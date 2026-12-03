/*
    FieldArcheryScoring – schema version 17: championship locations and their venues (API 3.2.42, Pete).

    The NFAS Nationals and the NFAS 3D Championships move to a new venue every year, so they can't have a map pin.
    - ShootLocation.Championship: NATIONALS or 3DS marks the one fixed location for each championship. It has no map
      pin, is public, and can't be put on the map, renamed, made private, merged or deleted. Admins' possible duplicates
      leave it out. Archers pick it for a round; which year's championship comes from the round's shoot date.
    - ChampVenue: where each year's championship was held, kept by Admins and the Owner (one per championship per year):
      a shoot location (VenueLocationId, so it can be on the map) or just a name (VenueName). VenueName is always filled
      in (the location's name when it was set) so it still reads right if that location is later deleted.
      No foreign keys (the API follows merges and keeps the name).

    The two name-only locations already used for them are turned into the championship locations and renamed:
        "NFAS 3d champs"  -> "NFAS 3D Championships" (3DS)
        "NFAS National Championships" -> "NFAS Nationals" (NATIONALS)
    (matched ignoring case; rounds already on them stay on them). If one isn't found it's made new. Check the names in
    #Champ below before running if they've changed.

    The fieldarchery_api login already reads and writes every table (009); nothing extra to grant.
    Run in SSMS on Mimir as an administrator (check the query window's status bar: not fieldarchery_api).
    Run this BEFORE publishing API 3.2.42. Safe to run again.
    (Fixed 3 Dec: the first version clashed on collation and didn't set up the two locations – 021a does that part.)
*/
USE FieldArcheryScoring;
GO

IF EXISTS (SELECT 1 FROM dbo.SchemaVersion WHERE Version >= 17)
BEGIN
    RAISERROR('Schema version 17 (championship locations) is already applied. Nothing done.', 16, 1);
    SET NOEXEC ON;
END
GO
IF NOT EXISTS (SELECT 1 FROM dbo.SchemaVersion WHERE Version = 16)
BEGIN
    RAISERROR('Run 020_location_not_same.sql first.', 16, 1);
    SET NOEXEC ON;
END
GO

-- The locations to turn into the championships: the name they have now, and the name they're given.
IF OBJECT_ID(N'tempdb..#Champ') IS NOT NULL DROP TABLE #Champ;
CREATE TABLE #Champ (Champs VARCHAR(10) NOT NULL, OldName NVARCHAR(60) COLLATE Latin1_General_100_CI_AS NOT NULL, NewName NVARCHAR(60) COLLATE Latin1_General_100_CI_AS NOT NULL);
INSERT #Champ VALUES ('3DS', N'NFAS 3d champs', N'NFAS 3D Championships'),
                     ('NATIONALS', N'NFAS National Championships', N'NFAS Nationals');
GO

-- Stop before changing anything if a name is a problem.
DECLARE @problem NVARCHAR(400) = (
    SELECT TOP (1) CONCAT(N'"', c.OldName, N'": ',
        CASE WHEN o.IsPrivate = 1 THEN N'it is a private location.' ELSE N'it has a map pin.' END)
    FROM #Champ c
    JOIN dbo.ShootLocation o ON o.Name = c.OldName AND o.MergedIntoId IS NULL
    WHERE o.IsPrivate = 1 OR o.Latitude IS NOT NULL);
IF @problem IS NULL
    SET @problem = (
        SELECT TOP (1) CONCAT(N'"', c.NewName, N'" is already the name of another public location.')
        FROM #Champ c
        JOIN dbo.ShootLocation n ON n.Name = c.NewName AND n.MergedIntoId IS NULL AND n.IsPrivate = 0
        LEFT JOIN dbo.ShootLocation o ON o.Name = c.OldName AND o.MergedIntoId IS NULL AND o.IsPrivate = 0
        WHERE n.LocationId <> ISNULL(o.LocationId, '00000000-0000-0000-0000-000000000000'));
IF @problem IS NOT NULL
BEGIN
    RAISERROR(N'Not changed: %s Sort it out (or change #Champ) and run again.', 16, 1, @problem);
    SET NOEXEC ON;
END
GO

ALTER TABLE dbo.ShootLocation ADD Championship VARCHAR(10) NULL;
GO
ALTER TABLE dbo.ShootLocation ADD
    CONSTRAINT CK_ShootLocation_Championship CHECK (Championship IS NULL OR Championship IN ('NATIONALS', '3DS')),
    -- A championship has no map pin and is public.
    CONSTRAINT CK_ShootLocation_ChampionshipNoPin CHECK (Championship IS NULL OR (Latitude IS NULL AND Longitude IS NULL AND IsPrivate = 0));
GO
CREATE UNIQUE INDEX UX_ShootLocation_Championship ON dbo.ShootLocation (Championship)
    WHERE Championship IS NOT NULL AND MergedIntoId IS NULL;
GO

CREATE TABLE dbo.ChampVenue (
    Champs          VARCHAR(10)      NOT NULL,   -- NATIONALS or 3DS
    [Year]          SMALLINT         NOT NULL,
    VenueLocationId UNIQUEIDENTIFIER NULL,       -- a shoot location, or NULL for a name only
    VenueName       NVARCHAR(60)     NOT NULL,
    SetById         UNIQUEIDENTIFIER NULL,
    SetUtc          DATETIME2(3)     NOT NULL CONSTRAINT DF_ChampVenue_SetUtc DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_ChampVenue PRIMARY KEY (Champs, [Year]),
    CONSTRAINT CK_ChampVenue_Champs CHECK (Champs IN ('NATIONALS', '3DS')),
    CONSTRAINT CK_ChampVenue_Year CHECK ([Year] BETWEEN 1900 AND 2200),
    CONSTRAINT CK_ChampVenue_Name CHECK (LEN(VenueName) BETWEEN 2 AND 60)
);
GO

-- Turn the existing name-only locations into the championships (or make them).
DECLARE @c VARCHAR(10), @old NVARCHAR(60), @new NVARCHAR(60), @id UNIQUEIDENTIFIER, @rounds INT;
DECLARE champs CURSOR LOCAL FAST_FORWARD FOR SELECT Champs, OldName, NewName FROM #Champ;
OPEN champs;
FETCH NEXT FROM champs INTO @c, @old, @new;
WHILE @@FETCH_STATUS = 0
BEGIN
    SET @id = (SELECT LocationId FROM dbo.ShootLocation WHERE Name = @old AND MergedIntoId IS NULL AND IsPrivate = 0);
    IF @id IS NULL SET @id = (SELECT LocationId FROM dbo.ShootLocation WHERE Name = @new AND MergedIntoId IS NULL AND IsPrivate = 0);
    IF @id IS NOT NULL
    BEGIN
        UPDATE dbo.ShootLocation SET Championship = @c, Name = @new, RenamedUtc = CASE WHEN Name = @new THEN RenamedUtc ELSE SYSUTCDATETIME() END
        WHERE LocationId = @id;
        SET @rounds = (SELECT COUNT(*) FROM dbo.Round WHERE LocationId = @id AND IsDeleted = 0);
        PRINT CONCAT(N'"', @old, N'" is now the championship location "', @new, N'" (', @c, N'), ', @rounds, N' rounds on it.');
    END
    ELSE
    BEGIN
        INSERT dbo.ShootLocation (Name, Latitude, Longitude, IsPrivate, Championship) VALUES (@new, NULL, NULL, 0, @c);
        PRINT CONCAT(N'"', @old, N'" wasn''t found, so "', @new, N'" (', @c, N') was made new.');
    END
    -- Possible-duplicate approvals and "not the same place" answers with it aren't needed any more.
    SET @id = (SELECT LocationId FROM dbo.ShootLocation WHERE Championship = @c AND MergedIntoId IS NULL);
    DELETE dbo.LocationPairApproval WHERE LocationLowId = @id OR LocationHighId = @id;
    DELETE dbo.LocationNotSame WHERE PublicLocationId = @id;
    FETCH NEXT FROM champs INTO @c, @old, @new;
END
CLOSE champs;
DEALLOCATE champs;
GO

INSERT dbo.SchemaVersion (Version, Description) VALUES (17, N'Championship locations (ShootLocation.Championship) and ChampVenue');
GO

SET NOEXEC OFF;
GO
SELECT MAX(Version) AS SchemaVersion FROM dbo.SchemaVersion;   -- should be 17
SELECT LocationId, Name, Championship FROM dbo.ShootLocation WHERE Championship IS NOT NULL;
GO
