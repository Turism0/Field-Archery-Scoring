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
/// 3.2.45 (Pete): a venue's map pin (SQL 022). An archer starting a round there sends their GPS position:
///   POST   /api/championships/venues/{champs}/{year}/pin { latitude, longitude } → { placed, venue }: only placed when
///          nothing at all is set for that year (any signed-in archer); otherwise placed = false and nothing changes
///   PUT    /api/championships/venues/{champs}/{year}/pin { latitude, longitude } → the venue: moves the pin; whoever
///          placed it, Admins and the Owner
///   A venue in GET is { champs, year, locationId, name, named, latitude, longitude, canMovePin }: named false for a
///   venue that's only a pin (name is then "(not named yet)" for older apps); latitude / longitude its pin (null: none).
///   Setting the name or location keeps the pin.
/// </summary>
public static class ChampionshipEndpoints
{
    public static void MapChampionshipEndpoints(this WebApplication app)
    {
        app.MapGet("/api/championships", Get).RequireAuthorization();
        app.MapGet("/api/championships/venues", GetVenues).RequireAuthorization();
        app.MapPut("/api/championships/venues/{champs}/{year:int}", SetVenue).RequireAuthorization();
        app.MapDelete("/api/championships/venues/{champs}/{year:int}", ClearVenue).RequireAuthorization();
        app.MapPost("/api/championships/venues/{champs}/{year:int}/pin", PlacePin).RequireAuthorization();   // 3.2.45
        app.MapPut("/api/championships/venues/{champs}/{year:int}/pin", MovePin).RequireAuthorization();
        app.MapGet("/api/championships/{champs}/{year:int}/summary", Summary).RequireAuthorization();   // 3.2.48
        app.MapDelete("/api/championships/{champs}/{year:int}", RemoveYear).RequireAuthorization();   // 3.2.52
    }

    private sealed class ResultsRow { public string Status { get; set; } = ""; public int Entries { get; set; } public int Classes { get; set; } }
    private sealed class AppRow { public int Rounds { get; set; } public int Archers { get; set; } public double? PerTarget { get; set; } }

    /// <summary>
    /// 3.2.48 (Pete): one year's championship in brief, for its venue pin on the map –
    /// { champs, year, venue, results: { status, entries, classes } (null: none loaded), app: { rounds, archers, perTarget } }.
    /// results are the published NFAS results; app is finished rounds scored in this app at the championship's location
    /// that year (perTarget: the average score per target). Statistics only.
    /// </summary>
    private static async Task<IResult> Summary(string champs, int year, ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        champs = champs.ToUpperInvariant();
        if (champs is not ("NATIONALS" or "3DS")) return Error(404, "no_such_championship", "That isn't a championship (NATIONALS or 3DS).");
        await using var conn = await db.OpenAsync(ct);
        var results = await conn.QuerySingleOrDefaultAsync<ResultsRow>(new CommandDefinition("""
            SELECT e.Status, (SELECT COUNT(*) FROM dbo.ChampResult r WHERE r.EventId = e.EventId) AS Entries,
                   (SELECT COUNT(*) FROM (SELECT DISTINCT r.Style, r.Class FROM dbo.ChampResult r WHERE r.EventId = e.EventId) c) AS Classes
            FROM dbo.ChampEvent e WHERE e.Champs = @champs AND e.[Year] = @year AND e.Status <> 'NONE';
            """, new { champs, year }, cancellationToken: ct));
        var app = await conn.QuerySingleAsync<AppRow>(new CommandDefinition("""
            SELECT COUNT(*) AS Rounds, COUNT(DISTINCT r.ArcherId) AS Archers,
                   AVG(CAST(r.TotalPoints AS float) / NULLIF(r.TargetCount, 0)) AS PerTarget
            FROM dbo.Round r JOIN dbo.ShootLocation l ON l.LocationId = r.LocationId AND l.Championship = @champs
            WHERE r.Status = 'COMPLETED' AND r.IsDeleted = 0 AND YEAR(r.ShootDate) = @year;
            """, new { champs, year }, cancellationToken: ct));
        var venue = (await VenuesAsync(conn, champs, ct)).FirstOrDefault(v => v.Year == year);
        return Results.Ok(new
        {
            champs, year,
            venue = venue?.Json(user),
            results = results is null ? null : new { status = results.Status, entries = results.Entries, classes = results.Classes },
            app = new { rounds = app.Rounds, archers = app.Archers, perTarget = app.PerTarget is { } p ? Math.Round(p, 1) : (double?)null },
        });
    }

    /// <summary>[Name] null: only a pin so far (3.2.45). [Latitude] / [Longitude]: the venue's own pin; [PinById] who placed it.</summary>
    public sealed record Venue(string Champs, int Year, Guid? LocationId, string? Name, double? Latitude, double? Longitude, Guid? PinById)
    {
        public const string NotNamed = "(not named yet)";
        public bool CanMovePin(ClaimsPrincipal user) => Latitude is not null && (user.IsAdmin() || (PinById is { } by && by == user.ArcherId()));
        public object Json(ClaimsPrincipal user) => new
        {
            champs = Champs, year = Year, locationId = LocationId, name = Name ?? NotNamed, named = Name is not null,
            latitude = Latitude, longitude = Longitude, canMovePin = CanMovePin(user),
        };
    }
    /// <summary>3.2.47: a class Dapper fills by property name (not a record matched by constructor), so a column's type can differ slightly.</summary>
    private sealed class VenueRow
    {
        public string Champs { get; set; } = "";
        public int Year { get; set; }
        public Guid? LocationId { get; set; }
        public string? Name { get; set; }
        public decimal? PinLatitude { get; set; }
        public decimal? PinLongitude { get; set; }
        public Guid? PinById { get; set; }
    }
    public sealed record VenueRequest(Guid? LocationId, string? Name);
    public sealed record PinRequest(double? Latitude, double? Longitude);

    /// <summary>
    /// The venues set ([champs] null: both championships). A venue that's a shoot location shows its current name and id
    /// (merges are followed when they happen); if that location has gone or been made private, the name it had.
    /// </summary>
    public static async Task<List<Venue>> VenuesAsync(SqlConnection conn, string? champs, CancellationToken ct) =>
        (await conn.QueryAsync<VenueRow>(new CommandDefinition("""
            SELECT v.Champs, v.[Year], l.LocationId, COALESCE(l.Name, v.VenueName) AS Name, v.PinLatitude, v.PinLongitude, v.PinById
            FROM dbo.ChampVenue v
            LEFT JOIN dbo.ShootLocation l ON l.LocationId = v.VenueLocationId AND l.MergedIntoId IS NULL AND l.IsPrivate = 0
            WHERE @champs IS NULL OR v.Champs = @champs
            ORDER BY v.[Year] DESC, v.Champs DESC;
            """, new { champs }, cancellationToken: ct))).Select(v => new Venue(v.Champs, v.Year, v.LocationId, v.Name,
                (double?)v.PinLatitude, (double?)v.PinLongitude, v.PinById)).ToList();

    private static async Task<IResult> GetVenues(ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        // 3.2.49: the 3.2.47 Owner-only error details are gone again (security review); errors are handled as everywhere else.
        await using var conn = await db.OpenAsync(ct);
        var venues = await VenuesAsync(conn, null, ct);
        return Results.Ok(new { venues = venues.Select(v => v.Json(user)).ToList() });
    }

    private static IResult? PinProblem(string champs, int year, PinRequest req)
    {
        if (champs is not ("NATIONALS" or "3DS")) return Error(404, "no_such_championship", "That isn't a championship (NATIONALS or 3DS).");
        if (year is < 1900 or > 2200) return Error(400, "invalid_year", "The year must be 1900 to 2200.");
        if (req.Latitude is not (>= -90 and <= 90) || req.Longitude is not (>= -180 and <= 180))
            return Error(400, "invalid_position", "Send a latitude and longitude.");
        return null;
    }

    /// <summary>3.2.45: the GPS position of an archer starting a round there becomes the pin if nothing's set for that year.</summary>
    private static async Task<IResult> PlacePin(string champs, int year, PinRequest req, ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        champs = champs.ToUpperInvariant();
        if (PinProblem(champs, year, req) is { } bad) return bad;
        // 3.2.49 (security review): archers can only start this year's venue; other years are for Admins and the Owner.
        if (year != DateTime.UtcNow.Year && !user.IsAdmin())
            return Error(403, "not_this_year", "Only this year's championship venue can be put on the map from a round.");
        await using var conn = await db.OpenAsync(ct);
        var placed = await conn.ExecuteAsync(new CommandDefinition("""
            INSERT dbo.ChampVenue (Champs, [Year], VenueLocationId, VenueName, SetById, PinLatitude, PinLongitude, PinById, PinUtc)
            SELECT @champs, @year, NULL, NULL, @by, @lat, @lon, @by, SYSUTCDATETIME()
            WHERE NOT EXISTS (SELECT 1 FROM dbo.ChampVenue WITH (UPDLOCK, HOLDLOCK) WHERE Champs = @champs AND [Year] = @year);
            """, new { champs, year, lat = Math.Round(req.Latitude!.Value, 5), lon = Math.Round(req.Longitude!.Value, 5), by = user.ArcherId() },
            cancellationToken: ct)) > 0;
        var venue = (await VenuesAsync(conn, champs, ct)).FirstOrDefault(v => v.Year == year);
        return Results.Ok(new { placed, venue = venue?.Json(user) });
    }

    /// <summary>3.2.45: moves a venue's pin – whoever placed it, Admins and the Owner.</summary>
    private static async Task<IResult> MovePin(string champs, int year, PinRequest req, ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        champs = champs.ToUpperInvariant();
        if (PinProblem(champs, year, req) is { } bad) return bad;
        await using var conn = await db.OpenAsync(ct);
        var venue = (await VenuesAsync(conn, champs, ct)).FirstOrDefault(v => v.Year == year);
        if (venue?.Latitude is null) return Error(404, "no_pin", "That year's venue isn't on the map.");
        if (!venue.CanMovePin(user)) return Error(403, "not_yours", "Only whoever put the venue on the map, or an Admin, can move it.");
        await conn.ExecuteAsync(new CommandDefinition("""
            UPDATE dbo.ChampVenue SET PinLatitude = @lat, PinLongitude = @lon, PinUtc = SYSUTCDATETIME()
            WHERE Champs = @champs AND [Year] = @year;
            """, new { champs, year, lat = Math.Round(req.Latitude!.Value, 5), lon = Math.Round(req.Longitude!.Value, 5) }, cancellationToken: ct));
        venue = (await VenuesAsync(conn, champs, ct)).First(v => v.Year == year);
        return Results.Ok(venue.Json(user));
    }

    private static IResult? VenueProblem(ClaimsPrincipal user, string champs, int year)
    {
        if (!user.IsAdmin()) return Error(403, "not_admin", "Only an Admin can set where a championship was held.");
        if (champs is not ("NATIONALS" or "3DS")) return Error(404, "no_such_championship", "That isn't a championship (NATIONALS or 3DS).");
        if (year is < 1900 or > 2200) return Error(400, "invalid_year", "The year must be 1900 to 2200.");
        return null;
    }

    /// <summary>
    /// 3.2.52 (Pete): Admins and the Owner take a year off a championship, e.g. one added by mistake for a year with no
    /// championship: its venue and pin go, and rounds (live groups, round requests) at the championship that year lose the
    /// location, so their archers can choose another. Rounds are marked changed so phones download them.
    /// </summary>
    private static async Task<IResult> RemoveYear(string champs, int year, ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        champs = champs.ToUpperInvariant();
        if (VenueProblem(user, champs, year) is { } bad) return bad;
        await using var conn = await db.OpenAsync(ct);
        await using var tx = await conn.BeginTransactionAsync(ct);
        var cleared = await conn.ExecuteScalarAsync<int>(new CommandDefinition("""
            DECLARE @loc TABLE (LocationId UNIQUEIDENTIFIER PRIMARY KEY);
            INSERT @loc SELECT LocationId FROM dbo.ShootLocation WHERE Championship = @champs;
            UPDATE dbo.Round
            SET LocationId = NULL, ClientUpdatedUtc = DATEADD(millisecond, 1, ClientUpdatedUtc), ServerUpdatedUtc = SYSUTCDATETIME()
            WHERE LocationId IN (SELECT LocationId FROM @loc) AND YEAR(ShootDate) = @year;
            DECLARE @rounds INT = @@ROWCOUNT;
            UPDATE dbo.ScoreGroup SET LocationId = NULL, UpdatedUtc = SYSUTCDATETIME()
            WHERE LocationId IN (SELECT LocationId FROM @loc) AND YEAR(ShootDate) = @year;
            UPDATE dbo.RoundOffer SET LocationId = NULL, UpdatedUtc = SYSUTCDATETIME()
            WHERE LocationId IN (SELECT LocationId FROM @loc) AND YEAR(ShootDate) = @year;
            DELETE dbo.ChampVenue WHERE Champs = @champs AND [Year] = @year;
            SELECT @rounds;
            """, new { champs, year }, tx, cancellationToken: ct));
        await tx.CommitAsync(ct);
        return Results.Ok(new { champs, year, roundsCleared = cleared });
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
