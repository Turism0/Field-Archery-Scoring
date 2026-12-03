using Dapper;
using FieldArcheryApi.Data;

namespace FieldArcheryApi.Admin;

/// <summary>
/// 3.2.34 (Pete, after 28 Nov: the API was deployed before SQL 020 was run, and archers with private locations got
/// errors). The API knows the database schema it needs; while the database is older, every /api call gets 503
/// database_out_of_date naming the script to run, and /health says so. Checked at most once a minute.
/// </summary>
public static class SchemaGuard
{
    /// <summary>The schema version this API needs, and the script that brings the database up to it.</summary>
    public const int Required = 17;
    public const string RequiredScript = "021_championship_locations.sql";

    private static int? _found;
    private static DateTime _checkedUtc = DateTime.MinValue;
    private static readonly SemaphoreSlim Gate = new(1, 1);

    /// <summary>The database's schema version (cached for a minute), or null if it can't be read.</summary>
    public static async Task<int?> CurrentAsync(Db db, CancellationToken ct, bool fresh = false)
    {
        if (!fresh && _found is not null && DateTime.UtcNow - _checkedUtc < TimeSpan.FromMinutes(1)) return _found;
        await Gate.WaitAsync(ct);
        try
        {
            await using var conn = await db.OpenAsync(ct);
            _found = await conn.ExecuteScalarAsync<int?>(new CommandDefinition("SELECT MAX(Version) FROM dbo.SchemaVersion;", cancellationToken: ct));
            _checkedUtc = DateTime.UtcNow;
            return _found;
        }
        finally { Gate.Release(); }
    }

    public static string Message(int? found) =>
        $"The database is at schema version {found?.ToString() ?? "unknown"} but this API ({ApiInfo.Version}) needs {Required}. " +
        $"Run server/sql/{RequiredScript} (and any scripts before it) in SSMS.";

    public static void UseSchemaGuard(this WebApplication app) => app.Use(async (ctx, next) =>
    {
        if (ctx.Request.Path.StartsWithSegments("/api"))
        {
            int? found;
            try { found = await CurrentAsync(ctx.RequestServices.GetRequiredService<Db>(), ctx.RequestAborted); }
            catch { found = null; }   // database unreachable: let the call fail as it would have
            if (found is { } f && f < Required)
            {
                ctx.Response.StatusCode = StatusCodes.Status503ServiceUnavailable;
                await ctx.Response.WriteAsJsonAsync(new { error = "database_out_of_date", message = Message(f), schemaVersion = f, requiredSchema = Required });
                return;
            }
        }
        await next();
    });
}
