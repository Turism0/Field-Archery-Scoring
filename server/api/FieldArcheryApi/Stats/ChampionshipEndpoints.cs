using Dapper;
using FieldArcheryApi.Data;

namespace FieldArcheryApi.Stats;

/// <summary>
/// 3.2.34 (Pete): the Championships page – the Nationals and 3D Championships results the jobs read from the published
/// results (ChampEvent / ChampResult, also used for the handicap fit), as statistics only: no names or clubs.
///   GET /api/championships → { events: [{ champs, year, status, entries, targetsPerDay }],
///       classes: [{ champs, year, style, cls, entries, first, second, third, average }] }
///   champs NATIONALS or 3DS; status RESULTS (scores), PLACINGS (positions only: first/second/third/average null) or NONE.
/// </summary>
public static class ChampionshipEndpoints
{
    public static void MapChampionshipEndpoints(this WebApplication app) =>
        app.MapGet("/api/championships", Get).RequireAuthorization();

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
