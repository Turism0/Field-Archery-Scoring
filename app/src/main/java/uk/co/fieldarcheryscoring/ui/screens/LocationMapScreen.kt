package uk.co.fieldarcheryscoring.ui.screens

import uk.co.fieldarcheryscoring.domain.NearbyLocation
import uk.co.fieldarcheryscoring.domain.LocationMatch
import uk.co.fieldarcheryscoring.domain.PlaceMatch
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import android.view.MotionEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ListItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.infowindow.InfoWindow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.DrawableCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import uk.co.fieldarcheryscoring.data.MapLocation
import uk.co.fieldarcheryscoring.ui.Load
import uk.co.fieldarcheryscoring.ui.LocationMapViewModel

/**
 * Map of shoot locations (OpenStreetMap). Locations you've shot at are in the primary colour, others grey;
 * your private ones are included. Tap a pin for its name, tap the name for the location page.
 * Name-only locations (3.0, no map pin) are listed from the "No map pin" button. Place mode puts one on the map.
 * 3.2.14: your own position shows on the map (once location is allowed), with a "Me" button to go to it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationMapScreen(
    vm: LocationMapViewModel,
    onBack: () -> Unit,
    onProfile: () -> Unit,
    onOpenLocation: (MapLocation) -> Unit,
    /** Choosing a location for a round: tapping a pin's pop-up picks it instead of opening its page. */
    pickMode: Boolean = false,
    /** Pick mode: the round being given a location (tap the map to name a new one there). */
    roundId: String? = null,
    /** Pick mode: called after a new location has been named and given to the round. */
    onPicked: () -> Unit = {},
    /** Place mode (3.0): the name-only location to put on the map where the archer taps. */
    placeId: String? = null,
    placeName: String? = null,
    /** Place mode: called once it's on the map. */
    onPlaced: () -> Unit = {},
    /** 3.2.14: place mode moves a location that's already on the map (Admins and the Owner). */
    move: Boolean = false,
    /** 3.2.45 (Pete): move a championship year's venue pin (NATIONALS or 3DS, and the year) where the archer taps. */
    venueChamps: String? = null,
    venueYear: Int? = null,
    /** 3.2.48 (Pete): from a championship venue pin's sheet – one of your scorecards there, and the championship results. */
    onOpenScorecard: (roundId: String) -> Unit = {},
    onChampResults: (champs: String) -> Unit = {},
) {
    val movingVenue = venueChamps != null && venueYear != null
    val venueTitle = if (movingVenue) "${uk.co.fieldarcheryscoring.data.Championships.champsName(venueChamps)} $venueYear" else null
    /** Putting something where the archer taps: a name-only location, a location being moved, or a venue pin. */
    val placingOne = placeId != null || movingVenue
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    val locations by vm.locations.collectAsStateWithLifecycle()
    val taken by vm.taken.collectAsStateWithLifecycle()
    val similar by vm.similar.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val allNamed by vm.named.collectAsStateWithLifecycle()
    // 3.2.42 (Pete): the championships have no fixed place, so they're never in the "No map pin" list (nobody can put
    // them on the map); when choosing a location for a round they're offered on their own, above it.
    val named = allNamed.filter { it.championship == null }
    val champLocations = if (pickMode) allNamed.filter { it.championship != null } else emptyList()
    var showNamed by remember { mutableStateOf(false) }
    // 3.2.46 (Pete): which pins show – shoot locations (on by default), and each championship's venues (off by default).
    var showShoot by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var showNationals by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var show3ds by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    /** 3.2.33: the list of your private locations with a similar public one, when there's more than one. */
    var showCheck by remember { mutableStateOf(false) }
    var newAt by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    /** "New location" tapped: the next tap on the map is where it goes. */
    var placing by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }

    LaunchedEffect(signedIn) { if (signedIn) vm.load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (movingVenue) "Move the venue pin" else if (placeId != null) (if (move) "Move it on the map" else "Put it on the map") else if (pickMode) "Choose the shoot location" else "Shoot locations") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = { uk.co.fieldarcheryscoring.ui.components.HelpAction("map") },   // 3.2.56
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!pickMode && !placingOne && signedIn && !placing && locations is Load.Ready) {
                ExtendedFloatingActionButton(
                    onClick = { placing = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New location") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                !signedIn -> Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Sign in to see shoot locations", style = MaterialTheme.typography.headlineSmall)
                    Button(onClick = onProfile) { Text("Sign in") }
                }
                else -> when (val l = locations) {
                    Load.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    is Load.Failed -> Card(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(l.message, color = MaterialTheme.colorScheme.onErrorContainer)
                            FilledTonalButton(onClick = { vm.load() }) { Text("Try again") }
                        }
                    }
                    is Load.Ready -> {
                        val filtering = !pickMode && !placingOne && !placing
                        // 3.2.31: others' private locations (Owner only) can't be picked for a round. 3.2.45: nor
                        // championship venue pins (the championships are offered in their own list). 3.2.46: the filter.
                        val shown = when {
                            pickMode -> l.value.filter { !it.othersPrivate && it.venueYear == null }
                            movingVenue -> l.value
                            else -> l.value.filter {
                                when {
                                    it.venueYear == null -> showShoot
                                    it.championship == "3DS" -> show3ds
                                    else -> showNationals
                                }
                            }
                        }
                        LocationMap(
                            // 3.2.48: a championship venue pin opens that year's shoot in brief (not straight to its page).
                            shown, { loc -> if (loc.venueYear != null && !pickMode) vm.openVenue(loc) else onOpenLocation(loc) }, pickMode,
                            onMapTap = if ((pickMode && roundId != null) || placing || placingOne) { lat, lon -> newAt = lat to lon } else null,
                        )
                        if (filtering) {
                            androidx.compose.foundation.layout.Row(
                                Modifier.align(Alignment.TopStart).padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MapFilterChip("Shoot locations", showShoot) { showShoot = it }
                                MapFilterChip("Nationals", showNationals) { showNationals = it }
                                MapFilterChip("3Ds", show3ds) { show3ds = it }
                            }
                        }
                        if (placingOne) {
                            Surface(
                                Modifier.align(Alignment.TopCenter).padding(12.dp),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shadowElevation = 2.dp,
                            ) {
                                Text("Tap the map where ${venueTitle ?: placeName ?: "the shoot"} ${if (move || movingVenue) "really " else ""}is.", style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                            }
                        } else if ((named.isNotEmpty() || champLocations.isNotEmpty()) && !placing) {
                            // Name-only locations aren't on the map: a button lists them (3.2.42: and the championships).
                            FilledTonalButton(
                                onClick = { showNamed = true },
                                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).padding(bottom = if (pickMode) 0.dp else 72.dp),
                            ) { Text(if (champLocations.isNotEmpty()) "Championships & no map pin" else "No map pin (${named.size})") }
                        }
                        Legend(
                            Modifier.align(Alignment.BottomStart).padding(12.dp),
                            shot = shown.count { it.myRounds > 0 && !it.isPrivate && it.venueYear == null },
                            total = shown.count { !it.isPrivate && it.venueYear == null },
                            venues = shown.count { it.venueYear != null },
                            myPrivate = shown.count { it.isPrivate && !it.othersPrivate },   // 3.2.39
                            othersPrivate = shown.count { it.othersPrivate },
                        )
                        // 3.2.33 (Pete): your private locations that have a similar public one (the Locations tile badge).
                        val toCheck = (l.value + named).filter { it.checkSimilar }.distinctBy { it.id }
                        if (toCheck.isNotEmpty() && !pickMode && !placing && !placingOne) {
                            Surface(
                                Modifier.align(Alignment.TopCenter).padding(12.dp).padding(top = 48.dp),   // 3.2.46: below the filter
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shadowElevation = 2.dp,
                            ) {
                                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (toCheck.size == 1) "Your private location ${toCheck[0].name} has a similar public one."
                                        else "${toCheck.size} of your private locations have a similar public one.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    TextButton(onClick = { if (toCheck.size == 1) onOpenLocation(toCheck[0]) else showCheck = true }) { Text("Check") }
                                }
                            }
                        }
                        if (showCheck) {
                            ModalBottomSheet(onDismissRequest = { showCheck = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Similar public locations", style = MaterialTheme.typography.headlineSmall)
                                    Text("These private locations of yours have a public location that looks like the same place. Open one to merge it, or say it's a different place.",
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    toCheck.forEach { loc ->
                                        ListItem(
                                            headlineContent = { Text(loc.name) },
                                            modifier = Modifier.clickable { showCheck = false; onOpenLocation(loc) },
                                        )
                                        HorizontalDivider()
                                    }
                                }
                            }
                        }
                        if (placing) {
                            Surface(
                                Modifier.align(Alignment.TopCenter).padding(12.dp),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shadowElevation = 2.dp,
                            ) {
                                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Tap the map where the new location is.", style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f, fill = false))
                                    TextButton(onClick = { placing = false }) { Text("Cancel") }
                                }
                            }
                        }
                        if (pickMode) {
                            Surface(
                                Modifier.align(Alignment.TopCenter).padding(12.dp),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shadowElevation = 2.dp,
                            ) {
                                Text(
                                    "Tap a pin, then its name, to use it. Or tap the map where the shoot is to name a new location.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNamed) {
        ModalBottomSheet(onDismissRequest = { showNamed = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (champLocations.isNotEmpty()) {
                    Text("Championships", style = MaterialTheme.typography.headlineSmall)
                    Text("Held somewhere different each year: the year comes from the round's date.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    champLocations.forEach { loc ->
                        ListItem(
                            headlineContent = { Text(loc.name) },
                            supportingContent = { Text((if (loc.myRounds > 0) "You: ${loc.myRounds}" else "Not shot") + " · everyone: ${loc.rounds}") },
                            modifier = Modifier.clickable { showNamed = false; onOpenLocation(loc) },
                        )
                        HorizontalDivider()
                    }
                }
                if (named.isNotEmpty()) Text("No map pin", style = MaterialTheme.typography.headlineSmall)
                if (named.isNotEmpty()) Text(
                    "Shoots known by name only." + if (pickMode) " Tap one to use it for this round." else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(named, key = { it.id }) { loc ->
                        ListItem(
                            headlineContent = { Text(loc.name + if (loc.isPrivate) " (private)" else "") },
                            supportingContent = {
                                Text((if (loc.myRounds > 0) "You: ${loc.myRounds}" else "Not shot") + if (loc.isPrivate) "" else " · everyone: ${loc.rounds}")
                            },
                            modifier = Modifier.clickable { showNamed = false; onOpenLocation(loc) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    vm.venue.collectAsStateWithLifecycle().value?.let { v ->
        VenueSheet(
            v, onDismiss = vm::closeVenue,
            onPage = { vm.closeVenue(); onOpenLocation(v.location) },
            onScorecard = { id -> vm.closeVenue(); onOpenScorecard(id) },
            onResults = { vm.closeVenue(); v.location.championship?.let(onChampResults) },
        )
    }

    val point = newAt
    if (point != null && movingVenue) {
        AlertDialog(
            onDismissRequest = { newAt = null },
            title = { Text("Move it here?") },
            text = { Text("Move the pin for $venueTitle to the point you tapped?") },
            confirmButton = {
                TextButton(onClick = { vm.moveVenuePin(venueChamps, venueYear, point.first, point.second) { newAt = null; onPlaced() } }) {
                    Text("Move it here")
                }
            },
            dismissButton = { TextButton(onClick = { newAt = null }) { Text("Cancel") } },
        )
    } else if (point != null && placeId != null) {
        AlertDialog(
            onDismissRequest = { newAt = null },
            title = { Text(if (move) "Move it here?" else "Put it on the map") },
            text = {
                Text(
                    if (move) "Move ${placeName ?: "this location"} to the point you tapped? Phones scoring there from now on are " +
                        "matched to the new place; rounds already there keep it."
                    else "Put ${placeName ?: "this location"} at the point you tapped? From then on it's on the map and phones scoring " +
                        "there are matched to it. An Admin can move it later.",
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.place(placeId, point.first, point.second, move) { newAt = null; onPlaced() } }) {
                    Text(if (move) "Move it here" else "Put it here")
                }
            },
            dismissButton = { TextButton(onClick = { newAt = null }) { Text("Cancel") } },
        )
    } else if (point != null && roundId != null) {
        NewLocationDialog(
            taken = taken?.name,
            onDismiss = { newAt = null; vm.clearTaken() },
            onSave = { name, private -> vm.createAt(roundId, name, point.first, point.second, private) { newAt = null; onPicked() } },
            onUseExisting = { taken?.let { t -> vm.chooseExisting(roundId, t) { newAt = null; vm.clearTaken(); onPicked() } } },
            similar = similar,
            onUseMatch = { m -> vm.chooseExisting(roundId, NearbyLocation(m.id, m.name, m.distanceMetres ?: -1)) { newAt = null; vm.clearTaken(); onPicked() } },
            onAnyway = { name, private -> vm.createAt(roundId, name, point.first, point.second, private, check = false) { newAt = null; onPicked() } },
        )
    } else if (point != null && placing) {
        // Not for a round: just add the location (a name already used comes back as a message).
        NewLocationDialog(
            taken = null,
            onDismiss = { newAt = null; placing = false; vm.clearTaken() },
            onSave = { name, private -> vm.createNew(name, point.first, point.second, private) { newAt = null; placing = false } },
            onUseExisting = {},
            forRound = false,
            similar = similar,
            onAnyway = { name, private -> vm.createNew(name, point.first, point.second, private, check = false) { newAt = null; placing = false } },
        )
    }
}

/** 3.2.48 (Pete): a championship venue pin – that year's shoot in brief, your scorecards there, and links on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VenueSheet(
    v: LocationMapViewModel.VenueInfo,
    onDismiss: () -> Unit,
    onPage: () -> Unit,
    onScorecard: (String) -> Unit,
    onResults: () -> Unit,
) {
    val year = v.location.venueYear
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(v.location.name, style = MaterialTheme.typography.headlineSmall)
            val s = (v.summary as? Load.Ready)?.value
            Text((s?.venueName ?: v.location.venueName)?.let { "Held at $it" } ?: "Venue not named yet",
                style = MaterialTheme.typography.bodyLarge)
            when (val sum = v.summary) {
                Load.Loading -> CircularProgressIndicator(Modifier.size(24.dp))
                is Load.Failed -> Text(sum.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                is Load.Ready -> {
                    val r = sum.value
                    Text("Published results", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (r.entries == null) "None loaded for $year."
                        else "${r.entries} entries in ${r.classes} classes" + if (r.resultsStatus == "PLACINGS") " (placings only)" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text("Scored in this app", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (r.rounds == 0) "No rounds yet."
                        else "${r.rounds} round${if (r.rounds == 1) "" else "s"} by ${r.archers} archer${if (r.archers == 1) "" else "s"}" +
                            (r.perTarget?.let { " · average ${String.format(java.util.Locale.UK, "%.1f", it)} a target" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (v.mine.isNotEmpty()) {
                Text("Your scorecards", style = MaterialTheme.typography.titleSmall)
                v.mine.forEach { r ->
                    ListItem(
                        headlineContent = { Text("${r.totalPoints} points · ${r.targetCount} targets") },
                        supportingContent = { Text(r.shootDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.UK))) },
                        modifier = Modifier.clickable { onScorecard(r.id) },
                    )
                }
            }
            FilledTonalButton(onClick = onPage) { Text(if (v.mine.isNotEmpty()) "Your stats and scorecards for $year" else "Scorecards and stats for $year") }
            TextButton(onClick = onResults) { Text("Championship results") }
        }
    }
}

/** Name a new location at the point tapped on the map. */
@Composable
private fun NewLocationDialog(
    taken: String?,
    onDismiss: () -> Unit,
    onSave: (name: String, private: Boolean) -> Unit,
    onUseExisting: () -> Unit,
    forRound: Boolean = true,
    /** 3.2.25: locations that might be this one; [onUseMatch] (for a round) or [onAnyway] ("It's a new place"). */
    similar: List<PlaceMatch>? = null,
    onUseMatch: ((PlaceMatch) -> Unit)? = null,
    onAnyway: (name: String, private: Boolean) -> Unit = { _, _ -> },
) {
    var name by remember { mutableStateOf("") }
    var private by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New shoot location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (forRound) "Name the location at the point you tapped. It's used for this round."
                    else "Name the location at the point you tapped.",
                    style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Club or ground name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Private", style = MaterialTheme.typography.bodyLarge)
                        Text("Other archers can't see it", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = private, onCheckedChange = { private = it })
                }
                if (taken != null) {
                    Text("There's already a location called \"$taken\".", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onUseExisting) { Text("Use $taken") }
                }
                if (!similar.isNullOrEmpty()) {
                    Text(if (forRound) "Is it one of these? They're already known." else "These are already known. Is it one of them?",
                        style = MaterialTheme.typography.titleSmall)
                    similar.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(m.name, style = MaterialTheme.typography.bodyLarge)
                                Text(LocationMatch.why(m), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (onUseMatch != null) TextButton(onClick = { onUseMatch(m) }) { Text("Use") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!similar.isNullOrEmpty()) {
                TextButton(onClick = { onAnyway(name, private) }, enabled = name.trim().length >= 2) { Text("It's a new place") }
            } else {
                TextButton(onClick = { onSave(name, private) }, enabled = name.trim().length >= 2) { Text("Save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun LocationMap(
    locations: List<MapLocation>,
    onOpenLocation: (MapLocation) -> Unit,
    pickMode: Boolean,
    onMapTap: ((lat: Double, lon: Double) -> Unit)? = null,
) {
    val currentOnMapTap by rememberUpdatedState(onMapTap)
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val shotColour = MaterialTheme.colorScheme.primary.toArgb()
    val otherColour = Color(0xFF8A8A8A).toArgb()
    val othersPrivateColour = OthersPrivateColour.toArgb()
    val myPrivateColour = MyPrivateColour.toArgb()
    val venueColour = VenueColour.toArgb()   // 3.2.45
    val fitted = remember { booleanArrayOf(false) }   // zoom to the pins once, not on every update
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
            minZoomLevel = 4.0
            controller.setZoom(6.0)
            controller.setCenter(GeoPoint(54.0, -2.5))   // Great Britain until the pins are placed
            // Taps on the map itself (pins get theirs first): close any pop-up; in pick mode, name a new location there.
            overlays.add(0, MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    InfoWindow.closeAllInfoWindowsOn(this@apply)
                    val tap = currentOnMapTap ?: return false
                    tap(p.latitude, p.longitude)
                    return true
                }

                override fun longPressHelper(p: GeoPoint): Boolean = false
            }))
        }
    }

    // 3.2.14 (Pete): where you are, as osmdroid's person icon with how accurate it is. Only drawn on this map; the
    // position isn't stored or sent anywhere.
    var canLocate by remember { mutableStateOf(locationAllowed(context)) }
    var goToMe by remember { mutableStateOf(false) }
    val me = remember { MyLocationNewOverlay(GpsMyLocationProvider(context), mapView).apply { isDrawAccuracyEnabled = true } }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        canLocate = result.values.any { it }
        if (canLocate) goToMe = true
    }
    LaunchedEffect(canLocate) {
        if (canLocate) {
            if (me !in mapView.overlays) mapView.overlays.add(me)
            me.enableMyLocation()
            mapView.invalidate()
        }
    }
    LaunchedEffect(goToMe) {
        if (!goToMe) return@LaunchedEffect
        goToMe = false
        val centre = {
            me.myLocation?.let { at ->
                if (mapView.zoomLevelDouble < 14.0) mapView.controller.setZoom(14.0)
                mapView.controller.animateTo(at)
            }
        }
        if (me.myLocation != null) centre() else me.runOnFirstFix { mapView.post { centre() } }
    }

    // osmdroid needs its own resume / pause.
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    mapView.onResume()
                    canLocate = locationAllowed(context)
                    if (canLocate) me.enableMyLocation()
                }
                Lifecycle.Event.ON_PAUSE -> { me.disableMyLocation(); mapView.onPause() }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            me.disableMyLocation()
            mapView.onDetach()
        }
    }

    Box(Modifier.fillMaxSize()) {
    AndroidView(
        factory = { mapView },
        modifier = Modifier.fillMaxSize(),
        update = { map ->
            map.overlays.removeAll { it is Marker }
            locations.forEach { loc ->
                val lat = loc.latitude ?: return@forEach   // only pinned locations come here
                val lon = loc.longitude ?: return@forEach
                val marker = Marker(map).apply {
                    position = GeoPoint(lat, lon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = tinted(icon, when {
                        loc.venueYear != null -> venueColour   // 3.2.45: a championship year's venue
                        loc.othersPrivate -> othersPrivateColour
                        loc.isPrivate -> myPrivateColour   // 3.2.39 (Pete): your own private locations in their own colour
                        loc.myRounds > 0 -> shotColour
                        else -> otherColour
                    })
                    title = loc.name + when {
                        loc.othersPrivate -> " (${loc.createdBy?.let { "$it's" } ?: "someone's"} private location)"
                        loc.isPrivate -> " (private)"
                        else -> ""
                    }
                    snippet = if (loc.venueYear != null) (loc.venueName?.let { "Championship venue: $it" } ?: "Championship venue, not named yet") else buildString {
                        append(if (loc.myRounds > 0) "You: ${loc.myRounds} round${if (loc.myRounds == 1) "" else "s"}" else "Not shot here yet")
                        if (!loc.isPrivate) append(" · everyone: ${loc.rounds}")
                        // 3.2.41 (Pete): Admins and the Owner see who named a public location (the server only sends it to them).
                        if (!loc.isPrivate) loc.createdBy?.let { append(" · named by $it") }
                    }
                    subDescription = if (pickMode) "Tap here to use this location" else if (loc.venueYear != null) "Tap here for ${loc.venueYear}'s scorecards and stats" else "Tap here for scorecards and stats"
                    setOnMarkerClickListener { m, _ ->
                        if (m.isInfoWindowShown) {
                            m.closeInfoWindow()
                            onOpenLocation(loc)
                        } else {
                            m.showInfoWindow()
                            // osmdroid shares one pop-up between all pins and its own touch handler just closes it,
                            // so point the pop-up at this location each time it opens: a tap on it opens the page.
                            m.infoWindow?.view?.setOnTouchListener { v, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    v.performClick()
                                    m.closeInfoWindow()
                                    onOpenLocation(loc)
                                }
                                true
                            }
                        }
                        true
                    }
                }
                map.overlays.add(marker)
            }
            // First time: zoom to fit the pins (shot-at ones if there are any).
            val pinned = locations.filter { it.hasPin }
            if (!fitted[0] && pinned.isNotEmpty()) {
                val focus = pinned.filter { it.myRounds > 0 }.ifEmpty { pinned }
                if (focus.size == 1) {
                    map.controller.setZoom(12.0)
                    map.controller.setCenter(GeoPoint(focus[0].latitude!!, focus[0].longitude!!))
                } else {
                    val box = BoundingBox.fromGeoPoints(focus.map { GeoPoint(it.latitude!!, it.longitude!!) })
                    map.post { map.zoomToBoundingBox(box.increaseByScale(1.3f), false, 64) }
                }
                fitted[0] = true
            }
            map.invalidate()
        },
    )
        FilledTonalButton(
            onClick = {
                if (canLocate) goToMe = true
                else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).padding(top = 48.dp),
        ) { Text("Me") }
    }
}

private fun locationAllowed(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** osmdroid's own pin, recoloured. */
private fun tinted(pin: Drawable?, colour: Int): Drawable? =
    pin?.constantState?.newDrawable()?.mutate()?.let { d -> DrawableCompat.wrap(d).also { DrawableCompat.setTint(it, colour) } }

@Composable
private fun Legend(modifier: Modifier, shot: Int, total: Int, othersPrivate: Int = 0, myPrivate: Int = 0, venues: Int = 0) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (total > 0 || venues == 0) {   // 3.2.46: not when only championship venues are shown
                LegendRow(MaterialTheme.colorScheme.primary, "Shot here ($shot)")
                LegendRow(Color(0xFF8A8A8A), "Not yet (${total - shot})")
            }
            if (myPrivate > 0) LegendRow(MyPrivateColour, "Your private ($myPrivate)")
            // 3.2.31 (Pete): the Owner sees other archers' private locations in their own colour.
            if (othersPrivate > 0) LegendRow(OthersPrivateColour, "Others' private ($othersPrivate)")
            if (venues > 0) LegendRow(VenueColour, "Championship venues ($venues)")   // 3.2.45
            Text("© OpenStreetMap contributors", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 3.2.46: one of the map's filters (shoot locations, Nationals, 3Ds). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapFilterChip(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.material3.FilterChip(
        selected = on,
        onClick = { onChange(!on) },
        label = { Text(label) },
        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
private fun LegendRow(colour: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = CircleShape, color = colour, modifier = Modifier.size(12.dp)) {}
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

/** 3.2.31: other archers' private locations on the Owner's map (purple, unlike the green / grey of the others). */
private val OthersPrivateColour = Color(0xFF7B4FA0)
/** 3.2.39 (Pete): your own private locations (amber). */
private val MyPrivateColour = Color(0xFFE09B2D)
/** 3.2.45 (Pete): a championship year's venue (red). */
private val VenueColour = Color(0xFFC62828)
