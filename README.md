# Field Archery Scoring

Android app for scoring field archery rounds (Big Game and Woodsman). Works fully offline; central sync to a self-hosted server comes in iteration 2.

**Stack:** Kotlin, Jetpack Compose (Material 3), Room (SQLite), Navigation Compose, WorkManager, osmdroid (OpenStreetMap). minSdk 26, targetSdk 36, compileSdk 36. AGP 9.5.2 (built-in Kotlin 2.4), Gradle 9.6, KSP 2.3, Room 2.8.

## Version 3.2.56

- **3.2.56 (API, app and web app; no SQL): help (Pete).**
  - **One source:** `help/content.mjs` holds every help topic (14: getting started, starting a round, scoring, Woodsman, groups and live groups, scorecards and history, stats, handicaps, shoot locations, equipment, friends, account and privacy, the web app on iPhone and computer, problems). `node help/build.mjs` writes `app/src/main/assets/help.json`, `web/src/help.json` and the website pages; edit the source, not the outputs. Each topic has the text shown everywhere and extra detail and screenshots for the website only.
  - **Android and web app:** a **Help** tile on Home (after Shoot locations; in the desktop sidebar too) with the list of topics, and a **?** at the top of the main screens (Score a round, Round type, New round, scoring, live group lobby and join, scorecard, Score history, Stats, Handicaps, the map and location pages, Equipment, Friends, Profile and Sign in; Add a round on a computer) that opens that screen's topic. Built in, so it works with no signal; each topic links to the website for more.
  - **Website:** full documentation at https://fieldarcheryscoring.fnurble.co.uk/help/ (a page per topic at /help/<topic>/, with demo screenshots in `wwwroot/help/img`), linked from the home page and added to `/sitemap.xml`. Help pages opened at the API's address go to the public address.

## Version 3.2.55

- **3.2.55 (API, app and web app; no SQL): a public home page, and small fixes (Pete).**
  - **Home page:** https://fieldarcheryscoring.fnurble.co.uk/ is now a home page (`wwwroot/home.html`, pictures in `wwwroot/site/`) instead of going straight to the web app, so archers can find the app on Google: what it does, a Google Play button, how to use the web app on an iPhone (Safari → Share → Add to Home Screen) and on a computer, questions, and links to the privacy policy and account deletion. The screenshots use made-up demo rounds. The web app stays at /app/ (installed copies are unaffected). `/robots.txt` and `/sitemap.xml` are served by the API (the API's own address asks not to be indexed). Search tags: title, description, canonical, Open Graph picture (the Play feature graphic) and schema.org SoftwareApplication data.
  - **Google Search Console (Pete):** add a Domain property for `fieldarcheryscoring.fnurble.co.uk`, add the TXT record it gives you in Cloudflare DNS, Verify, then Sitemaps → submit `https://fieldarcheryscoring.fnurble.co.uk/sitemap.xml` and URL inspection → Request indexing for the home page.
  - **System tile:** shows the .NET runtime the API is running on and the server's OS (`dotnetVersion`, `os` in `GET /api/admin/system`).
  - **Android:** the "host's phone has gone quiet" popup says "for a while" instead of always "30 seconds" (a web-app host whose screen locked gets 10 minutes). Build warnings fixed.

## Version 3.2.54

- **3.2.54 (API, app and web app; no SQL): duplicate locations the archer has answered (Pete).** When an archer says their private location is a different place from a similar public one, Admins and the Owner still see the pair under Possible duplicates, marked "The archer says these are different places", but it no longer counts towards the red alert number and isn't highlighted. It sits below the alerts in a "Said to be different places" section, with "Agree – different places" to approve it. Pairs an Admin has approved as different places now stay in that section too (marked "Approved as different places") instead of disappearing, and an Admin can still merge either kind later. API: `GET /api/admin/locations/duplicates?all=true` adds the approved pairs, and every pair has `settled` (null, `archer` or `admin`); without `all=true` older apps get the list as before. `/api/me` duplicateLocations counts alerts only. An Admin-approved private location can now be merged. Tests: Test-LocationReview.

## Version 3.2.53

- **3.2.53 (app and web app; nothing changed in the API apart from its version; no SQL needed for the app): year drop-down on the champs pages (Pete).** On a championship's page the year is chosen from a drop-down (All years, then each year) instead of a button for every year.
- **SQL 026 (data only, run any time):** `026_champ_venue_sites.sql` moves eight older champs venues from the town to the actual site named on nfas.net Champs History, found on OpenStreetMap: Nationals 1975 Norwood, Teversal; 1977 Black Bank Wood, Delamere; 1979 Amen Corner, Edwinstowe; 1980 Brokerswood; 1987 Close Wood, Meriden; 2002 Bigland Estate; 3Ds 2002 Wythop Hall Farm, Cockermouth; 2007 Blanchdown Woods, Tavistock. Only where nobody has renamed the venue or moved its pin. (8 Dec: fixed a collation error, Msg 468, on the first run; nothing had changed, so just run it again.)

## SQL 025 (data only, 8 Dec)

- **`025_champ_venue_2025.sql`** (run it once, any time; no app or API change): adds the 2025 NFAS Nationals (the 50th) at Dearne Valley FAC with its what3words pin, and moves the 2026 3Ds pin from the Belvoir estate to the entry form's what3words spot (only if nobody has moved it). From nfas.net Champs History and the entry info pages. No 2026 Nationals, and the 2027 3Ds are cancelled (Pete). It lists any venue set for a year with no champs, to remove on the championship's page. Nationals 2022 and 3Ds 2001 and 2010 are left as they are until checked against the magazines.

## Version 3.2.52

- **3.2.52 (API, app and web app; no SQL): remove a championship year (Pete).** For a year added by mistake, when there was no Nationals or 3D Championships. On the championship's page, Admins and the Owner tap a year's **Change** / **Set venue**, then **Remove {year} (no championship that year)** and confirm. The year's venue and map pin are removed, and any rounds at the championship that year (and live groups or round requests) lose the location, so their archers can choose another; their phones download the change. The year then drops off the page. The championship itself (NFAS Nationals / NFAS 3D Championships) stays.
  - API: DELETE /api/championships/{champs}/{year} (Admins) → { roundsCleared }. Test-Locations checks it (test year 1903).
  - The Android app skips 3.2.51 (that was API and web app only).

## Version 3.2.51

- **3.2.51 (API and web app only; the Android app stays 3.2.50; no SQL): the web app hosts live groups again, where there's good signal (Pete).**
  - **Making a live group on the web app** checks the signal first: three quick calls to the server, all answered and the middle one within 1.5 seconds; otherwise it says the signal isn't good enough and suggests the Android app. New round says to host from the web app only where there's good mobile signal for the whole round (it can't share scores phone to phone).
  - **While hosting, the web app keeps the screen on** where the browser allows it. If the screen locks anyway, the page tells the server it's going to sleep (POST /api/groups/{id}/sleep, host only), so the others aren't asked to take over unless it then stays quiet for 10 minutes. A phone that just dies sends nothing, so the 30-second popup still comes.
  - **Web phones get the take-over popup too** ("The host's phone has gone quiet", Take over / Not now), with the same signal check before taking over. The server no longer refuses hosting or taking over from the web app (3.2.50's `web_cannot_host` is gone).
  - Tests: Test-GroupApps checks a web host can make a group, only the host can say it's asleep, a sleeping web host isn't treated as gone after 30 seconds, and once awake 30 seconds' quiet asks the others again (it waits about 70 seconds).

## Version 3.2.50

- **3.2.50 (API, app and web app; no SQL): taking over as host, and only the Android app hosts (Pete).**
  - **Only the Android app hosts live groups.** A browser stops when the phone's screen locks, so nobody could tell a sleeping web host from a dead phone. The web app can still score a group on one phone, and join live groups with the code; New round no longer offers "Live group" there (it points to Join). The server refuses to make a group, or take over, from the web app (403 `web_cannot_host`); groups a web host already had can still be finished.
  - **The host's phone checks in every 10 seconds**, even with the screen off (other phones stay at 30 seconds with the screen off).
  - **When the host's phone has been out of touch for 30 seconds** (was 3 minutes in 3.2.49), every Android phone in the group gets a popup: "The host's phone has gone quiet" with **Take over** / **Not now**, and the background notification says so too. The first phone to take over becomes the host: with signal the server now decides before the phone switches, so only one can. With no signal, taking over works on the phones as before and the server is told later. Web phones in the group see a note that someone on the Android app can take over.
  - Hosts still on an Android app before 3.2.50 check in only every 30 seconds with the screen off, so their groups wait 75 seconds instead.
  - API: the group has `hostQuiet` (for the other members). Tests: Test-Groups waits 35 seconds and checks `hostQuiet`; Test-GroupApps checks the web app can't host or take over, and that nobody can while the host is in touch.

## Version 3.2.49

- **3.2.49 (API, app and web app; no SQL): security review fixes (Pete asked for a security review, then for all ten fixes).**
  - **Locations:** once other archers have rounds at a location (or at one merged into it), only an Admin or the Owner can delete it or make it private; whoever named it gets "only an Admin can…" (403 `others_shot_here_admin`). Before, they could take it off everyone's scorecards.
  - **Lock-outs:** wrong passwords lock an account for 15 minutes per IP address after 5 tries, and for everyone after 20 (from anywhere). Wrong recovery / reset codes have their own counts (same limits), so wrong passwords no longer block a reset. The web deletion form counts like signing in. Someone guessing from one place can no longer lock the real archer out.
  - **Live groups:** a joined archer can only take over as host once the host's phone hasn't been in touch with the server for 3 minutes (409 `host_still_here` before then). The Android host no longer shows the join code to nearby phones: it advertises a slow hash of the code salted with the group id (members from older versions that only have the code can't find a 3.2.49 host by Bluetooth; they still can through the server). Messages from other phones are refused if over 1 MB unpacked.
  - **Rate limits:** a home-network address is only exempt when NPM's X-Forwarded-For was trusted and used; if `KnownProxies` is ever wrong, callers now share one allowance instead of nobody being limited.
  - **Championship pins:** archers can only start this year's venue pin from a round; other years are for Admins and the Owner (403 `not_this_year`, ignored quietly by the apps).
  - **New locations:** at most 20 a day per archer (Admins and the Owner aren't limited); 403 `too_many_locations`.
  - The 3.2.47 Owner-only error details on the venues call are removed.
  - A round sent to a friend keeps its live group only if both archers are in that group. An uploaded round drops a bow or arrows that belong to another archer.
  - Tests: Test-Groups waits 3 minutes before taking over (the host must be quiet); Test-Security checks the location, pin, lock-out and limit rules.
  - Test fix (7 Dec, tests only): Test-Locations' two merge checks failed because `$r2` (a venues reply, since 3.2.41) overwrote the round id `$R2` – PowerShell names ignore case. Renamed; the API was fine.
  - Also: the "JSON is truncated" warning in Test-Locations came from building the details text for the championship page check (ConvertTo-Json's default depth of 2); it now uses -Depth 6. Nothing was wrong.

## Version 3.2.48

- **3.2.48 (API, app and web app; no SQL): championship venue pins and taking ownership (Pete).**
  - Tapping a Nationals or 3Ds venue pin on the map shows that year's shoot in brief: where it was held, the published results (entries and classes, if loaded) and the rounds scored in the app there that year (rounds, archers, average a target). It lists your own scorecards there (tap to open one), links to your stats and scorecards for that year (the championship's page) and to the Championship results (Handicaps → Results on that championship).
  - Admins and the Owner can **Take ownership** of someone else's public location on its page: they become the archer who named it (put it on the map, make it private, delete it); whoever named it loses those rights. Not private locations or championships.
  - API: GET /api/championships/{champs}/{year}/summary; POST /api/locations/{id}/take-ownership (Admins); the location page has canTakeOwnership. Test-Locations checks both.

## Version 3.2.47

- **3.2.47 (API and web app only; the Android app stays 3.2.46; no SQL): championship venues fixed.** Since 3.2.45 the venues (`/api/championships/venues`) and the championships' pages failed with a server error, so no venue pins showed. The venues are now read by column name (a class rather than a record matched by constructor). If reading them ever fails again, the Owner gets the actual error in the reply.
  - **SQL 024** (`024_champ_venue_collation.sql`, run it once): the real cause. 022 changed ChampVenue.VenueName's collation to the database default, which clashed with ShootLocation.Name when the venues were read. 024 sets it back to Latin1_General_100_CI_AS; 022 is fixed for new databases.

## Version 3.2.46

- **SQL 023 (data only, 5 Dec):** `023_champ_venue_history.sql` loads where each year's Nationals (1973–2022) and 3D Championships (1998–2026) were held, with map pins, from the NFAS magazines (run after 022; safe to run again; venues already set keep their name and only get a pin if they have none). Not loaded: years that didn't happen and the 2025/2026 Nationals (not known yet).

- **3.2.46 (app and web app; no SQL, nothing changed in the API apart from its version): map filter (Pete).**
  - The shoot locations map has filters for **Shoot locations**, **Nationals** and **3Ds**. Only Shoot locations is on when the map opens; the championship venue pins show when Nationals or 3Ds is turned on. The legend follows the filter.
  - Not shown when choosing a location for a round, putting a location on the map or moving a pin.

## Version 3.2.45

- **3.2.45 (API, app and web app; SQL 022, schema 18 – run it BEFORE publishing the API): championship venues on the map (Pete).**
  - Starting a round at NFAS Nationals or NFAS 3D Championships with a GPS position puts that year's venue on the map where you are, if nothing at all is set for that year yet (no name, location or pin). Only the first archer's position counts; with no signal it's skipped.
  - Whoever placed the pin, Admins and the Owner can move it: **Move pin** on the championship's page for that year opens the map; tap where it really is.
  - Venue pins are on the main map in their own colour (red) as e.g. "NFAS Nationals 2026"; tapping one opens that year on the championship's page. They aren't offered when choosing a location for a round (the championships are in their own list).
  - A venue that's only a pin reads "venue on the map, not named yet"; Admins can still name it or link it to a shoot location, and the pin stays.
  - API: POST /api/championships/venues/{champs}/{year}/pin (only places when nothing's set) and PUT …/pin (moves it); venues now carry named, latitude, longitude and canMovePin. SQL 022 adds ChampVenue.PinLatitude / PinLongitude / PinById / PinUtc and lets VenueName be empty. Test-Locations checks it.

## Version 3.2.44

- **3.2.44 (app and web app; no SQL, nothing changed in the API apart from its version): choosing a location on the new round screen (Pete).**
  - "Search all locations" is now a search-or-pick drop-down: type to narrow it, or open the list to scroll every known location. NFAS Nationals and NFAS 3D Championships are at the top, the rest A to Z.

## Version 3.2.43

- **3.2.43 (app and web app; no SQL, nothing changed in the API): the location is chosen when you set up a round (Pete).**
  - The new round screen has a **Location** card. Signed in, it gets your position when the screen opens and fills in the nearest known location within a quarter of a mile; **Change** (or **Choose** when there's none) lists the locations near you, searches every known location (championships included), adds a new one (pinned where you are now, or name only with no position; similar names are checked as before) or sets no location.
  - Starting without a location is allowed; it can be added later in Round details. For a group or live group the host's choice is for everyone. With no signal a new name is kept and added when there's signal, as before.
  - The location line on the scoring screen and the scorecard is read-only (no more location sheet popping up while scoring). It's changed in **Round details**, which has a Location section (saved straight away).
  - Android: the location permission is asked when the new round screen opens instead of when the round starts.

## Version 3.2.42

- **3.2.42 (API, app and web app; SQL 021, schema 17 – run it BEFORE publishing the API): championship locations (Pete).**
  - The NFAS Nationals and NFAS 3D Championships are held somewhere different every year, so each has one fixed location with no map pin. SQL 021 turns the name-only "NFAS National Championships" and "NFAS 3d champs" into **NFAS Nationals** and **NFAS 3D Championships** (rounds on them stay), adds ShootLocation.Championship and the ChampVenue table.
  - They can't be put on the map, renamed, made private, merged or deleted, and are never possible duplicates or merge suggestions. They're no longer in the map's "No map pin" list; when choosing a location for a round they're offered on their own under **Championships**.
  - A round there is that year's championship (the year from its shoot date). The location line on the scorecard and scoring screen says e.g. "NFAS Nationals 2025 · held at Bowmen of X" (or "venue not set yet"), also with no signal (kept on the device with the locations).
  - **Venues**: Admins and the Owner set where each year's championship was held on its location page – a known shoot location (linked) or just a name (GET/PUT/DELETE /api/championships/venues/{champs}/{year}).
  - The championship's page has a year choice (All years, or one year); your scorecards, friends and the all-archer stats follow it.
  - Test-Locations checks the championships stay as they are, aren't duplicates, and that only Admins set venues.
  - **021a** (3 Dec): the first 021 stopped part-way in SSMS (a collation clash and a PRINT it wouldn't compile): the schema was made but the two locations weren't set up. Run `021a_championship_locations_fix.sql` to finish it (021 itself is fixed for new databases). On the live database 021a didn't find "championships" (it's "NFAS National Championships") and made an empty NFAS Nationals; that was swapped by hand on 3 Dec (the empty one removed, "NFAS National Championships" made NFAS Nationals with its 11 rounds). Both scripts now use the right name.

## Version 3.2.41

- **3.2.41 (API, app and web app; no SQL): Admins and the Owner see who named each public location (Pete).**
  - Map pop-up: "… · named by <username>"; location page: "Named by <username>". Only sent by the server to Admins and the Owner (archers still see no names). Test-Locations checks it.

## Version 3.2.40

- **3.2.40 (app and web app; API version only; no SQL): look and feel tidy-up from the UX review (Pete).**
  - **Stats dates** are the same choice as Score history: When – All time (the default), Last 12 months, a year or Choose dates. A choice saved before is kept if it was "Last 1 year (rolling)" (now Last 12 months); others start again on All time.
  - **One PB per bow style**: the PB (badge, scorecard "Personal best" card, Stats → Bests) is the best average per animal from a fully scored **36- or 40-target** round, per round type and bow style. Stats → Bests shows just that (the best totals are gone), and Home's Score history tile no longer shows a "best" total.
  - **Sign in**: one "Sign in" button that goes straight to the sign-in page – Home, Friends, Shoot locations, New round (live group / adding friends) and Join (web); "Sign in (Profile)" and "Go to Profile" are gone. Web: Friends no longer shows a blank page when signed out.
  - **Profile (web)**: Save is a bar at the bottom, like the Android app.
  - **Scorecard**: the floating "Edit scores" button is gone (the ✎ in the top bar does it); the "Handicap competition" card only shows when there's a handicap or multiplier; "Overrides 0" is gone – typed-in scores show as "Typed in" only when there are some.
  - **Scoring**: the ⋮ menu by the target type is gone, and so are Override score and Clear target – a fun shot is the typed-in score, and tapping a score again takes it off (Woodsman: Undo last arrow). Targets overridden before can still have the override removed. **Live groups** move on through the archers on a target but not on to the next target (tap Next target); opening an archer who's already scored no longer moves you on. Web: live groups now move through the archers too.
  - **Handicaps** tabs: Mine · Multipliers · Calculator · Results (fit on a phone; Results is headed "Championships").
  - **Score history and Stats filters** wrap onto a second line instead of running off the side.
  - New round: no "Not set" under an empty Age group; Profile only mentions "automatic" when there's a date of birth. Analysis: "The 1 round" (not "All 1 rounds"). Stats no longer repeats the handicap card (it's on Handicaps).

## Version 3.2.39

- **3.2.39 (app and web app; API version only; no SQL): your private locations in their own colour (Pete).**
  - On the map your own private locations are **amber**, with "Your private (n)" in the key; Shot here / Not yet now count public locations only. Other archers' private ones (the Owner's map) stay purple.

## Version 3.2.38

- **3.2.38 (API only; no SQL; apps unchanged): the Owner can move and delete anyone's private location (Pete).**
  - On another archer's private location page the Owner now gets **Move it on the map** and **Delete location** (before: view-only). The apps already show these whenever the server allows them, so no app update is needed. Deleting it clears the location from that archer's rounds, as for any delete.

## Version 3.2.37

- **3.2.37 (app, web app and API; no SQL): whose private location it is (Pete).**
  - The Owner's map and location page now name the archer who made someone else's private location ("Raith's private location" instead of "someone's"). API: `GET /api/locations/map` and the page add `createdBy` (username) with `othersPrivate`; nobody else gets it.

## Version 3.2.36

- **3.2.36 (app and web app; API version only; no SQL): NFAS named (Pete changed the no-NFAS rule).**
  - It scores NFAS rounds, so it says so: the round type descriptions ("The NFAS Big Game round…", "The NFAS Woodsman round…"), Handicaps → Championships ("NFAS Nationals", "NFAS 3D Championships") and the multipliers and calculator wording.
  - "Not affiliated with or endorsed by the NFAS" under the version on Home (app and web, and the desktop sidebar). App name, logo and internal names unchanged.
  - Play listing text updated in docs/PLAY_STORE.md (short and full description, with the disclaimer) for Pete to paste.

## Version 3.2.35

- **3.2.35 (app and web app; API version only; no SQL): Championships moved under Handicaps (Pete).**
  - The Championships tile is gone from Home; it's now the **Championships** tab on the Handicaps screen (the tabs scroll on a phone), opened from there with signal. It says the class multipliers are worked out from these results, with **See the multipliers**; the Multipliers tab has **See the championship results**. Old links to /championships in the web app open Handicaps.
  - "NFAS" taken out of the multipliers and calculator wording.

## Version 3.2.34

- **3.2.34 (app, web app and API; no SQL – needs schema 16): Championships, System tile, schema check and security fixes (Pete; fixes agreed with Gemini).**
  - **Championships** (Home tile, everyone): Nationals and 3D Championships from the published results the jobs already read, statistics only – no names or clubs. Pick a bow style and class: 1st/2nd/3rd and average totals and entries each year (with the targets shot), a chart of winner and average points per target over the years, entries each year and by bow style. API `GET /api/championships`.
  - **System** (Home tile, Owner only): API and schema versions (and the schema it needs), SQL Server version, database response time, server time and uptime, your IP as the rate limits see it, counts (archers, active, devices, rounds, locations, live groups), app versions calling since the API started, when the weekly jobs last ran. API `GET /api/admin/system`.
  - **Schema check:** the API knows the schema it needs (16). While the database is older, `/health` says `database_out_of_date` with the script to run, and every `/api` call gets 503 `database_out_of_date` (instead of errors like 28 Nov's).
  - **Rate limits** per caller IP, sliding windows: sign-in etc. 10 a minute, password reset and recovery codes 5 per 15 minutes, joining a live group 20 a minute; home network not limited. **Needs NPM's realip set up first** (server/README.md).
  - **Live groups:** an entry's time is capped at server time + 2 minutes (a phone with its clock ahead can't win for ever); entries are saved under a lock so two phones sending the same one at once don't clash.
  - **Account deletion:** in a live group that hasn't finished, the scores they entered on other archers' cards stay and they show as "Deleted archer"; finished groups as before.

## Version 3.2.33

- **3.2.33 (app, web app and API; SQL 020, schema 16): you're told when a public location looks like your private one (Pete).**
  - If someone makes a public location that's the same or similar to one of your private ones (the same name anywhere, a similar name within 500 m or with no pin, or anything within 300 m), the **Shoot locations** tile on Home gets a red number (like the Friends tile) and says "1 private location with a similar public one to check". The map shows a note at the top with a **Check** button (a list if there's more than one); the web app's dashboard has a tile for it.
  - Your private location's page shows **There's a similar public location**, with **Merge** (the 3.2.32 merge, straight to the confirm) or **It's a different place**. A different place is remembered on the server (every phone and the web) and stops it being suggested; a new similar public location is still suggested. **Merge into a public location** still offers it.
  - API: `/api/me` `similarLocations`; the map and name-only lists mark them `checkSimilar`; the page has `location.similarPublic`; `POST /api/locations/{id}/not-same { publicIds }` (only the archer who named it). SQL `020_location_not_same.sql` (table LocationNotSame; schema 16) must be run before the API is published.
  - Test-SimilarLocations: the count, the page suggestion, not-same (someone else can't; then it's not counted or shown but can still be merged), a new similar public location counted again, and nothing counted once merged.

## Version 3.2.32

- **3.2.32 (app, web app and API; no SQL): merge your private location into a similar public one (Pete).**
  - On the page of a private location you named, **Merge into a public location** lists public locations like it (the new-location suggestion rules: the same name anywhere, a similar name within 500 m or with no pin, or anything within 300 m). Pick one and confirm: your private location goes and your rounds there move to the public one; the page then shows the public location, and rounds on the phone pick it up on the next sync (straight away in the web app).
  - API: `GET /api/locations/{id}/merge-targets`, `POST /api/locations/{id}/merge-into { intoId }` (only the archer who named it, only into one of those targets: 409 `not_similar` otherwise); the page has `location.canMergeIntoPublic`. Admin merges share the same merge code.
  - Test-SimilarLocations: merge targets and merge-into (someone else can't; a public location that isn't similar is refused; the old id leads to the public one).

## Version 3.2.31

- **3.2.31 (app, web app and API; no SQL): the Owner can see private shoot locations; Bests shows 40 and 36 only (Pete).**
  - **Map:** the Owner's map also shows other archers' private locations, in **purple** ("Others' private (n)" in the key). They're view-only: never offered when picking a location for a round, never matched to rounds and never kept in the phone's or browser's copy of locations. Their page opens for the Owner (view-only: no delete, move or privacy switch). API: `GET /api/locations/map` includes them for the Owner, marked `othersPrivate: true`; the page has `location.othersPrivate`.
  - **Admin → Shoot locations:** the Owner now sees their names and positions (before: "Private location", hidden), still view-only (`othersPrivate`; `hidden` always false, kept for older apps). Admins still don't see them.
  - **Wording:** private locations now say "Other archers can't see it" (was "Only you see it"); the Admins sentence is gone.
  - **Privacy policy** (26 November 2026): private shoot locations aren't shown to other archers; the person who runs the app can access the data on the server only to run and look after the service.
  - Test-LocationReview: the Owner's map, page and admin list for someone else's private location (Admin checks unchanged).
  - **Stats → Bests** (Pete): each round type and bow style now shows only the best average per animal and the best 40- and 36-target totals (40 first); rounds of other lengths aren't listed.
  - Android Gradle Plugin 9.5.3 (Pete).

## Version 3.2.30

- **3.2.30 (app and web app; API just renumbered, no SQL): deleting a bow takes it off its arrows (Pete).**
  - Deleting a bow now also removes it from any arrows linked to it (the arrows are synced like any other change). Arrows left with no bow show "No bow: not offered for rounds" and the warning on their screen.
  - Bows deleted before this (or on an older app) are no longer shown as linked on the Equipment screen or ticked on the arrows' screen, and come off the arrows the next time they're saved. Rounds shot with a deleted bow keep it.

## Version 3.2.29

- **3.2.29 (app and web app; API just renumbered, no SQL): equipment figures moved to Stats, by bow + arrows pair (Pete).**
  - The **Equipment** screen no longer shows rounds, averages and bests on each bow and set of arrows (arrows used with two bows mixed both together). It says the figures are in Stats → Analysis.
  - **Stats → Analysis → By equipment** now lists each **bow + arrows pair** you've actually shot together ("Border Hex 7 + Port Orford Cedar", "Bodnik + Port Orford Cedar"; "… (no arrows picked)" / "(no bow picked)" when only one was), with rounds, average, best and kills, so arrows used with two bows aren't averaged together. Shown once any round has a bow or arrows (before: only with two or more). `Analysis.equipmentPair` / web `equipmentPair`; tests updated.
  - `server/sql/901_set_round_equipment.sql` (one-off, run in SSMS): gives an archer's older rounds of one bow style (default Turismo, CL) that have no equipment the bow set up for that style and the arrows linked to it (asks you to pick if there's more than one); @DryRun = 1 by default; moves the rounds' edit times to now so phones pick it up on their next sync.

## Version 3.2.28

- **3.2.28 (app, web app and API; no SQL): fewer odd "Is it one of these?" suggestions (Pete, "option 5").**
  - When naming a new location, the **same name** is still suggested anywhere, but a **similar name** (a typo, or one name inside another) is now only suggested within **500 m**, or when either place has no map pin (distance unknown). Places within 300 m are still suggested whatever their name.
  - One name inside another now only counts when the shorter is at least half the longer: "Sherwood" still matches "Sherwood Forest", but "Test Ground" (key "test") no longer matches every name containing "test", and "Kent" doesn't match "Kentish Woodsmen".
  - Only the suggestions changed: the Admin duplicate finder keeps its rules (Pete). Server `LocationEndpoints.CloseName` / `SimilarNameMetres`, `DuplicateFinder.NearlySame`; app `LocationMatch.closeName` / `SIMILAR_NAME_METRES`; web `closeName` / `SIMILAR_NAME_METRES`. Tests: Test-SimilarLocations (typo 400 m suggested, 11 km made, no pin suggested), Kotlin 138, web 133.

## Version 3.2.27

- **3.2.27 (app, web app and API; no SQL): friend request badge, and equipment that isn't linked yet (Pete).**
  - **Friends tile badge:** friend requests waiting for your answer now count on the Friends tile's badge (with rounds scored for you), and the tile says "2 friend requests waiting". Web: the same on Home, the side menu and the desktop dashboard. API: `GET /api/me` has `friendRequests` (requests sent to you, not ones you sent); refreshed on each sync and whenever the Friends list loads.
  - **Bows with no bow style, arrows with no bow:** can now be saved (the API no longer refuses them). They're kept in Equipment, marked "not offered for rounds" (and the bow / arrows screen warns "won't be available when you start a round until you pick one" while none is picked), and aren't offered in New round / Join / Add a round until they're linked (Pete's choice). Add arrows works before you have a bow.
  - Tests: Test-Friends (the /api/me count), Test-Equipment (unlinked bows/arrows kept; an unknown bow style still refused); Kotlin and web equipment tests updated.

## Version 3.2.26

- **3.2.26 (app only; no SQL, API and web app just renumbered): the QR scanner works in the Play build (Pete's error screenshot).**
  - Tapping **Scan QR code** (Join a live group, and the group QR check) said "Couldn't open the scanner (NullPointerException … getClass() on a null object reference)". The release build's R8 shrinking (on since 3.2.13) removed the empty constructors of ML Kit's `CommonComponentRegistrar` and `VisionCommonRegistrar` (listed in `build/outputs/mapping/release/usage.txt`). ML Kit makes those by name from the manifest, so its parts were never set up and `GmsBarcodeScanning.getClient` found nothing. Debug builds don't shrink, so it only happened in Play builds.
  - `app/proguard-rules.pro`: keep every `ComponentRegistrar` and its empty constructor.

## Version 3.2.25

- **3.2.25 (app, web app and API; no SQL): fewer duplicate shoot locations, and locations with no signal (Pete).**
  - **Suggest instead of a duplicate:** naming a new location (location sheet, Choose on map, map → New, desktop Add a round) first asks whether it's one already known: a public location (or your own private one) with the **same or a similar name** anywhere (the Admin duplicate rules: ignoring words like Archers, Bowmen, Club; small typos), or **within 300 m**. "Is it one of these?" → **Use** it, or **No, it's a new place**. API: `POST /api/locations` with `checkSimilar: true` → 409 `similar_exists { matches }` (older apps don't send it and are unchanged).
  - **No signal:** every location you can use (public and your own private, with or without a pin) is kept on the phone / in the browser and refreshed on each sync (`PlaceCache` / kv `placeCache`, cleared at sign-out). With no signal a new round is matched to the nearest known location within the catchment, Nearby and Known locations work from the copy ("No signal: using the locations saved…"), and a new name is checked against the copy, then kept on the round ("… (added when there's signal)") and made on the next sync. If the server then knows locations that might be the same one, the round asks: **"…: already known?"** → Use one, or keep your name.
  - Phone database v10 (`round.pending_location`, phone only). New `domain/LocationMatch.kt` / `domain/locationMatch.ts` with tests (Kotlin 137, web 131); server test `server/tests/Test-SimilarLocations.ps1` (in Run-AllTests). Web app checked in a browser (offline matching, the copy, queued names, the server's suggestions). App versionCode 87, versionName 3.2.25.

## Version 3.2.24

- **3.2.24 (app, web app and API; run `server/sql/019_equipment.sql` first): equipment profiles and handicap over time (Pete).**
  - **Equipment (new Home tile):** your **bows** (type from a list, make, model, poundage, and the bow styles you shoot each in) and **arrows** (make, model, length, arrow weight, spine, point weight, fletches: how many, material, length, colours; and the bows you use them with). The spine is tidied as you type it into the usual style: carbon 500 ("0.500" → 500), wood 45-50 ("45/50#" → 45-50), aluminium 2213 ("22-13" → 2213). Synced with your account (`dbo.Bow`, `dbo.ArrowSet`, schema 15; `GET /api/equipment`, `PUT /api/equipment/bows|arrows/{id}`) and private: only ever returned to you. Deleting keeps them, flagged, so rounds shot with them still show their names. Put away and brought back with the account at sign-out and sign-in, like rounds.
  - **New round, Join a live group, Add a round (desktop):** Bow and Arrows under Bow style, offering only the bows for the bow style picked and the arrows for the bow picked. Each starts on the last one used with that bow style, and is hidden when there are fewer than two to choose from (the only one is used). The Archer card (class, age group, bow style, equipment) now comes before Shoot. Own card only in groups.
  - **Rounds:** `Round.BowId` / `ArrowId` (owner only, like notes; older apps keep what's stored); scorecards show the bow and arrows; Round details can change them (shown with even one bow, so older rounds can be given it).
  - **Comparing:** Score history and Stats filter by bow and arrows (when you've used two or more); Stats → Analysis → **By equipment** compares each bow and set of arrows (rounds, average, best, kill rate); the Equipment page shows the same for each.
  - **Handicap over time:** a chart of your handicap after each round for each bow style, on Stats (under Handicap) and on Handicaps → My handicap.
  - Privacy policy: equipment added to what the server keeps (private to you).
  - Phone database v9 (`bow`, `arrow_set`, `round.bow_id/arrow_id`). New `domain/Equipment.kt` / `domain/equipment.ts` with tests (Kotlin 130, web 124); server test `server/tests/Test-Equipment.ps1` (in Run-AllTests). Web app checked in a browser. App versionCode 86, versionName 3.2.24.
  - **Test-Equipment fix:** the script stored the downloaded bow and arrows in `$b` and `$a`, and PowerShell variable names ignore case, so they overwrote the test accounts `$A` and `$B`; every call after that went without a token (401). The API was fine; the script now uses other names and two checks that passed with nothing to check now check the reply first.

## Version 3.2.23

- **3.2.23 (app, web app and API; run `server/sql/018_group_member_app.sql` first): names you give other archers; Bluetooth and web app wording in live groups (Pete).**
  - **Names for other archers (this device only):** usernames stay as they are, but you can give anyone with an account a name you know them by. It's shown instead of their username, with the username in small text underneath, in Friends (friend list, requests, their rounds), live group lobbies, the scoring names strip, group scorecards and messages ("Waiting for Dave to enter"). Add or change one from **Friends → Add a name**, the lobby (**Add a name** under each archer), the scoring screen (**⋮ → Name archers**, or long press someone in the names strip on Android), and it's remembered for future groups. Kept only on that phone or in that browser (`ArcherNamesStore` / kv `archerNames`), put away and brought back with the account at sign-out and sign-in, and **never sent anywhere**: no privacy policy change. Live group cards now remember each member's account (`round.group_archer_id`) so names can be shown.
  - **Add as friends?** on a finished group round's scorecard: archers you named who aren't friends yet (or asked either way), with an Add friend button.
  - **Bluetooth wording (Android):** "No signal: sharing scores over Bluetooth" (with "N of M phones" when some are out of range, and "Out of Bluetooth range of the host" for a joined phone).
  - **Web app members:** the API notes which app each archer in a live group uses (`ScoreGroupMember.App`, schema 14, from the `X-App-Version` header; `app` in the group). With no signal, Android phones say who's on the web app and that it can't use Bluetooth, so their scores come through once both have signal; lobbies label them **Web app**. On the web app itself, losing signal says it's lost touch with the group and that the web app can't share scores over Bluetooth like the Android app.
  - New `domain/ArcherNames.kt` / `domain/archerNames.ts` with tests (Kotlin 114, web 109); server test `server/tests/Test-GroupApps.ps1` (in Run-AllTests). Web Friends naming, the scoring strip, ⋮ → Name archers and Add as friends checked in a browser. App versionCode 85, versionName 3.2.23 (includes 3.2.22).
  - **Test-Delete fix:** the privacy page check failed because Cloudflare's Email Address Obfuscation replaces the contact address with an encoded `data-cfemail` value (browsers still show it). The test now decodes that too.

## Version 3.2.22

- **3.2.22 (app and web app; API version number only): clearer live group setup; the QR scanner can't close the app (testers via Pete).**
  - **Live group setup:** testers were adding a guest for someone who'd then join on their own phone. Now the Live group text says everyone with the app joins on their own phone with the code or QR once the group's made, so don't add them. Adding friends or guests is under **Someone without a phone? → Score someone on this phone** (hidden until tapped, or while anyone's added), in a section called **Scored on this phone**. "Archers in the group" explains it counts both.
  - **QR scanner (Android):** a tester's app closed when tapping Scan QR code on the Join screen. Starting the scanner (Join screen and the scoring screen's check QR) now catches any error and shows it ("Couldn't open the scanner (…). Type the code instead.") rather than closing, and logs it (`adb logcat -s JoinScreen`). Joining also now shows any unexpected error instead of closing the app (only server errors were caught). The root cause isn't known yet: no crash report in Play Console; if the crash is inside Google's scanner screen itself this won't stop it, but the log will show it.
  - Tests: Kotlin 111, web 106 (unchanged); the web live group setup checked in a browser. App versionCode 84, versionName 3.2.22 (not released on its own: in 3.2.23).

## Version 3.2.21

- **3.2.21 (app, web app and API; run `server/sql/017_round_notes.sql` first): round notes (Pete).**
  - **Notes (optional)** box on the New round screen (up to 500 characters), and in **Round details** to add or change them later, during or after the round. In a group or live round they go on your own card only; friends', guests' and other phones' cards have none. An archer joining a live group can add theirs in Round details.
  - Shown on the scorecard (under the date and class) and as a **📝 Notes** mark in Score history, which also has a **Search notes** box (every word must appear, any case) when any of your rounds have notes.
  - **Private:** synced with the round (`dbo.Round.Notes`, schema 13; phone database v8, column `notes`), but the API only returns them to the archer who owns the round. Friends viewing your scorecards, round offers and Admins never get them, and they're never sent to a live group. Privacy policy updated.
  - **Backwards compatible:** older apps don't send notes, so the API keeps what's stored when one of them uploads a round; a phone keeps its notes if an older API doesn't send them. No MinVersions change.
  - New `domain/RoundNotes.kt` / `domain/roundNotes.ts` (search), tests `RoundNotesTest` / `roundNotes.test.ts`; server test `server/tests/Test-RoundNotes.ps1` (in Run-AllTests). Kotlin 111, web 106. Web new round, scorecard, history search and Round details checked in a browser. App versionCode 83, versionName 3.2.21 (includes 3.2.20, which wasn't released on its own).

## Version 3.2.20

- **3.2.20 (app and web app; API version number only): display options while scoring (Pete).**
  - The scoring screen's ⋮ menu has **Display options** (replacing 3.2.18's single remaining / max possible switch): switch each of Running total, Average (per animal; per target for Woodsman), Hit counts (inner kill / kill / wound / miss, and which arrow scored in the ☰ sheet), Remaining and Max possible on or off. Knowing how you're doing can affect your shooting. "Scored x/y" always shows.
  - In group and live scoring there are separate settings for **your card** and **other archers' cards** (friends, guests and other phones' cards). The choices apply to the stats at the top, the ☰ scorecard sheet and the totals in the names strip.
  - Defaults as before: total, average and hit counts on; remaining and max possible off. 3.2.18's switch carries over if it was on. Kept on the phone (`ScoringOptionsStore` "display") / browser (localStorage `scoringDisplay`).
  - `domain/ScoringDisplay.kt` (app) and `domain/scoringDisplay.ts` (web), tests `ScoringDisplayTest` / `scoringDisplay.test.ts`: Kotlin 108, web 102. The web dialog, strip and stats checked in a browser with a 3-archer group. App versionCode 82, versionName 3.2.20.
  - Also: Android Gradle Plugin 9.5.2 (Pete's upgrade).

## Version 3.2.19

- **3.2.19 (app and web app; API version number only): group scoring moves target by target (Pete).**
  - Group and live scoring: the bottom button only goes to the next target (no more "Next: Dave" stepping through archers). It's greyed out ("Score all archers to continue") until every archer in the group is scored on this target; switch archers with the names strip at the top. Each target starts on the first archer in the group order that this phone scores. Prev goes back a target the same way; Finish round on the last target also waits for everyone.
  - Update available (app): Home asks Google Play again each time it comes back on screen (from the background or another screen), at most every 2 minutes, instead of once an hour, so testers see an update without fully closing the app.
  - Tests: Kotlin 104, web 98 (unchanged); the web group buttons checked in a browser with a 3-archer group. App versionCode 81, versionName 3.2.19.

## Version 3.2.18

- **3.2.18 (app and web app; API version number only): remaining and max possible while scoring (a tester, via Pete).**
  - The scoring screen's ⋮ menu has **Show remaining and max possible** (off until switched on; kept on the phone / browser). When it's on, under the running total: **Remaining** (the most still available) and **Max possible** (the total plus that), updating with every score.
  - Remaining: 24 for each Big Game animal still to score (a prey only while the predator is unscored or left it arrows); a target not reached yet counts as one animal (24), so it goes up if a target turns out to be a fan or predator/prey. Woodsman: a kill on the next arrow (30 / 20 / 10). Scored and overridden targets add nothing; a fun shot can't be known, so it adds nothing.
  - `TargetScore.remainingPoints`, `Round.remainingPoints` / `maxPossiblePoints` (app); `remainingPoints`, `roundRemaining` (web). New `ScoringOptionsStore` (app), localStorage `showRemaining` (web).
  - Tests: Kotlin 104 (new `RemainingTest`), web 98 (new `remaining.test.ts`). App versionCode 80, versionName 3.2.18.

## Version 3.2.17

- **3.2.17 (app, web app and API; run `server/sql/016_round_weather.sql` first): round weather and a new Stats → Analysis tab (Pete).**
  - **Weather per round:** the API looks up the weather for each finished round from Open-Meteo (free, no key; "Weather data by Open-Meteo.com") using the shoot location's map pin, the date and the hours it was shot: from starting on the phone to its last change if both were that day (up to 6 hours), otherwise 10:00 UK time for about 5 minutes a target. Only the pin, date and hours are sent, never anything about the archer or the phone's position. A background job in the API (`Weather/WeatherService.cs`, appsettings `"Weather": { "Enabled", "IntervalMinutes": 10 }`, also straight after an upload) fills `dbo.RoundWeather` (schema 12), back-filling past rounds; it looks again if a round's location, pin or date changes. Rounds with no location or a name-only one get none. Odin needs to reach api.open-meteo.com and archive-api.open-meteo.com. Phones download it with `GET /api/rounds/weather` (cursor; Android table `round_weather`, database v7; web kv `weather`).
  - **Shown:** a weather line on the scorecard ("🌧️ 6°C · Rain, 3.1 mm · wind 19 mph, gusts 31 mph") and a symbol and temperature next to the location in Score history.
  - **Stats → Analysis tab** (both apps, with the usual filters): form and consistency (average, usual spread, last 5 against before, runs at or above average); which arrow scored (bars); hits (inner kill / kill / wound / miss; last 10 against all, and a chart over time by year or month); by target type (standard, predator/prey, fan); start, middle and finish (thirds in shooting order from the starting target); compared with others (`POST /api/stats/compare`: "better than 70% of Gents Adult Longbow rounds", anonymous, only with 20+ rounds from 5+ archers); by location (average and best); weather (wet / dry, windy 15+ mph / calmer, cold under 8°C / milder). Woodsman gets the same per target. Fun shots left out of everything.
  - Privacy policy updated (weather and comparisons).
  - Tests: Kotlin 101 (new `AnalysisTest`), web 95 (new `analysis.test.ts`); the web Analysis tab, scorecard weather and history checked in a browser against the mock server. New `server/tests/Test-StatsWeather.ps1` (in Run-AllTests). Android screens and the API not compiled here. App versionCode 79, versionName 3.2.17.

## Version 3.2.16

- **3.2.16 (app, web app and API): deleting a shoot location (Pete).**
  - **Who:** the archer who named a location can delete it (from its page); the Owner can delete any location (its page, or Admin → Shoot locations → Delete location…). Admins can only delete their own. `DELETE /api/locations/{id}`; the location page says `canDelete` and `roundsHere`.
  - **Asks first:** "Delete Sherwood? The 5 rounds there (anyone's) lose their location; each archer can give theirs a new one. This can't be undone."
  - **Scorecards keep everything but the location:** every round there loses it (and groups and round requests); duplicates that were merged into it go too. Rounds are marked as changed a millisecond later, so phones download them without it and show "No location" with Add. A phone that hadn't synced yet and sends a round with the deleted location has it dropped the same way.
  - Compatible with older apps (no MinVersions change).
  - Tests: Kotlin 92, web 86 (`deleteLocationWarning`); the web delete checked in a browser against the mock server. Android screens and the API not compiled here. App versionCode 78, versionName 3.2.16.

## Version 3.2.15

- **3.2.15 (app, web app and API): older apps keep working, and the app says when there's an update (Pete).**
  - **Rules for changing the API** in `docs/API_COMPATIBILITY.md`: keeping older apps working is **preferred, not required** (Pete). Changes old apps can live with when it costs nothing (add rather than remove, new request fields optional); but functionality and efficiency come first, and a change that breaks old apps is made anyway, with `MinVersions` raised in the same deploy so those apps get 426 and show "Update required for online features" instead of going wrong. **Run `server/tests/Test-OldApps.ps1` after every API deploy** (also in Run-AllTests): it acts as the oldest app (`android/66`, `web/3.2.05`; a round without roundType, startTarget, locationId or groupId) and checks sign up / in, round upload, download, read, delete and friends, and every field old apps read; a version below a raised MinVersions must get the clean 426 instead.
  - **When an old app can't be kept working:** raise `MinVersions` in appsettings.json (as since 3.2.05). Older apps then show **"Update required for online features"** on Home (wording changed in both apps): backup, friends, groups and shoot locations stop; scoring carries on and rounds back up after updating.
  - **"Update available" on Home (app):** the app asks Google Play (in-app updates, `com.google.android.play:app-update-ktx` 2.1.0) whether a newer version is there for you, at most once an hour. Update opens the Play page; Later hides it until the app next opens. Only shows once Play really has it, so deploying the API first is fine. Builds run from Android Studio never show it.
  - **App version at the bottom of Home** in small text ("Version 3.2.15"). The web app already showed "Web app 3.2.15".
  - App versionCode 77, versionName 3.2.15.

## Version 3.2.14

- **3.2.14 (app, web app and API): shoot location fixes and extras (Pete).**
  - **Fix: putting a location on the map didn't show.** After "Put it on the map", the screen you came back to (Admin → Shoot locations, the map's "No map pin" list, the location page) still showed it with no map pin and offered to put it on the map again. The app now reloads those screens whenever a location is added, put on the map, moved or made private / public (`LocationPageRepository.changes`). The web app already reloaded them.
  - **Admins and the Owner can move a location on the map** (e.g. one pinned in the car park): "Move it on the map" in Admin → Shoot locations and on the location page, then tap where it really is. `PUT /api/locations/{id}/position { latitude, longitude, move: true }` (Admins only; without `move` a location already on the map is still refused with 409 already_placed). The location page says `canMove`. Rounds already there keep the location; phones scoring there from then on are matched to the new place.
  - **Your position on the shoot locations map:** a blue dot (web) or osmdroid's person icon (app), with how accurate it is, and a "Me" button to go to it. The app asks for location the first time you tap "Me" if it isn't already allowed. The position is only drawn on the map; it isn't stored or sent.
  - Web: the "Me" button, the dot and moving a location checked in a browser against the mock server (the move is sent with `move: true`). Android map, admin and page changes not compiled here; API not compiled here (no dotnet). App versionCode 76, versionName 3.2.14.

## Version 3.2.13

- **3.2.13 (app; API and web app version only): Play Console's three warnings on the first closed test release (Pete).**
  - **DEX code optimisation / obfuscation 0%:** the release build now runs R8 (`isMinifyEnabled = true`, `isShrinkResources = true`), which shrinks, optimises and obfuscates the code. The bundle carries the mapping file, so Play Console still shows crash reports with real names. `proguard-rules.pro` keeps line numbers and keeps osmdroid (the map) as it is, since it ships no rules of its own; the other libraries bring theirs. **Test the release build before uploading**: scoring, sync, the map, live groups (QR and nearby) and the live group notification.
  - **Outdated androidx.fragment 1.1.0:** it comes in with Google Play services; the app now asks for `androidx.fragment:fragment` 1.8.6 directly, which replaces it.
  - **Large screens (resizability and orientation):** the app's own screen has no restrictions; the portrait lock came from Google's QR scanner (`GmsBarcodeScanningDelegateActivity`, an invisible hand-over step). The app's manifest now overrides it to follow the device.
  - App versionCode 75, versionName 3.2.13.

## Version 3.2.12

- **3.2.12 (app, web app and API): the archer who named a location can make it private or public from its page (Pete).** Before, the Private choice was only offered when naming a location; afterwards only the Admin screen had it, and the server only let the creator use it, so a normal archer couldn't change it at all.
  - **Location page:** a Private switch, shown only to the archer who named the location (both apps). `PUT /api/locations/{id}/private { isPrivate, confirm }`; the page (`GET /api/locations/{id}/page`) now says `canChangePrivacy`, `otherArchers` and `otherRounds`.
  - **Making it private when others have shot there** shows a warning first ("2 other archers have 5 rounds at …. Making it private takes it off their scorecards, and it won't go back on if you make it public again.") with Cancel / Make private. Without `confirm` the server answers 409 `others_shot_here` with the counts, so a round shot since the page loaded still gets asked about.
  - **Taken off other archers' scorecards:** their rounds there lose the location (and their groups and round requests). Their rounds are marked as changed a millisecond later, so their phones download them without it at the next sync and show "No location". A phone that hadn't synced yet and uploads a round still showing the location has it dropped by the server the same way (someone else's private location can't be put on a round).
  - **Making it public** fails with "There's already a location called …" if a public location has the same name.
  - The Admin screen's Private switch is unchanged, but refuses (409 `others_shot_here`) when other archers have shot there and points to the location page, which asks first.
  - Tests: Kotlin 91 (new `LocationPrivacyTest`), web 85 (new `locationPrivacy.test.ts`); the web switch, warning, Cancel, Make private and back to public checked in a browser against the mock server. API not compiled here (no dotnet). App versionCode 74, versionName 3.2.12.

## Version 3.2.11

- **3.2.11 (app; API and web app version only): native debug symbols in the release bundle (Pete, Play Console warning).** `ndk { debugSymbolLevel = "FULL" }` on the release build, so the native code in the libraries (Google Play services) comes with whatever debug symbols they ship, for readable crash reports. Libraries that ship stripped code have none, so Play Console may still show the warning; it doesn't block releasing. The "no deobfuscation file" warning doesn't apply: code shrinking (R8) is off, so crash reports already show real names. App versionCode 73, versionName 3.2.11.

## Version 3.2.10

- **3.2.10 (app; API and web app version only): the app's package is renamed `uk.co.fieldarcheryscoring` (Pete)** (was uk.co.fnurble.fieldarchery): `applicationId`, `namespace`, the source folders (`app/src/main/java/uk/co/fieldarcheryscoring/`, same for `src/test`), every `package` / `import`, the live group notification's Stop action, and the Room schema folder (`app/schemas/uk.co.fieldarcheryscoring.data.local.FieldArcheryDatabase/`, versions 4 to 6 copied over). The phone database file (`fieldarchery.db`) and the class names are unchanged.
  - **Delete the old folders** (Android Studio won't build with both): `app/src/main/java/uk/co/fnurble`, `app/src/test/java/uk/co/fnurble` and `app/schemas/uk.co.fnurble.fieldarchery.data.local.FieldArcheryDatabase`.
  - **Android sees this as a new app** (as with 2.0.15): on the old app, pull to refresh so everything's backed up, install this one, sign in (your rounds download), re-enter your profile (real name and date of birth are only ever on the phone), then uninstall the old app.
  - **Google Play:** an app's package name can't be changed once it has a bundle uploaded in Play Console. If you've uploaded one with the old name, make a new app in Play Console for this one.
  - Tests: Kotlin 88 (under the new package). App versionCode 72, versionName 3.2.10.

## Version 3.2.09

- **3.2.09 (app, web app and API): signing out puts your rounds away instead of wiping them, and phones can rebuild the server's rounds (Pete).**
  - **Signing out** hides your rounds, profile (with real name and date of birth) and Stats choices on the device; nobody else signing in there sees them, and they're all back, with no signal needed, when you sign in there again. The sign-out box has **Also remove my rounds from this device** (with the warning about anything not yet backed up) to delete them instead. A sign-in the server ends (password reset elsewhere, expired) puts them away the same way. Live groups on the device are still ended at sign-out.
  - **Signing in** asks about rounds that aren't on the account: ones scored while nobody was signed in (as before), and now ones from an **earlier account with the same username** (a different account id: it was deleted, or the server lost it), e.g. "There are 95 rounds on this phone from an earlier account called Turismo (the server no longer has it)". **Add to <username>** brings them (and that account's profile) in and sends them all to the server again; **Remove** deletes them; Cancel doesn't sign in. Before 3.2.09 a new account id on the phone meant the rounds there were removed without asking, which after a server loss would have deleted the only copies.
  - **Rounds the server is missing go up again.** Once a day (and after each sign-in) the apps fetch the ids of the account's rounds on the server (new `GET /api/rounds/ids`) and re-send any finished round marked as backed up that isn't there (the database lost data, or was restored from an older backup). Older servers without the call are skipped quietly. Accounts, friends, shoot locations and the handicap data can't be rebuilt from phones: back up the database.
  - Android database v6 (`hidden_owner` on rounds; existing rounds all showing). New test `server/tests/Test-RoundIds.ps1` (in Run-AllTests; also checks the 3.2.06 security headers and the 3.2.05 version header).
  - Tests: Kotlin 88, web 82; the web app's sign-out / sign-in / server-loss / missing-round flows checked end to end against the mock server. App versionCode 71, versionName 3.2.09. Server: publish the API, run `Test-RoundIds.ps1`.

## Version 3.2.08

- **3.2.08 (app and web app; API version only): Save and Cancel swapped (Pete).** Editing a finished round: **Save** is now on the left of the top bar and **Cancel** on the right. App versionCode 70, versionName 3.2.08.

## Version 3.2.07

- **3.2.07 (app and web app; API version only): Save and Cancel when editing a finished round (Pete, from testers).** Edit scores on a finished round's scorecard (or tap a target) opens scoring with **Cancel** on the left of the top bar (instead of the back arrow) and **Save** on the right, on every target; the last target's button says Save too. Both go back to the screen before.
  - **Save** keeps the changes (they're saved as you go, so nothing is lost if the phone dies mid-edit).
  - **Cancel** puts every score back as it was when the screen opened, everyone's in a group round. It's saved as a new edit, so if a change was backed up mid-edit the server gets the original back too. Round details changed on their own screen (with its own Save) aren't undone.
  - **Back** (the phone's Back, or the browser's) asks **Save your changes?** (Save / Discard / Keep editing) if anything changed; with no changes it just goes back.
  - Rounds still being scored are unchanged (back arrow, Finish round).
  - Tested in the web app (Cancel, Save, Back with and without changes, the dialog's Discard). App versionCode 69, versionName 3.2.07.

## Version 3.2.06

- **3.2.06 (API; app and web app version only): API security review (Pete).**
  - **Browser security headers on everything** (`SecurityHeaders.cs`): a Content-Security-Policy that only lets the web app run its own scripts (so injected script can't run, or send a sign-in token anywhere) and load map tiles from OpenStreetMap; no other site can show the pages in a frame (so nobody can trick a click on Delete my account); files are only treated as the type sent; other sites see only the site's address as the referrer; camera and location for this site only; and HSTS (browsers only use https) when the request came in over https. Every web app screen was checked under the policy at phone and desktop sizes with no blocked items.
  - **Joining a live group by code is rate limited** per IP address like sign-in (120 a minute), so codes can't be tried in bulk.
  - Reviewed with no change needed: sign-in tokens (32 random bytes, only a hash stored, revoked on sign-out and on a password reset); passwords (ASP.NET Core Identity hashing, 8 to 128 characters, locked for 15 minutes after 5 wrong tries, also on recovery codes and the web deletion form); recovery and reset codes (random, hashed, reset codes expire); every endpoint needs a sign-in except sign-in itself, /health and the public pages; ownership checks on rounds, requests, groups and private locations; Admin / Owner checks read from the database on every call; all SQL parameterised; no secrets in the repo; web app libraries: `npm audit` 0 vulnerabilities.
  - App versionCode 68, versionName 3.2.06 (no app changes).

## Version 3.2.05

- **3.2.05 (app, web app and API): ready for real use (Pete: review).**
  - **Update required.** Both apps now say which version they are with every call (`X-App-Version: android/67` or `web/3.2.05`). The server's `appsettings.json` has `"MinVersions": { "Android": 0, "Web": "" }` (0 / empty = any). Raise them when a server change would break older apps: an older app then gets 426 and shows **Please update the app** on Home (Android: **Update** opens Google Play; web: **Update now** fetches the new version and reloads). Scoring carries on, and rounds waiting to upload aren't marked as failed: they go up after updating. Calls without the header (apps before 3.2.05, scripts, monitoring) are always let through, so only raise the minimums once phones have 3.2.05 or later. Signing out always works. To try it: set `"Android": 999`, recycle the app pool, pull to refresh in the app; then set it back.
  - **Live groups and the battery (Android).** The phone was held awake for the whole group (up to 12 hours). That drains the battery, and since March 2026 Google Play counts more than 2 hours a day as "excessive", which can bring a warning on the store listing. Now: when the screen goes off the phone stays awake one more minute to send what was just scored; after that it checks every 30 seconds (not 3) whenever Android has it awake anyway, and catches up straight away when the screen comes on. Scoring with the screen on is unchanged.
  - **Sign-in limit** raised from 30 to 120 attempts a minute per IP address (`RateLimits:AuthPerMinute`), so a club on shared Wi-Fi isn't blocked. Each account still locks for 15 minutes after 5 wrong passwords. If `appsettings.Production.json` on Odin sets `RateLimits`, change it there too.
  - **Google Play Data safety correction** (`docs/PLAY_STORE.md` and the launch guide): precise location is **collected, not ephemeral**, because naming a new shoot location stores its position with who named it.
  - Tests: Kotlin 83, web 77; the update notice tested in the web app against the mock server. App versionCode 67, versionName 3.2.05.

## Version 3.2.04

- **3.2.04 (web app; app and API version only): weak signal (Pete: real-world review).**
  - **Calls give up after 20 seconds** (the Android app already did, at 15). On weak signal a call could hang for minutes, and every later sync waited behind it. A timeout counts as no signal ("No answer in time (weak signal?)"), not as the server being down, and is tried again as usual.
  - **Live groups: one update at a time per group.** The 3-second updates were piling up behind a slow call on weak signal; now a tick that comes while one is still going waits for that one.
  - App versionCode 66, versionName 3.2.04 (no app changes).

## Version 3.2.03

- **3.2.03 (app and web app; API version only): two more gaps where one account's data could reach another (Pete: review after 3.2.02).**
  - **Signing out during a sync:** a sync already running kept going with the old sign-in and could put that account's rounds, friends and download position back on the just-cleared device. Sync now stops as soon as the sign-in it started with has ended, and keeps nothing more.
  - **Android backup / new phone:** the record of whose rounds are on the phone is now backed up with the rounds, so a restored phone keeps them for that account (no question) and clears them if someone else signs in. Before, a restored phone would have asked about its own rounds as if scored while signed out.
  - Reviewed with no change needed: the server only lets an account read or change its own rounds, requests, groups and private locations (friends see finished rounds only; Admin and Owner checks on every admin call); the web app's offline copy holds only the app's own files, never anyone's data; nothing else is kept in the browser or on the phone beyond what signing out now clears.
  - App versionCode 65, versionName 3.2.03.

## Version 3.2.02

- **3.2.02 (app and web app; API version only): signing out clears the device (Pete, bug fix).** Before, signing out left everything on the phone or browser, so the next account to sign in saw the last person's rounds, profile and friends.
  - **Signing out** now removes every round, the profile (including real name and date of birth, which are never backed up), friends, live groups, sync state and the Stats filters. Home's layout and the handicap model stay. Your rounds come back from the server when you sign in again.
  - The sign-out dialog says what will go, and warns (**Sign out anyway**) if any changes haven't been backed up yet or a round is still in progress.
  - **Signing in** keeps the rounds on the device if they're that account's. It removes another account's without asking (left behind when the server ended a sign-in, e.g. a password reset elsewhere). For rounds scored while nobody was signed in it asks: **Add to <username>** (they're backed up to that account), **Remove them**, or Cancel (not signed in).
  - Deleting your account still leaves its rounds on the device; the next sign-in asks about them.
  - Devices signed in before 3.2.02 count their rounds as that account's.
  - Tests: Kotlin 83, web 77 (new `DeviceDataRulesTest.kt`, `deviceData.test.ts`). App versionCode 64, versionName 3.2.02.

## Version 3.2.01

- **3.2.01 (app and web app; API version only): sort Score history (Pete).** A Sort choice with the filters: newest first (as before, the default each time), oldest first, highest average or lowest average. The average is the one on each tile (per animal; Woodsman per target; fun shots left out); rounds with nothing scored go last, and a tie goes newest first. Works with the filters; the web Export uses the shown order. Tests: Kotlin 81, web 74. App versionCode 63, versionName 3.2.01.

## Version 3.2

- **3.2 (app and web app; API version only): filters on the Stats screen (Pete).** One filter bar above the Bests, Trends and Seasons tabs:
  - **Round type:** Big Game, Woodsman or both (shown when you've shot both).
  - **Bow style:** any number of the bow styles you have finished rounds with (only those are offered); never none.
  - **Dates:** the last 1, 2, 3, 5 or 10 years **rolling** (back from today), the last 1, 2, 3, 5 or 10 **calendar** years including this one (1 = this year so far; 3 = e.g. 2024–2026), or all time.
  - **Defaults:** the first time, both round types, your Profile's bow style (or the one you've shot most if it has no rounds) and the last year rolling. After that, whatever you chose last time (remembered on that phone or browser; a bow or type you no longer have rounds for drops out).
  - Bests, best averages and seasons only count the rounds that match. Trends shows a chart for each round type chosen, with the chosen bows together (Trends' own round type and bow pickers are gone). The Handicap card on Bests isn't filtered: a handicap always uses your last 20 rounds.
  - Tests: Kotlin 78, web 72. App versionCode 62, versionName 3.2.

## Version 3.1.09

- **3.1.09 (app and web app; API version only): no handicap or net score on the Score history tiles (Pete).** Each round's net score and the handicap before it are on its scorecard (Handicap competition card), not on the history list. The desktop Home's Recent rounds table keeps its Net column. App versionCode 61, versionName 3.1.09.

## Version 3.1.08

- **3.1.08 (app and web app; API version only): the PB badge is your current best, by average (Pete).** It used to go on every round that beat your best total when it was shot, so with years of history many rounds had one. Now only one round per round type and bow style has it: the finished, fully scored round with the highest average per animal (Woodsman: per target; fun shots left out), whatever its number of targets, so 36s and 40s are compared fairly. The first shot wins a tie. Score history shows each round's average under its points ("avg 21.3/animal"). The scorecard of your PB says it's your best average and what it beat. The Stats screen's personal bests (best total for each number of targets) are unchanged; its season line counts the current PBs shot that season. Tests: Kotlin 71, web 65. App versionCode 60, versionName 3.1.08.

## Version 3.1.07

- **3.1.07 (server tool; app, API and web app version only): the historical import uses the championship names as they are in the CSV (Pete).** No year is added any more: every year's rounds go to one "NFAS National Championships" and one "NFAS 3D Championships" location (name-only, no map pin), as the grounds aren't known. App versionCode 59, versionName 3.1.07.

## Version 3.1.06

- **3.1.06 (server tool; app, API and web app version only): the historical import leaves out the Elmtree 2017-08-03 card again (Pete).** It has 13 targets of 15/25/30/35: a shoot usually has only 1 or 2 fun shots, so it isn't known what happened there. 94 of Pete's 97 cards load (less any already in the app). App versionCode 58, versionName 3.1.06.

## Version 3.1.05

- **3.1.05 (server tool; app, API and web app version only): the historical import loads odd target scores as fun shots (Pete).** A target score that isn't one Big Game shot (e.g. 15, 25, 30, 32, 34, 40, 44), where the card doesn't say what it was, is now loaded as a fun shot: in the round total, left out of all stats and handicaps. So the 11 cards with two-animal totals and the Elmtree 2017-08-03 card (13 such targets) are loaded instead of left out; the dry run lists every fun shot by card and target. Still left out: the second photo of the 21 June 2025 Druids card and the 2017-07-29 Woodsman (fun shots are Big Game only). That's 95 of Pete's 97 cards, less any already in the app. Needs API 3.1 and schema 11. App versionCode 57, versionName 3.1.05.

## Version 3.1.04

- **3.1.04 (server test fix; app, API and web app version only):** `Test-FunShots.ps1` had every good round refused with a blank 400: it added up the round total with Measure-Object, which gives a decimal, so the total went to the API as `85.0` and the API (whole numbers only) couldn't read the round. The total is now a whole number. The API itself was fine. App versionCode 56, versionName 3.1.04.

## Version 3.1.03

- **3.1.03 (app, web app and API): the starting target can be any target on the course (Pete).** It was limited to 1 to the number of targets being shot, so an 18-target half of a 36-target course couldn't start at 19. Now it's any number from 1 to 999 (new round, Add a round, Round details; the server and live groups the same). It's still only noted on the scorecard ("Started at target 19"): scoring and the score sheet always start at 1, the first target shot. No database change; publish API 3.1.03 (an older API refuses a start target above the number of targets). `Test-StartTarget.ps1` checks 19 on a 3-target round is saved and 1000 is refused. App versionCode 55, versionName 3.1.03.

## Version 3.1.02

- **3.1.02 (server test fix; app, API and web app version only):** `Test-FunShots.ps1` stopped with "Cannot find a process with the process identifier 1": its helper was called `Kill`, which on Windows is PowerShell's alias for Stop-Process (aliases win over functions), so `Kill 1` tried to stop process 1. The helpers are now `New-KillTarget` and `New-FunTarget`. App versionCode 54, versionName 3.1.02.

## Version 3.1.01

- **3.1.01 (server tests; app, API and web app version only): the Owner password is asked for once per test run (Pete).** `Run-AllTests.ps1 -Username …` asks for the password at the start and passes it to the five tests that sign in as the Owner (Test-Roles, Test-Locations, Test-LocationReview, Test-Handicap, Test-Reset), instead of each asking. It's kept in memory for that run only and never saved, so the next run asks again. Run on their own, those tests still ask (or take `-OwnerPassword`). App versionCode 53, versionName 3.1.01.

## Version 3.1

- **3.1 (app, web app, API and database): fun shots (Pete).** Some Big Game courses add a fun shot with unusual scoring. Any target can now be a **Fun shot**: pick it from the target type (scoring screen, app and web; on a computer, the target kind on the score sheet) and type its score, any whole number from 0 to 999. A round can have any number of them.
  - **Counts in the round total** (scorecard, Score history, Home, group totals, exports) and nowhere else: averages, hit counts, overrides, share of maximum, personal bests, handicaps, net scores and score × multiplier all leave it out, as do friends' and location page stats on the server. Personal bests compare rounds on the total without fun shots, on the number of targets without them (a 36-target round with one fun shot counts as 35).
  - Scorecards show "Fun shot · Not in stats" on that target and "3 targets · 1 fun shot" in the round line; the stats box says how many points of the total are fun shots. The handicap card says when fun shots were left out. The per-round CSV export has a Fun shot points column.
  - Works in live groups and the QR check (letter X).
  - **Server: run `sql/015_fun_shots.sql` in SSMS on Mimir first (schema 11), then publish API 3.1, then `Test-FunShots.ps1`.** An app on 3.0 or older skips a round with a fun shot when it syncs (it doesn't know the target type), so update the app with the server; the web app updates itself.
  - App versionCode 52, versionName 3.1. Tests: Kotlin 71, web 65.

## Version 3.0.02

- **3.0.02 (server tool; app, API and web app version only): the historical import leaves out scorecards with two-animal totals (Pete).** A card with any target scored 30, 32, 34, 40 or 44 (two animals, split unknown) isn't an ordinary Big Game round, so `Import-HistoricalRounds.ps1` now leaves the whole card out and lists it in the dry run (11 of Pete's cards), instead of loading those targets as a fan of 2 with the total by hand. With the 3 cards already left out, 83 of Pete's 97 cards load. App versionCode 51, versionName 3.0.02.

## Version 3.0.01

- **3.0.01 (server tool; app, API and web app version only): loading historical scorecards (Pete).** `server/tools/Import-HistoricalRounds.ps1` loads rounds from the scorecard CSV (one row per card, points per target) into one account through the API. Run it in PowerShell 7 after 3.0 is deployed: first without `-Apply` (a dry run that lists what it would load, skip and which locations it would make), then with `-Apply`.
  - Only the named archer's rows (default Pete Bullock; Jo's are left out). Left out (Pete): the second photo of the 21 June 2025 Druids card, Elmtree 2017-08-03 (15/25/30/35 aren't Big Game scores) and the Woodsman 2017-07-29 (35/40/45 are over the Woodsman maximum of 30). June 2019 is Druids, not the 3D Championships.
  - Points become an arrow and hit as on the desktop score sheet (24/20/16 arrow 1, 14/10 arrow 2, 8/4 arrow 3, 0 a miss), so stats and handicaps work. (Totals for two animals were loaded as a fan of 2 with the total by hand; 3.0.02 leaves those cards out.)
  - Locations: the club name, or e.g. "NFAS National Championships 2016" for championships (a different ground each year). A location you can already see with that name is used; otherwise a public name-only one is made (3.0). If a club is already on the map under another name, map it in `$LocationNames` at the top of the script after the dry run.
  - Safe to run again: each round's id comes from its photo's file name, so a second run changes nothing, and a round you already have on that date with that total (e.g. scored in the app) is skipped.
  - App versionCode 50, versionName 3.0.01.

## Version 3.0

- **3.0 (app, web app, API and database): shoot locations with a name but no map pin (Pete).** For historical scores where you know the shoot's name but not where it was, e.g. a Nationals years ago.
  - **Naming one:** the location sheet (scorecard or scoring screen, app and web) has **Name only – no map pin**: type the shoot's name (or pick an existing one from Known locations, which now lists name-only locations too, marked "no map pin"). On a computer, **Add a round** has **New name only – no map pin…** in the Shoot location list. A name already used offers that location instead (Add a round uses it and says so).
  - **What it does:** the name shows on scorecards, Score history, friends' rounds and the export like any location, and it has a location page (your scorecards, friends', all-archer stats). It isn't on the map and phones are never matched to it by GPS. Everyone can see and pick it, like a public location (unless made private).
  - **Map:** Shoot locations lists them under **No map pin** (web: under the map; app: a button on the map). In pick mode, tap one to use it for the round.
  - **Putting it on the map later:** its creator, or an Admin, gets **Put it on the map** on its location page (Admins also in Admin → Shoot locations); tap where it is. From then on it's an ordinary location. It can only be placed once (an Admin can merge it into another location).
  - **Admin:** name-only locations say "no map pin"; Possible duplicates pairs them by name only ("one has no map pin" instead of a distance); merging lists the others by name when there's no distance.
  - **Server: run `sql/014_location_no_pin.sql` in SSMS on Mimir first (schema 10: `ShootLocation.Latitude` / `Longitude` nullable, both or neither), then publish API 3.0** (`Update-Api.ps1`), then run `Test-NameOnlyLocations.ps1`. API 3.0: `POST /api/locations` takes `noPin: true`; new `GET /api/locations/named` and `PUT /api/locations/{id}/position`; the map and nearby leave name-only locations out; location pages give a null position and `canPlace`. Older apps keep working (they never see name-only locations on the map; a round at one shows its name).
  - App versionCode 49, versionName 3.0.

## Version 2.9.03

- **2.9.03 (app and web app; API version only): screens scale to the phone (Pete).**
  - **Everything scales:** text, spacing, tiles and buttons are laid out for a typical phone (about 390 × 800–844) and scaled to fit this one – down to 0.85 on small phones, up to 1.2 on big ones. The phone's own text size setting still applies on top. App: in the theme (`screenScale`, tablets not scaled); web: font sizes as `calc(N * var(--k))` (computers stay at 1).
  - **The scoring screen fills the screen:** the tiles, their points and labels, the Woodsman arrow boxes and the Miss tile take their size from the screen height, so there's no empty space on big phones and nothing hidden under Prev / Next on small ones. Predator/prey and fans get smaller tiles. On short screens the running stats go to one line (Total · Avg · Scored). If a target still can't fit (predator/prey on a small phone), only the target area scrolls. Web: phone turned sideways shows the stats and the target side by side.
  - App versionCode 48, versionName 2.9.03.
- **2.9.02 (app and web app; API version only):** the Multipliers and Calculator tables say **Cub Boys / Cub Girls** (were "U12 Boys / U12 Girls"), as the age group is called everywhere else. App versionCode 47, versionName 2.9.02.
- **2.9.01 (web app fix; API version only):** Handicaps → Multipliers highlighted Longbow Gents when your profile has no bow style or class (e.g. a browser that isn't signed in): that was only the calculator's starting point, not yours. Now nothing is highlighted until the profile says your bow and class (as the Android app already did). The calculator still starts on Longbow Gents Adult, and its table highlights whatever bow and class you're calculating for.
- **2.9 (app, web app and API): handicaps for competitions (Pete).** The Home tile is now **Handicaps** (the old "Handicap calculator – Handicap out of 1000…" wording didn't make sense), with three tabs:
  - **My handicap** – a personal handicap like golf, but par is **960**, the maximum on a 40-target course. One per bow style. Your usual score is the average of your best 40% (at least 3) of your last 20 finished Big Game rounds with every target scored, each scaled to 40 targets – the best 8 of 20 once you have 20. **Handicap = 960 − usual score**; **net score = score + handicap** (scaled to the targets shot: 36/40 of it on 36 targets), so a usual round nets about par and the highest net wins whatever anyone's standard.
  - **Multipliers** – for a class / bow style handicap competition: score × multiplier. Every bow style and class is measured against the maximum score (Pete): multiplier = maximum ÷ a typical score for that bow and class (an average archer at recent Nationals and 3Ds), so everyone has one and a typical archer of any class comes out at about the maximum. A table of every bow style × class, yours highlighted.
  - **Calculator** – as before (a score as every other bow and class), plus × your multiplier.
  - **Scorecards** (finished Big Game) show the net score with the handicap you had before that round, and score × multiplier (friends' and offered rounds: the multiplier). **Score history** shows net and handicap on each round. **Friends** show each friend's handicap per bow (list and their rounds). The CSV export (per round) has Handicap, Net score, Multiplier and Score × multiplier. Location pages show Avg 40 × multiplier per bow.
  - **Removed (Pete):** the out-of-1000 "handicap" and rating – on scorecards, Stats, Home, friends, locations, the calculator and the export.
  - **API 2.9:** `GET /api/handicap` adds `BASE:ALL` (typical championship level, from the stored championship factors; no job or database change); `GET /api/friends` gives each friend's latest 20 finished Big Game rounds **per bow style** with `targetsScored` (was 10 in all). `Test-Handicap.ps1` checks BASE. Older apps keep working. Until a phone has the 2.9 handicap download (daily, or Download now), Multipliers says so.
  - App versionCode 46, versionName 2.9.
- **2.8 (app and web app; API version only): check scores by QR, and the web app keeps scoring a live group with no signal.**
  - **Checking by QR (Pete: compare only, as well as reading out).** With double / 3+ scorers and no way to reach the other scorer, the every-5-targets check now also has **Show my QR** and **Scan their QR** (and both are in ⋮ while out of touch). One phone shows a QR of its scores waiting to be compared; the other scans it. Matching scores are saved on the phone that scanned, as with They agree; any that differ are listed with both scores and what was hit (e.g. "Target 3, Dave: you 16 (Wound, 1st arrow), Sue 20 (Kill, 1st arrow)") to agree and put right. Nothing is copied between the phones, and everything is still compared again once they're back in touch. Scan both ways so both phones are checked. Works between the Android app and the web app in either direction. Reading the scores out and They agree / Not now are still there.
  - **Web app: live groups with no signal.** The web app keeps its last copy of the group and its own scores, so with no signal it carries on scoring (even after closing and reopening), works out matching itself and brings up the same checks by hand (read out or QR). Scores are sent, and the server compares them as usual, once there's signal. Join, and have the host start, while there's signal: the web app can't hear about the group starting, or other phones' scores, without it (no phone to phone in a browser).
  - **Web app fix:** with double / 3+ scorers, moving to the next archer no longer jumps back to target 1 until the other scorer's entries arrive.
  - App versionCode 45, versionName 2.8. No server or database changes.
- **2.7.06 (app and web app; API version only): QR scanning on the web, and no repeated figures.**
  - **Web app: Join a live group has Scan QR code.** It opens the camera (back camera, after the browser asks for permission) and reads the QR in the host's lobby, from the Android app or the web app, then fills in the code. Uses the browser's own BarcodeDetector where there is one (Chrome on Android) and jsQR otherwise (Safari on iPhone); jsQR (`assets/jsQR.js`, about 47 kB zipped) loads only when the scanner opens, and is kept for offline use like the rest of the app. A QR that isn't a group code says so.
  - **Repeated figures removed (Pete):** the Woodsman scoring screen no longer has a "Target N" heading or "Woodsman" (the top bar says both), just "Shoot until you kill it, up to 3 arrows"; scorecards (yours, a friend's, a round offered to you) no longer repeat the total in the stats box, as the header shows it in large type (the scoring screen and the scorecard sheet keep it); the desktop score sheet's Score column is blank when it would only repeat the number typed (one animal, or =N), and shows the target's score for predator/prey, fans and Woodsman.
  - App versionCode 44, versionName 2.7.06.
- **2.7.05 (web app fix; API version only): Shoot locations when signed out.** A browser that isn't signed in (e.g. the computer, when rounds come from the phone) showed an empty map box with "Shot here (0) · Not yet (0)" instead of "Sign in to see shoot locations". The page tested for a missing account with `=== null`, but no account reads as undefined. It now shows the Sign in card; signed in, the map is unchanged.
- **2.7.04 (app and web app; API version only): no points line on the scoring screen.** The big "20 / 24" with "Target scored" / "Not scored yet" beside the target type is gone (Pete: at a glance it read like the target number at the top, and Next already waits until the target is scored); Woodsman's "25 / 30" is gone too. The points still show in the tile you tapped, the running stats at the top and the scorecard sheet (☰); an overridden target still says "Overridden to N". App versionCode 43, versionName 2.7.04.
- **2.7.03 (web app, desktop; API version only): export scores as CSV or JSON.** On a computer, Score history has **⤓ Export** for the rounds matching the filters (all finished rounds with no filter), and a scorecard's ⋮ has **Export…** for that one round. Pick **CSV – one row per round** (date, location, bow, class, total, average per animal, inner kills / kills / wounds / misses, hits on each arrow, 1st arrow / kill / miss %, handicap points), **CSV – one row per target** (the round's details on every row, then target, type, animals, points, max, overridden, arrow, hit and the result in words; for pivoting in Excel or Power BI), or **JSON** (the server's round layout, with every animal on every target, plus the round id, location and bow names). The CSV opens straight in Excel (UTF-8 with a BOM). Files are named e.g. `field-archery-rounds-2026-11-10.csv`, `…-targets.csv`, or `field-archery-round-2026-10-04.json` for one round.
- **2.7.02 (web app build; API version only): the web app's files keep the same names every build** (`wwwroot/app/assets/index.js` and `index.css` rather than a new hashed name each time), so copying a new build over the old one replaces them and nothing old is left behind. The server sends them with no-cache, so browsers check for a newer copy, and the offline copy still updates by itself. One-off tidy-up: delete every `index-*.js` and `index-*.css` in `wwwroot\app\assets` (in the repo and on Odin).
- **2.7.01 (web app; API version only): the web app on a phone now works like the Android app.** Score a round goes to the same screen (Start a new round, Join a live group, Continue a round), then Round type, then New round (quick picks 18 / 20 / 36 / 40, where the age group comes from, "Your main style", friends and guests added with Add friend / Add guest and edited like the app). Scoring matches the app: the points tiles (24 Inner kill, 20 Kill, 16 Wound; 14 / 10; 8 / 4; Miss · 0), running stats at the top, "20 / 24" and Target scored, the target type and ⋮ (Override score, Clear target), the fan +/− stepper, a card per animal on predator/prey and fans with "Score the predator first", Woodsman's three arrow boxes and next-arrow tiles (30 / 20 / 10 Kill, 5 Wound), Prev / Next ("Score target 5 to continue", "Next: Bob", "Target 6: You", Finish round, Done), the progress bar, the scorecard sheet (☰) and the ⋮ menu (Finish / Reopen, Round details, Take over as host, Delete). Scorecards match too (FINISHED / IN PROGRESS, the long date, Group card with what happens to each round, running stats with the per-arrow row, target rows that open for predator/prey and fans, Edit scores, ⋮ Reopen / Edit round details / Delete), as do history cards (Backed up / Waiting to upload, group of N), Home's account line, and wording on Sign in, Profile and live groups. Join a live group is on Score a round (as in the app) rather than a Home tile. Still not on the web: scanning a QR code (type the code), and phone-to-phone scoring.
- **2.7 (app, API, database and web app): starting target.** When you start or add a round you can type the **starting target** (optional), e.g. 12 when your group starts at peg 12 of a 36-target course. Scoring is unchanged and targets keep their own numbers; the scorecard just says "Started at target 12". It can be changed in Round details, is saved with the round and synced (so it shows on every phone, the web app and to friends), and in a group (on one phone or a live group) it's set once for everyone: the host's choice goes to the others. Web: on the new round form, in Add a round on a computer and in Round details. Server: run `sql/013_start_target.sql` (schema 9), publish API 2.7, run `Test-StartTarget.ps1`. App 2.7 (versionCode 42; phone database v5).
- **2.6.03 (API and web app): the website moves to https://fieldarcheryscoring.fnurble.co.uk** (Pete: the public address; the Android app and the API stay at fieldarchery.fnurble.co.uk). The same server answers both names. Opening the web app, /privacy or /delete-account at the old address goes to the new one (pages only: the apps' calls and form posts are never redirected), and the new address on its own opens the web app. A web app installed from the old address shows a note to sync and move. Set in appsettings.json (`Web:PublicHost`, `Web:RedirectFrom`). The Play Store guide now uses the new address for the privacy policy and account deletion.
- **2.6.02 (web app; API version only): the desktop layout is for catching up, not scoring in the woods.** On a computer the menu has **Add a round** instead of live scoring: type in a round shot on paper (or scored before) as a score sheet, one box per animal with its points (24 / 20 / 16, 14 / 10, 8 / 4, 0; predator/prey and fans get a box per animal; Woodsman takes the arrows, e.g. WK; =N enters a target by hand), with the hits and stats worked out from the points, a choice of shoot location, and Enter or Tab to move on. Scorecards on a computer have **Edit scores** (the same sheet). Home shows rounds without a location, unfinished rounds to finish typing in, this year so far, recent rounds and bests. Joining a live group on a computer just says it's for phones. Phones are unchanged.
- **2.6.01 (web app; API version only): a desktop layout.** In a wide browser window (about 1000 pixels or more, so computers and tablets in landscape) the web app has a sidebar menu (in your Home tile order, hidden tiles left out, with the Friends and Admin badges, connection notices and Sync) and wider pages: Home becomes a dashboard (new round, handicap rating, recent rounds, personal bests, anything waiting), and scorecards, stats, history, friends, location pages, the handicap calculator and Admin use two or three columns. Phones and narrow windows keep the phone layout; it switches as the window is resized.
- **2.6 (web app and API): everything in the web app.** The iPhone web app now has what the Android app has, apart from scoring phone to phone with no signal (browsers can't use Bluetooth): **Stats** (bests, trends, seasons, handicap rating), **history filters** and **PB** marks, **handicap calculator** and handicap points on scorecards, **Friends** (requests, their rounds and scorecards, rounds scored for you to accept or decline), **shoot locations** (GPS position when a round starts, matched when there's signal, "Not here?", name a new one, map with OpenStreetMap, location pages with the class filter), **round details** editing, **arrange Home** (drag by ≡ or arrows, hide tiles), offline / server-unavailable notices, and **Admin** (accounts, reset codes, possible duplicates, locations, handicap). API 2.6 only changes the version (it serves the new web app). The Android app is unchanged (still 2.4.02).
- **2.5.01 (API only):** fixes /app/ redirecting to itself in a loop, so the web app now opens (the /app redirect matched /app/ too). No other changes.
- **2.5 (web app and API): the web app for iPhones** at https://fieldarchery.fnurble.co.uk/app/ (`web/`, see `web/README.md`). Open it in Safari and Add to Home Screen. First version, the core: accounts (sign in, create, recovery code, forgotten password, delete), Profile, Big Game and Woodsman scoring with no signal (on your own or a group on one phone), scorecards, history, two-way sync (rounds show in both apps), and live groups through the server with the Android app or other web phones (all four scoring methods, Start waits for everyone, take over as host). Stats, handicap, friends and locations stay in the Android app for now. Built with TypeScript + Preact; scoring rules ported from the app with the same tests. API 2.5 serves it from `wwwroot/app` (no other server changes). The Android app is unchanged (still 2.4.02).
- **2.4.02 (app and API), getting ready for Google Play:** **delete your account** in the app (Profile → Delete account, asks for your password) or on the web at fieldarchery.fnurble.co.uk/delete-account: the account and everything the server keeps about it go straight away (rounds, friends, round requests, your place in live groups, private locations you named; public locations stay as club details). The Owner's account can't be deleted. **Privacy policy** at fieldarchery.fnurble.co.uk/privacy. The position used to find nearby shoot locations is now sent in the request body, so it isn't written to the web server's logs. Targets Android 16 (API 36), which Google Play needs for new apps. Publishing steps, store listing and the Play Console answers: `docs/PLAY_STORE.md`. Server: publish API 2.4.02, run `Test-Delete.ps1`.
- **2.4.01:** **arrange Home your way.** Tap **Arrange tiles** (under the tiles) to drag tiles by ≡ or move them with the arrows, and switch off any you don't use (Score a round always shows). **Done** at the top saves it; **Back to the usual order** undoes it all. Kept on this phone only. App only.
- **2.4 (app, API and database):** **live groups keep going in the background.** From making or joining a live group until it's finished, the app keeps sharing scores (phone to phone and through the server) with the app in the background or the screen off, with a "Live group" notification saying how it's keeping in touch; its **Stop** button stops that until you open the group again. It starts again by itself if the phone restarts mid-shoot. The app asks for notifications along with Nearby devices. **Password reset with no email or phone number:** every account gets a **recovery code** to write down or screenshot (shown when you make the account; existing accounts make one in Profile → New recovery code, which asks for your password). Forgot your password? Sign in → **Forgot your password?** → the code and a new password; your other phones are signed out and you get a new code. Lost both? The Owner or an Admin (Admin → the account → **Password reset code**) gives you a one-off code after checking it's you; it works once, for 24 hours. **Friends list** shows each friend's handicap rating. **Location pages** have a **Class** filter on the all-archer table (the handicap column then uses that class). Server: run `sql/012_password_reset.sql` (schema 8), publish API 2.4, run `Test-Reset.ps1` and `Test-LocationPage.ps1`.
- **2.3.01 (app and API):** live groups: **Start waits for everyone.** Making a live group asks how many archers are in it (with you and anyone you add); the lobby shows "3 of 5" and Start stays off until they're all in, with **Start anyway** (and a confirm listing who's in) for someone who doesn't turn up. **Getting back in during a shoot:** leaving a started group (or deleting the round, or reinstalling, or using another phone signed in as yourself) keeps your card in the group, so joining again with the code gets it back with every score so far. **The host's phone dies:** any archer on their own phone can **Take over as host** (lobby, or the scoring menu), with no signal too; the others follow that phone, the old host's card is scored by the rest, and who scores what is shared out again (targets already agreed stay agreed). The host can also join their own group on another phone with signal and carry on as host. If two phones take over, the later one wins. API 2.3.01: `POST /api/groups/{id}/host`, and friends already in a group are kept when a new host sends it. Server: publish the API and run `Test-Groups.ps1`.
- **2.3:** live groups work **with no signal**. Every phone keeps the whole group (who's in, who scores which card, every scorer's entries) and fills it two ways at once, with nothing to switch: **the server** whenever it has signal (as before; a future web app for iPhones would use only this), and **phone to phone** (Google Nearby Connections over Bluetooth / Wi-Fi, the host's phone as the hub). The host's phone makes the group, code and scorers itself (the server's rules, now also in the app), so a group can be made, joined (stand near the host's phone) and started with no signal; the server is told when someone has signal, and the host's phone passes on everyone's entries. Matching for double / 3+ scorers is worked out on every phone. A phone **out of range** of everyone keeps scoring ("Out of range of the host" in the banner) and catches up when it's back; the newest entry wins. **Checks by hand** (Pete): with double / 3+ scorers and no way to reach the other scorer, every 5 targets entered but not compared brings up "Check with Sue: targets 6–10, Dave 98 (20, 18, 24, 16, 20)…"; **They agree** saves them to the cards (compared again when the phones are back in touch; a mismatch then shows as usual), **Not now** asks again after the next target. The banner and lobby say when Bluetooth or Wi-Fi is off or Nearby devices isn't allowed, with a button to turn it on; the app asks for Nearby devices (and location) on the join, lobby and scoring screens. Works while the app is open. New library: Play services Nearby 19.3.0. No server changes.
- **2.2.08:** finished Big Game scorecards (yours and friends') show the round's **handicap** (out of 1000) under the stats.
- **2.2.07:** build fix: the live-group code (from 2.1.01) passed a group id that could be empty to the server polling; scoring now stops looking for a live group when the round isn't in a group. First successful build of 2.1 onwards.
- **2.2.06:** handicapped scores are shown as **handicap points out of 1000** instead of Unlimited Gents scores (some traditional archers don't want to be measured against Unlimited). The scale is neutral: set at the middle (median) of all bow styles and classes, the same number for the same performance whatever the bow or class. Calculator: "Handicap 742" plus the same performance as every bow and class (no bow highlighted except yours); rating = average handicap points of your last 10 Big Game rounds; friends' rounds "Handicap 742"; location pages "Handicap" column and All bows row. No server change.
- **2.2.05:** app side of the handicap. The phone downloads the handicap model from the server (`GET /api/handicap`, no sign-in, at most daily) and keeps it, so everything works offline. New **Handicap calculator** tile on Home: enter a score, its targets, your bow and class, and see it as an Unlimited Gents score plus a table of the same performance for every bow style and class. **Handicap rating** (Stats → Bests, and the Stats tile): the average of your last 10 Big Game rounds as an Unlimited Gents score on 40 targets (needs 3+), with the rounds it's made from. **Friends:** each of a friend's rounds shows its Unlimited Gents equivalent, and their rating. **Location pages:** a "≈ UL" column (each bow's 40-target average as Unlimited Gents) and an "All bows" row. **Admin → Handicap:** last job run, Fetch at the next run, models with their tests (Owner: use a waiting model), championships with targets per day (tap to set 36 / 40 or back to automatic; doubtful ones highlighted). Paper faces and 3D are averaged (half of each bow's 3D term). Unit tests in `HandicapTest.kt`. Needs server 2.2.01+.
- **2.2.04:** server jobs fix: saving results failed with "User does not have ALTER TABLE permission on table 'dbo.ChampResult'" (a bulk insert into a table with check rules needs ALTER unless told to check them); now inserts with CHECK_CONSTRAINTS, so the read/write login is enough. Jobs only.
- **2.2.03:** server jobs take the database connection from the API's `appsettings.Production.json` (one copy of the password); the job's own settings file holds only the NameKeySecret, made by `Update-Jobs.ps1` the first time (a copy of the password left there is removed). `Update-Jobs.ps1` also locks both settings files to Administrators, SYSTEM and the API's app pool. Jobs only; the API stays 2.2.02.
- **2.2.02:** server jobs run once a week (Monday 03:23, `FieldArcheryJobs.exe fetch`) instead of every 15 minutes; Admin "Fetch now" and target count changes are picked up by the next weekly run (or run the job by hand). API 2.2.02 only changes those messages.
- **2.2.01:** server side of the handicap (no app changes). Schema v7 (`server/sql/011_handicap.sql`): NFAS Nationals and 3D Championships results (`ChampEvent`, `ChampResult`; archers stored as a keyed hash, never names), handicap models and factors, job runs. New **server job** `server/jobs/FieldArcheryJobs` (console, .NET 10), run by Task Scheduler on Odin every 15 minutes: reads nfas.net weekly or on "Fetch now", works out targets per day (36 / 40), refits the handicap in C# (archer ability, bow style changing over the years, class, 3D) with test results and 90% ranges, and makes it live if the tests are no worse; `verify` checks the C# fit against the Python reference. API 2.2.01: `GET /api/handicap` (factors for the app) and Admin calls (championships and target counts, models, Fetch now, Owner activates). Install with `Update-Jobs.ps1`; test with `Test-Handicap.ps1`. Design in `docs/HANDICAP.md`. Also: Android Gradle Plugin 9.5.1 (Pete's upgrade).
- **2.2:** history and stats (app only, works offline from the rounds on the phone). **Score history** gets filters (round type, bow style, location, and When: last 12 months, a year or chosen dates) with "Showing n of m · Clear filters", and a **PB** mark on rounds that were a new personal best when shot. New **Stats** tile on Home with three tabs: **Bests** (best total per round type, bow style and number of targets from fully scored rounds, with rounds shot and average total; best average per animal / per target from rounds of 18+ targets), **Trends** (chart of each round's average per animal over time with a line for the last-5 average, choose round type and bow; last 5 against the 5 before; list of rounds) and **Seasons** (each calendar year per round type: rounds, targets, locations, PBs set, average, inner kills / kills, % of maximum, 1st-arrow / kill / miss rates, best round, average by bow). The scorecard of a round that set a new PB says what it beat. Only your own rounds count (not friends' or guests' in a group). Tap any round in Stats for its scorecard. Unit tests in `PersonalStatsTest.kt`. No-signal group scoring moves to 2.3.
- **2.1.01:** live groups get **Double scoring** (the host and the first archer to join both enter every score) and **Three or more scorers** (everyone on their own phone scores two others, never themselves, shared out evenly; needs 3+ on their own phones). Go archer by archer: they call their score, both their scorers enter it, and it's only saved to the round when the two entries match (same hits, not just the same points). The scoring banner says who it's waiting for, "Scores don't match (you 20, Dave 16)" in red when they differ (both check and re-enter: the new entry replaces the old) and "saved" when they match; every phone then moves on. With 3+ scorers the banner also lists whose cards you score. What you've entered shows on screen while waiting; the round, scorecard, group strip and history only ever hold matched scores. Fan / predator-prey type isn't copied across the group in these methods (each scorer sets it). App only: the server has done the matching since 1.9.06.
- **2.1:** live groups (app only; uses the API 1.9.06 group endpoints already on the server). New round → **Live group**: choose **Single scorer** (one phone scores, the others watch) or **Self scoring** (everyone scores their own card), then the lobby shows a 6-character code and a QR. Others tap Score a round → **Join a live group**, scan the QR (Google's code scanner) or type the code, check class / age group / bow, and wait in the lobby; every phone opens scoring by itself when the host taps Start. Each phone holds a copy of everyone's card (new "Own phone" member type, not uploaded or in history, deleted after 30 days); scores go through the server and every phone refreshes every 3 seconds and moves on to the next archer / target as scores are saved (tap someone to jump to them). Cards you don't score are read-only with "Dave scores this card". No signal: scores are kept and sent when it's back. The host finishing the round closes the group for everyone; cancelling before anyone scores deletes it everywhere. New libraries: ZXing core 3.5.3 (draws the QR), Play services code scanner 16.1.0. Next: 2.1.01 double scoring and 3+ scorers with matching.
- **2.0.19:** `Test-LocationReview.ps1` fix: the "not a clash" check used a location whose test name was similar enough to the private one to really be flagged (the shared "zz_test" and tag). It now uses a far-away location with a clearly different name. No app or API changes.
- **2.0.18:** app side of the private location change. Admin → Shoot locations: other people's private locations show as "Private location" (Owner only) and can't be opened; Possible duplicates won't offer to keep a private location in a merge (only to merge it into the public one) and explains why private ones appear. Wording on the location sheet, map and location page now says only you see a private location. Needs API 2.0.17.
- **2.0.17:** server: **private locations are only their creator's.** Admins no longer see them (map, location pages, names on rounds, Admin → Shoot locations), except in **Possible duplicates** when a private location clashes with a **public** one (nearby, same or similar name): there they see its name and can merge it into the public location (its rounds move) or mark them as different places. Two private locations are never flagged. Nothing can be merged into someone else's private location, Admins can't rename one, and only a location's creator can make it private. The Owner's admin list still shows that other people's private locations exist (name and position hidden). `Test-LocationReview.ps1` updated. No database changes.
- **2.0.16:** `server/tests/Run-AllTests.ps1` runs every automatic API test in one go and ends with a summary table (pass `-Username` with the Owner account to include the three admin tests). No app, API or schema changes.
- **2.0.15:** the app's package is renamed **uk.co.fnurble.fieldarchery** (was uk.co.fnurble.nfas): source folder, `applicationId`, `namespace`, Gradle project name `FieldArcheryScoring`, and the classes `FieldArcheryApp`, `FieldArcheryApi`, `FieldArcheryDatabase`, `FieldArcheryTheme`, `FieldArcheryNavHost`. The phone database file is `fieldarchery.db` and the sign-in store `fieldarchery_account`. **Android sees this as a new app:** sync everything on the old app first, install this one, sign in (your rounds download), re-enter your profile (it's only ever on the phone), then uninstall the old app. No API or server changes.
- **2.0.14:** the API project is renamed **FieldArcheryApi** (`server/api/FieldArcheryApi`, `FieldArcheryApi.csproj`, namespaces `FieldArcheryApi.*`, `FieldArcheryApi.dll`). The connection string key is now `FieldArchery`; the old `Nfas` key still works. `Update-Api.ps1` looks for `FieldArcheryApi.csproj` and stops if the old `NfasApi.csproj` is still in the folder. No behaviour, app or schema changes (API 2.0.14).
- **2.0.13:** `server/sql/010_rename_database.sql` renames the database **NfasScoring → FieldArcheryScoring** (stop the API and close other SSMS windows on it first; the script takes it to single-user mode so the rename can lock it, then back) and moves the API logins' default database. Every script, the settings example and the docs now use FieldArcheryScoring. No app or API code changes; no schema change.
- **2.0.12:** `Update-Api.ps1` and `Rename-Iis.ps1` tell "not answering" apart from "answering but can't reach the database" (HTTP 503, e.g. a wrong SQL login or password) and say where to look. Windows PowerShell 5.1 treats any HTTP error as no answer, so before this a database problem looked like the API being down. No app, API or schema changes.
- **2.0.11:** `Update-Api.ps1` says to run `Rename-Iis.ps1` first if the FieldArcheryApi app pool doesn't exist yet, instead of an IIS error. No app, API or schema changes.
- **2.0.10:** `server/api/FieldArcheryApi/Rename-Iis.ps1` (one-off, on Odin): moves the API in IIS from the NFAS names to **FieldArcheryApi** – a new app pool with the old one's settings, the site renamed (same port 8085, so Nginx Proxy Manager doesn't change) and the files copied to `C:\inetpub\fieldarchery-api` (with `appsettings.Production.json`), then checks `/health`. The old pool and folder are kept for going back. `Update-Api.ps1` now uses the new pool and folder. No app, API or schema changes.
- **2.0.09:** `009_fieldarchery_api_permissions.sql`: the fix it suggests for "must change password" now sets the password on its own (SQL Server refuses it combined with turning expiry off); running the script again then turns expiry off. No app, API or schema changes.
- **2.0.08:** `009_fieldarchery_api_permissions.sql` fix: a login made with "User must change password at next login" ticked can't have password expiry turned off (Msg 15128), so the script now says how to set the password again instead of failing, and shows the login's settings with its roles. No app, API or schema changes.
- **2.0.07:** `server/sql/009_fieldarchery_api_permissions.sql`: gives the new SQL login `fieldarchery_api` the same permissions as `nfas_api` (read and write data in the app's database, nothing else; no schema changes) and checks it hasn't been given more. No app, API or schema changes.
- **2.0.06:** app renamed **Field Archery Scoring** (it isn't affiliated with the NFAS): the name under the icon, the Home title and the round type ("Big Game"); every NFAS mention in the app, server messages, scripts and docs has gone. Internal names (package, database, API project, repo) are renamed in a later step. Location pages: the bow-style table shows **Avg 36** and **Avg 40** (the per-animal average over a whole 36- or 40-target round), and friends at a location show both; the course-size guess from 2.0.03 is gone. Needs API 2.0.05.
- **2.0.05:** server: location pages give `average36` and `average40` (average per animal × 36 / 40) for each friend and bow style, instead of the 2.0.02 course size and course average. The API's own messages say Field Archery Scoring. Test script `Test-CourseSize.ps1` replaced by `Test-CourseAverages.ps1`. No database changes.
- **2.0.04:** `Test-CourseSize.ps1` fix: its helper was called `Kill`, which PowerShell already uses as a short name for Stop-Process, so the script tried to stop a process. Renamed to `New-Kill`. No app or API changes.
- **2.0.03:** location pages and friends' rounds in the app. The bow-style table's **Avg** column is now **Avg 36** / **Avg 40** (or 18 / 20 for a half course): the per-animal average over a whole round of the course's current size, so predator/prey and fans no longer push it up and rounds of different lengths compare fairly. The course size comes from the latest round shot there (courses change between 36 and 40 a couple of times a year). Friends at a location show their course average too. Friends' round lists and location pages now say e.g. "36 targets · 37 animals (1 predator/prey)". Needs API 2.0.02 (older servers: just the number of targets, and Avg shows –).
- **2.0.02:** server: location pages give the course size (`courseTargets`: the number of targets on the latest finished round there that's 18, 20, 36 or 40, else the latest round's count rounded to the nearest of those) and a `courseAverage` (average per animal × course size) for each friend and bow style; round summaries on location pages and in friends' round lists include `animalCount`, `predatorPrey` and `fans`. Test script `server/tests/Test-CourseSize.ps1`. No database changes.
- **2.0.01:** rounds with predator/prey or fan targets say so: history, unfinished rounds and the scorecard show e.g. "36 targets · 37 animals (1 predator/prey)", so a higher total than a plain 36-target round makes sense. Averages were already per animal (predator/prey = 2, fan = its animals) on scorecards, friends' summaries and location stats. No API or database changes.
- **2.0:** **group scoring on one phone** (roadmap step 4, first app part). On the new round screen choose **Group** (or Just me): you plus friends (picked from your friends list, which the app now remembers so it works with no signal) and guests (name only), each with their own class, age group and bow style, in scoring order (move up / down), up to 8 archers. Scoring goes **archer by archer** on each target: the title says who's being scored ("Target 3 · Dave"), **Next: Dave** moves to the next archer and after the last one to the next target; a strip shows everyone's running total with a tick once they're scored on this target (tap someone to score them). Choosing a target type (predator/prey, fan) copies it to everyone not yet scored on that target. Round details change the date and number of targets for the whole group, and class / age group / bow for that archer; the location is shared. Finishing finishes everyone's round. Your round is in your history ("group of n") with a **group scorecard** card showing everyone's totals (open anyone's scorecard). Friends' rounds are sent to them as **requests** when finished (status shown on the group card); guests' scores stay on this phone and are deleted after 30 days. On the receiving side, the **Friends** tile shows a badge for rounds scored for you; Friends lists them under **Rounds scored for you** with Scorecard, Accept and Decline. Accepted rounds download into your history. Phone database v4 (group columns; existing rounds unchanged). Needs API 1.9.06.
- **1.9.09:** two `Test-Groups.ps1` fixes, both in the script rather than the API: the `since=` check sent the time in PowerShell's local text form (no milliseconds, read as month/day), so every entry came back; the self-scoring check read the first letter of the scorer's id when there was only one scorer. No app or API changes.
- **1.9.08:** `Test-Groups.ps1` fix: one call still used the old helper name `Join`, so the script stopped at "a wrong code is not found". No app or API changes.
- **1.9.07:** the server's address is now **https://fieldarchery.fnurble.co.uk** (was nfas.fnurble.co.uk). The app, the test scripts and the docs all use the new address. No API or database changes. Install this app build: older builds still look for the old address.
- **1.9.06:** server side of **group scoring** (roadmap step 4). `server/sql/008_group_scoring.sql` (schema v6). A group shoots the same round together; the host's phone makes the group and a 6-character join code (no 0/O/1/I/L). Members: the host, archers who **join** with the code on their own phone, **friends** added by name and **guests** (name only). Four scoring methods: **single scorer** (others watch), **double scoring** (two scorers enter every score; saved only when they match), **three or more scorers** (nobody scores their own card, two scorers per card, cards shared as evenly as possible, re-shared if someone joins or leaves) and **self scoring**. Entries are matched by the server (waiting / matched / mismatch) and everyone sees live totals. Rounds scored for a friend arrive as a **request** they accept (or decline) before it's in their history; `/api/me` gives the count for a badge. Groups (with guests' names and scores) are deleted after 30 days; codes stop working when the group closes or after 24 hours. Test scripts `server/tests/Test-Groups.ps1` and `Test-Offers.ps1`. No app changes yet (app 2.0 next).
- **1.9.05:** **Woodsman** rounds in the app (roadmap step 3). Choose Woodsman when starting a round. Each target: record each arrow in order (Kill, Wound or Miss, showing what it scores on that arrow) until a kill or three arrows; undo the last arrow; override and clear in the target's ⋮ menu. Scorecards show the arrows (e.g. "Wound, Kill (2nd)"); stats per target out of 30 (kills, wounds and misses count arrows; which arrow killed; first-arrow kill rate). Rounds are labelled "Woodsman ·" in lists, headers and friends' rounds; friends' summaries show Woodsman rounds and best separately; location pages split all-archer stats and friends by round type. Phone database v3 (round type, Woodsman arrows; existing rounds are Big Game). Needs API 1.9.01.
- **1.9.04:** `Test-Woodsman.ps1` fix: a loop variable `$b` overwrote the test account `$B` (PowerShell names ignore case), so the friend and location checks ran signed out. No app or API changes.
- **1.9.03:** `Test-Woodsman.ps1` shows the HTTP status and server message when the friends and location checks fail. No app or API changes.
- **1.9.02:** test script fix: `Test-Woodsman.ps1` built the round total in a way PowerShell left empty, so every Woodsman upload was refused before the rules were checked. No app or API changes.
- **1.9.01:** server side of round types, starting with **Woodsman** (roadmap step 3). `server/sql/007_round_types.sql` (schema v5): every round has a type (Big Game for all existing ones); Woodsman targets store their arrows in order (W wound 5, K kill 30 / 20 / 10 on arrow 1 / 2 / 3, M miss; nothing after a kill, up to 3). The API checks Woodsman rules (and keeps Big Game and Woodsman targets apart), round downloads and friends' rounds say which type they are, friends' summaries keep Big Game and Woodsman separate, and location stats have a row per round type (Woodsman average is per target, out of 30). Test script `server/tests/Test-Woodsman.ps1`. No app changes yet; older apps keep working (no type = Big Game).
- **1.8.05:** edit a round's details after it's started or finished: **Round details** in the scoring screen's ⋮ menu and **Edit round details** in the scorecard's ⋮ menu. Change the shoot date, number of targets, class, age group and bow style. Fewer targets removes the ones above (asks first if any are scored); more targets adds unscored ones and reopens a finished round. Scores aren't changed; a finished round uploads again with the new details.
- **1.8.04:** **New location** button on the Shoot locations map: tap it, then tap the map where the location is, name it (Private switch too) and it's added to the map. A name already used is refused with a message.
- **1.8.03:** more ways to set a round's location. The location sheet now also has a **Known locations** drop-down (every public location and your private ones, by name), shown even when the round has no GPS position. On **Choose on map**, tap the map itself where the shoot is to name a **new location** there (with the Private switch); a name already used offers the existing location instead.
- **1.8.02:** change a round's location by picking it on the map. The location sheet (tap the location line on the scoring screen or scorecard) has **Choose on map**: the map opens in pick mode, tap a pin then its pop-up to use that location. Works for rounds with no GPS position too. A finished round uploads again with its new location.
- **1.8.01:** map fix: tapping the pop-up over a pin now opens the location page too (as well as tapping the pin again).
- **1.8:** shoot location **map** and **location page**. New Home tile **Shoot locations** opens an OpenStreetMap map (osmdroid, no API key) of every public location plus your private ones: pins you've shot at are in the app's colour, others grey, with a small legend. Tap a pin for its name and round counts, tap again for the location page: your scorecards there (tap to open), friends who've shot there with rounds / best / average per animal (tap a friend for their rounds, tap a round for their scorecard), and all archers' stats per bow style (archers, rounds, best, average, per animal; no names). Private locations show only your own rounds. Needs API 1.7.03. New dependency `org.osmdroid:osmdroid-android` (Gradle sync needed).
- **1.7.03:** server side of the shoot location map and location page. `GET /api/locations/map`: every public location (plus your private ones) with how many finished rounds you and everyone have shot there. `GET /api/locations/{id}/page`: your rounds there, friends' rounds there with a summary each, and all-archer stats per bow style (archers, rounds, best, average, average per animal; no names). Private locations: only their creator and Admins can open the page, with no friends or all-archer sections. Test script `server/tests/Test-LocationPage.ps1`. No database or app changes.
- **1.7.02:** duplicate alerts and private locations in the app. Admins see a red count on the **Admin** tile when there are possible duplicate locations; Admin → **Possible duplicates** lists each pair (nearby / same name / similar name, distance, rounds, who named them) with **Keep 1st**, **Keep 2nd** (merge, with a confirm) or **Different places – stop flagging**. Naming a location has a **Private** switch (only you and admins see it; others shooting there aren't matched to it). Admin → Shoot locations shows a PRIVATE badge and can switch a location between private and public. Needs API 1.7.01.
- **1.7.01:** server side of possible-duplicate alerts and private locations. `server/sql/006_location_review_private.sql` (schema v4): locations can be **private** (only the archer who named them and Admins see the name; never auto-matched for anyone else; friends see "Private location"); location names only need to be unique among public locations. Admins get a list of **possible duplicates** (within the catchment, or the same / a similar name ignoring words like Archers, Bowmen, Club, Field) and can **approve** a pair as different places so it stops being flagged. `/api/me` tells Admins how many are waiting. Test script `server/tests/Test-LocationReview.ps1`. No app changes yet.
- **1.6.04:** Admin location tools (roadmap step 2c, completes shoot locations). Admin → **Shoot locations** lists every location with its rounds and who named it. Tap one to fix its name, or merge a duplicate into the location to keep (choices listed nearest first, with a confirm); its rounds move across. Your phone's rounds pick up the new names straight away; other phones on their next sync. Admins and the Owner only; uses the 1.5.01 API.
- **1.6.03:** the app tells "device offline" apart from "server unavailable". Home shows a small **Device offline** notice when the phone has no working internet, or **Server unavailable** when it's online but the server doesn't answer (or Nginx Proxy Manager says it's down: 502/503/504). Home checks the server when it opens, when the phone comes back online, and every 30 seconds while it's down; the notice goes as soon as it answers. Error messages say which it is, and simply say "the server".
- **1.6.02:** `server/api/FieldArcheryApi/Update-Api.ps1`: one command on Odin to stop the app pool, publish, start it again (always, even if the publish fails) and check `/health` shows the new version and the database. Test scripts now say plainly when the API isn't answering. No app or API changes (API stays 1.6.01).
- **1.6.01:** shoot location catchment cut from half a mile to a quarter mile (402 m) in the API (`Locations:CatchmentMetres` in `appsettings.json`). No app changes.
- **1.6:** shoot locations in the app (roadmap step 2b). Starting a round asks for location permission (once) and takes one GPS position in the background. Signed in with signal, the app finds the shoot location nearby (within a quarter mile from 1.6.01); if none is known it asks you to name it (first to shoot there names it). No signal: the position waits on the phone and is looked up on the next sync. A location line on the scoring screen and scorecard shows the name; tap it for **Not here?** (pick another location within 10 km, or name a new one), or to get a position now for a round that has none. Locations show on round lists, scorecards and friends' rounds; renamed or merged locations update on sync. Your own position never leaves the phone except to ask what's nearby. Phone database v2 (adds location columns; existing rounds keep working with no location).
- **1.5.01:** shoot locations in the database and API (roadmap step 2a). `server/sql/005_shoot_locations.sql` adds the `ShootLocation` table and a location on each round. New calls: locations near a position (half-mile catchment, or a wider radius for "Not here?"), name a new location (same name as an existing one is refused), resolve ids a phone holds (follows merges); Admins list, rename and merge locations. Rounds upload and download with an optional location; friends' rounds show the location name. Test script `server/tests/Test-Locations.ps1`; `900_delete_test_accounts.sql` also removes test locations. No app changes yet.
- **1.5:** roles in the app (roadmap step 1 done). The app learns the account's role when signing in and on every sync. Admins and the Owner get an **Admin** tile on Home ("Signed in as … · Owner/Admin" too); the Admin screen lists every account with its role, joined and last sign-in dates. The Owner switches Admin on or off per account; Admins see the list only. Everyone else sees nothing new. The server checks the role on every admin call.
- **1.4.03:** roles in the database and API (roadmap step 1, first half). `server/sql/004_roles.sql` gives every account a role (User, Admin or Owner; only one Owner) and makes your account the Owner. `/api/me` now returns the role; new admin calls list accounts (Admins and Owner) and set Admin on or off (Owner only). Test script `server/tests/Test-Roles.ps1`. No app changes yet.
- **1.4.02:** the app's version number now matches (1.4.02, shown in Android Settings → Apps → the app). New `server/tests/Test-FriendView.ps1`: a throwaway test friend sends you a request so you can check the Friends screens on the phone. No API changes.
- **1.4.01:** agreed plan for the next features recorded in `docs/DESIGN.md` (roles and Admin menu, shoot locations, round types with Woodsman). No app or API changes.
- **1.4:** Friends in the app: add friends by username, accept / decline / cancel requests, friends list with rounds, best and average per animal; tap a friend for their finished rounds and open any scorecard read-only. Remove a friend from their page. Completes the online features.
- **1.3.01:** friends in the API: request by username, accept / decline / cancel / unfriend, friends list with a summary per friend (rounds, best, average per animal), and read-only access to friends' finished rounds. Test script `server/tests/Test-Friends.ps1`. No app changes yet.
- **1.3:** new home screen with tiles for **Score a round**, **Score history** and **Friends** (coming next), plus sign-in / last-synced status and pull-to-sync. Score a round lists unfinished rounds to continue, or starts a new round via a **round type** choice (Big Game for now; more types can be added in `domain/RoundType.kt`). Score history shows finished rounds only.
- **1.2.11:** pull down on the home screen to sync now (upload and download), with a message saying how it went and a "Last synced" line. Sync problems are now reported instead of ignored.
- **1.2.10:** `server/tests/Test-Download.ps1`: acts as a second phone on your account to check the app downloads new, edited and deleted rounds. No app or API changes.
- **1.2.09:** download rounds: after uploading, the app fetches this archer's rounds changed on the server (new API `GET /api/rounds?since=`), so a new or reset phone gets all its rounds back after signing in, and two phones on one account stay in step, deletions included. Newest edit wins.
- **1.2.08:** the app uploads finished rounds (and deletions) in the background when signed in, using WorkManager: waits for signal, retries automatically, catches up on app start and after signing in. Round cards show Backed up / Waiting to upload / Couldn't upload.
- **1.2.07:** test script fix: `Test-Accounts.ps1` version check failed on API 1.2.05 and later. No app or API changes.
- **1.2.06:** API fix: dates are sent to SQL Server as `datetime2`, so re-sending the same round is correctly reported as unchanged (Dapper's default `datetime` rounded times by a few milliseconds).
- **1.2.05:** round upload in the API (`PUT/GET/DELETE /api/rounds/{id}`) with full Big Game rule checks, safe re-sends (newest edit wins) and soft delete; test script `server/tests/Test-Rounds.ps1`. No app changes yet.
- **1.2.04:** sign in / create account in the app (optional). Profile has an Account card; the Account screen checks the username, then asks for the password (existing user) or a new password typed twice (new user). Token stored encrypted with the Android Keystore and left out of backups.
- **1.2.03:** accounts in the API: check username, register, sign in / out, `/api/me`; password hashing, per-phone tokens, lockout and rate limiting. PowerShell test script `server/tests/Test-Accounts.ps1`. No app changes.
- **1.2.02:** API skeleton (`server/api/FieldArcheryApi`, .NET 10) with a `/health` check, and deployment steps for Odin (`server/README.md`). No app changes.
- **1.2.01:** server database scripts for the online features (`server/sql/`). No app changes.
- **1.2:** single-user offline scoring, Material 3 UI, running stats, end-of-round scorecard with edit.

Versioning: minor changes go 1.9.01, 1.9.02 … 1.9.99; major changes move to the next tenth (2.0). Numbers only ever go up: when a feature is split into server then app releases, the app release takes the next number after the server ones.

## Status: online features, shoot locations and map, round types (Big Game, Woodsman), group scoring (one phone 2.0; live groups 2.1 / 2.1.01; no signal 2.3; to test with 2+ phones) and history and stats (2.2) done; see `docs/DESIGN.md`

### Screens

- **Home:** "Device offline" / "Server unavailable" notice when needed, sign-in and "last synced" status (tap for Profile), and tiles (plus **Admin** for Admins and the Owner):
  - **Score a round** (shows how many are in progress) → continue an unfinished round, or **Start a new round** → choose the **round type** → New round.
  - **Score history** (finished rounds and best score) → finished rounds only, newest first, with Backed up / Waiting / Couldn't upload labels and PB marks; filter by type, bow, location and period; tap for the scorecard.
  - **Stats** → Bests, Trends and Seasons (2.2).
  - **Friends** → add by username, requests, friends with a summary each → a friend's finished rounds → their scorecard (read-only).
  Pull down on Home or Score history to sync now. **Arrange tiles** (under the tiles, 2.4.01) changes their order and hides any you don't use.
- **Friends** (signed in, needs signal): add a friend by username (they accept before either sees the other's rounds); incoming requests with Accept / Decline, outgoing with Cancel; each friend shows rounds, best total, average per animal and last shoot. Tap a friend for their finished rounds (⋮ → Remove friend), and a round for its scorecard, same layout as yours but with no editing. Pull down to refresh. Nothing about friends is stored on the phone.
- **Shoot locations** (signed in, needs signal): map of locations (shot-at pins highlighted); **New location** button, then tap the map to add one. Tap a pin, then its name, for the **location page**: your scorecards there, friends' rounds and stats there, all-archer stats by bow style.
- **Admin** (Admins and the Owner only, needs signal): every account with its role (Owner, Admin, User), joined and last sign-in. The Owner has an Admin switch on each account; Admins see the list only. **Possible duplicates** (count shown on the Admin tile) → merge, or mark as different places. **Shoot locations** → rename, make private / public, or merge a duplicate into another (nearest first, confirm first). Pull down to refresh.
- **Round type:** Big Game or **Woodsman**. Add new types in `domain/RoundType.kt`.
- **Woodsman scoring:** the three arrows so far, then Kill / Wound / Miss buttons for the next arrow (with points for that arrow) until a kill or three arrows; Undo last arrow; override / clear in ⋮.
- **Profile:** Account card (sign in / create account, or "Signed in as …" with Sign out); name and date of birth (phone only); class (Ladies/Gents), age group (automatic from date of birth, or manual), main bow style.
- **Account** (optional, needs signal): enter a username → if it exists, "That username already exists" and enter the password; if not, choose a password (typed twice) to create the account. No email; no password reset yet. Scoring works without an account.
- **New round:** date, number of targets (quick picks 18 / 20 / 36 / 40), class and age group filled in from the profile, bow style defaulting to the main style. Changes only affect that round.
- **Shoot location** (signed in): a line under the scoring header and on the scorecard shows where the round is. New location → asked to name it once. Tap for **Not here?**: nearby locations (10 km) or name a new one (optionally **Private**: only you and admins see it); a name already used is offered instead of duplicated. No position → "Get position now". **Known locations** drop-down, or **Choose on map**: pick a pin, or tap the map to name a new location there.
- **Round details** (⋮ on the scoring screen or scorecard): change date, targets, class, age group, bow style.
- **Scoring:**
  - Big Game card layout: 1st / 2nd / 3rd arrow × inner kill / kill / wound, plus miss. Tap a selected score again to clear it.
  - Target type (Standard, Predator / Prey, Fan) is a small chip on the target; the fan animal count only appears for fans. Override score and clear target are in the target's ⋮ menu.
  - No skipping ahead: Next is disabled until the current target is scored. Earlier targets can always be revisited and corrected.
  - Running stats panel and a progress bar across the top.
  - Scorecard sheet (list icon) for a quick look mid-round; targets not yet reachable are locked.
- **Scorecard:** opens when a round is finished and when opening a past round. Shows the total, full stats and every target (predator/prey and fans expand per animal). **Edit scores**, or tapping a target, opens the scoring screen to make changes; on a finished round the last target's button says **Done** and returns to the scorecard. Reopen and delete are in the ⋮ menu.

### Stats

| Stat | How it's worked out |
|---|---|
| Total | All points, including overrides and partly scored targets |
| Avg per animal | Points ÷ animals on fully scored targets. Predator/prey = 2 animals, fan = its animal count, standard = 1. Out of 24 |
| Scored | Fully scored targets ÷ targets in the round |
| Inner kill / kill / wound / miss | Count of animals with that result (overridden targets left out, as no arrows were recorded) |
| 1st / 2nd / 3rd arrow | Count of animals scored on that arrow |
| Of maximum | Points on fully scored targets ÷ (24 × animals) |
| 1st arrow / Kills / Misses (%) | Share of animals on fully scored, non-overridden targets scored on the 1st arrow / inner kill or kill / missed |

A prey left with no arrows (the predator took all three) counts as an animal scoring 0.

### Look and feel

Material 3 with Material You dynamic colour on Android 12+ (green palette otherwise; switch with `USE_DYNAMIC_COLOUR` in `ui/theme/Theme.kt`), light and dark themes.

## Scoring rules implemented

| Arrow at that animal | Inner kill | Kill | Wound |
|---|---|---|---|
| 1st | 24 | 20 | 16 |
| 2nd | – | 14 | 10 |
| 3rd | – | 8 | 4 |

No scoring arrow = 0.

- **Predator/Prey:** 3 arrows shared. Shoot the predator until it scores, then the prey with the remaining arrows. Each animal is scored by arrows shot at *that* animal (max 48). Predator not scored → prey gets nothing.
- **Fan:** 2–6 animals on one peg, each up to 3 arrows, normal scoring (max 24 × animals).
- **Override:** any target can have a manual score, which replaces the calculated score and is flagged on the card.

**Age groups** (age on the day of the shoot): Adult 16+, Junior 12–15, Cub under 12.

**Bow styles:** AFB, BB, BH, CL, XB, TXB, FS, HT, LB, PV, TD, TB, UL.

## Server

Rounds sync to SQL Server 2025 on Mimir through an ASP.NET Core API on Odin; the app never talks to SQL Server directly. Accounts are a username and password (no email, no real names on the server). Friends (request + accept) see each other's finished rounds read-only.

Database setup, run in SSMS in order (details in `docs/DESIGN.md`):

1. `server/sql/001_create_database_and_login.sql` as sysadmin. Change the `nfas_api` password first.
2. `server/sql/002_create_tables.sql` as sysadmin.
3. `server/sql/003_test_as_api_login.sql` connected as `nfas_api`; every message should start with OK.

API: ASP.NET Core on .NET 10 under IIS on Odin, at https://fieldarchery.fnurble.co.uk. Build, update and test steps and the list of endpoints are in `server/README.md`.

## Building

Open the folder in Android Studio and run the `app` configuration. Unit tests for the scoring engine: `./gradlew test`.

## Project layout

```
app/src/main/java/uk/co/fieldarcheryscoring/
  domain/        Pure Kotlin scoring engine, age groups, bow styles (unit tested)
  data/local/    Room entities, DAOs, database
  data/          Repositories (domain <-> database mapping)
  ui/            ViewModels, navigation, theme
  ui/screens/    Home, Score a round, Round type, New round, Scoring, Scorecard (+ sheet), Score history,
                 Friends, Friend's rounds, Friend's scorecard, Profile, Account
  ui/components/ Shared form fields, section cards, running stats panel
server/sql/      Database and login scripts for SQL Server (run in order)
server/api/      ASP.NET Core API (.NET 10) for IIS on Odin; deploy steps in server/README.md
server/tests/    PowerShell scripts that test the live API
docs/DESIGN.md   Architecture, data model, privacy and sync design
docs/PLAY_STORE.md   Publishing on Google Play: steps, store listing, Play Console answers
web/             The web app for iPhones (TypeScript + Preact), built into server/api/FieldArcheryApi/wwwroot/app
```
