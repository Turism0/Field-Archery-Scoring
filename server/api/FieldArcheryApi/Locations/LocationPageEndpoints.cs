using System.Security.Claims;
using Dapper;
using FieldArcheryApi.Auth;
using FieldArcheryApi.Data;
using FieldArcheryApi.Rounds;

namespace FieldArcheryApi.Locations;

/// <summary>
/// Shoot location map and location page (API 1.7.03). All calls need "Authorization: Bearer &lt;token&gt;".
///   GET /api/locations/map         → { locations: [{ locationId, name, latitude, longitude, isPrivate, myRounds, rounds }] }
///                                    public live locations, plus your own private ones (not name-only ones, API 3.0);
///                                    3.2.31: the Owner also gets everyone's private ones, marked othersPrivate: true
///                                    (3.2.37: with createdBy, the username of the archer who named it);
///                                    3.2.33: checkSimilar: true on your private ones with a similar public one to look at;
///                                    myRounds = your finished rounds there, rounds = everyone's (public only)
///   (2.0.05: friends and bowStyles get average36 / average40 = average per animal × 36 / 40;
///    rounds get animalCount, predatorPrey, fans.)
///   GET /api/locations/{id}/page   → { location, myRounds: [...], friends: [{ archerId, username, roundType, rounds, bestTotal,
///                                    averagePerAnimal, roundsList: [...] }], bowStyles: [{ roundType, bowStyle, archers, rounds,
///                                    bestTotal, averageTotal, averagePerAnimal }] }  (one row per round type)
///   (API 2.4: bowClasses: the same per bow style, class (G / L) and age group, for the app's class filter.)
///   (API 3.0: location.latitude / longitude null for a name-only location; location.canPlace: you can put it on the map.)
///   (API 3.2.12: location.canChangePrivacy: you named it, so you can make it private or public with
///    PUT /api/locations/{id}/private; location.otherArchers / otherRounds: other archers' rounds here.)
///   (API 3.2.33: location.similarPublic: [{ locationId, name, isPrivate, distanceMetres, reasons }] – on your own private
///    location, similar public ones you haven't said are a different place: the app suggests merging.)
///   (API 3.2.42, Pete: a championship location – location.championship NATIONALS / 3DS – has location.years: [{ year, rounds,
///    venue: { locationId, name } | null }] newest first, and ?year=YYYY limits myRounds, friends, bowStyles and bowClasses
///    to that year's championship; location.canSetVenue for Admins and the Owner. It can't be placed, deleted or made private.)
/// Only finished, not-deleted rounds count. A private location's page is only for the archer who named it (3.2.31: and the
/// Owner), and has no friends or all-archer sections. Friends' rounds open with GET /api/friends/{id}/rounds/{roundId}.
/// </summary>
public static class LocationPageEndpoints
{
    private sealed record MapRow(Guid LocationId, string Name, decimal Latitude, decimal Longitude, bool IsPrivate, int MyRounds, int Rounds, bool OthersPrivate, string? CreatedBy);

    private sealed record Loc(Guid LocationId, string Name, decimal? Latitude, decimal? Longitude, bool IsPrivate, Guid? CreatedById, string? CreatedBy,
        string? Championship = null);
    private sealed record YearRow(short Year, int Rounds);

    public sealed record RoundRow(Guid RoundId, Guid ArcherId, DateTime ShootDate, short TargetCount, string ArcherClass,
        string AgeGroup, string BowStyle, int TotalPoints, string RoundType, int AnimalCount = 0, int PredatorPrey = 0, int Fans = 0,
        int FunShots = 0, int FunPoints = 0);

    private sealed record FriendRow(Guid ArcherId, string Username, string RoundType, int Rounds, int? BestTotal, double? AveragePerAnimal);

    private sealed record BowClassRow(string RoundType, string BowStyle, string ArcherClass, string AgeGroup, int Archers, int Rounds,
        int? BestTotal, double? AverageTotal, double? AveragePerAnimal);

    private sealed record BowRow(string RoundType, string BowStyle, int Archers, int Rounds, int? BestTotal, double? AverageTotal, double? AveragePerAnimal);

    /// <summary>
    /// Animals in round "d" for averages: Big Game counts animals (predator/prey 2, fan n),
    /// Woodsman one per target. Both give a per-animal average (out of 24 / out of 30).
    /// </summary>
    private const string AnimalsPerRoundSql =
        "SELECT CASE WHEN d.RoundType = 'WOODSMAN' " +
        "THEN (SELECT COUNT(*) FROM dbo.TargetScore t WHERE t.RoundId = d.RoundId) " +
        "ELSE (SELECT COUNT(*) FROM dbo.AnimalScore s WHERE s.RoundId = d.RoundId) END AS Animals";

    public static void MapLocationPageEndpoints(this WebApplication app)
    {
        var locations = app.MapGroup("/api/locations").RequireAuthorization();
        locations.MapGet("/map", Map);
        locations.MapGet("/{locationId:guid}/page", Page);
    }

    private static async Task<IResult> Map(ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        await using var conn = await db.OpenAsync(ct);
        var rows = await conn.QueryAsync<MapRow>(new CommandDefinition("""
            WITH done AS (
                SELECT LocationId, ArcherId FROM dbo.Round
                WHERE LocationId IS NOT NULL AND Status = 'COMPLETED' AND IsDeleted = 0)
            SELECT l.LocationId, l.Name, l.Latitude, l.Longitude, l.IsPrivate,
                   (SELECT COUNT(*) FROM done d WHERE d.LocationId = l.LocationId AND d.ArcherId = @me) AS MyRounds,
                   (SELECT COUNT(*) FROM done d WHERE d.LocationId = l.LocationId) AS Rounds,
                   CAST(CASE WHEN l.IsPrivate = 1 AND (l.CreatedById IS NULL OR l.CreatedById <> @me) THEN 1 ELSE 0 END AS bit) AS OthersPrivate,
                   a.Username AS CreatedBy
            FROM dbo.ShootLocation l
            LEFT JOIN dbo.Archer a ON a.ArcherId = l.CreatedById
            WHERE l.MergedIntoId IS NULL
              AND l.Latitude IS NOT NULL   -- name-only locations (3.0) aren't on the map
              AND (l.IsPrivate = 0 OR l.CreatedById = @me OR @isOwner = 1)   -- 3.2.31: the Owner sees every private one
            ORDER BY l.Name;
            """, new { me = user.ArcherId(), isOwner = user.IsOwner() }, cancellationToken: ct));
        var check = await LocationEndpoints.SimilarPublicIdsAsync(conn, user.ArcherId(), ct);   // 3.2.33
        var isAdmin = user.IsAdmin();
        return Results.Ok(new
        {
            locations = rows.Select(r => new
            {
                r.LocationId, r.Name, latitude = (double)r.Latitude, longitude = (double)r.Longitude,
                r.IsPrivate, r.MyRounds, r.Rounds,
                // 3.2.31 (Pete): someone else's private location (only ever sent to the Owner): shown on the map in its own
                // colour, never used for matching rounds or kept in the apps' copy of locations.
                r.OthersPrivate,
                // 3.2.37 (Pete): whose private location it is (only ever sent to the Owner, with othersPrivate).
                // 3.2.41 (Pete): Admins and the Owner also see who named each public location.
                createdBy = r.OthersPrivate || (isAdmin && !r.IsPrivate) ? r.CreatedBy : null,
                // 3.2.33 (Pete): your private location has a similar public one you haven't answered.
                checkSimilar = check.Contains(r.LocationId),
            }),
        });
    }

    private static async Task<IResult> Page(Guid locationId, int? year, ClaimsPrincipal user, Db db, CancellationToken ct)
    {
        var me = user.ArcherId();
        await using var conn = await db.OpenAsync(ct);

        // A merged id goes to the location kept.
        if (await LocationEndpoints.CurrentAsync(conn, locationId, null, ct) is not { } current) return NotFound();
        var loc = await conn.QuerySingleAsync<Loc>(new CommandDefinition(
            "SELECT l.LocationId, l.Name, l.Latitude, l.Longitude, l.IsPrivate, l.CreatedById, a.Username AS CreatedBy, l.Championship FROM dbo.ShootLocation l LEFT JOIN dbo.Archer a ON a.ArcherId = l.CreatedById WHERE l.LocationId = @id;",
            new { id = current.LocationId }, cancellationToken: ct));
        var mine = loc.CreatedById == me;
        // 3.2.31: the Owner can open anyone's private location (to look after location data); nobody else can.
        if (loc.IsPrivate && !mine && !user.IsOwner()) return NotFound();
        // 3.2.42 (Pete): a championship's page can be for one year's championship (other locations ignore ?year).
        var champ = loc.Championship is not null;
        if (!champ) year = null;

        var myRounds = await conn.QueryAsync<RoundRow>(new CommandDefinition($"""
            SELECT r.RoundId, r.ArcherId, CAST(r.ShootDate AS datetime2(3)) AS ShootDate, r.TargetCount, r.ArcherClass, r.AgeGroup,
                   r.BowStyle, r.TotalPoints, r.RoundType, {RoundShape.ColumnsSql}
            FROM dbo.Round r
            WHERE r.LocationId = @id AND r.ArcherId = @me AND Status = 'COMPLETED' AND IsDeleted = 0
              AND (@year IS NULL OR YEAR(r.ShootDate) = @year)
            ORDER BY r.ShootDate DESC, r.ClientCreatedUtc DESC;
            """, new { id = loc.LocationId, me, year }, cancellationToken: ct));

        // Averages are also given as a whole 36- and 40-target round, from the per-animal average, so predator/prey
        // and fans don't push them up and rounds of different lengths compare fairly.
        static double? Over(double? perAnimal, int targets) => perAnimal is { } a ? Math.Round(a * targets) : null;

        object friends = Array.Empty<object>();
        object bowStyles = Array.Empty<object>();
        object bowClasses = Array.Empty<object>();
        if (!loc.IsPrivate)
        {
            // Friends' finished rounds here, with a summary each (average per animal, out of 24).
            var friendRows = (await conn.QueryAsync<FriendRow>(new CommandDefinition($"""
                WITH fr AS (SELECT FriendId FROM dbo.vFriend WHERE ArcherId = @me),
                done AS (
                    SELECT r.RoundId, r.ArcherId, r.RoundType, {RoundShape.StatsPointsSql("r")} AS TotalPoints   -- 3.1: less fun shots
                    FROM dbo.Round r JOIN fr ON fr.FriendId = r.ArcherId
                    WHERE r.LocationId = @id AND r.Status = 'COMPLETED' AND r.IsDeleted = 0
                      AND (@year IS NULL OR YEAR(r.ShootDate) = @year)),
                an AS (
                    SELECT d.ArcherId, d.RoundType, SUM(x.Animals) AS Animals
                    FROM done d CROSS APPLY ({AnimalsPerRoundSql}) x
                    GROUP BY d.ArcherId, d.RoundType)
                SELECT a.ArcherId, a.Username, d.RoundType, COUNT(*) AS Rounds, MAX(d.TotalPoints) AS BestTotal,
                       CAST(SUM(CAST(d.TotalPoints AS bigint)) AS float) / NULLIF(MAX(an.Animals), 0) AS AveragePerAnimal
                FROM done d
                JOIN dbo.Archer a ON a.ArcherId = d.ArcherId
                LEFT JOIN an ON an.ArcherId = d.ArcherId AND an.RoundType = d.RoundType
                GROUP BY a.ArcherId, a.Username, d.RoundType
                ORDER BY d.RoundType, MAX(d.TotalPoints) DESC, a.Username;
                """, new { id = loc.LocationId, me, year }, cancellationToken: ct))).ToList();
            var friendRounds = (await conn.QueryAsync<RoundRow>(new CommandDefinition($"""
                SELECT r.RoundId, r.ArcherId, CAST(r.ShootDate AS datetime2(3)) AS ShootDate, r.TargetCount, r.ArcherClass,
                       r.AgeGroup, r.BowStyle, r.TotalPoints, r.RoundType, {RoundShape.ColumnsSql}
                FROM dbo.Round r JOIN dbo.vFriend f ON f.FriendId = r.ArcherId AND f.ArcherId = @me
                WHERE r.LocationId = @id AND r.Status = 'COMPLETED' AND r.IsDeleted = 0
                  AND (@year IS NULL OR YEAR(r.ShootDate) = @year)
                ORDER BY r.ShootDate DESC, r.ClientCreatedUtc DESC;
                """, new { id = loc.LocationId, me, year }, cancellationToken: ct))).ToLookup(r => r.ArcherId);
            friends = friendRows.Select(f => new
            {
                f.ArcherId, f.Username, f.RoundType, f.Rounds, f.BestTotal,
                averagePerAnimal = f.AveragePerAnimal is { } avg ? Math.Round(avg, 1) : (double?)null,
                average36 = Over(f.AveragePerAnimal, 36),
                average40 = Over(f.AveragePerAnimal, 40),
                roundsList = friendRounds[f.ArcherId].Where(r => r.RoundType == f.RoundType).Select(Summary),
            }).ToList();

            // Everyone's finished rounds here, per bow style (no names).
            var bowRows = await conn.QueryAsync<BowRow>(new CommandDefinition($"""
                WITH done AS (
                    SELECT RoundId, ArcherId, RoundType, BowStyle, {RoundShape.StatsPointsSql("d")} AS TotalPoints FROM dbo.Round d
                    WHERE LocationId = @id AND Status = 'COMPLETED' AND IsDeleted = 0
                      AND (@year IS NULL OR YEAR(ShootDate) = @year)),
                an AS (
                    SELECT d.RoundType, d.BowStyle, SUM(x.Animals) AS Animals
                    FROM done d CROSS APPLY ({AnimalsPerRoundSql}) x
                    GROUP BY d.RoundType, d.BowStyle)
                SELECT d.RoundType, d.BowStyle, COUNT(DISTINCT d.ArcherId) AS Archers, COUNT(*) AS Rounds, MAX(d.TotalPoints) AS BestTotal,
                       AVG(CAST(d.TotalPoints AS float)) AS AverageTotal,
                       CAST(SUM(CAST(d.TotalPoints AS bigint)) AS float) / NULLIF(MAX(an.Animals), 0) AS AveragePerAnimal
                FROM done d LEFT JOIN an ON an.BowStyle = d.BowStyle AND an.RoundType = d.RoundType
                GROUP BY d.RoundType, d.BowStyle
                ORDER BY d.RoundType, COUNT(*) DESC, d.BowStyle;
                """, new { id = loc.LocationId, year }, cancellationToken: ct));
            bowStyles = bowRows.Select(b => new
            {
                b.RoundType, b.BowStyle, b.Archers, b.Rounds, b.BestTotal,
                averageTotal = b.AverageTotal is { } t ? Math.Round(t, 1) : (double?)null,
                averagePerAnimal = b.AveragePerAnimal is { } a ? Math.Round(a, 1) : (double?)null,
                average36 = Over(b.AveragePerAnimal, 36),
                average40 = Over(b.AveragePerAnimal, 40),
            }).ToList();

            // The same, per class and age group (API 2.4).
            var classRows = await conn.QueryAsync<BowClassRow>(new CommandDefinition($"""
                WITH done AS (
                    SELECT RoundId, ArcherId, RoundType, BowStyle, ArcherClass, AgeGroup, {RoundShape.StatsPointsSql("d")} AS TotalPoints FROM dbo.Round d
                    WHERE LocationId = @id AND Status = 'COMPLETED' AND IsDeleted = 0
                      AND (@year IS NULL OR YEAR(ShootDate) = @year)),
                an AS (
                    SELECT d.RoundType, d.BowStyle, d.ArcherClass, d.AgeGroup, SUM(x.Animals) AS Animals
                    FROM done d CROSS APPLY ({AnimalsPerRoundSql}) x
                    GROUP BY d.RoundType, d.BowStyle, d.ArcherClass, d.AgeGroup)
                SELECT d.RoundType, d.BowStyle, d.ArcherClass, d.AgeGroup, COUNT(DISTINCT d.ArcherId) AS Archers, COUNT(*) AS Rounds,
                       MAX(d.TotalPoints) AS BestTotal, AVG(CAST(d.TotalPoints AS float)) AS AverageTotal,
                       CAST(SUM(CAST(d.TotalPoints AS bigint)) AS float) / NULLIF(MAX(an.Animals), 0) AS AveragePerAnimal
                FROM done d LEFT JOIN an ON an.BowStyle = d.BowStyle AND an.RoundType = d.RoundType
                    AND an.ArcherClass = d.ArcherClass AND an.AgeGroup = d.AgeGroup
                GROUP BY d.RoundType, d.BowStyle, d.ArcherClass, d.AgeGroup
                ORDER BY d.RoundType, COUNT(*) DESC, d.BowStyle;
                """, new { id = loc.LocationId, year }, cancellationToken: ct));
            bowClasses = classRows.Select(b => new
            {
                b.RoundType, b.BowStyle, archerClass = b.ArcherClass.Trim(), b.AgeGroup, b.Archers, b.Rounds, b.BestTotal,
                averageTotal = b.AverageTotal is { } t ? Math.Round(t, 1) : (double?)null,
                averagePerAnimal = b.AveragePerAnimal is { } a ? Math.Round(a, 1) : (double?)null,
                average36 = Over(b.AveragePerAnimal, 36),
                average40 = Over(b.AveragePerAnimal, 40),
            }).ToList();
        }

        // 3.2.12: the archer who named it can make it private or public from here; other archers' rounds here are counted
        // so the app can warn that making it private takes it off their scorecards.
        var roundsHere = mine || user.IsOwner()
            ? await conn.ExecuteScalarAsync<int>(new CommandDefinition(
                "SELECT COUNT(*) FROM dbo.Round WHERE LocationId = @id AND IsDeleted = 0;", new { id = loc.LocationId }, cancellationToken: ct))
            : 0;
        var (otherArchers, otherRounds) = mine && !loc.IsPrivate
            ? await LocationEndpoints.OthersHereAsync(conn, loc.LocationId, me, null, ct)
            : (0, 0);

        // 3.2.33 (Pete): similar public locations to suggest merging into (less ones the archer said are a different place).
        var similarPublic = mine && loc.IsPrivate
            ? await LocationEndpoints.SuggestedMergesAsync(conn, loc.LocationId, me, ct)
            : new List<LocationEndpoints.SimilarMatch>();

        // 3.2.42 (Pete): a championship – its years (with rounds or a venue set), newest first, and each year's venue.
        object? years = null;
        if (champ)
        {
            var counts = (await conn.QueryAsync<YearRow>(new CommandDefinition("""
                SELECT CAST(YEAR(ShootDate) AS smallint) AS [Year], COUNT(*) AS Rounds FROM dbo.Round
                WHERE LocationId = @id AND Status = 'COMPLETED' AND IsDeleted = 0
                GROUP BY YEAR(ShootDate);
                """, new { id = loc.LocationId }, cancellationToken: ct))).ToDictionary(y => (int)y.Year, y => y.Rounds);
            var venues = (await FieldArcheryApi.Stats.ChampionshipEndpoints.VenuesAsync(conn, loc.Championship, ct)).ToDictionary(v => v.Year);
            years = counts.Keys.Union(venues.Keys).OrderByDescending(y => y).Select(y => new
            {
                year = y,
                rounds = counts.GetValueOrDefault(y),
                venue = venues.TryGetValue(y, out var v) ? v.Json(user) : null,   // 3.2.45: with its pin
            }).ToList();
        }

        return Results.Ok(new
        {
            location = new
            {
                loc.LocationId, loc.Name, latitude = (double?)loc.Latitude, longitude = (double?)loc.Longitude, loc.IsPrivate,
                championship = loc.Championship,   // 3.2.42
                years,
                canSetVenue = champ && user.IsAdmin(),
                // API 3.0: a name-only location can be put on the map by its creator or an Admin (3.2.42: not a championship).
                canPlace = loc.Latitude is null && !champ && (mine || user.IsAdmin()),
                // API 3.2.14: Admins and the Owner can move a location that's on the map.
                canMove = loc.Latitude is not null && user.IsAdmin() && (!loc.IsPrivate || mine || user.IsOwner()),   // 3.2.38: Owner, anyone's private
                canChangePrivacy = mine && !champ,
                // 3.2.32: you named this private location, so you can merge it into a similar public one.
                canMergeIntoPublic = mine && loc.IsPrivate,
                similarPublic,
                // API 3.2.16: the archer who named it, or the Owner, can delete it; roundsHere (everyone's, not deleted)
                // is for the warning.
                // 3.2.31: someone else's private location is view-only for the Owner on its page.
                canDelete = (mine || user.IsOwner()) && !champ,
                // 3.2.48 (Pete): Admins and the Owner can take ownership of someone else's (or nobody's) public location.
                canTakeOwnership = user.IsAdmin() && !loc.IsPrivate && !champ && !mine,   // 3.2.38 (Pete): the Owner can delete anyone's private location too
                othersPrivate = loc.IsPrivate && !mine,
                // 3.2.37 (Pete): whose it is, for the Owner looking at someone else's private location.
                // 3.2.41 (Pete): and who named a public location, for Admins and the Owner.
                createdBy = (loc.IsPrivate && !mine) || (!loc.IsPrivate && user.IsAdmin()) ? loc.CreatedBy : null,
                roundsHere,
                otherArchers,
                otherRounds,
            },
            myRounds = myRounds.Select(Summary),
            friends,
            bowStyles,
            bowClasses,
        });
    }

    private static object Summary(RoundRow r) => new
    {
        r.RoundId,
        shootDate = DateOnly.FromDateTime(r.ShootDate),
        targetCount = (int)r.TargetCount,
        archerClass = r.ArcherClass.Trim(),
        r.AgeGroup,
        r.BowStyle,
        r.TotalPoints,
        r.RoundType,
        r.AnimalCount,
        r.PredatorPrey,
        r.Fans,
        r.FunShots,
        r.FunPoints,
    };

    private static IResult NotFound() =>
        Results.Json(new { error = "no_such_location", message = "That shoot location isn't available." }, statusCode: 404);
}
