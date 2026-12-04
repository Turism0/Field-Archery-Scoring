/*
    FieldArcheryScoring – where each year's NFAS Nationals and 3D Championships were held (data only, no schema change).
    Pete, 5 Dec 2026. From the NFAS magazines (members area): Harry Boyce's list of every championship since 1973 / 1998
    (Nov/Dec 2012 newsletter) and each year's entry form. Positions: the entry form's what3words where it gave one
    (2020 3Ds, 2021 Nationals, 2025 3Ds), the magazine's map link (2019 Nationals), otherwise the entry form's postcode,
    the named estate/hall, or (most years before 2008) just the town. Full table with sources and how accurate each one is:
    the project doc claude/championship-venues.md.
    Not loaded: championships that didn't happen (Nationals 2020, 2023, 2024; 3Ds 2020, 2021) and the 2025 and 2026
    Nationals (not known yet).

    For each year: a venue that isn't set yet is added (name and pin; nobody "placed" the pin, so only Admins and the Owner
    can move it). A venue already set keeps its name and location; it only gets the pin if it has none. Safe to run again.
    Needs schema 18 (022_champ_venue_pin.sql). Run in SSMS on Mimir as an administrator.
*/
USE FieldArcheryScoring;
GO

IF NOT EXISTS (SELECT 1 FROM dbo.SchemaVersion WHERE Version >= 18)
BEGIN
    RAISERROR('Run 022_champ_venue_pin.sql first.', 16, 1);
    SET NOEXEC ON;
END
GO

DECLARE @v TABLE (Champs VARCHAR(10) NOT NULL, [Year] SMALLINT NOT NULL, VenueName NVARCHAR(60) NOT NULL,
    Lat DECIMAL(8, 5) NOT NULL, Lon DECIMAL(8, 5) NOT NULL);
INSERT @v VALUES
    ('NATIONALS', 1973, N'Arley, Worcestershire', 52.41723, -2.34896),
    ('NATIONALS', 1974, N'Rhondda, South Wales', 51.66516, -3.45776),
    ('NATIONALS', 1975, N'Mansfield, Nottinghamshire', 53.14438, -1.19642),
    ('NATIONALS', 1976, N'Chessington, Surrey', 51.35834, -0.29862),
    ('NATIONALS', 1977, N'Delamere Forest, Cheshire', 53.24229, -2.69228),
    ('NATIONALS', 1978, N'Ross on Wye, Herefordshire', 51.91408, -2.58384),
    ('NATIONALS', 1979, N'Edwinstowe, Nottinghamshire', 53.19507, -1.06462),
    ('NATIONALS', 1980, N'Westbury, Wiltshire', 51.26108, -2.18365),
    ('NATIONALS', 1981, N'Rufford Forest, Nottinghamshire', 53.17642, -1.03567),
    ('NATIONALS', 1982, N'Trentham Gardens, Stoke', 52.95821, -2.20304),
    ('NATIONALS', 1983, N'Broadstone Warren, Sussex', 51.07789, 0.03997),
    ('NATIONALS', 1984, N'Lount, Leicestershire', 52.77028, -1.42851),
    ('NATIONALS', 1985, N'Padiham, Lancashire', 53.80036, -2.31341),
    ('NATIONALS', 1986, N'Hodnet, Shropshire', 52.85234, -2.58054),
    ('NATIONALS', 1987, N'Meriden, Warwickshire', 52.43732, -1.64712),
    ('NATIONALS', 1988, N'Bishops Castle, Shropshire', 52.49363, -2.99792),
    ('NATIONALS', 1989, N'Ombersley, Worcestershire', 52.26916, -2.23072),
    ('NATIONALS', 1990, N'Somerford, Cheshire', 53.17633, -2.27578),
    ('NATIONALS', 1991, N'Bispham Hall, Lancashire', 53.51671, -2.72018),
    ('NATIONALS', 1992, N'Compton Bassett, Wiltshire', 51.44906, -1.94780),
    ('NATIONALS', 1993, N'Brampton Bryan, Shropshire', 52.34686, -2.92591),
    ('NATIONALS', 1994, N'Aberford, West Yorkshire', 53.84323, -1.35442),
    ('NATIONALS', 1995, N'Ashcombe, Devon', 50.60583, -3.53677),
    ('NATIONALS', 1996, N'Cannock Chase, Staffordshire', 52.70692, -1.97843),
    ('NATIONALS', 1997, N'Finsthwaite, Cumbria', 54.28257, -2.97220),
    ('NATIONALS', 1998, N'Canterbury, Kent', 51.28003, 1.08025),
    ('NATIONALS', 1999, N'Wyre Forest, Worcestershire', 52.38506, -2.23480),
    ('NATIONALS', 2000, N'Belvoir Castle, Grantham', 52.89469, -0.78269),
    ('NATIONALS', 2001, N'Broadstone Warren, Sussex', 51.07789, 0.03997),
    ('NATIONALS', 2002, N'Haverthwaite, Lake District', 54.24619, -3.01367),
    ('NATIONALS', 2003, N'Bovey Tracey, Devon', 50.60466, -3.68568),
    ('NATIONALS', 2004, N'Clifton Wood, Yeovil', 50.94000, -2.63000),
    ('NATIONALS', 2005, N'Hulton Park, Bolton', 53.54154, -2.48529),
    ('NATIONALS', 2006, N'Thoresby, Nottinghamshire', 53.23356, -1.04188),
    ('NATIONALS', 2007, N'Usk, South Wales', 51.70509, -2.90384),
    ('NATIONALS', 2008, N'Heart of England, Fillongley', 52.46599, -1.60759),
    ('NATIONALS', 2009, N'Heart of England, Fillongley', 52.46599, -1.60759),
    ('NATIONALS', 2010, N'Gaddesden Estate, Hemel Hempstead', 51.79430, -0.49164),
    ('NATIONALS', 2011, N'Eastnor Castle, Ledbury', 52.03003, -2.39061),
    ('NATIONALS', 2012, N'Arley Hall, Northwich', 53.32441, -2.48881),
    ('NATIONALS', 2013, N'Gaddesden Home Farm, Hemel Hempstead', 51.79461, -0.49157),
    ('NATIONALS', 2014, N'Catton Park, Walton-on-Trent', 52.73523, -1.69532),
    ('NATIONALS', 2015, N'Graythwaite Estate, Ulverston', 54.31335, -2.96850),
    ('NATIONALS', 2016, N'Gaddesden Estate, Hemel Hempstead', 51.79430, -0.49164),
    ('NATIONALS', 2017, N'Castle House, Usk', 51.73090, -2.89823),
    ('NATIONALS', 2018, N'Cornbury Park, Charlbury', 51.86095, -1.52180),
    ('NATIONALS', 2019, N'Royle Farm, Drakelow, Burton upon Trent', 52.76864, -1.62546),
    ('NATIONALS', 2021, N'Burnhopeside Hall, Lanchester', 54.81068, -1.71173),
    ('NATIONALS', 2022, N'Mains Farm, Kirkoswald, Penrith', 54.75411, -2.68331),
    ('3DS', 1998, N'Dunkeld, Scotland', 56.56557, -3.58625),
    ('3DS', 1999, N'Dunkeld, Scotland', 56.56557, -3.58625),
    ('3DS', 2000, N'Trentham Gardens, Stoke', 52.95821, -2.20304),
    ('3DS', 2001, N'Woodhall Spa, Lincolnshire', 53.14669, -0.21895),
    ('3DS', 2002, N'Cockermouth, Cumbria', 54.66365, -3.36578),
    ('3DS', 2003, N'Clumber Park, Nottinghamshire', 53.26787, -1.05904),
    ('3DS', 2004, N'Otley, West Yorkshire', 53.90551, -1.69389),
    ('3DS', 2005, N'Shepton Mallet, Somerset', 51.19095, -2.54613),
    ('3DS', 2006, N'Spetchley Park, Worcestershire', 52.17910, -2.15646),
    ('3DS', 2007, N'Gunnislake, Tavistock', 50.52388, -4.21619),
    ('3DS', 2008, N'Arley Hall, Northwich', 53.32441, -2.48881),
    ('3DS', 2009, N'Osmaston Park, Ashbourne', 52.99095, -1.70381),
    ('3DS', 2010, N'Graythwaite Estate, Windermere', 54.31313, -2.96914),
    ('3DS', 2011, N'Osmaston Park, Ashbourne', 52.99095, -1.70381),
    ('3DS', 2012, N'Osmaston Park, Ashbourne', 52.99095, -1.70381),
    ('3DS', 2013, N'Osmaston Park, Ashbourne', 52.99095, -1.70381),
    ('3DS', 2014, N'Osmaston Park, Ashbourne', 52.99095, -1.70381),
    ('3DS', 2015, N'Flete Estate, Holbeton', 50.34655, -3.93031),
    ('3DS', 2016, N'Thoresby Park, Newark', 53.23296, -1.02706),
    ('3DS', 2017, N'Osmaston Park, Ashbourne', 52.96520, -1.68008),
    ('3DS', 2018, N'Flete Estate, Holbeton', 50.35030, -3.95044),
    ('3DS', 2019, N'Thoresby Park, Newark', 53.23363, -1.04521),
    ('3DS', 2022, N'Thoresby Park, Newark', 53.23363, -1.04521),
    ('3DS', 2023, N'Belvoir Castle, Grantham', 52.89469, -0.78269),
    ('3DS', 2024, N'Markshall Estate, Coggeshall', 51.89743, 0.67381),
    ('3DS', 2025, N'Thoresby Park, Ollerton', 53.23241, -1.05885),
    ('3DS', 2026, N'Belvoir Castle, Grantham', 52.89469, -0.78269);

DECLARE @added INT, @pinned INT;
UPDATE c SET PinLatitude = v.Lat, PinLongitude = v.Lon, PinUtc = SYSUTCDATETIME()
FROM dbo.ChampVenue c JOIN @v v ON v.Champs = c.Champs AND v.[Year] = c.[Year]
WHERE c.PinLatitude IS NULL;
SET @pinned = @@ROWCOUNT;

INSERT dbo.ChampVenue (Champs, [Year], VenueLocationId, VenueName, SetById, PinLatitude, PinLongitude, PinById, PinUtc)
SELECT v.Champs, v.[Year], NULL, v.VenueName, NULL, v.Lat, v.Lon, NULL, SYSUTCDATETIME()
FROM @v v
WHERE NOT EXISTS (SELECT 1 FROM dbo.ChampVenue c WHERE c.Champs = v.Champs AND c.[Year] = v.[Year]);
SET @added = @@ROWCOUNT;

PRINT CONCAT(@added, N' venues added, ', @pinned, N' existing venues given a pin.');
GO

SET NOEXEC OFF;
GO
SELECT Champs, [Year], VenueName, PinLatitude, PinLongitude FROM dbo.ChampVenue ORDER BY Champs DESC, [Year];
GO
