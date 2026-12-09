package uk.co.fieldarcheryscoring.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import uk.co.fieldarcheryscoring.domain.RoundStatus
import uk.co.fieldarcheryscoring.domain.RoundType
import uk.co.fieldarcheryscoring.ui.screens.AccountScreen
import uk.co.fieldarcheryscoring.ui.screens.AdminDuplicatesScreen
import uk.co.fieldarcheryscoring.ui.screens.AdminLocationsScreen
import uk.co.fieldarcheryscoring.ui.screens.AdminScreen
import uk.co.fieldarcheryscoring.ui.screens.SystemScreen
import uk.co.fieldarcheryscoring.ui.screens.EditRoundScreen
import uk.co.fieldarcheryscoring.ui.screens.FriendRoundsScreen
import uk.co.fieldarcheryscoring.ui.screens.FriendScorecardScreen
import uk.co.fieldarcheryscoring.ui.screens.FriendsScreen
import uk.co.fieldarcheryscoring.ui.screens.AdminHandicapScreen
import uk.co.fieldarcheryscoring.ui.screens.HandicapCalculatorScreen
import uk.co.fieldarcheryscoring.ui.screens.EquipmentScreen
import uk.co.fieldarcheryscoring.ui.screens.BowEditScreen
import uk.co.fieldarcheryscoring.ui.screens.ArrowsEditScreen
import uk.co.fieldarcheryscoring.ui.screens.HistoryScreen
import uk.co.fieldarcheryscoring.ui.screens.HomeScreen
import uk.co.fieldarcheryscoring.ui.screens.JoinScreen
import uk.co.fieldarcheryscoring.ui.screens.LobbyScreen
import uk.co.fieldarcheryscoring.ui.screens.LocationMapScreen
import uk.co.fieldarcheryscoring.ui.screens.LocationPageScreen
import uk.co.fieldarcheryscoring.ui.screens.NewRoundScreen
import uk.co.fieldarcheryscoring.ui.screens.OfferScreen
import uk.co.fieldarcheryscoring.ui.screens.ProfileScreen
import uk.co.fieldarcheryscoring.ui.screens.RoundTypeScreen
import uk.co.fieldarcheryscoring.ui.screens.ScoreRoundScreen
import uk.co.fieldarcheryscoring.ui.screens.ScorecardScreen
import uk.co.fieldarcheryscoring.ui.screens.ScoringScreen
import uk.co.fieldarcheryscoring.ui.screens.StatsScreen

private const val ROUTE_SCORING = "round/{roundId}?${ScoringViewModel.ARG_START_TARGET}={${ScoringViewModel.ARG_START_TARGET}}"
private const val ROUTE_SCORECARD = "card/{roundId}"

/** Scoring screen for a round; [targetNo] 0 opens the next unscored target. */
private fun scoringRoute(roundId: String, targetNo: Int = 0) =
    "round/$roundId?${ScoringViewModel.ARG_START_TARGET}=$targetNo"

private fun scorecardRoute(roundId: String) = "card/$roundId"

@Composable
fun FieldArcheryNavHost() {
    val nav = rememberNavController()
    // 3.2.42 (Pete): the championship venues, for every location line ("NFAS Nationals 2025 · held at X").
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as uk.co.fieldarcheryscoring.FieldArcheryApp
    val champs by app.container.championshipStore.state.collectAsState()
    CompositionLocalProvider(
        uk.co.fieldarcheryscoring.ui.components.LocalChampionships provides champs,
        // 3.2.56 (Pete): every screen's ? opens its help topic.
        uk.co.fieldarcheryscoring.ui.components.LocalOpenHelp provides { topic: String -> nav.navigate("help/$topic") },
    ) {
        NavHost(navController = nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    vm = appViewModel { c, _ -> HomeViewModel(c.roundRepository, c.accountRepository, c.roundSyncer, c.accountStore, c.networkStatus, c::checkServer, c.handicapRepository, c.homeLayoutStore, c.appUpdates, c.versionName) },
                    onProfile = { nav.navigate("profile") },
                    onScoreRound = { nav.navigate("scoreRound") },
                    onHistory = { nav.navigate("history") },
                    onStats = { nav.navigate("stats") },
                    onHandicap = { nav.navigate("handicap") },
                    onEquipment = { nav.navigate("equipment") },
                    onFriends = { nav.navigate("friends") },
                    onAdmin = { nav.navigate("admin") },
                    onSystem = { nav.navigate("system") },
                    onMap = { nav.navigate("map") },
                    onHelp = { nav.navigate("help") },
                    onSignIn = { nav.navigate("account") },
                )
            }
            // Map of shoot locations → a location's page → your scorecard / a friend's scorecard.
            composable("map") {
                LocationMapScreen(
                    vm = appViewModel { c, _ -> LocationMapViewModel(c.locationPageRepository, c.accountRepository, c.locationRepository) },
                    onOpenScorecard = { id -> nav.navigate(scorecardRoute(id)) },   // 3.2.48: from a venue pin
                    onChampResults = { champs -> nav.navigate("handicap?tab=3&champs=$champs") },
                    onBack = { nav.popBackStack() },
                    onProfile = { nav.navigate("account") },   // 3.2.40: its "Sign in" button
                    // 3.2.45: a championship venue pin opens that year on the championship's page.
                    onOpenLocation = { loc -> nav.navigate("location/${loc.id}" + (loc.venueYear?.let { "?champYear=$it" } ?: "")) },
                )
            }
            // 3.2.45 (Pete): move a championship year's venue pin (whoever placed it, Admins and the Owner).
            composable(
                "moveVenue/{champs}/{year}",
                arguments = listOf(navArgument("champs") { type = NavType.StringType }, navArgument("year") { type = NavType.IntType }),
            ) { entry ->
                LocationMapScreen(
                    vm = appViewModel { c, _ -> LocationMapViewModel(c.locationPageRepository, c.accountRepository) },
                    onBack = { nav.popBackStack() },
                    onProfile = { nav.navigate("account") },
                    onOpenLocation = {},
                    venueChamps = entry.arguments?.getString("champs"),
                    venueYear = entry.arguments?.getInt("year"),
                    onPlaced = { nav.popBackStack() },
                )
            }
            // Edit a round's details (date, targets, class, age group, bow style).
            composable(
                "editRound/{roundId}",
                arguments = listOf(navArgument("roundId") { type = NavType.StringType }),
            ) { entry ->
                val roundId = entry.arguments?.getString("roundId").orEmpty()
                EditRoundScreen(
                    vm = appViewModel { c, saved -> EditRoundViewModel(c.roundRepository, saved, c.equipmentRepository) },
                    onBack = { nav.popBackStack() },
                    // 3.2.43 (Pete): the location is changed here.
                    locationVm = appViewModel { c, saved -> RoundLocationViewModel(c.locationRepository, c.accountRepository, saved, c.locationPageRepository) },
                    onPickLocation = { nav.navigate("pickLocation/$roundId") },
                )
            }
            // Choose a round's location on the map (from the location sheet).
            composable(
                "pickLocation/{roundId}",
                arguments = listOf(navArgument("roundId") { type = NavType.StringType }),
            ) { entry ->
                val roundId = entry.arguments?.getString("roundId").orEmpty()
                val vm = appViewModel { c, _ -> LocationMapViewModel(c.locationPageRepository, c.accountRepository, c.locationRepository) }
                LocationMapScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onProfile = { nav.navigate("account") },   // 3.2.40: its "Sign in" button
                    onOpenLocation = { loc -> vm.choose(roundId, loc) { nav.popBackStack() } },
                    pickMode = true,
                    roundId = roundId,
                    onPicked = { nav.popBackStack() },
                )
            }
            composable(
                "location/{locationId}?champYear={champYear}",
                arguments = listOf(
                    navArgument("locationId") { type = NavType.StringType },
                    navArgument("champYear") { type = NavType.IntType; defaultValue = 0 },   // 3.2.45: 0 = all years
                ),
            ) {
                LocationPageScreen(
                    vm = appViewModel { c, saved -> LocationPageViewModel(c.locationPageRepository, saved, c.handicapRepository) },
                    onBack = { nav.popBackStack() },
                    onOpenMyRound = { id -> nav.navigate(scorecardRoute(id)) },
                    onOpenFriendRound = { f, r -> nav.navigate("friendCard/${f.archerId}/${f.username}/${r.roundId}") },
                    onPlace = { id, name -> nav.navigate("placeLocation/$id?name=${Uri.encode(name)}") },
                    onMove = { id, name -> nav.navigate("placeLocation/$id?name=${Uri.encode(name)}&move=true") },
                    onMoveVenuePin = { champs, year -> nav.navigate("moveVenue/$champs/$year") },   // 3.2.45
                )
            }
            // 3.0: put a name-only location on the map (from its page, or Admin → Shoot locations). 3.2.14: move=true moves
            // one already on the map (Admins and the Owner).
            composable(
                "placeLocation/{locationId}?name={name}&move={move}",
                arguments = listOf(
                    navArgument("locationId") { type = NavType.StringType },
                    navArgument("name") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("move") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                LocationMapScreen(
                    vm = appViewModel { c, _ -> LocationMapViewModel(c.locationPageRepository, c.accountRepository) },
                    onBack = { nav.popBackStack() },
                    onProfile = { nav.navigate("account") },   // 3.2.40: its "Sign in" button
                    onOpenLocation = {},
                    placeId = entry.arguments?.getString("locationId"),
                    placeName = entry.arguments?.getString("name"),
                    move = entry.arguments?.getBoolean("move") ?: false,
                    onPlaced = { nav.popBackStack() },
                )
            }
            // Admin menu: Admins and the Owner only (the tile is hidden for everyone else; the server checks too).
            // 3.2.34 (Pete): the Owner's System tile.
            // 3.2.56 (Pete): help, built into the app.
            composable("help") {
                uk.co.fieldarcheryscoring.ui.screens.HelpListScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate("help/$it") })
            }
            composable("help/{topic}", arguments = listOf(navArgument("topic") { type = NavType.StringType })) { entry ->
                uk.co.fieldarcheryscoring.ui.screens.HelpTopicScreen(
                    topicId = entry.arguments?.getString("topic").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onOpen = { nav.navigate("help/$it") },
                    onAll = { nav.navigate("help") { popUpTo("help") { inclusive = true } } },
                )
            }
            composable("system") {
                SystemScreen(vm = appViewModel { c, _ -> JsonPageViewModel { c.adminRepository.system() } }, onBack = { nav.popBackStack() })
            }
            composable("admin") {
                AdminScreen(
                    vm = appViewModel { c, _ -> AdminViewModel(c.adminRepository, c.accountStore) },
                    onBack = { nav.popBackStack() },
                    onLocations = { nav.navigate("adminLocations") },
                    onDuplicates = { nav.navigate("adminDuplicates") },
                    onHandicap = { nav.navigate("adminHandicap") },
                )
            }
            composable("adminHandicap") {
                AdminHandicapScreen(
                    vm = appViewModel { c, _ -> AdminHandicapViewModel(c.handicapRepository, c.accountStore) },
                    onBack = { nav.popBackStack() },
                )
            }
            // Equipment (3.2.24): bows and arrows.
            composable("equipment") {
                EquipmentScreen(
                    vm = appViewModel { c, _ -> EquipmentViewModel(c.equipmentRepository, c.roundRepository) },
                    onBack = { nav.popBackStack() },
                    onBow = { id -> nav.navigate("bow/$id") },
                    onArrows = { id -> nav.navigate("arrows/$id") },
                )
            }
            composable("bow/{bowId}", arguments = listOf(navArgument("bowId") { type = NavType.StringType })) {
                BowEditScreen(
                    vm = appViewModel { c, saved -> BowEditViewModel(c.equipmentRepository, saved, c.profileRepository) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable("arrows/{arrowId}", arguments = listOf(navArgument("arrowId") { type = NavType.StringType })) {
                ArrowsEditScreen(
                    vm = appViewModel { c, saved -> ArrowsEditViewModel(c.equipmentRepository, saved) },
                    onBack = { nav.popBackStack() },
                )
            }
            // Handicaps (2.9): personal handicap, class multipliers, and the calculator (2.2.05).
            // 3.2.48: tab and champs open the Results tab on a championship (from a venue pin on the map).
            composable(
                "handicap?tab={tab}&champs={champs}",
                arguments = listOf(
                    navArgument("tab") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("champs") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                HandicapCalculatorScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    initialChamps = entry.arguments?.getString("champs"),
                    vm = appViewModel { c, _ -> HandicapCalculatorViewModel(c.profileRepository, c.handicapRepository, c.roundRepository) },
                    // 3.2.35 (Pete): Championships moved here from Home, as the multipliers are worked out from them.
                    champs = appViewModel { c, _ -> JsonPageViewModel(autoLoad = false) { c.adminRepository.championships() } },
                    onBack = { nav.popBackStack() },
                    onOpenRound = { id -> nav.navigate(scorecardRoute(id)) },
                )
            }
            composable("adminDuplicates") {
                AdminDuplicatesScreen(
                    vm = appViewModel { c, _ -> AdminDuplicatesViewModel(c.adminRepository, c.locationRepository, c.accountStore) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable("adminLocations") {
                AdminLocationsScreen(
                    vm = appViewModel { c, _ -> AdminLocationsViewModel(c.adminRepository, c.locationRepository, c.accountStore, c.locationPageRepository.changes) },
                    onBack = { nav.popBackStack() },
                    onPlace = { id, name -> nav.navigate("placeLocation/$id?name=${Uri.encode(name)}") },
                    onMove = { id, name -> nav.navigate("placeLocation/$id?name=${Uri.encode(name)}&move=true") },
                )
            }
            // Friends: list and requests → a friend's finished rounds → their scorecard (read-only).
            composable("friends") {
                FriendsScreen(
                    vm = appViewModel { c, _ -> FriendsViewModel(c.friendsRepository, c.accountRepository, c.handicapRepository, c.archerNamesStore) },
                    onBack = { nav.popBackStack() },
                    onProfile = { nav.navigate("account") },   // 3.2.40: its "Sign in" button
                    onOpenFriend = { f -> nav.navigate("friend/${f.archerId}/${f.username}") },
                    onOpenOffer = { o -> nav.navigate("offer/${o.roundId}/${o.fromUsername}") },
                )
            }
            // A round a friend scored for you: scorecard with Accept / Decline.
            composable(
                "offer/{roundId}/{username}",
                arguments = listOf(
                    navArgument("roundId") { type = NavType.StringType },
                    navArgument("username") { type = NavType.StringType },
                ),
            ) {
                OfferScreen(
                    vm = appViewModel { c, saved -> OfferViewModel(c.friendsRepository, saved) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(
                "friend/{archerId}/{username}",
                arguments = listOf(
                    navArgument("archerId") { type = NavType.StringType },
                    navArgument("username") { type = NavType.StringType },
                ),
            ) { entry ->
                val archerId = entry.arguments?.getString("archerId").orEmpty()
                val username = entry.arguments?.getString("username").orEmpty()
                FriendRoundsScreen(
                    vm = appViewModel { c, saved -> FriendRoundsViewModel(c.friendsRepository, saved, c.handicapRepository, c.archerNamesStore) },
                    onBack = { nav.popBackStack() },
                    onOpenRound = { r -> nav.navigate("friendCard/$archerId/$username/${r.roundId}") },
                )
            }
            composable(
                "friendCard/{archerId}/{username}/{roundId}",
                arguments = listOf(
                    navArgument("archerId") { type = NavType.StringType },
                    navArgument("username") { type = NavType.StringType },
                    navArgument("roundId") { type = NavType.StringType },
                ),
            ) {
                FriendScorecardScreen(
                    vm = appViewModel { c, saved -> FriendScorecardViewModel(c.friendsRepository, saved, c.handicapRepository) },
                    onBack = { nav.popBackStack() },
                )
            }
            // Continue an unfinished round or start a new one.
            composable("scoreRound") {
                ScoreRoundScreen(
                    vm = appViewModel { c, _ -> ScoreRoundViewModel(c.profileRepository, c.roundRepository) },
                    onBack = { nav.popBackStack() },
                    onContinue = { r -> nav.navigate(scoringRoute(r.id)) },
                    onStartNew = { nav.navigate("roundType") },
                    onProfile = { nav.navigate("profile") },
                    onJoin = { nav.navigate("join") },
                )
            }
            // Live groups (2.1): join with a code or QR → the group's lobby → scoring once the host starts.
            composable("join") {
                JoinScreen(
                    vm = appViewModel { c, _ -> JoinViewModel(c.profileRepository, c.liveGroupRepository, c.roundRepository, c.equipmentRepository) },
                    onBack = { nav.popBackStack() },
                    onJoined = { id -> nav.navigate("lobby/$id") { popUpTo("home") } },
                )
            }
            composable(
                "lobby/{groupId}",
                arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
            ) {
                LobbyScreen(
                    vm = appViewModel { c, saved -> LobbyViewModel(c.liveGroupRepository, c.roundRepository, saved, c.archerNamesStore) },
                    onBack = { nav.popBackStack() },
                    onStarted = { id -> nav.navigate(scoringRoute(id)) { popUpTo("home") } },
                    onGone = { nav.popBackStack("home", inclusive = false) },
                )
            }
            composable("roundType") {
                RoundTypeScreen(
                    onBack = { nav.popBackStack() },
                    onChoose = { type -> nav.navigate("newRound/${type.name}") },
                )
            }
            // Finished rounds only; each opens its scorecard.
            composable("history") {
                HistoryScreen(
                    vm = appViewModel { c, _ -> HistoryViewModel(c.roundRepository, c.accountRepository, c.roundSyncer, c.accountStore, c.equipmentRepository) },
                    onBack = { nav.popBackStack() },
                    onOpenRound = { r ->
                        nav.navigate(if (r.status == RoundStatus.COMPLETED) scorecardRoute(r.id) else scoringRoute(r.id))
                    },
                )
            }
            // Personal bests, trends and seasons; each round opens its scorecard.
            composable("stats") {
                StatsScreen(
                    vm = appViewModel { c, _ -> StatsViewModel(c.roundRepository, c.handicapRepository, c.profileRepository, c.statsFilterStore, c.compareRepository, c.equipmentRepository) },
                    onBack = { nav.popBackStack() },
                    onOpenRound = { id -> nav.navigate(scorecardRoute(id)) },
                )
            }
            composable("profile") {
                ProfileScreen(
                    vm = appViewModel { c, _ -> ProfileViewModel(c.profileRepository, c.accountRepository) },
                    onBack = { nav.popBackStack() },
                    onAccount = { nav.navigate("account") },
                )
            }
            composable("account") {
                AccountScreen(
                    vm = appViewModel { c, _ -> AccountViewModel(c.accountRepository, c.profileRepository) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(
                "newRound/{roundType}",
                arguments = listOf(navArgument("roundType") { type = NavType.StringType }),
            ) { entry ->
                val roundType = entry.arguments?.getString("roundType")
                    ?.let { name -> RoundType.entries.firstOrNull { it.name == name } } ?: RoundType.BIG_GAME
                NewRoundScreen(
                    vm = appViewModel { c, _ -> NewRoundViewModel(c.profileRepository, c.roundRepository, c.locationRepository, roundType, c.accountStore, c.liveGroupRepository, c.equipmentRepository) },
                    roundType = roundType,
                    onBack = { nav.popBackStack() },
                    onEditProfile = { nav.navigate("profile") },
                    onSignIn = { nav.navigate("account") },
                    onStarted = { id ->
                        nav.navigate(scoringRoute(id)) { popUpTo("home") }
                    },
                    onLive = { groupId -> nav.navigate("lobby/$groupId") { popUpTo("home") } },
                )
            }
            composable(
                ROUTE_SCORING,
                arguments = listOf(
                    navArgument("roundId") { type = NavType.StringType },
                    navArgument(ScoringViewModel.ARG_START_TARGET) { type = NavType.IntType; defaultValue = 0 },
                ),
            ) { entry ->
                val roundId = entry.arguments?.getString("roundId").orEmpty()
                ScoringScreen(
                    vm = appViewModel { c, saved -> ScoringViewModel(c.roundRepository, saved, c.liveGroupRepository, c.scoringOptionsStore, c.archerNamesStore) },
                    locationVm = appViewModel { c, saved -> RoundLocationViewModel(c.locationRepository, c.accountRepository, saved, c.locationPageRepository) },
                    onBack = { nav.popBackStack() },
                    // Finishing shows the scorecard; back from there goes home.
                    onFinished = { nav.navigate(scorecardRoute(roundId)) { popUpTo("home") } },
                    onPickLocation = { nav.navigate("pickLocation/$roundId") },
                    // In a group, the archer being scored now.
                    onEditDetails = { id -> nav.navigate("editRound/$id") },
                    onLobby = { groupId -> nav.navigate("lobby/$groupId") { popUpTo("home") } },
                )
            }
            composable(
                ROUTE_SCORECARD,
                arguments = listOf(navArgument("roundId") { type = NavType.StringType }),
            ) { entry ->
                val roundId = entry.arguments?.getString("roundId").orEmpty()
                ScorecardScreen(
                    vm = appViewModel { c, saved -> ScorecardViewModel(c.roundRepository, saved, c.handicapRepository, c.friendsRepository, c.archerNamesStore, c.equipmentRepository) },
                    locationVm = appViewModel { c, saved -> RoundLocationViewModel(c.locationRepository, c.accountRepository, saved, c.locationPageRepository) },
                    onBack = { nav.popBackStack() },
                    onEdit = { targetNo -> nav.navigate(scoringRoute(roundId, targetNo)) },
                    onPickLocation = { nav.navigate("pickLocation/$roundId") },
                    onEditDetails = { nav.navigate("editRound/$roundId") },
                    onOpenMember = { id -> nav.navigate(scorecardRoute(id)) },
                )
            }
        }
    }
}
