#Requires -Version 7
<#
    API – shoot location tests (roadmap step 2a). Run in PowerShell 7 (pwsh):

        .\Test-Locations.ps1 -Username pete                                  # against https://fieldarchery.fnurble.co.uk
        .\Test-Locations.ps1 -Username pete -BaseUrl http://localhost:8085   # on Odin, straight to IIS

    -Username is the Owner (or an Admin) account, for the rename and merge tests; it asks for the password.
    Creates a throwaway account (zz_test_…) and test locations (zz_test …) out in the North Sea, so
    they can't clash with real clubs. Every line should start with OK.
    Tidy up afterwards with server/sql/900_delete_test_accounts.sql (removes test locations too).
#>
param(
    [Parameter(Mandatory)][string]$Username,
    [string]$BaseUrl = 'https://fieldarchery.fnurble.co.uk',
    # 3.1.01: Run-AllTests asks once and passes it in; on its own the script asks.
    [securestring]$OwnerPassword
)

$ErrorActionPreference = 'Stop'
$script:problems = 0

function Call([string]$Method, [string]$Path, $Body = $null, [string]$Token = $null) {
    $params = @{
        Method = $Method; Uri = "$BaseUrl$Path"; SkipHttpErrorCheck = $true
        StatusCodeVariable = 'status'; ContentType = 'application/json'
    }
    if ($null -ne $Body) { $params.Body = ($Body | ConvertTo-Json -Depth 10) }
    if ($Token) { $params.Headers = @{ Authorization = "Bearer $Token" } }
    $result = Invoke-RestMethod @params
    [pscustomobject]@{ Status = [int]$status; Body = $result }
}

function Expect([string]$What, [bool]$Ok, $Detail = '') {
    if ($Ok) { Write-Host "OK: $What" -ForegroundColor Green }
    else     { Write-Host "PROBLEM: $What $Detail" -ForegroundColor Red; $script:problems++ }
}

function Scored($index, $arrow, $hit, $points) { @{ index = $index; state = 'SCORED'; arrowNo = $arrow; hit = $hit; points = $points } }

# 1 target, kill 1st arrow (20). Each call is a newer edit than the last.
function New-Round($LocationId) {
    $script:clock = if ($script:clock) { $script:clock.AddSeconds(1) } else { [datetime]::UtcNow }
    $now = $script:clock.ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
    @{
        shootDate = (Get-Date).ToString('yyyy-MM-dd'); targetCount = 1
        archerClass = 'G'; ageGroup = 'ADULT'; bowStyle = 'LB'; status = 'COMPLETED'; totalPoints = 20
        clientCreatedUtc = $now; clientUpdatedUtc = $now; locationId = $LocationId
        targets = @(@{ targetNo = 1; type = 'STANDARD'; overridePoints = $null; points = 20; animals = @((Scored 0 1 'KILL' 20)) })
    }
}

function Nearby([double]$Lat, [double]$Lon, $Radius = $null, [string]$Token) {
    $q = "lat=$($Lat.ToString([cultureinfo]::InvariantCulture))&lon=$($Lon.ToString([cultureinfo]::InvariantCulture))"
    if ($Radius) { $q += "&radius=$Radius" }
    Call GET "/api/locations/nearby?$q" -Token $Token
}

Write-Host "Testing $BaseUrl`n"
$r = Call GET '/health'
if (-not $r.Body.apiVersion) { throw "The API isn't answering at $BaseUrl/health (HTTP $($r.Status)). Is the FieldArcheryApi app pool started? (server\api\FieldArcheryApi\Update-Api.ps1 starts it)" }
Expect 'API is version 1.5.01 or later' ([version]($r.Body.apiVersion -replace '\.0(\d)$', '.$1') -ge [version]'1.5.1') "(got $($r.Body.apiVersion) – publish the new build?)"
Expect 'database is schema version 3 or later (005_shoot_locations.sql run)' ($r.Body.schemaVersion -ge 3) "(got $($r.Body.schemaVersion))"

$password = if ($OwnerPassword) { ConvertFrom-SecureString $OwnerPassword -AsPlainText } else { Read-Host "Password for $Username (Owner or Admin)" -MaskInput }
$r = Call POST '/api/auth/login' @{ username = $Username; password = $password; deviceName = 'Location test script' }
if ($r.Status -ne 200) { throw "Sign-in failed ($($r.Status)): $($r.Body.message)" }
$admin = $r.Body.token

$name = 'zz_test_' + -join ((97..122) | Get-Random -Count 6 | ForEach-Object { [char]$_ })
$r = Call POST '/api/auth/register' @{ username = $name; password = 'Test-password-123'; deviceName = 'location tests' }
if ($r.Status -ne 201) { throw "Couldn't create test user ($($r.Status)): $($r.Body.message)" }
$A = $r.Body.token

try {
    # A random spot in the North Sea, ~100 km off the coast. 0.0027° of latitude ≈ 300 m.
    $lat = 54.0 + (Get-Random -Minimum 0 -Maximum 1000) / 1000.0
    $lon = 2.5 + (Get-Random -Minimum 0 -Maximum 1000) / 1000.0
    $tag = -join ((97..122) | Get-Random -Count 5 | ForEach-Object { [char]$_ })

    # --- Nearby and naming ------------------------------------------------------------------------
    $r = Nearby $lat $lon -Token $A
    Expect 'nothing near an empty spot' ($r.Status -eq 200 -and @($r.Body.locations).Count -eq 0) "($($r.Status), $(@($r.Body.locations).Count))"
    Expect 'catchment is about a quarter mile' ($r.Body.catchmentMetres -ge 350 -and $r.Body.catchmentMetres -le 450) "(got $($r.Body.catchmentMetres))"

    $r = Call POST '/api/locations' @{ name = "  zz_test   Bowmen $tag "; latitude = $lat; longitude = $lon } -Token $A
    $L1 = $r.Body.locationId
    Expect 'a User names a new location' ($r.Status -eq 201 -and $L1) "($($r.Status) $($r.Body.message))"
    Expect 'name is tidied (spaces trimmed and squashed)' ($r.Body.name -eq "zz_test Bowmen $tag") "(got '$($r.Body.name)')"

    $r = Nearby ($lat + 0.0027) $lon -Token $A
    $first = @($r.Body.locations)[0]
    Expect 'found from 300 m away' ($first.locationId -eq $L1 -and $first.distanceMetres -ge 250 -and $first.distanceMetres -le 350) "($($first.distanceMetres) m)"
    $r = Nearby ($lat + 0.0108) $lon -Token $A
    Expect 'not found from 1.2 km away (outside the catchment)' (@($r.Body.locations).Count -eq 0)
    $r = Nearby ($lat + 0.0108) $lon 5000 -Token $A
    Expect "found from 1.2 km with a 5 km radius (for 'Not here?')" (@($r.Body.locations | Where-Object locationId -eq $L1).Count -eq 1)

    $r = Call POST '/api/locations' @{ name = "ZZ_TEST BOWMEN $tag"; latitude = $lat + 0.01; longitude = $lon } -Token $A
    Expect 'same name (any case) refused, offering the existing one' ($r.Status -eq 409 -and $r.Body.error -eq 'name_taken' -and $r.Body.existing.locationId -eq $L1) "($($r.Status) $($r.Body.error))"
    $r = Call POST '/api/locations' @{ name = 'x'; latitude = $lat; longitude = $lon } -Token $A
    Expect 'one-letter name refused' ($r.Status -eq 400 -and $r.Body.error -eq 'invalid_name') "($($r.Status))"
    $r = Call POST '/api/locations' @{ name = "zz_test Nowhere $tag"; latitude = 100; longitude = $lon } -Token $A
    Expect 'impossible position refused' ($r.Status -eq 400 -and $r.Body.error -eq 'invalid_position') "($($r.Status))"
    $r = Nearby 0 0
    Expect 'no token: refused' ($r.Status -eq 401) "($($r.Status))"

    # "Not here?": a second location 200 m away is allowed.
    $r = Call POST '/api/locations' @{ name = "zz_test Duplicate $tag"; latitude = $lat + 0.0018; longitude = $lon } -Token $A
    $L2 = $r.Body.locationId
    Expect 'a second location nearby can be named' ($r.Status -eq 201) "($($r.Status) $($r.Body.message))"
    $r = Nearby $lat $lon -Token $A
    $ids = @($r.Body.locations | ForEach-Object locationId)
    Expect 'both listed, nearest first' ($ids.Count -eq 2 -and $ids[0] -eq $L1 -and $ids[1] -eq $L2) "($($ids -join ', '))"

    # --- Rounds carry the location ----------------------------------------------------------------
    $R1 = [guid]::NewGuid(); $R2 = [guid]::NewGuid(); $R3 = [guid]::NewGuid()
    $r = Call PUT "/api/rounds/$R1" (New-Round $L1) -Token $A
    Expect 'round uploaded with a location' ($r.Status -eq 200) "($($r.Status) $($r.Body.message))"
    $r = Call GET "/api/rounds/$R1" -Token $A
    Expect 'round comes back with location id and name' ($r.Body.locationId -eq $L1 -and $r.Body.locationName -eq "zz_test Bowmen $tag") "($($r.Body.locationName))"
    $r = Call PUT "/api/rounds/$R2" (New-Round $L2) -Token $A
    $r = Call PUT "/api/rounds/$R3" (New-Round ([guid]::NewGuid())) -Token $A
    Expect 'round with an unknown location id still saved' ($r.Status -eq 200) "($($r.Status) $($r.Body.message))"
    $r = Call GET "/api/rounds/$R3" -Token $A
    Expect '...with no location' ($null -eq $r.Body.locationId) "($($r.Body.locationId))"
    $r = Call PUT "/api/rounds/$([guid]::NewGuid())" ((New-Round $null)) -Token $A
    Expect 'round with no location saved' ($r.Status -eq 200) "($($r.Status))"

    # --- Admin: users can't ------------------------------------------------------------------------
    $r = Call GET '/api/admin/locations' -Token $A
    Expect 'a User cannot list locations for admin' ($r.Status -eq 403 -and $r.Body.error -eq 'not_admin') "($($r.Status))"
    $r = Call PUT "/api/admin/locations/$L1" @{ name = "zz_test Hacked $tag" } -Token $A
    Expect 'a User cannot rename' ($r.Status -eq 403) "($($r.Status))"
    $r = Call POST "/api/admin/locations/$L2/merge" @{ intoId = $L1 } -Token $A
    Expect 'a User cannot merge' ($r.Status -eq 403) "($($r.Status))"

    # --- Admin: list, rename, merge ----------------------------------------------------------------
    $r = Call GET '/api/admin/locations' -Token $admin
    $l1Row = @($r.Body.locations | Where-Object locationId -eq $L1)[0]
    Expect 'admin list shows the location, who named it and its rounds' ($r.Status -eq 200 -and $l1Row.createdBy -eq $name -and $l1Row.rounds -eq 1) "($($r.Status), $($l1Row.createdBy), $($l1Row.rounds))"

    # 3.2.41 (Pete): on the map and a location's page, Admins (and the Owner) see who named a public location; archers don't.
    $r = Call GET '/api/locations/map' -Token $A
    $mine = @($r.Body.locations) | Where-Object { $_.locationId -eq $L1 }
    $other2 = Call GET '/api/locations/map' -Token $admin
    $theirs = @($other2.Body.locations) | Where-Object { $_.locationId -eq $L1 }
    Expect 'map: only Admins see who named a public location' ($r.Status -eq 200 -and $mine -and -not $mine.createdBy -and $theirs.createdBy -eq $name) "($($mine.createdBy), $($theirs.createdBy))"
    $p1 = Call GET "/api/locations/$L1/page" -Token $A
    $p2 = Call GET "/api/locations/$L1/page" -Token $admin
    Expect 'page: only Admins see who named a public location' ($p1.Status -eq 200 -and -not $p1.Body.location.createdBy -and $p2.Body.location.createdBy -eq $name) "($($p1.Status) $($p1.Body.location.createdBy), $($p2.Body.location.createdBy))"

    # 3.2.42 (Pete): the championship locations (SQL 021) are offered for rounds but stay as they are, and aren't duplicates.
    $r = Call GET '/api/locations/named' -Token $A
    $nat = @($r.Body.locations) | Where-Object { $_.championship -eq 'NATIONALS' } | Select-Object -First 1
    $tds = @($r.Body.locations) | Where-Object { $_.championship -eq '3DS' } | Select-Object -First 1
    Expect 'the Nationals and 3D Championships locations are offered (021_championship_locations.sql run)' ($r.Status -eq 200 -and $nat -and $tds) "($($r.Status))"
    if ($nat) {
        $NAT = $nat.locationId
        $r = Call PUT "/api/locations/$NAT/position" @{ latitude = $lat; longitude = $lon } -Token $admin
        Expect "a championship can't be put on the map" ($r.Status -eq 409 -and $r.Body.error -eq 'championship') "($($r.Status) $($r.Body.error))"
        $r = Call PUT "/api/admin/locations/$NAT" @{ name = "zz_test Nats $tag" } -Token $admin
        Expect "a championship can't be renamed" ($r.Status -eq 409 -and $r.Body.error -eq 'championship') "($($r.Status) $($r.Body.error))"
        $r = Call POST "/api/admin/locations/$L1/merge" @{ intoId = $NAT } -Token $admin
        Expect "nothing can be merged into a championship" ($r.Status -eq 409 -and $r.Body.error -eq 'championship') "($($r.Status) $($r.Body.error))"
        $r = Call DELETE "/api/locations/$NAT" -Token $admin
        Expect "a championship can't be deleted" ($r.Status -in 403, 409) "($($r.Status) $($r.Body.error))"
        $r = Call GET '/api/admin/locations/duplicates' -Token $admin
        $withChamp = @($r.Body.pairs) | Where-Object { $_.a.locationId -in $NAT, $tds.locationId -or $_.b.locationId -in $NAT, $tds.locationId }
        Expect "championships are never possible duplicates" ($r.Status -eq 200 -and -not $withChamp) "($(@($withChamp).Count))"
        $p = Call GET "/api/locations/$NAT/page" -Token $A
        Expect "a championship's page: no pin, can't be placed or deleted" ($p.Status -eq 200 -and $p.Body.location.championship -eq 'NATIONALS' -and -not $p.Body.location.canPlace -and -not $p.Body.location.canDelete -and -not $p.Body.location.canSetVenue) "($($p.Body.location | ConvertTo-Json -Compress -Depth 6))"

        # Venues: Admins and the Owner set where each year's championship was held (1901: a test year nobody uses).
        $r = Call PUT '/api/championships/venues/NATIONALS/1901' @{ name = "zz_test Venue $tag" } -Token $A
        Expect "an archer can't set a championship's venue" ($r.Status -eq 403) "($($r.Status))"
        $r = Call PUT '/api/championships/venues/NATIONALS/1901' @{ name = "zz_test Venue $tag" } -Token $admin
        Expect "an Admin sets a venue by name" ($r.Status -eq 200 -and $r.Body.name -eq "zz_test Venue $tag" -and -not $r.Body.locationId) "($($r.Status) $($r.Body | ConvertTo-Json -Compress))"
        $r = Call PUT '/api/championships/venues/NATIONALS/1901' @{ locationId = $L1 } -Token $admin
        Expect "...or as a shoot location" ($r.Status -eq 200 -and $r.Body.locationId -eq $L1) "($($r.Status) $($r.Body | ConvertTo-Json -Compress))"
        $r = Call PUT '/api/championships/venues/NATIONALS/1901' @{ locationId = $tds.locationId } -Token $admin
        Expect "...but not a championship" ($r.Status -eq 400) "($($r.Status))"
        $r = Call GET '/api/championships/venues' -Token $A
        $v = @($r.Body.venues) | Where-Object { $_.champs -eq 'NATIONALS' -and $_.year -eq 1901 }
        Expect "archers get the venues" ($r.Status -eq 200 -and $v.locationId -eq $L1) "($($r.Status))"
        $p = Call GET "/api/locations/$NAT/page?year=1901" -Token $admin
        $y = @($p.Body.location.years) | Where-Object { $_.year -eq 1901 }
        Expect "the championship's page lists the year with its venue" ($p.Status -eq 200 -and $y.venue.locationId -eq $L1 -and $p.Body.location.canSetVenue) "($($p.Status))"
        $r = Call DELETE '/api/championships/venues/NATIONALS/1901' -Token $admin
        $other2 = Call GET '/api/championships/venues' -Token $A
        Expect "an Admin clears a venue" ($r.Status -eq 204 -and -not (@($other2.Body.venues) | Where-Object { $_.year -eq 1901 })) "($($r.Status))"

        # 3.2.45: a venue's pin from an archer's GPS, only when nothing's set for that year (1902: a test year nobody uses).
        # 3.2.49: archers can only start this year's pin from a round; the test years here are placed by the Admin.
        $r = Call POST '/api/championships/venues/NATIONALS/1902/pin' @{ latitude = $lat; longitude = $lon } -Token $A
        Expect "an archer can't start another year's venue pin (3.2.49)" ($r.Status -eq 403 -and $r.Body.error -eq 'not_this_year') "($($r.Status) $($r.Body.error))"
        $r = Call PUT '/api/championships/venues/NATIONALS/1901' @{ name = "zz_test Venue $tag" } -Token $admin
        $r = Call POST '/api/championships/venues/NATIONALS/1901/pin' @{ latitude = $lat; longitude = $lon } -Token $admin
        Expect "no pin from GPS when the year's venue is already set" ($r.Status -eq 200 -and -not $r.Body.placed -and $null -eq $r.Body.venue.latitude) "($($r.Status) $($r.Body | ConvertTo-Json -Compress))"
        Call DELETE '/api/championships/venues/NATIONALS/1901' -Token $admin | Out-Null
        $r = Call POST '/api/championships/venues/NATIONALS/1902/pin' @{ latitude = $lat; longitude = $lon } -Token $admin
        Expect "a GPS position becomes the venue's pin" ($r.Status -eq 200 -and $r.Body.placed -and -not $r.Body.venue.named -and [math]::Abs($r.Body.venue.latitude - $lat) -lt 0.0001 -and $r.Body.venue.canMovePin) "($($r.Status) $($r.Body | ConvertTo-Json -Compress))"
        $r = Call POST '/api/championships/venues/NATIONALS/1902/pin' @{ latitude = $lat + 1; longitude = $lon } -Token $admin
        Expect "...only the first one" ($r.Status -eq 200 -and -not $r.Body.placed -and [math]::Abs($r.Body.venue.latitude - $lat) -lt 0.0001) "($($r.Status))"
        $r = Call PUT '/api/championships/venues/NATIONALS/1902/pin' @{ latitude = $lat; longitude = $lon } -Token $A
        Expect "an archer who didn't place it can't move it" ($r.Status -eq 403) "($($r.Status))"
        $r = Call PUT '/api/championships/venues/NATIONALS/1902/pin' @{ latitude = $lat; longitude = $lon } -Token $admin
        Expect "an Admin moves it" ($r.Status -eq 200) "($($r.Status))"
        $r = Call PUT '/api/championships/venues/NATIONALS/1902' @{ name = "zz_test Venue $tag" } -Token $admin
        $other2 = Call GET '/api/championships/venues' -Token $A
        $v = @($other2.Body.venues) | Where-Object { $_.champs -eq 'NATIONALS' -and $_.year -eq 1902 }
        Expect "naming the venue keeps its pin" ($r.Status -eq 200 -and $v.named -and $null -ne $v.latitude) "($($v | ConvertTo-Json -Compress))"
        Call DELETE '/api/championships/venues/NATIONALS/1902' -Token $admin | Out-Null

        # 3.2.52 (Pete): an Admin takes a year off a championship (1903: a test year nobody uses; rounds can't be that old,
        # so only the venue is checked here).
        $r = Call PUT '/api/championships/venues/NATIONALS/1903' @{ name = "zz_test Venue $tag" } -Token $admin
        $r = Call DELETE '/api/championships/NATIONALS/1903' -Token $A
        Expect "an archer can't remove a championship year" ($r.Status -eq 403) "($($r.Status))"
        $r = Call DELETE '/api/championships/NATIONALS/1903' -Token $admin
        $p = Call GET "/api/locations/$NAT/page" -Token $admin
        Expect "an Admin removes a year: it's gone from the championship (3.2.52)" ($r.Status -eq 200 -and $r.Body.roundsCleared -eq 0 -and -not (@($p.Body.location.years) | Where-Object { $_.year -eq 1903 })) "($($r.Status) $($r.Body.roundsCleared))"

        # 3.2.48: a championship year in brief (for its venue pin).
        $r = Call GET '/api/championships/NATIONALS/2019/summary' -Token $A
        Expect "a championship year's summary" ($r.Status -eq 200 -and $null -ne $r.Body.app -and $r.Body.year -eq 2019) "($($r.Status) $($r.Body | ConvertTo-Json -Compress -Depth 4))"
        $r = Call GET '/api/championships/NOPE/2019/summary' -Token $A
        Expect "...only for NATIONALS or 3DS" ($r.Status -eq 404) "($($r.Status))"
    }

    # 3.2.48 (Pete): Admins and the Owner take ownership of a public location.
    $r = Call POST "/api/locations/$L1/take-ownership" -Token $A
    Expect "an archer can't take ownership" ($r.Status -eq 403) "($($r.Status))"
    $p = Call GET "/api/locations/$L1/page" -Token $admin
    $canTake = $p.Body.location.canTakeOwnership
    $r = Call POST "/api/locations/$L1/take-ownership" -Token $admin
    $p2 = Call GET "/api/locations/$L1/page" -Token $admin
    $pA = Call GET "/api/locations/$L1/page" -Token $A
    Expect "an Admin takes ownership of a public location" ($canTake -and $r.Status -eq 200 -and -not $p2.Body.location.canTakeOwnership -and $p2.Body.location.canDelete -and -not $pA.Body.location.canDelete) "($($r.Status) $canTake)"

    $r = Call PUT "/api/admin/locations/$L1" @{ name = "zz_test Renamed $tag" } -Token $admin
    Expect 'admin renames a location' ($r.Status -eq 200 -and $r.Body.name -eq "zz_test Renamed $tag") "($($r.Status) $($r.Body.message))"
    $r = Call GET "/api/rounds/$R1" -Token $A
    Expect 'rounds show the new name' ($r.Body.locationName -eq "zz_test Renamed $tag") "($($r.Body.locationName))"
    $r = Call PUT "/api/admin/locations/$L2" @{ name = "zz_test renamed $tag" } -Token $admin
    Expect "can't rename to another location's name" ($r.Status -eq 409 -and $r.Body.error -eq 'name_taken') "($($r.Status))"

    $r = Call POST "/api/admin/locations/$L1/merge" @{ intoId = $L1 } -Token $admin
    Expect "can't merge into itself" ($r.Status -eq 400) "($($r.Status))"
    $r = Call POST "/api/admin/locations/$L2/merge" @{ intoId = $L1 } -Token $admin
    Expect 'admin merges the duplicate; its round moves' ($r.Status -eq 200 -and $r.Body.roundsMoved -eq 1 -and $r.Body.locationId -eq $L1) "($($r.Status) $($r.Body.message) moved $($r.Body.roundsMoved))"
    $r = Call GET "/api/rounds/$R2" -Token $A
    Expect "the duplicate's round is now at the kept location" ($r.Body.locationId -eq $L1) "($($r.Body.locationId))"
    $r = Call POST "/api/admin/locations/$L2/merge" @{ intoId = $L1 } -Token $admin
    Expect "can't merge an already merged location" ($r.Status -eq 404) "($($r.Status))"
    $r = Nearby $lat $lon -Token $A
    Expect 'merged duplicate no longer listed nearby' (@($r.Body.locations | Where-Object locationId -eq $L2).Count -eq 0 -and @($r.Body.locations).Count -eq 1)

    $r = Call POST '/api/locations/resolve' @{ ids = @($L2, $L1, [guid]::NewGuid()) } -Token $A
    $map = @{}; foreach ($x in @($r.Body.locations)) { $map[$x.requestedId] = $x }
    Expect "resolve sends the merged id to the kept one" ($map[$L2].locationId -eq $L1 -and $map[$L2].name -eq "zz_test Renamed $tag") "($($map[$L2].locationId))"
    Expect 'resolve leaves unknown ids out' (@($r.Body.locations).Count -eq 2) "($(@($r.Body.locations).Count))"

    $r = Call PUT "/api/rounds/$R2" (New-Round $L2) -Token $A
    $r = Call GET "/api/rounds/$R2" -Token $A
    Expect 'a phone still sending the old id is stored at the kept location' ($r.Body.locationId -eq $L1) "($($r.Body.locationId))"
}
finally {
    $null = Call POST '/api/auth/logout' -Token $admin
    $null = Call POST '/api/auth/logout' -Token $A
}

Write-Host ''
if ($script:problems -eq 0) { Write-Host 'All location tests passed.' -ForegroundColor Green }
else { Write-Host "$($script:problems) problem(s)." -ForegroundColor Red }
Write-Host 'Remove the test account and locations with server/sql/900_delete_test_accounts.sql.'
