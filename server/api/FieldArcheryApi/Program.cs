// Field Archery Scoring API.
// Runs on Odin under IIS, behind Nginx Proxy Manager at https://fieldarchery.fnurble.co.uk (the API, used by the apps)
// and https://fieldarcheryscoring.fnurble.co.uk (the public website: web app, privacy policy, account deletion; 2.6.03).
// The connection string (with the fieldarchery_api password) lives in appsettings.Production.json
// on the server only; it is never committed to Git.

using System.Data;
using System.Net;
using System.Threading.RateLimiting;
using Dapper;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.HttpOverrides;
using Microsoft.AspNetCore.StaticFiles;
using FieldArcheryApi;
using FieldArcheryApi.Admin;
using FieldArcheryApi.Auth;
using FieldArcheryApi.Data;
using FieldArcheryApi.Equipment;
using FieldArcheryApi.Friends;
using FieldArcheryApi.Groups;
using FieldArcheryApi.Handicap;
using FieldArcheryApi.Locations;
using FieldArcheryApi.Offers;
using FieldArcheryApi.Rounds;
using FieldArcheryApi.Stats;
using FieldArcheryApi.Weather;

var builder = WebApplication.CreateBuilder(args);

// "FieldArchery" (2.0.14 on); settings files from before the rename call it "Nfas", which still works.
var connectionString = builder.Configuration.GetConnectionString("FieldArchery");
if (string.IsNullOrWhiteSpace(connectionString)) connectionString = builder.Configuration.GetConnectionString("Nfas");
if (string.IsNullOrWhiteSpace(connectionString))
{
    throw new InvalidOperationException(
        "Connection string 'FieldArchery' is missing. Create appsettings.Production.json next to FieldArcheryApi.dll " +
        "(copy appsettings.Production.json.example) and put the fieldarchery_api password in it.");
}

// Send C# dates to SQL Server as datetime2 (exact). Dapper's default is the old datetime type,
// which rounds to ~3 ms and breaks "is this copy newer?" comparisons.
SqlMapper.AddTypeMap(typeof(DateTime), DbType.DateTime2);
SqlMapper.AddTypeMap(typeof(DateTime?), DbType.DateTime2);

builder.Services.AddSingleton(new Db(connectionString));
builder.Services.AddSingleton<TokenService>();
// 3.2.17: weather for rounds from Open-Meteo, looked up in the background (Weather/WeatherService.cs).
builder.Services.AddHttpClient("weather", c =>
{
    c.Timeout = TimeSpan.FromSeconds(20);
    c.DefaultRequestHeaders.UserAgent.ParseAdd("FieldArcheryScoring/1.0 (+https://fieldarcheryscoring.fnurble.co.uk)");
});
builder.Services.AddHostedService<WeatherService>();
builder.Services.AddProblemDetails();

// Behind Nginx Proxy Manager: trust its X-Forwarded-For so rate limits see each phone's IP,
// not NPM's. KnownProxies (appsettings.json) must be the address NPM connects to Odin from.
builder.Services.Configure<ForwardedHeadersOptions>(o =>
{
    o.ForwardedHeaders = ForwardedHeaders.XForwardedFor | ForwardedHeaders.XForwardedProto;
    foreach (var ip in builder.Configuration.GetSection("ForwardedHeaders:KnownProxies").Get<string[]>() ?? [])
    {
        o.KnownProxies.Add(IPAddress.Parse(ip));
    }
});

builder.Services
    .AddAuthentication(TokenAuthHandler.SchemeName)
    .AddScheme<AuthenticationSchemeOptions, TokenAuthHandler>(TokenAuthHandler.SchemeName, _ => { });
builder.Services.AddAuthorization();

// Slows down password guessing: limited sign-in attempts per IP per minute (kept in memory only, not logged).
// 3.2.05 (Pete): 120, not 30. A club on shared Wi-Fi (or a mobile network sharing addresses) is one IP address, and
// each account still locks for 15 minutes after 5 wrong passwords, so a higher limit here costs little.
// 3.2.34 (agreed with Gemini): sliding windows per caller's IP (NPM passes the phone's real IP from Cloudflare's
// CF-Connecting-IP; see docs/SERVER_SETUP.md). Sign-in etc. 10 a minute; password reset and recovery codes 5 per
// 15 minutes; joining a live group 20 a minute (a club car park on one hotspot).
var rateConfig = builder.Configuration.GetSection("RateLimits");
builder.Services.AddRateLimiter(o =>
{
    o.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    // Callers on the home network (the test scripts, via Pi-hole straight to NPM) aren't limited.
    var exemptLan = rateConfig.GetValue("ExemptLan", true);
    // Home's public IP (the test scripts reach the API through Cloudflare, so they arrive from it, not the LAN).
    var exemptIps = (rateConfig.GetSection("ExemptIps").Get<string[]>() ?? [])
        .Select(x => IPAddress.TryParse(x, out var a) ? a : null).OfType<IPAddress>().ToHashSet();
    void Policy(string name, int permits, TimeSpan window) => o.AddPolicy(name, ctx =>
    {
        var ip = ctx.Connection.RemoteIpAddress;
        // 3.2.49 (security review): a LAN address only counts as home when no X-Forwarded-For is left over. If NPM isn't
        // trusted (KnownProxies wrong), its header stays and every caller looks like NPM's LAN address: they then share one
        // allowance instead of all going unlimited.
        var lan = ip is not null && exemptLan && RateLimits.IsLan(ip) && !ctx.Request.Headers.ContainsKey("X-Forwarded-For");
        if (ip is not null && (lan || exemptIps.Contains(ip.IsIPv4MappedToIPv6 ? ip.MapToIPv4() : ip)))
            return RateLimitPartition.GetNoLimiter("exempt");
        return RateLimitPartition.GetSlidingWindowLimiter(ip?.ToString() ?? "unknown",
            _ => new SlidingWindowRateLimiterOptions { PermitLimit = permits, Window = window, SegmentsPerWindow = 3, QueueLimit = 0 });
    });
    Policy(RateLimits.Auth, rateConfig.GetValue("AuthPerMinute", 10), TimeSpan.FromMinutes(1));
    Policy(RateLimits.Reset, rateConfig.GetValue("ResetPer15Minutes", 5), TimeSpan.FromMinutes(15));
    Policy(RateLimits.Join, rateConfig.GetValue("JoinPerMinute", 20), TimeSpan.FromMinutes(1));
});

var app = builder.Build();

app.UseForwardedHeaders();
app.UseSecurityHeaders();   // 3.2.06: browser security headers on everything (SecurityHeaders.cs)
// The web app (2.5, built from web/ into wwwroot/app): /app/ for iPhones and any browser. The page, service worker and
// manifest are always re-checked so updates reach phones; everything else has a content hash in its name.
var types = new FileExtensionContentTypeProvider();
types.Mappings[".webmanifest"] = "application/manifest+json";
// 2.6.03 (Pete): the website's public address is Web:PublicHost; the apps keep using the API's address. Pages opened at
// the old address (Web:RedirectFrom) go to the new one: the web app's pages, /privacy and /delete-account (GET only, so
// the apps and form posts are never redirected). The web app's files aren't redirected either, so a copy installed at
// the old address can still update (and then tells you about the new address). / on the public address is the home page.
var publicHost = app.Configuration["Web:PublicHost"];
var redirectFrom = app.Configuration.GetSection("Web:RedirectFrom").Get<string[]>() ?? [];
if (!string.IsNullOrWhiteSpace(publicHost))
{
    app.Use(async (ctx, next) =>
    {
        var host = ctx.Request.Host.Host;
        var path = ctx.Request.Path.Value ?? "/";
        var isGet = HttpMethods.IsGet(ctx.Request.Method) || HttpMethods.IsHead(ctx.Request.Method);
        // 3.2.56 (Pete): / on the public address is the website's home page (wwwroot/home.html: what the app is, Google
        // Play, the iPhone web app), so archers find it on Google. It used to go straight to the web app at /app/.
        if (isGet && string.Equals(host, publicHost, StringComparison.OrdinalIgnoreCase) && path == "/")
            ctx.Request.Path = "/home.html";
        var page = path is "/privacy" or "/delete-account" or "/app" or "/app/" ||
                   (path.StartsWith("/help", StringComparison.OrdinalIgnoreCase) && !Path.HasExtension(path)) ||   // 3.2.56
                   (path.StartsWith("/app/", StringComparison.OrdinalIgnoreCase) && (!Path.HasExtension(path) || path.EndsWith(".html", StringComparison.OrdinalIgnoreCase)));
        if (isGet && page && redirectFrom.Any(h => string.Equals(h, host, StringComparison.OrdinalIgnoreCase)))
        {
            ctx.Response.Redirect($"https://{publicHost}{path}{ctx.Request.QueryString}");
            return;
        }
        await next();
    });
}

// 2.5.01: only the exact /app is redirected (routing ignores a trailing slash, so a mapped /app also caught /app/ and looped).
app.Use(async (ctx, next) =>
{
    if (ctx.Request.Path.Value == "/app") { ctx.Response.Redirect("/app/"); return; }
    await next();
});
app.UseDefaultFiles();
app.UseStaticFiles(new StaticFileOptions
{
    ContentTypeProvider = types,
    OnPrepareResponse = ctx =>
    {
        // 2.7.02: the web app's files keep the same names every build, so the browser must check each time (a 304 if unchanged).
        if (ctx.File.Name is "index.html" or "sw.js" or "registerSW.js" or "manifest.webmanifest" or "index.js" or "index.css")
            ctx.Context.Response.Headers.CacheControl = "no-cache";
    },
});
app.UseSchemaGuard();   // 3.2.34: refuse /api calls while the database is older than this API needs
app.UseAppVersionCheck();   // 3.2.05: apps too old for this server are told to update (AppVersionCheck.cs)
app.UseRouting();   // after the static files, so /app/ is served as app/index.html before any endpoint is chosen
app.UseExceptionHandler();
app.UseStatusCodePages();
app.UseRateLimiter();
app.UseAuthentication();
app.UseAuthorization();

app.MapGet("/", () => Results.Text($"Field Archery Scoring API {ApiInfo.Version}"));

// 3.2.56 (Pete): search engines. The public address lists its pages (the home page, help, privacy policy, the web app); the
// API's own address asks not to be indexed at all.
app.MapGet("/robots.txt", (HttpContext ctx) =>
{
    var isPublic = !string.IsNullOrWhiteSpace(publicHost) && string.Equals(ctx.Request.Host.Host, publicHost, StringComparison.OrdinalIgnoreCase);
    return Results.Text(isPublic
        ? $"User-agent: *\nAllow: /\nDisallow: /api/\nDisallow: /delete-account\nSitemap: https://{publicHost}/sitemap.xml\n"
        : "User-agent: *\nDisallow: /\n", "text/plain");
});
app.MapGet("/sitemap.xml", (IWebHostEnvironment env) =>
{
    var site = $"https://{(string.IsNullOrWhiteSpace(publicHost) ? "fieldarcheryscoring.fnurble.co.uk" : publicHost)}";
    // 3.2.56 (Pete): the help pages too (wwwroot/help/<topic>/index.html, made by help/build.mjs).
    var helpDir = Path.Combine(env.WebRootPath ?? "wwwroot", "help");
    var help = Directory.Exists(helpDir)
        ? Directory.GetDirectories(helpDir).Where(d => File.Exists(Path.Combine(d, "index.html")))
            .Select(d => $"/help/{Path.GetFileName(d)}/").Order(StringComparer.Ordinal)
        : Enumerable.Empty<string>();
    var urls = new[] { "/", "/help/", "/app/", "/privacy" }.Concat(help).Select(u => $"  <url><loc>{site}{u}</loc></url>");
    return Results.Text("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n" +
        string.Join("\n", urls) + "\n</urlset>\n", "application/xml");
});

// Proves the API is running and can reach SQL Server on Mimir.
// Errors are logged (Windows Event Log, Application) but not shown to callers.
app.MapGet("/health", async (Db db, ILogger<Program> log, CancellationToken ct) =>
{
    try
    {
        await using var conn = await db.OpenAsync(ct);
        var schemaVersion = await conn.ExecuteScalarAsync<int?>(
            new CommandDefinition("SELECT MAX(Version) FROM dbo.SchemaVersion;", cancellationToken: ct));
        var behind = schemaVersion is null || schemaVersion < FieldArcheryApi.Admin.SchemaGuard.Required;   // 3.2.34

        return Results.Json(new
        {
            status = behind ? "database_out_of_date" : "ok",
            database = "ok",
            schemaVersion,
            requiredSchema = FieldArcheryApi.Admin.SchemaGuard.Required,
            message = behind ? FieldArcheryApi.Admin.SchemaGuard.Message(schemaVersion) : null,
            apiVersion = ApiInfo.Version,
            serverTimeUtc = DateTime.UtcNow,
        }, statusCode: behind ? StatusCodes.Status503ServiceUnavailable : StatusCodes.Status200OK);
    }
    catch (Exception ex)
    {
        log.LogError(ex, "Health check could not reach the database");
        return Results.Json(new
        {
            status = "error",
            database = "unreachable",
            apiVersion = ApiInfo.Version,
            serverTimeUtc = DateTime.UtcNow,
        }, statusCode: StatusCodes.Status503ServiceUnavailable);
    }
});

app.MapAuthEndpoints();
app.MapRoundEndpoints();
app.MapFriendEndpoints();
app.MapAdminEndpoints();
app.MapSystemEndpoints();
app.MapChampionshipEndpoints();   // 3.2.34: Championships page (stats only)   // 3.2.34: the Owner's System tile
app.MapLocationEndpoints();
app.MapLocationPageEndpoints();
app.MapGroupEndpoints();
app.MapOfferEndpoints();
app.MapHandicapEndpoints();
app.MapWeatherEndpoints();   // 3.2.17
app.MapCompareEndpoints();   // 3.2.17
app.MapEquipmentEndpoints();   // 3.2.24
app.MapAccountDeletion();   // API 2.4.02: POST /api/me/delete, /delete-account and /privacy pages
app.MapFallbackToFile("/app/{*path:nonfile}", "app/index.html");   // the web app's own pages (2.5)

app.Run();

// 3.2.15: every API change must keep older apps working; see docs/API_COMPATIBILITY.md and run server/tests/Test-OldApps.ps1.
static class ApiInfo
{
    public const string Version = "3.2.56";
}
