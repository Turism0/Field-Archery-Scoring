/*
    FieldArcheryScoring – finishes 021_championship_locations.sql (3.2.42) where it stopped part-way.

    021 as first published made the schema (version 17: ShootLocation.Championship, ChampVenue) but two of its steps
    failed in SSMS – a collation clash in its checks, and a PRINT the server wouldn't compile – so the two championship
    locations weren't set up. This does just that part:
        "NFAS 3d champs"  -> "NFAS 3D Championships" (3DS)
        "NFAS National Championships" -> "NFAS Nationals" (NATIONALS)
    (matched ignoring case; rounds already on them stay on them). If one isn't found it's made new. It stops without
    changing anything if an old one is private or has a map pin, or a new name belongs to another public location.

    Run in SSMS on Mimir as an administrator, after 021. Safe to run again (a championship already set up is left alone).
*/
USE FieldArcheryScoring;
GO

IF NOT EXISTS (SELECT 1 FROM dbo.SchemaVersion WHERE Version >= 17)
   OR COL_LENGTH('dbo.ShootLocation', 'Championship') IS NULL
BEGIN
    RAISERROR('Run 021_championship_locations.sql first.', 16, 1);
    SET NOEXEC ON;
END
GO

DECLARE @pairs TABLE (Champs VARCHAR(10) NOT NULL, OldName NVARCHAR(60) COLLATE Latin1_General_100_CI_AS NOT NULL, NewName NVARCHAR(60) COLLATE Latin1_General_100_CI_AS NOT NULL);
INSERT @pairs VALUES ('3DS', N'NFAS 3d champs', N'NFAS 3D Championships'),
                     ('NATIONALS', N'NFAS National Championships', N'NFAS Nationals');

DECLARE @c VARCHAR(10), @old NVARCHAR(60), @new NVARCHAR(60), @id UNIQUEIDENTIFIER, @problem NVARCHAR(400), @rounds INT;

-- Check everything first, so nothing is half done.
SELECT TOP (1) @problem = CONCAT(N'"', p.OldName, N'": ', CASE WHEN o.IsPrivate = 1 THEN N'it is a private location.' ELSE N'it has a map pin.' END)
FROM @pairs p
JOIN dbo.ShootLocation o ON o.Name = p.OldName AND o.MergedIntoId IS NULL
WHERE NOT EXISTS (SELECT 1 FROM dbo.ShootLocation x WHERE x.Championship = p.Champs AND x.MergedIntoId IS NULL)
  AND (o.IsPrivate = 1 OR o.Latitude IS NOT NULL);
IF @problem IS NULL
    SELECT TOP (1) @problem = CONCAT(N'"', p.NewName, N'" is already the name of another public location.')
    FROM @pairs p
    JOIN dbo.ShootLocation n ON n.Name = p.NewName AND n.MergedIntoId IS NULL AND n.IsPrivate = 0
    LEFT JOIN dbo.ShootLocation o ON o.Name = p.OldName AND o.MergedIntoId IS NULL AND o.IsPrivate = 0
    WHERE NOT EXISTS (SELECT 1 FROM dbo.ShootLocation x WHERE x.Championship = p.Champs AND x.MergedIntoId IS NULL)
      AND o.LocationId IS NOT NULL AND n.LocationId <> o.LocationId;
IF @problem IS NOT NULL
BEGIN
    RAISERROR(N'Nothing changed: %s Sort it out and run again.', 16, 1, @problem);
    RETURN;
END

DECLARE champs CURSOR LOCAL FAST_FORWARD FOR SELECT Champs, OldName, NewName FROM @pairs;
OPEN champs;
FETCH NEXT FROM champs INTO @c, @old, @new;
WHILE @@FETCH_STATUS = 0
BEGIN
    IF EXISTS (SELECT 1 FROM dbo.ShootLocation WHERE Championship = @c AND MergedIntoId IS NULL)
        PRINT CONCAT(N'"', @new, N'" (', @c, N') is already set up.');
    ELSE
    BEGIN
        SET @id = (SELECT LocationId FROM dbo.ShootLocation WHERE Name = @old AND MergedIntoId IS NULL AND IsPrivate = 0);
        IF @id IS NULL SET @id = (SELECT LocationId FROM dbo.ShootLocation WHERE Name = @new AND MergedIntoId IS NULL AND IsPrivate = 0 AND Latitude IS NULL);
        IF @id IS NOT NULL
        BEGIN
            UPDATE dbo.ShootLocation
            SET Championship = @c, RenamedUtc = CASE WHEN Name = @new THEN RenamedUtc ELSE SYSUTCDATETIME() END, Name = @new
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
    END
    FETCH NEXT FROM champs INTO @c, @old, @new;
END
CLOSE champs;
DEALLOCATE champs;
GO

SET NOEXEC OFF;
GO
SELECT LocationId, Name, Championship, (SELECT COUNT(*) FROM dbo.Round r WHERE r.LocationId = l.LocationId AND r.IsDeleted = 0) AS Rounds
FROM dbo.ShootLocation l WHERE Championship IS NOT NULL;
GO
