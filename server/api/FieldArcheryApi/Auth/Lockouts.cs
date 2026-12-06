using System.Collections.Concurrent;
using System.Net;

namespace FieldArcheryApi.Auth;

/// <summary>
/// 3.2.49 (security review): wrong passwords and wrong recovery / reset codes, counted per account AND per IP address.
///  - 5 wrong tries from one IP address lock that account for that address only (15 minutes), so someone guessing from
///    one place can't lock the real archer out everywhere.
///  - 20 wrong tries from anywhere lock the account for everyone (15 minutes): guessing from many addresses still stops.
///    Passwords keep this count in the database (Archer.FailedLoginCount / LockoutUntilUtc); codes keep it here.
///  - Passwords and codes are counted separately, so wrong passwords never stop a reset with the recovery code.
/// Counts here are kept in memory only (never logged) and cleared by the right password or code from that address.
/// </summary>
public static class Lockouts
{
    public const int PerAddress = 5;
    public const int PerAccount = 20;
    public static readonly TimeSpan LockTime = TimeSpan.FromMinutes(15);

    public const string Password = "pw";
    public const string Code = "code";

    private sealed record Entry(int Count, DateTime FirstUtc, DateTime? UntilUtc);
    private static readonly ConcurrentDictionary<string, Entry> Entries = new();

    private static string Key(string kind, Guid archerId, IPAddress? ip) =>
        $"{kind}|{archerId:N}|{(ip is null ? "?" : (ip.IsIPv4MappedToIPv6 ? ip.MapToIPv4() : ip).ToString())}";
    private static string AccountKey(string kind, Guid archerId) => $"{kind}|{archerId:N}|*";

    /// <summary>How long this address (or, for codes, anyone) must still wait, or null.</summary>
    public static TimeSpan? Wait(string kind, Guid archerId, IPAddress? ip)
    {
        var now = DateTime.UtcNow;
        TimeSpan? wait = null;
        foreach (var key in kind == Code ? new[] { Key(kind, archerId, ip), AccountKey(kind, archerId) } : new[] { Key(kind, archerId, ip) })
        {
            if (Entries.TryGetValue(key, out var e) && e.UntilUtc is { } until && until > now)
            {
                var left = until - now;
                if (wait is null || left > wait) wait = left;
            }
        }
        return wait;
    }

    /// <summary>Counts a wrong try; true if this address (or, for codes, the account) is now locked.</summary>
    public static bool Fail(string kind, Guid archerId, IPAddress? ip)
    {
        Tidy();
        var locked = Count(Key(kind, archerId, ip), PerAddress);
        if (kind == Code) locked |= Count(AccountKey(kind, archerId), PerAccount);
        return locked;
    }

    /// <summary>The right password or code: this address starts again (and, for codes, the account's count).</summary>
    public static void Clear(string kind, Guid archerId, IPAddress? ip)
    {
        Entries.TryRemove(Key(kind, archerId, ip), out _);
        if (kind == Code) Entries.TryRemove(AccountKey(kind, archerId), out _);
    }

    private static bool Count(string key, int limit)
    {
        var now = DateTime.UtcNow;
        var e = Entries.AddOrUpdate(key,
            _ => new Entry(1, now, null),
            (_, old) => old.UntilUtc is { } until && until > now ? old
                : now - old.FirstUtc > LockTime || old.UntilUtc is not null ? new Entry(1, now, null)
                : new Entry(old.Count + 1, old.FirstUtc, null));
        if (e.UntilUtc is null && e.Count >= limit)
        {
            Entries[key] = e with { UntilUtc = now.Add(LockTime) };
            return true;
        }
        return e.UntilUtc is { } u && u > now;
    }

    /// <summary>Forgets old counts now and then so memory can't grow without end.</summary>
    private static void Tidy()
    {
        if (Entries.Count < 10_000) return;
        var now = DateTime.UtcNow;
        foreach (var (key, e) in Entries)
        {
            if ((e.UntilUtc is { } u ? u : e.FirstUtc.Add(LockTime)) < now) Entries.TryRemove(key, out _);
        }
    }

    public static string Minutes(TimeSpan wait)
    {
        var minutes = Math.Max(1, (int)Math.Ceiling(wait.TotalMinutes));
        return $"{minutes} minute{(minutes == 1 ? "" : "s")}";
    }
}
