/*
    FieldArcheryScoring – schema version 18: a map pin for a championship year's venue (API 3.2.45, Pete).

    The NFAS Nationals and NFAS 3D Championships move every year (021). When an archer starts a round at one and nothing
    at all is set for that year's venue, the phone's GPS position becomes the venue's pin (PinLatitude / PinLongitude),
    with no name yet. The archer who placed it, Admins and the Owner can move it; Admins and the Owner can still name the
    venue or link it to a shoot location (the pin stays). The pin is on the main map as e.g. "NFAS Nationals 2026".
    - ChampVenue.VenueName can now be empty (a venue with only a pin), but a venue always has a name or a pin.

    Run in SSMS on Mimir as an administrator (check the query window's status bar: not fieldarchery_api).
    Run this BEFORE publishing API 3.2.45. Safe to run again.
*/
USE FieldArcheryScoring;
GO

IF EXISTS (SELECT 1 FROM dbo.SchemaVersion WHERE Version >= 18)
BEGIN
    RAISERROR('Schema version 18 (championship venue pins) is already applied. Nothing done.', 16, 1);
    SET NOEXEC ON;
END
GO
IF NOT EXISTS (SELECT 1 FROM dbo.SchemaVersion WHERE Version = 17)
BEGIN
    RAISERROR('Run 021_championship_locations.sql (and 021a) first.', 16, 1);
    SET NOEXEC ON;
END
GO

ALTER TABLE dbo.ChampVenue ADD
    PinLatitude  DECIMAL(8, 5)    NULL,
    PinLongitude DECIMAL(8, 5)    NULL,
    PinById      UNIQUEIDENTIFIER NULL,   -- who placed it (can move it); no foreign key, like SetById
    PinUtc       DATETIME2(3)     NULL;
GO
ALTER TABLE dbo.ChampVenue DROP CONSTRAINT CK_ChampVenue_Name;
GO
ALTER TABLE dbo.ChampVenue ALTER COLUMN VenueName NVARCHAR(60) COLLATE Latin1_General_100_CI_AS NULL;   -- keep ShootLocation.Name's collation (024)
GO
ALTER TABLE dbo.ChampVenue ADD
    CONSTRAINT CK_ChampVenue_Name CHECK (VenueName IS NULL OR LEN(VenueName) BETWEEN 2 AND 60),
    CONSTRAINT CK_ChampVenue_Pin CHECK ((PinLatitude IS NULL AND PinLongitude IS NULL)
        OR (PinLatitude BETWEEN -90 AND 90 AND PinLongitude BETWEEN -180 AND 180)),
    CONSTRAINT CK_ChampVenue_NameOrPin CHECK (VenueName IS NOT NULL OR PinLatitude IS NOT NULL);
GO

INSERT dbo.SchemaVersion (Version, Description) VALUES (18, N'Championship venue pins (ChampVenue.PinLatitude / PinLongitude)');
GO

SET NOEXEC OFF;
GO
SELECT MAX(Version) AS SchemaVersion FROM dbo.SchemaVersion;   -- should be 18
GO
