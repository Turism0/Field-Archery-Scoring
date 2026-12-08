/*
    FieldArcheryScoring – more exact positions for older champs venues (data only, no schema change). Pete, 8 Dec 2026.
    023 only knew the town for these years. nfas.net → Championships → Champs History names the actual site, found on
    OpenStreetMap (Nominatim). Most move 2–8 km. Details in the project doc claude/championship-venues.md.

    Each one changes only if its name and pin are still exactly what 023 loaded (nobody has renamed it or moved the pin).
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

DECLARE @v TABLE (Champs VARCHAR(10) NOT NULL, [Year] SMALLINT NOT NULL,
    -- Same collation as ChampVenue.VenueName (024), or comparing them fails (Msg 468).
    OldName NVARCHAR(60) COLLATE Latin1_General_100_CI_AS NOT NULL, OldLat DECIMAL(8, 5) NOT NULL, OldLon DECIMAL(8, 5) NOT NULL,
    NewName NVARCHAR(60) COLLATE Latin1_General_100_CI_AS NOT NULL, Lat DECIMAL(8, 5) NOT NULL, Lon DECIMAL(8, 5) NOT NULL);
INSERT @v VALUES
    ('NATIONALS', 1975, N'Mansfield, Nottinghamshire', 53.14438, -1.19642, N'Norwood, Teversal, nr Mansfield', 53.16452, -1.28634),
    ('NATIONALS', 1977, N'Delamere Forest, Cheshire', 53.24229, -2.69228, N'Black Bank Wood, Delamere', 53.20338, -2.65525),
    ('NATIONALS', 1979, N'Edwinstowe, Nottinghamshire', 53.19507, -1.06462, N'Amen Corner, nr Edwinstowe', 53.18323, -1.04046),
    ('NATIONALS', 1980, N'Westbury, Wiltshire', 51.26108, -2.18365, N'Brokerswood, nr Trowbridge', 51.26867, -2.23763),
    ('NATIONALS', 1987, N'Meriden, Warwickshire', 52.43732, -1.64712, N'Close Wood, Meriden', 52.45724, -1.62970),
    ('NATIONALS', 2002, N'Haverthwaite, Lake District', 54.24619, -3.01367, N'Bigland Estate, nr Newby Bridge', 54.23993, -2.99173),
    ('3DS', 2002, N'Cockermouth, Cumbria', 54.66365, -3.36578, N'Wythop Hall Farm, Cockermouth', 54.64465, -3.23620),
    ('3DS', 2007, N'Gunnislake, Tavistock', 50.52388, -4.21619, N'Blanchdown Woods, nr Tavistock', 50.53969, -4.23122);

UPDATE c SET VenueName = v.NewName, PinLatitude = v.Lat, PinLongitude = v.Lon, PinUtc = SYSUTCDATETIME()
FROM dbo.ChampVenue c JOIN @v v ON v.Champs = c.Champs AND v.[Year] = c.[Year]
WHERE c.VenueLocationId IS NULL AND c.VenueName = v.OldName AND c.PinLatitude = v.OldLat AND c.PinLongitude = v.OldLon;
PRINT CONCAT(@@ROWCOUNT, N' of 8 venues moved to their site.');
GO

SET NOEXEC OFF;
GO
SELECT Champs, [Year], VenueName, PinLatitude, PinLongitude FROM dbo.ChampVenue
WHERE (Champs = 'NATIONALS' AND [Year] IN (1975, 1977, 1979, 1980, 1987, 2002)) OR (Champs = '3DS' AND [Year] IN (2002, 2007))
ORDER BY Champs DESC, [Year];
GO
