/*
    FieldArcheryScoring – fixes ChampVenue.VenueName's collation (API 3.2.47, Pete). No schema version change.

    022 made VenueName nullable with ALTER COLUMN, which also changed its collation to the database default
    (SQL_Latin1_General_CP1_CI_AS). ShootLocation.Name is Latin1_General_100_CI_AS, so reading the venues
    (COALESCE of the two) failed: "Cannot resolve collation conflict … in CASE operator" – no venues or pins showed.
    This puts VenueName back to Latin1_General_100_CI_AS (its checks are dropped and remade around the change).
    022 itself is fixed for new databases. Run in SSMS on Mimir as an administrator. Safe to run again.
*/
USE FieldArcheryScoring;
GO

ALTER TABLE dbo.ChampVenue DROP CONSTRAINT IF EXISTS CK_ChampVenue_Name;
ALTER TABLE dbo.ChampVenue DROP CONSTRAINT IF EXISTS CK_ChampVenue_NameOrPin;
GO
ALTER TABLE dbo.ChampVenue ALTER COLUMN VenueName NVARCHAR(60) COLLATE Latin1_General_100_CI_AS NULL;
GO
ALTER TABLE dbo.ChampVenue ADD
    CONSTRAINT CK_ChampVenue_Name CHECK (VenueName IS NULL OR LEN(VenueName) BETWEEN 2 AND 60),
    CONSTRAINT CK_ChampVenue_NameOrPin CHECK (VenueName IS NOT NULL OR PinLatitude IS NOT NULL);
GO

SELECT c.name, c.collation_name FROM sys.columns c
WHERE c.object_id IN (OBJECT_ID('dbo.ChampVenue'), OBJECT_ID('dbo.ShootLocation')) AND c.name IN ('VenueName', 'Name');
-- both should say Latin1_General_100_CI_AS
GO
