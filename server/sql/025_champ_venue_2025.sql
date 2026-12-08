/*
    FieldArcheryScoring – champs venues found since 023 (data only, no schema change). Pete, 8 Dec 2026.
    From nfas.net → Championships → Champs History and the 2025 / 2026 entry info pages; full table with sources and
    accuracy in the project doc claude/championship-venues.md.

    - NFAS Nationals 2025 (the 50th): Dearne Valley FAC, 13–14 September 2025, ///wiggly.thighs.evidently.
      Added if that year has nothing set. If an archer's GPS already put a pin there, the pin is kept and the venue
      gets its name; a name already set is kept.
    - NFAS 3D Championships 2026: Belvoir Castle, Cliff Road, Grantham NG32 1PE, ///unfilled.trout.bonkers. 023 put the
      pin on the estate as a whole; it moves to the entry form's what3words spot, but only if it's still 023's pin
      (nobody has moved it or placed their own).
    Not loaded: there was no 2026 Nationals, and the 2027 3Ds are cancelled (Pete). The three years where Champs History
    and the magazines disagree (Nationals 2022, 3Ds 2001 and 2010) are unchanged until they're checked.

    Safe to run again. Needs schema 18 (022_champ_venue_pin.sql). Run in SSMS on Mimir as an administrator.
*/
USE FieldArcheryScoring;
GO

IF NOT EXISTS (SELECT 1 FROM dbo.SchemaVersion WHERE Version >= 18)
BEGIN
    RAISERROR('Run 022_champ_venue_pin.sql first.', 16, 1);
    SET NOEXEC ON;
END
GO

DECLARE @added INT = 0, @named INT = 0, @moved INT = 0;

-- Nationals 2025: a venue for a year with nothing set.
INSERT dbo.ChampVenue (Champs, [Year], VenueLocationId, VenueName, SetById, PinLatitude, PinLongitude, PinById, PinUtc)
SELECT 'NATIONALS', 2025, NULL, N'Dearne Valley FAC', NULL, 53.61229, -1.53905, NULL, SYSUTCDATETIME()
WHERE NOT EXISTS (SELECT 1 FROM dbo.ChampVenue WHERE Champs = 'NATIONALS' AND [Year] = 2025);
SET @added = @@ROWCOUNT;

-- ...or, if an archer's GPS already put a pin there with no name, its name.
UPDATE dbo.ChampVenue SET VenueName = N'Dearne Valley FAC'
WHERE Champs = 'NATIONALS' AND [Year] = 2025 AND VenueName IS NULL AND VenueLocationId IS NULL;
SET @named = @@ROWCOUNT;

-- 3Ds 2026: 023's estate pin to the entry form's what3words spot (only if it's still 023's pin).
UPDATE dbo.ChampVenue SET PinLatitude = 52.90040, PinLongitude = -0.77765, PinUtc = SYSUTCDATETIME()
WHERE Champs = '3DS' AND [Year] = 2026 AND PinById IS NULL AND PinLatitude = 52.89469 AND PinLongitude = -0.78269;
SET @moved = @@ROWCOUNT;

PRINT CONCAT(N'Nationals 2025: ', CASE WHEN @added = 1 THEN N'added' WHEN @named = 1 THEN N'named (pin kept)' ELSE N'already set, unchanged' END,
    N'. 3Ds 2026 pin: ', CASE WHEN @moved = 1 THEN N'moved to ///unfilled.trout.bonkers' ELSE N'unchanged (already moved or placed by someone)' END, N'.');

-- Years that didn't happen: there shouldn't be anything here. If there is, remove the year on the championship's page
-- (Change → Remove year, app 3.2.52), which also takes the location off any rounds.
IF EXISTS (SELECT 1 FROM dbo.ChampVenue WHERE (Champs = 'NATIONALS' AND [Year] IN (2020, 2023, 2024, 2026)) OR (Champs = '3DS' AND [Year] IN (2021, 2027)))
    PRINT N'Note: a venue is set for a year with no champs (listed below). Remove it on the championship''s page.';
GO

SET NOEXEC OFF;
GO
SELECT Champs, [Year], VenueName, PinLatitude, PinLongitude, PinById
FROM dbo.ChampVenue
WHERE (Champs = 'NATIONALS' AND [Year] IN (2020, 2023, 2024, 2025, 2026)) OR (Champs = '3DS' AND [Year] IN (2021, 2026, 2027))
ORDER BY Champs DESC, [Year];
GO
