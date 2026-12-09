using System.Text;
using Dapper;
using Microsoft.Data.SqlClient;

namespace FieldArcheryApi.Locations;

/// <summary>
/// Finds pairs of live shoot locations that might be the same place: within the catchment of each
/// other, or with the same or a similar name (ignoring case, punctuation and words like "Archers",
/// "Bowmen", "Club", "Field").
/// 3.2.54 (Pete): every pair is found, with [Pair.Settled] saying whether it has been answered: "archer" when the
/// private location's archer said it's a different place (not-same), "admin" when an Admin approved it as different
/// places. Settled pairs don't count as alerts, but stay listed (lower down) so an Admin can still merge them later.
/// Name-only locations (3.0, no map pin) can't be nearby anything, so they're paired on their names only.
/// Private locations (2.0.17) are only flagged against a public location: that's the one time Admins see a private
/// location, so they can merge it or mark it as a different place. Two private locations are never paired.
/// </summary>
public static class DuplicateFinder
{
    public sealed record Loc(Guid LocationId, string Name, decimal? Latitude, decimal? Longitude, bool IsPrivate, string? CreatedBy, int Rounds);

    /// <summary>[DistanceMetres] null when either has no map pin (3.0). [Settled] null (an alert), "archer" or "admin" (3.2.54).</summary>
    public sealed record Pair(Loc A, Loc B, int? DistanceMetres, IReadOnlyList<string> Reasons, string? Settled = null);

    public const string SettledByArcher = "archer";
    public const string SettledByAdmin = "admin";

    /// <summary>Words that don't tell clubs apart.</summary>
    private static readonly HashSet<string> CommonWords =
    [
        "the", "of", "and", "at", "club", "clubs", "archers", "archery", "bowmen", "bowman", "field", "fa", "fac",
        "society", "group", "ground", "grounds", "company", "co", "ltd", "nfas", "target", "targets", "range", "wood", "woods",
    ];

    public static async Task<List<Pair>> FindAsync(SqlConnection conn, int catchmentMetres, CancellationToken ct)
    {
        var locs = (await conn.QueryAsync<Loc>(new CommandDefinition("""
            SELECT l.LocationId, l.Name, l.Latitude, l.Longitude, l.IsPrivate, a.Username AS CreatedBy,
                   (SELECT COUNT(*) FROM dbo.Round r WHERE r.LocationId = l.LocationId AND r.IsDeleted = 0) AS Rounds
            FROM dbo.ShootLocation l
            LEFT JOIN dbo.Archer a ON a.ArcherId = l.CreatedById
            WHERE l.MergedIntoId IS NULL
              AND l.Championship IS NULL;   -- 3.2.42 (Pete): the championship locations are never possible duplicates
            """, cancellationToken: ct))).ToList();
        var approved = (await conn.QueryAsync<(Guid Low, Guid High)>(new CommandDefinition(
            "SELECT LocationLowId, LocationHighId FROM dbo.LocationPairApproval;", cancellationToken: ct)))
            .SelectMany(p => new[] { (p.Low, p.High), (p.High, p.Low) })
            .ToHashSet();
        // 3.2.54: the archer said their private location (first) isn't the same place as the public one (second).
        var archerSaid = (await conn.QueryAsync<(Guid Private, Guid Public)>(new CommandDefinition(
            "SELECT LocationId, PublicLocationId FROM dbo.LocationNotSame;", cancellationToken: ct)))
            .SelectMany(p => new[] { (p.Private, p.Public), (p.Public, p.Private) })
            .ToHashSet();

        var keys = locs.ToDictionary(l => l.LocationId, l => Key(l.Name));
        var pairs = new List<Pair>();
        for (var i = 0; i < locs.Count; i++)
        {
            for (var j = i + 1; j < locs.Count; j++)
            {
                var a = locs[i];
                var b = locs[j];
                if (a.IsPrivate && b.IsPrivate) continue;   // only private vs public counts as a conflict

                int? metres = a.Latitude is { } aLat && a.Longitude is { } aLon && b.Latitude is { } bLat && b.Longitude is { } bLon
                    ? (int)Math.Round(LocationEndpoints.Metres((double)aLat, (double)aLon, (double)bLat, (double)bLon))
                    : null;
                var reasons = new List<string>();
                if (metres <= catchmentMetres) reasons.Add("nearby");
                var ka = keys[a.LocationId];
                var kb = keys[b.LocationId];
                if (ka == kb) reasons.Add("same_name");
                else if (Similar(ka, kb)) reasons.Add("similar_name");

                if (reasons.Count == 0) continue;
                var settled = approved.Contains((a.LocationId, b.LocationId)) ? SettledByAdmin
                    : (a.IsPrivate || b.IsPrivate) && archerSaid.Contains((a.LocationId, b.LocationId)) ? SettledByArcher
                    : null;
                pairs.Add(new Pair(a, b, metres, reasons, settled));
            }
        }
        // Alerts first, then the ones the archer answered, then the ones an Admin approved (3.2.54); within each, the
        // most likely duplicates first: both reasons, then nearest.
        return pairs
            .OrderBy(p => p.Settled switch { null => 0, SettledByArcher => 1, _ => 2 })
            .ThenByDescending(p => p.Reasons.Count).ThenBy(p => p.DistanceMetres ?? int.MaxValue).ToList();
    }

    /// <summary>
    /// True if the two locations are a possible duplicate pair right now (in either order), answered or not: 3.2.54 (Pete)
    /// an Admin can still merge a pair that was said to be different places.
    /// </summary>
    public static async Task<bool> IsPairAsync(SqlConnection conn, int catchmentMetres, Guid x, Guid y, CancellationToken ct) =>
        (await FindAsync(conn, catchmentMetres, ct)).Any(p =>
            (p.A.LocationId == x && p.B.LocationId == y) || (p.A.LocationId == y && p.B.LocationId == x));

    /// <summary>"The Bowmen of Foo-Bar!" → "foobar". Falls back to all the words if they're all common ones.</summary>
    public static string Key(string name)
    {
        var words = new List<string>();
        var sb = new StringBuilder();
        foreach (var c in name.ToLowerInvariant() + " ")
        {
            if (char.IsLetterOrDigit(c)) { sb.Append(c); continue; }
            if (c is '-' or '\'' or '’') continue;   // "Foo-Bar", "St. Mary's" → one word
            if (sb.Length > 0) { words.Add(sb.ToString()); sb.Clear(); }
        }
        var significant = words.Where(w => !CommonWords.Contains(w)).ToList();
        return string.Concat(significant.Count > 0 ? significant : words);
    }

    /// <summary>One contains the other (4+ letters), or at least 80% the same by edit distance.</summary>
    public static bool Similar(string a, string b)
    {
        if (a.Length == 0 || b.Length == 0) return false;
        if (Math.Min(a.Length, b.Length) >= 4 && (a.Contains(b) || b.Contains(a))) return true;
        return NearlySame(a, b);
    }

    /// <summary>At least 80% the same by edit distance (typos). 3.2.28: also used by the new-location suggestions.</summary>
    public static bool NearlySame(string a, string b)
    {
        if (a.Length == 0 || b.Length == 0) return false;
        var distance = Levenshtein(a, b);
        return 1.0 - (double)distance / Math.Max(a.Length, b.Length) >= 0.8;
    }

    private static int Levenshtein(string a, string b)
    {
        var prev = new int[b.Length + 1];
        var cur = new int[b.Length + 1];
        for (var j = 0; j <= b.Length; j++) prev[j] = j;
        for (var i = 1; i <= a.Length; i++)
        {
            cur[0] = i;
            for (var j = 1; j <= b.Length; j++)
            {
                var cost = a[i - 1] == b[j - 1] ? 0 : 1;
                cur[j] = Math.Min(Math.Min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            (prev, cur) = (cur, prev);
        }
        return prev[b.Length];
    }
}
