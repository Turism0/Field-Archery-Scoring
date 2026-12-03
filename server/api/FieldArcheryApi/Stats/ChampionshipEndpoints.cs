using System.Security.Claims;
using Dapper;
using Microsoft.Data.SqlClient;
using FieldArcheryApi.Auth;
using FieldArcheryApi.Data;
using FieldArcheryApi.Locations;

namespace FieldArcheryApi.Stats;

/// <summary>
/// 3.2.34 (Pete): the Championships page – the Nationals and 3D Championships results the jobs read from the published
/// results (ChampEvent / ChampResult, also used for the handicap fit), as statistics only: no names or clubs.
///   GET /api/championships → { events: [{ champs, year, status, entries, targetsPerDay }],
///       classes: [{ champs, year, style, cls, entries, first, second, third, average }] }
///   champs NATIONALS or 3DS; status RESULTS (scores), PLACINGS (positions only: first/second/third/average null) or NONE.
/// 3.2.42 (Pete): where each year's championship was held (ChampVenue, SQL 021), kept by Admins and the Owner:
///   GET    /api/championships/venues → { venues: [{ champs, year, locationId, name }] } (locationId null for a name only)
///   PUT    /api/championships/venues/{champs}/{year} { locationId } or { name } → the venue; Admins and the Owner
///          (a public shoot location, not a championship; or a name, 2–60 characters)
///   DELETE /api/championships/venues/{champs}/{year} → 204; Admins and the Owner
/// </summary>
public static class ChampionshipEndpoints
{
    public static void MapChampionshipEndpoints(this WebApplication app)
    {
        app.MapGet("/api/championships", Get).RequireAuthorization();
        app.MapGet("/api/championships/venues", GetVenues).RequireAuthorization();
        app.MapPut("/api/championships/venues/{champs}/{year:int}", SetVenue).RequireAuthorization();
        app.MapDelete("/api/championships/venues/{champs}/{year:int}", ClearVenue).RequireAuthorization();
    }

    public sealed record Venue(string Champs, int Year, Guid? LocationId, string Name);
    private sealed record VenueRow(string Champs, short Year, Guid? LocationId, string Name);
    public sealed record VenueRequest(Guid? LocationId, string? Name);

    /// <summary>
    /// The venues set ([champs] null: both championships). A venue that's a shoot location shows its current name and id
    /// (merges are followed when they happen); if that location has gone or been made private, the name it had.
    /// </summary>
    public static async Task<List<Venue>> VenuesAsync(SqlConnection conn, string? champs, CancellationToken ct) =>
        (await conn.QueryAsync<VenueRow>(new CommandDefinition("""
            SELECT v.Champs, v.[Year], l.LocationId, COALESCE(l.Name, v.VenueName) AS Name
            FROM dbo.ChampVenue v
            LEFT JOIN dbo.ShootLocation l ON l.LocationId = v.VenueLocationId AND l.MergedIntoId IS NULL AND l.IsPrivate = 0
            WHERE @champs IS NULL OR v.Champs = @champs
            ORDER BY v.[Year] DESC, v.Champs DESC;
            """, new { champs }, cancellationToken: ct))).Select(v => new Venue(v.Champs, v.Year, v.LocationId, v.Name)).ToList();

    private static async Task<IResult> GetVenues(Db db, CancellationToken ct)
    {
        await using var conn = await db.OpenAsync(ct);
        var venues = await VenuesAsync(conn, null, ct);
        return Results.Ok(new { venues = venues.Select(v => new { champs = v.Champs, year = v.Year, locationId = v.LocationId, name = v.Name }) });
    }

    private static IResult? VenueProblem(ClaimsPrincipal user, string champs, int year)
    {
        if (!user.IsAdmin()) return Error(403, "not_admin", "Only an Admin can set where a championship was held.");
        if (champs is not ("NATIONALS" or "3DS")) return Error(404, "no_such_championship", "That isn't a championship (NATIONALS or 3DS).");
        if (year is < 1900 or > 2200) return Error(400, "invalid_year", "The year must be 1900 to 2200.");
        return null;
    }

    private static async Task<IResult> SetVenue(string champs, int year, VenueRequest req, ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        champs = champs.ToUpperInvariant();
        if (VenueProblem(user, champs, year) is { } bad) return bad;
        await using var conn = await db.OpenAsync(ct);
        Guid? locationId = null;
        string name;
        if (req.LocationId is { } id)
        {
            // A public shoot location (following merges), not a championship.
            if (await LocationEndpoints.CurrentAsync(conn, id, null, ct) is not { } current)
                return Error(404, "no_such_location", "There's no location with that id.");
            var ok = await conn.ExecuteScalarAsync<int>(new CommandDefinition(
                "SELECT COUNT(*) FROM dbo.ShootLocation WHERE LocationId = @id AND IsPrivate = 0 AND Championship IS NULL;",
                new { id = current.LocationId }, cancellationToken: ct)) > 0;
            if (!ok) return Error(400, "invalid_venue", "Choose a public shoot location (not a championship) for the venue.");
            locationId = current.LocationId;
            name = current.Name;
        }
        else
        {
            name = string.Join(' ', (req.Name ?? "").Split(' ', StringSplitOptions.RemoveEmptyEntries));
            if (name.Length is < 2 or > 60) return Error(400, "invalid_name", "The venue's name is 2 to 60 characters.");
        }
        await conn.ExecuteAsync(new CommandDefinition("""
            MERGE dbo.ChampVenue WITH (HOLDLOCK) AS t
            USING (SELECT @champs AS Champs, @year AS [Year]) AS s ON t.Champs = s.Champs AND t.[Year] = s.[Year]
            WHEN MATCHED THEN UPDATE SET VenueLocationId = @locationId, VenueName = @name, SetById = @by, SetUtc = SYSUTCDATETIME()
            WHEN NOT MATCHED THEN INSERT (Champs, [Year], VenueLocationId, VenueName, SetById) VALUES (@champs, @year, @locationId, @name, @by);
            """, new { champs, year, locationId, name, by = user.ArcherId() }, cancellationToken: ct));
        return Results.Ok(new { champs, year, locationId, name });
    }

    private static async Task<IResult> ClearVenue(string champs, int year, ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        champs = champs.ToUpperInvariant();
        if (VenueProblem(user, champs, year) is { } bad) return bad;
        await using var conn = await db.OpenAsync(ct);
        await conn.ExecuteAsync(new CommandDefinition(
            "DELETE dbo.ChampVenue WHERE Champs = @champs AND [Year] = @year;", new { champs, year }, cancellationToken: ct));
        return Results.NoContent();
    }

    private static IResult Error(int status, string code, string message) =>
        Results.Json(new { error = code, message }, statusCode: status);

    private sealed record EventRow(string Champs, short Year, string Status, int Entries, byte? TargetsPerDay);
    private sealed record ClassRow(string Champs, short Year, string Style, string Cls, int Entries, int? First, int? Second, int? Third, double? Average);

    private static async Task<IResult> Get(Db db, CancellationToken ct)
    {
        await using var conn = await db.OpenAsync(ct);
        var events = await conn.QueryAsync<EventRow>(new CommandDefinition("""
            SELECT e.Champs, e.[Year], e.Status, (SELECT COUNT(*) FROM dbo.ChampResult r WHERE r.EventId = e.EventId) AS Entries, e.TargetsPerDay
            FROM dbo.ChampEvent e WHERE e.Status <> 'NONE'
            ORDER BY e.[Year] DESC, e.Champs DESC;
            """, cancellationToken: ct));
        var classes = await conn.QueryAsync<ClassRow>(new CommandDefinition("""
            SELECT e.Champs, e.[Year], r.Style, r.Class AS Cls, COUNT(*) AS Entries,
                   CASE WHEN e.Status = 'RESULTS' THEN CAST(MAX(CASE WHEN r.Position = 1 THEN r.Total END) AS int) END AS First,
                   CASE WHEN e.Status = 'RESULTS' THEN CAST(MAX(CASE WHEN r.Position = 2 THEN r.Total END) AS int) END AS Second,
                   CASE WHEN e.Status = 'RESULTS' THEN CAST(MAX(CASE WHEN r.Position = 3 THEN r.Total END) AS int) END AS Third,
                   CASE WHEN e.Status = 'RESULTS' THEN AVG(CAST(r.Total AS float)) END AS Average
            FROM dbo.ChampResult r JOIN dbo.ChampEvent e ON e.EventId = r.EventId
            WHERE e.Status <> 'NONE'
            GROUP BY e.Champs, e.[Year], e.Status, r.Style, r.Class
            ORDER BY e.[Year] DESC, e.Champs DESC, r.Style, r.Class;
            """, cancellationToken: ct));
        return Results.Ok(new
        {
            events = events.Select(e => new { champs = e.Champs, year = (int)e.Year, status = e.Status, entries = e.Entries, targetsPerDay = (int?)e.TargetsPerDay }),
            classes = classes.Select(c => new
            {
                champs = c.Champs, year = (int)c.Year, style = c.Style, cls = c.Cls, entries = c.Entries,
                first = c.First, second = c.Second, third = c.Third, average = c.Average is { } a ? Math.Round(a, 1) : (double?)null,
            }),
        });
    }
}
