#Requires -Version 7
<#
    API 3.2.49 – the security review fixes. Run in PowerShell 7 (pwsh):

        .\Test-Security.ps1
        .\Test-Security.ps1 -BaseUrl http://localhost:8085

    Makes three throwaway accounts (zz_test_…). Checks: a location other archers have shot at can't be deleted or made
    private by whoever named it; archers can't start another year's championship venue pin; wrong passwords and wrong
    recovery codes are counted separately (a locked password doesn't stop a reset); at most 20 new locations a day.
    Every line should start with OK. Tidy up afterwards with server/sql/900_delete_test_accounts.sql.
#>

param(
    [string]$BaseUrl = 'https://fieldarchery.fnurble.co.uk'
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

function Why($r) { "($($r.Status) $($r.Body.error) $($r.Body.message)$($r.Body.title))" }

function New-TestUser {
    $name = 'zz_test_' + -join ((97..122) | Get-Random -Count 6 | ForEach-Object { [char]$_ })
    $r = Call POST '/api/auth/register' @{ username = $name; password = 'Test-password-123'; deviceName = 'security tests' }
    if ($r.Status -ne 201) { throw "Couldn't create test user ($($r.Status)): $($r.Body.message)" }
    [pscustomobject]@{ Name = $r.Body.username; Id = $r.Body.archerId; Token = $r.Body.token; Recovery = $r.Body.recoveryCode }
}

function Scored($index, $arrow, $hit, $points) { @{ index = $index; state = 'SCORED'; arrowNo = $arrow; hit = $hit; points = $points } }

function New-Round($LocationId) {
    $now = [datetime]::UtcNow.ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
    @{
        shootDate = (Get-Date).ToString('yyyy-MM-dd'); targetCount = 1
        archerClass = 'G'; ageGroup = 'ADULT'; bowStyle = 'LB'; status = 'COMPLETED'; totalPoints = 20
        clientCreatedUtc = $now; clientUpdatedUtc = $now; locationId = $LocationId
        targets = @(@{ targetNo = 1; type = 'STANDARD'; overridePoints = $null; points = 20; animals = @((Scored 0 1 'KILL' 20)) })
    }
}

Write-Host "Testing $BaseUrl`n"
$r = Call GET '/health'
if (-not $r.Body.apiVersion) { throw "The API isn't answering at $BaseUrl/health (HTTP $($r.Status)). Is the FieldArcheryApi app pool started?" }
Expect 'API is version 3.2.49 or later' ([version]($r.Body.apiVersion -replace '\.0(\d)$', '.$1') -ge [version]'3.2.49') "(got $($r.Body.apiVersion) – publish the new build?)"

$A = New-TestUser; $B = New-TestUser; $C = New-TestUser
$tag = -join ((97..122) | Get-Random -Count 5 | ForEach-Object { [char]$_ })
# A random spot in the North Sea, ~100 km off the coast.
$lat = 54.0 + (Get-Random -Minimum 0 -Maximum 1000) / 1000.0
$lon = 2.5 + (Get-Random -Minimum 0 -Maximum 1000) / 1000.0

try {
    # --- Locations other archers have shot at ---------------------------------------------------------
    Write-Host "`nLocations other archers have shot at"
    $r = Call POST '/api/locations' @{ name = "zz_test Security $tag"; latitude = $lat; longitude = $lon } -Token $A.Token
    Expect 'A names a public location' ($r.Status -eq 201) (Why $r)
    $L = $r.Body.locationId
    $r = Call PUT "/api/rounds/$([guid]::NewGuid())" (New-Round $L) -Token $B.Token
    Expect 'B scores a round there' ($r.Status -eq 200) (Why $r)
    $r = Call DELETE "/api/locations/$L" -Token $A.Token
    Expect 'A can''t delete it now (only an Admin)' ($r.Status -eq 403 -and $r.Body.error -eq 'others_shot_here_admin' -and $r.Body.rounds -eq 1) (Why $r)
    $r = Call PUT "/api/locations/$L/private" @{ isPrivate = $true; confirm = $true } -Token $A.Token
    Expect 'A can''t make it private either, even confirmed' ($r.Status -eq 403 -and $r.Body.error -eq 'others_shot_here_admin') (Why $r)
    $r = Call POST '/api/locations' @{ name = "zz_test Security Own $tag"; latitude = $lat + 0.1; longitude = $lon } -Token $A.Token
    $r = Call DELETE "/api/locations/$($r.Body.locationId)" -Token $A.Token
    Expect 'A can still delete one nobody else has shot at' ($r.Status -eq 200) (Why $r)

    # --- Championship venue pins ----------------------------------------------------------------------
    Write-Host "`nChampionship venue pins"
    $r = Call POST '/api/championships/venues/NATIONALS/2001/pin' @{ latitude = $lat; longitude = $lon } -Token $A.Token
    Expect 'an archer can''t start another year''s venue pin' ($r.Status -eq 403 -and $r.Body.error -eq 'not_this_year') (Why $r)

    # --- Lock-outs: passwords and codes counted separately --------------------------------------------
    Write-Host "`nLock-outs"
    for ($i = 1; $i -le 5; $i++) { $r = Call POST '/api/auth/login' @{ username = $A.Name; password = 'wrong-password'; deviceName = 'security tests' } }
    Expect 'five wrong passwords from here lock A (from here)' ($r.Status -eq 423) (Why $r)
    $r = Call POST '/api/auth/login' @{ username = $A.Name; password = 'Test-password-123'; deviceName = 'security tests' }
    Expect '... even the right password waits' ($r.Status -eq 423) (Why $r)
    $r = Call POST '/api/auth/reset' @{ username = $A.Name; code = $A.Recovery; newPassword = 'Test-password-456'; deviceName = 'security tests' }
    Expect 'the recovery code still works (codes have their own count)' ($r.Status -eq 200 -and $r.Body.token) (Why $r)
    $A.Token = $r.Body.token
    $r = Call POST '/api/auth/login' @{ username = $A.Name; password = 'Test-password-456'; deviceName = 'security tests' }
    Expect 'and A can sign in with the new password straight away' ($r.Status -eq 200) (Why $r)
    if ($r.Body.token) { $null = Call POST '/api/auth/logout' -Token $r.Body.token }

    # --- New locations a day --------------------------------------------------------------------------
    Write-Host "`nNew locations a day (private ones, so they go with the test account)"
    $made = 0
    for ($i = 1; $i -le 20; $i++) {
        $r = Call POST '/api/locations' @{ name = "zz_test Limit $tag $i"; latitude = $lat - 0.01 * $i; longitude = $lon; isPrivate = $true } -Token $C.Token
        if ($r.Status -eq 201) { $made++ }
    }
    Expect 'C names 20 locations' ($made -eq 20) "($made)"
    $r = Call POST '/api/locations' @{ name = "zz_test Limit $tag 21"; latitude = $lat - 0.3; longitude = $lon; isPrivate = $true } -Token $C.Token
    Expect 'the 21st in a day is refused' ($r.Status -eq 403 -and $r.Body.error -eq 'too_many_locations') (Why $r)
}
finally {
    foreach ($u in $A, $B, $C) { if ($u.Token) { $null = Call POST '/api/auth/logout' -Token $u.Token } }
}

Write-Host ''
if ($script:problems -eq 0) { Write-Host 'All security tests passed.' -ForegroundColor Green }
else { Write-Host "$($script:problems) problem(s)." -ForegroundColor Red }
Write-Host 'Remove the test accounts and locations with server/sql/900_delete_test_accounts.sql.'
