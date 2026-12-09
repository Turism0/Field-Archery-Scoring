using System.Diagnostics;
using System.Security.Claims;
using Dapper;
using FieldArcheryApi.Auth;
using FieldArcheryApi.Data;

namespace FieldArcheryApi.Admin;

/// <summary>
/// 3.2.34 (Pete): the Owner's System tile.
///   GET /api/admin/system → { apiVersion, dotnetVersion (3.2.55), schemaVersion, requiredSchema, schemaOk, sqlServerVersion, databaseMs, serverTimeUtc,
///       startedUtc, counts: { archers, activeArchers30d, rounds, finishedRounds, roundsLast7d, publicLocations,
///       privateLocations, liveGroups, signedInDevices }, apps: [{ app, lastSeenUtc }], jobs: { resultsCheckedUtc,
///       handicapFittedUtc } } – Owner only (403 otherwise).
/// </summary>
public static class SystemEndpoints
{
    private static readonly DateTime StartedUtc = Process.GetCurrentProcess().StartTime.ToUniversalTime();

    public static void MapSystemEndpoints(this WebApplication app) =>
        app.MapGet("/api/admin/system", SystemStatus).RequireAuthorization();

    private sealed record Counts(int Archers, int ActiveArchers30d, int Rounds, int FinishedRounds, int RoundsLast7d,
        int PublicLocations, int PrivateLocations, int LiveGroups, int SignedInDevices);

    private static async Task<IResult> SystemStatus(ClaimsPrincipal user, HttpContext http, Db db, CancellationToken ct)
    {
        if (!user.IsOwner()) return Results.Json(new { error = "not_owner", message = "Only the Owner can see this." }, statusCode: 403);
        var watch = Stopwatch.StartNew();
        await using var conn = await db.OpenAsync(ct);
        var schema = await conn.ExecuteScalarAsync<int?>(new CommandDefinition("SELECT MAX(Version) FROM dbo.SchemaVersion;", cancellationToken: ct));
        var databaseMs = (int)watch.ElapsedMilliseconds;
        var sqlVersion = await conn.ExecuteScalarAsync<string>(new CommandDefinition("SELECT CAST(SERVERPROPERTY('ProductVersion') AS nvarchar(40));", cancellationToken: ct));
        var counts = await conn.QuerySingleAsync<Counts>(new CommandDefinition("""
            SELECT
              (SELECT COUNT(*) FROM dbo.Archer) AS Archers,
              (SELECT COUNT(DISTINCT ArcherId) FROM dbo.AuthToken WHERE LastUsedUtc >= DATEADD(day, -30, SYSUTCDATETIME())) AS ActiveArchers30d,
              (SELECT COUNT(*) FROM dbo.Round WHERE IsDeleted = 0) AS Rounds,
              (SELECT COUNT(*) FROM dbo.Round WHERE IsDeleted = 0 AND Status = 'COMPLETED') AS FinishedRounds,
              (SELECT COUNT(*) FROM dbo.Round WHERE IsDeleted = 0 AND ServerUpdatedUtc >= DATEADD(day, -7, SYSUTCDATETIME())) AS RoundsLast7d,
              (SELECT COUNT(*) FROM dbo.ShootLocation WHERE MergedIntoId IS NULL AND IsPrivate = 0) AS PublicLocations,
              (SELECT COUNT(*) FROM dbo.ShootLocation WHERE MergedIntoId IS NULL AND IsPrivate = 1) AS PrivateLocations,
              (SELECT COUNT(*) FROM dbo.ScoreGroup WHERE Status <> 'CLOSED') AS LiveGroups,
              (SELECT COUNT(*) FROM dbo.AuthToken WHERE LastUsedUtc >= DATEADD(day, -30, SYSUTCDATETIME())) AS SignedInDevices;
            """, cancellationToken: ct));
        var jobs = await conn.QuerySingleAsync<(DateTime? ResultsCheckedUtc, DateTime? HandicapFittedUtc)>(new CommandDefinition("""
            SELECT (SELECT MAX(CheckedUtc) FROM dbo.ChampEvent), (SELECT MAX(FittedUtc) FROM dbo.HandicapModel);
            """, cancellationToken: ct));
        return Results.Ok(new
        {
            apiVersion = ApiInfo.Version,
            // 3.2.55 (Pete): the .NET runtime the API is running on (e.g. "10.0.1"), and what the OS is.
            dotnetVersion = Environment.Version.ToString(),
            os = System.Runtime.InteropServices.RuntimeInformation.OSDescription,
            schemaVersion = schema,
            requiredSchema = SchemaGuard.Required,
            schemaOk = schema >= SchemaGuard.Required,
            sqlServerVersion = sqlVersion,
            databaseMs,
            serverTimeUtc = DateTime.UtcNow,
            startedUtc = StartedUtc,
            // Your address as the rate limits see it: your phone's public IP once NPM passes Cloudflare's CF-Connecting-IP on
            // (a Cloudflare address means NPM's realip isn't set up; a 192.168.x one means you're at home).
            yourIp = http.Connection.RemoteIpAddress?.ToString(),
            counts,
            apps = AppVersionCheck.Seen.OrderByDescending(a => a.Value).Select(a => new { app = a.Key, lastSeenUtc = a.Value }),
            jobs = new { resultsCheckedUtc = jobs.ResultsCheckedUtc, handicapFittedUtc = jobs.HandicapFittedUtc },
        });
    }
}
