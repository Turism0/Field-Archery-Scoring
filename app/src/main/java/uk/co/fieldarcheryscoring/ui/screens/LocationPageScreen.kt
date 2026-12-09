package uk.co.fieldarcheryscoring.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import uk.co.fieldarcheryscoring.ui.ClassChoice
import uk.co.fieldarcheryscoring.ui.components.FilterMenuChip
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uk.co.fieldarcheryscoring.data.BowStyleStats
import uk.co.fieldarcheryscoring.data.FriendRoundSummary
import uk.co.fieldarcheryscoring.data.LocationFriend
import uk.co.fieldarcheryscoring.domain.BowStyle
import uk.co.fieldarcheryscoring.domain.AgeGroup
import uk.co.fieldarcheryscoring.domain.ArcherClass
import uk.co.fieldarcheryscoring.domain.HandicapModel
import uk.co.fieldarcheryscoring.domain.RoundType
import uk.co.fieldarcheryscoring.ui.Load
import uk.co.fieldarcheryscoring.ui.LocationPageViewModel
import uk.co.fieldarcheryscoring.ui.components.UkDateLong
import java.util.Locale

/**
 * A shoot location: your scorecards there, friends' scorecards and stats there, and everyone's stats per
 * bow style. Private locations only show your own rounds. Pull down to refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationPageScreen(
    vm: LocationPageViewModel,
    onBack: () -> Unit,
    onOpenMyRound: (roundId: String) -> Unit,
    onOpenFriendRound: (friend: LocationFriend, round: FriendRoundSummary) -> Unit,
    /** 3.0: put this name-only location on the map (its creator or an Admin). */
    onPlace: (id: String, name: String) -> Unit = { _, _ -> },
    /** 3.2.14: move it on the map (Admins and the Owner). */
    onMove: (id: String, name: String) -> Unit = { _, _ -> },
    /** 3.2.45: move a championship year's venue pin. */
    onMoveVenuePin: (champs: String, year: Int) -> Unit = { _, _ -> },
) {
    val page by vm.page.collectAsStateWithLifecycle()
    val handicap by vm.handicapModel.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val champYear by vm.year.collectAsStateWithLifecycle()   // 3.2.42
    var venueFor by remember { mutableStateOf<ChampYearEdit?>(null) }
    var removeYear by remember { mutableStateOf<ChampYearEdit?>(null) }   // 3.2.52
    val askPrivate by vm.askPrivate.collectAsStateWithLifecycle()
    val askDelete by vm.askDelete.collectAsStateWithLifecycle()
    val mergeTargets by vm.mergeTargets.collectAsStateWithLifecycle()
    val mergeInto by vm.mergeInto.collectAsStateWithLifecycle()
    val privacyBusy by vm.privacyBusy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    // 3.2.16: deleting it (the archer who named it, or the Owner).
    askDelete?.let { warning ->
        AlertDialog(
            onDismissRequest = { if (!privacyBusy) vm.cancelDelete() },
            title = { Text("Delete this location?") },
            text = { Text(warning) },
            confirmButton = {
                TextButton(onClick = { vm.delete(onDeleted = onBack) }, enabled = !privacyBusy) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { vm.cancelDelete() }, enabled = !privacyBusy) { Text("Cancel") } },
        )
    }

    // 3.2.32 (Pete): merging your private location into a similar public one.
    mergeInto?.let { m ->
        AlertDialog(
            onDismissRequest = { if (!privacyBusy) vm.cancelMerge() },
            title = { Text("Merge into ${m.name}?") },
            text = {
                Text("Your private location goes, and your rounds there move to ${m.name} (a public location, on the map). " +
                    "It can't be undone.")
            },
            confirmButton = { TextButton(onClick = { vm.merge() }, enabled = !privacyBusy) { Text("Merge") } },
            dismissButton = { TextButton(onClick = { vm.cancelMerge() }, enabled = !privacyBusy) { Text("Cancel") } },
        )
    } ?: mergeTargets?.let { list ->
        AlertDialog(
            onDismissRequest = { vm.cancelMerge() },
            title = { Text("Merge into a public location") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (list.isEmpty()) {
                        Text("There's no public location with the same or a similar name, or nearby, to merge it into.")
                    } else {
                        Text("Public locations like this one. Pick the one it really is:", style = MaterialTheme.typography.bodyMedium)
                        list.forEach { m ->
                            Column(Modifier.fillMaxWidth().clickable { vm.pickMerge(m) }.padding(vertical = 6.dp)) {
                                Text(m.name, style = MaterialTheme.typography.titleSmall)
                                Text(uk.co.fieldarcheryscoring.domain.LocationMatch.why(m), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.cancelMerge() }) { Text("Cancel") } },
        )
    }

    // 3.2.12: making it private when other archers have shot here.
    askPrivate?.let { warning ->
        AlertDialog(
            onDismissRequest = { if (!privacyBusy) vm.cancelPrivate() },
            title = { Text("Make it private?") },
            text = { Text(warning) },
            confirmButton = {
                TextButton(onClick = { vm.changePrivate(makePrivate = true, confirm = true) }, enabled = !privacyBusy) {
                    Text("Make private", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { vm.cancelPrivate() }, enabled = !privacyBusy) { Text("Cancel") } },
        )
    }
    // Class filter for the all-archer table (2.4): "G-ADULT", "L-JUNIOR" … or "" for all classes.
    var classKey by rememberSaveable { mutableStateOf("") }
    val title = (page as? Load.Ready)?.value?.location?.name ?: "Shoot location"
    // Back from putting it on the map: reload so the page shows it has a pin.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val placing = remember { booleanArrayOf(false) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && placing[0]) { placing[0] = false; vm.load() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    venueFor?.let { edit ->
        VenueDialog(edit, choices = remember { vm.venueChoices() }, onDismiss = { venueFor = null },
            onSave = { y, id, name -> vm.setVenue(y, id, name); venueFor = null },
            onRemoveYear = { removeYear = edit; venueFor = null })
    }
    // 3.2.52 (Pete): take a year off the championship (e.g. added for a year there wasn't one).
    removeYear?.let { edit ->
        val champName = (page as? Load.Ready)?.value?.location?.name ?: "this championship"
        AlertDialog(
            onDismissRequest = { removeYear = null },
            title = { Text("Remove ${edit.year} from $champName?") },
            text = {
                Text(
                    "For a year with no championship. Its venue and map pin are removed" +
                        (if (edit.rounds > 0) ", and the ${edit.rounds} round${if (edit.rounds == 1) "" else "s"} here in ${edit.year} " +
                            "lose this location (their archers can choose another)" else "") + ". This can't be undone.",
                )
            },
            confirmButton = { TextButton(onClick = { edit.year?.let { vm.removeYear(it) }; removeYear = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removeYear = null }) { Text("Cancel") } },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = { uk.co.fieldarcheryscoring.ui.components.HelpAction("location") },   // 3.2.56
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.load(showSpinner = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            when (val p = page) {
                Load.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is Load.Failed -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.message, color = MaterialTheme.colorScheme.error)
                    FilledTonalButton(onClick = { vm.load() }) { Text("Try again") }
                }
                is Load.Ready -> {
                    val data = p.value
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // 3.2.33 (Pete): a similar public location exists for your private one: merge, or say it's different.
                        if (data.location.similarPublic.isNotEmpty()) {
                            item(key = "similar") {
                                SimilarPublicCard(
                                    data.location.similarPublic,
                                    busy = privacyBusy,
                                    onMerge = { m -> vm.pickMerge(m) },
                                    onNotSame = vm::notSame,
                                )
                            }
                        }
                        if (data.location.canChangePrivacy) {
                            // 3.2.12: you named it, so you can make it private or public.
                            item(key = "privacy") {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Private", style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                if (data.location.isPrivate) "Other archers can't see it. Turn off to share it: it goes on the map and other archers can be matched to it."
                                                else "You named this location, so you can make it private: other archers won't see it, e.g. your garden.",
                                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(checked = data.location.isPrivate, onCheckedChange = { vm.togglePrivate(it) }, enabled = !privacyBusy)
                                    }
                                    // 3.2.32 (Pete): a private location that's really a public one: merge it in.
                                    if (data.location.canMergeIntoPublic) {
                                        TextButton(onClick = { vm.startMerge() }, enabled = !privacyBusy,
                                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                                            Text("Merge into a public location")
                                        }
                                    }
                                }
                            }
                        } else if (data.location.isPrivate) {
                            item(key = "private") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    PrivateBadge()
                                    Text(if (data.location.othersPrivate) "${data.location.createdBy?.let { "$it's" } ?: "Someone else's"} private location: other archers can't see it." else "Other archers can't see this location.", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else if (data.location.createdBy != null) {
                            // 3.2.41 (Pete): Admins and the Owner see who named a public location (the server only sends it to them).
                            item(key = "namedBy") {
                                Text("Named by ${data.location.createdBy}", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        // 3.2.48 (Pete): Admins and the Owner can take ownership of someone else's public location.
                        if (data.location.canTakeOwnership) {
                            item(key = "takeOwnership") {
                                var ask by remember { mutableStateOf(false) }
                                OutlinedButton(onClick = { ask = true }, enabled = !privacyBusy) { Text("Take ownership") }
                                if (ask) AlertDialog(
                                    onDismissRequest = { ask = false },
                                    title = { Text("Take ownership?") },
                                    text = {
                                        Text("You become the archer who named ${data.location.name}, so you can put it on the map, make it " +
                                            "private or delete it. ${data.location.createdBy ?: "Whoever named it"} can't any more.")
                                    },
                                    confirmButton = { TextButton(onClick = { ask = false; vm.takeOwnership() }) { Text("Take ownership") } },
                                    dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } },
                                )
                            }
                        }

                        // 3.2.42 (Pete): a championship – held somewhere different each year.
                        if (data.location.championship != null) {
                            item(key = "championship") {
                                ChampionshipCard(
                                    years = data.location.years, year = champYear, canSetVenue = data.location.canSetVenue,
                                    onYear = vm::setYear,
                                    onMovePin = { y -> onMoveVenuePin(data.location.championship, y) },
                                    onEditVenue = { y -> venueFor = ChampYearEdit(y?.year, y?.venueLocationId, y?.venueName, y?.rounds ?: 0) },
                                )
                            }
                        }

                        if (!data.location.hasPin && data.location.championship == null) {
                            item(key = "noPin") {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("No map pin", style = MaterialTheme.typography.titleMedium)
                                        Text("This shoot is known by its name only, so it isn't on the map.",
                                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (data.location.canPlace) {
                                            FilledTonalButton(onClick = { placing[0] = true; onPlace(data.location.id, data.location.name) }) {
                                                Icon(Icons.Filled.LocationOn, contentDescription = null)
                                                Text("Put it on the map", Modifier.padding(start = 8.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (data.location.canMove) {
                            item(key = "move") {
                                OutlinedButton(onClick = { onMove(data.location.id, data.location.name) }) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = null)
                                    Text("Move it on the map (Admin)", Modifier.padding(start = 8.dp))
                                }
                            }
                        }

                        if (data.location.canDelete) {
                            item(key = "delete") {
                                TextButton(onClick = { vm.startDelete() }, enabled = !privacyBusy) {
                                    Text("Delete location", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        // ---- Yours ----
                        item(key = "mineHeader") { Header("Your scorecards here") }
                        if (data.myRounds.isEmpty()) {
                            item(key = "mineNone") { Muted("You haven't finished a round here yet.") }
                        } else {
                            item(key = "mineSummary") {
                                Muted(summary(data.myRounds.size, data.myRounds.maxOf { it.totalPoints }))
                            }
                            items(data.myRounds, key = { "me-" + it.roundId }) { r -> RoundRow(r) { onOpenMyRound(r.roundId) } }
                        }

                        if (!data.location.isPrivate) {
                            // ---- Friends ----
                            item(key = "friendsHeader") { Header("Friends here") }
                            if (data.friends.isEmpty()) {
                                item(key = "friendsNone") { Muted("None of your friends have finished a round here yet.") }
                            }
                            items(data.friends, key = { "f-" + it.archerId + it.roundType }) { f -> FriendCard(f) { r -> onOpenFriendRound(f, r) } }

                            // ---- Everyone ----
                            item(key = "allHeader") { Header("All archers, by bow style") }
                            // Class filter (2.4): the classes shot here, in the usual order.
                            val classes = data.bowClasses.mapNotNull { b -> b.ageGroup?.let { a -> b.archerClass?.let { ClassChoice(it, a) } } }
                                .distinct().sortedWith(compareBy({ it.ageGroup.ordinal }, { it.archerClass.ordinal }))
                            val chosen = classes.firstOrNull { "${it.archerClass.name}-${it.ageGroup.name}" == classKey }
                            if (classes.isNotEmpty()) {
                                item(key = "classFilter") {
                                    FilterMenuChip(
                                        title = "Class", anyLabel = "All classes", options = classes, selected = chosen,
                                        optionLabel = { it.label },
                                        onSelect = { c -> classKey = c?.let { "${it.archerClass.name}-${it.ageGroup.name}" } ?: "" },
                                    )
                                }
                            }
                            val shown = if (chosen == null) data.bowStyles
                            else data.bowClasses.filter { it.archerClass == chosen.archerClass && it.ageGroup == chosen.ageGroup }
                            if (shown.isEmpty()) {
                                item(key = "allNone") { Muted("No finished rounds here yet.") }
                            } else {
                                shown.groupBy { it.roundType }.forEach { (type, rows) ->
                                    item(key = "allTable-$type") {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (shown.any { it.roundType != type }) {
                                                Text(typeName(type), style = MaterialTheme.typography.labelLarge)
                                            }
                                            BowStyleTable(rows, if (type == "BIG_GAME") handicap else null)
                                        }
                                    }
                                }
                                item(key = "allNote") {
                                    Muted("Everyone's finished rounds here. Big Game average per animal is out of 24 (predator/prey counts as 2, " +
                                        "a fan as its animals); Woodsman is per target, out of 30. Avg 36 and Avg 40 are that " +
                                        "average over a whole 36- or 40-target round, so rounds of any length compare fairly." +
                                        (if (handicap != null) " × mult. is Avg 40 times the class multiplier for each bow (as in a handicap competition; " +
                                            (if (chosen == null) "each bow taken as Gents" else "for ${chosen.label}") +
                                            "), so bow styles compare directly; All bows is their average, by rounds." else ""))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun summary(rounds: Int, best: Int?) =
    "$rounds round${if (rounds == 1) "" else "s"}" + (best?.let { " · best $it" } ?: "")

@Composable
private fun RoundRow(r: FriendRoundSummary, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.shootDate.format(UkDateLong), style = MaterialTheme.typography.titleSmall)
                Text("${r.classLine} · ${r.targetsLine}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${r.totalPoints}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** Friend's summary here; tap to show their rounds, tap a round for their scorecard. */
@Composable
private fun FriendCard(f: LocationFriend, onOpenRound: (FriendRoundSummary) -> Unit) {
    var expanded by rememberSaveable(f.archerId + f.roundType) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        f.username + if (f.roundType == "WOODSMAN") " · Woodsman" else "",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        summary(f.rounds, f.bestTotal) +
                            (f.averagePerAnimal?.let {
                                " · avg ${String.format(Locale.UK, "%.1f", it)} per ${if (f.roundType == "WOODSMAN") "target" else "animal"}"
                            } ?: "") +
                            (if (f.average36 != null && f.average40 != null) " · avg 36 targets ${f.average36.toInt()}, 40 targets ${f.average40.toInt()}" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Hide rounds" else "Show rounds")
            }
            if (expanded) {
                f.roundsList.forEach { r ->
                    HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenRound(r) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(r.shootDate.format(UkDateLong), style = MaterialTheme.typography.bodyMedium)
                            Text("${r.classLine} · ${r.targetsLine}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${r.totalPoints}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun BowStyleTable(rows: List<BowStyleStats>, handicap: HandicapModel? = null) {
    // Each bow's 40-target average × its class multiplier (2.9; was handicap points out of 1000): for the class
    // filtered on, else taken as Gents.
    fun ul(b: BowStyleStats): Double? {
        val m = handicap ?: return null
        val bow = BowStyle.fromCode(b.bowStyle) ?: return null
        val avg = b.average40 ?: return null
        val archer = HandicapModel.Archer(bow, b.archerClass ?: ArcherClass.GENTS, b.ageGroup ?: AgeGroup.ADULT)
        return m.multiplier(archer)?.let { avg * it }
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                Cell("Bow", weight = 1.6f, header = true, start = true)
                Cell("Archers", header = true)
                Cell("Rounds", header = true)
                Cell("Best", header = true)
                // Average whole 36- and 40-target rounds (from the per-animal average), not raw round totals.
                Cell("Avg 36", header = true)
                Cell("Avg 40", header = true)
                Cell("Per animal", weight = 1.2f, header = true)
                if (handicap != null) Cell("× mult.", weight = 1.2f, header = true)
            }
            rows.forEach { b ->
                HorizontalDivider()
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cell(BowStyle.fromCode(b.bowStyle)?.displayName ?: b.bowStyle, weight = 1.6f, start = true)
                    Cell("${b.archers}")
                    Cell("${b.rounds}")
                    Cell(b.bestTotal?.toString() ?: "–")
                    Cell(b.average36?.let { String.format(Locale.UK, "%.0f", it) } ?: "–")
                    Cell(b.average40?.let { String.format(Locale.UK, "%.0f", it) } ?: "–")
                    Cell(b.averagePerAnimal?.let { String.format(Locale.UK, "%.1f", it) } ?: "–", weight = 1.2f)
                    if (handicap != null) Cell(ul(b)?.let { String.format(Locale.UK, "%.0f", it) } ?: "–", weight = 1.2f)
                }
            }
            // All bow styles together (Avg 40 × multiplier, weighted by rounds).
            val withUl = rows.mapNotNull { b -> ul(b)?.let { it to b.rounds } }
            if (handicap != null && withUl.size > 1) {
                HorizontalDivider()
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cell("All bows", weight = 1.6f, start = true)
                    Cell("${rows.sumOf { it.archers }}")
                    Cell("${rows.sumOf { it.rounds }}")
                    Cell(""); Cell(""); Cell(""); Cell("", weight = 1.2f)
                    Cell(String.format(Locale.UK, "%.0f", withUl.sumOf { it.first * it.second } / withUl.sumOf { it.second }), weight = 1.2f)
                }
            }
        }
    }
}

@Composable
private fun RowScope.Cell(text: String, weight: Float = 1f, header: Boolean = false, start: Boolean = false) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        style = if (header) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
        color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        textAlign = if (start) TextAlign.Start else TextAlign.End,
        maxLines = 2,
    )
}

private fun typeName(type: String): String = RoundType.entries.firstOrNull { it.name == type }?.displayName ?: type

/**
 * 3.2.33 (Pete): on your private location's page when a public location looks like the same place: merge into it (the
 * same confirm as "Merge into a public location"), or say it's a different place so it isn't suggested again.
 */
@Composable
private fun SimilarPublicCard(
    matches: List<uk.co.fieldarcheryscoring.domain.PlaceMatch>,
    busy: Boolean,
    onMerge: (uk.co.fieldarcheryscoring.domain.PlaceMatch) -> Unit,
    onNotSame: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (matches.size == 1) "There's a similar public location" else "There are similar public locations",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                "If your private location is really " + (if (matches.size == 1) "it" else "one of them") +
                    ", merge it in: your rounds here move there. If not, say it's a different place and it won't be suggested again.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            matches.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text(uk.co.fieldarcheryscoring.domain.LocationMatch.why(m), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                    TextButton(onClick = { onMerge(m) }, enabled = !busy) { Text("Merge") }
                }
            }
            TextButton(onClick = onNotSame, enabled = !busy, modifier = Modifier.align(Alignment.End)) {
                Text(if (matches.size == 1) "It's a different place" else "They're different places")
            }
        }
    }
}


/** 3.2.42: the venue being set for a championship year ([year] null: the Admin types the year). */
private data class ChampYearEdit(val year: Int?, val venueId: String?, val venueName: String?, val rounds: Int = 0)

/**
 * 3.2.42 (Pete): a championship's page – choose a year (or all years; the stats below follow) and see where each year's
 * championship was held. Admins and the Owner set the venues.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChampionshipCard(
    years: List<uk.co.fieldarcheryscoring.data.ChampYear>,
    year: Int?,
    canSetVenue: Boolean,
    onYear: (Int?) -> Unit,
    onMovePin: (year: Int) -> Unit,
    onEditVenue: (uk.co.fieldarcheryscoring.data.ChampYear?) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Championship", style = MaterialTheme.typography.titleMedium)
            Text("Held somewhere different each year. A round here is that year's championship (from its date). The first archer to " +
                "start a round here in a year puts that year's venue on the map where they are; they can move it.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // 3.2.53 (Pete): a drop-down for the year rather than a chip for each one.
            if (years.isNotEmpty()) {
                var open by remember { mutableStateOf(false) }
                Box {
                    androidx.compose.material3.OutlinedButton(onClick = { open = true }) {
                        Text("Year: ${year ?: "All years"}")
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                    }
                    androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        androidx.compose.material3.DropdownMenuItem(text = { Text("All years") }, onClick = { open = false; onYear(null) })
                        years.forEach { y ->
                            androidx.compose.material3.DropdownMenuItem(text = { Text("${y.year}") }, onClick = { open = false; onYear(y.year) })
                        }
                    }
                }
            }
            val shown = if (year == null) years else years.filter { it.year == year }
            shown.forEach { y ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${y.year}: " + when {
                            y.venueName != null -> "held at ${y.venueName}" + if (y.hasPin) " (on the map)" else ""
                            y.hasPin -> "venue on the map, not named yet"
                            else -> "venue not set yet"
                        }, style = MaterialTheme.typography.bodyLarge)
                        Text("${y.rounds} round${if (y.rounds == 1) "" else "s"} here", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (y.canMovePin) TextButton(onClick = { onMovePin(y.year) }) { Text("Move pin") }   // 3.2.45
                    if (canSetVenue) TextButton(onClick = { onEditVenue(y) }) { Text(if (y.venueName == null) "Set venue" else "Change") }
                }
            }
            if (year != null && shown.isEmpty()) Text("No rounds here in $year.", style = MaterialTheme.typography.bodyMedium)
            if (canSetVenue) TextButton(onClick = { onEditVenue(null) }) { Text("Set another year's venue (Admin)") }
        }
    }
}

/** 3.2.42: Admins and the Owner set where a year's championship was held – a known shoot location or just a name. */
@Composable
private fun VenueDialog(
    edit: ChampYearEdit,
    choices: List<uk.co.fieldarcheryscoring.domain.KnownPlace>,
    onDismiss: () -> Unit,
    onSave: (year: Int, venueId: String?, name: String?) -> Unit,
    onRemoveYear: () -> Unit = {},
) {
    var yearText by remember { mutableStateOf(edit.year?.toString() ?: "") }
    var name by remember { mutableStateOf(edit.venueName ?: "") }
    var venueId by remember { mutableStateOf(edit.venueId) }
    val year = yearText.toIntOrNull()?.takeIf { it in 1900..2200 }
    val matches = if (name.trim().length < 2 || venueId != null) emptyList()
        else choices.filter { it.name.contains(name.trim(), ignoreCase = true) }.take(5)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (edit.year != null) "Venue for ${edit.year}" else "Set a year's venue") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (edit.year == null) {
                    androidx.compose.material3.OutlinedTextField(value = yearText, onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Year") }, singleLine = true)
                }
                androidx.compose.material3.OutlinedTextField(value = name, onValueChange = { name = it.take(60); venueId = null },
                    label = { Text("Where it was held") }, singleLine = true,
                    supportingText = { Text(if (venueId != null) "A shoot location (on its page and the map)" else "Pick a shoot location below, or keep it as a name") })
                matches.forEach { m ->
                    TextButton(onClick = { name = m.name; venueId = m.id }) { Text(m.name) }
                }
                // 3.2.52 (Pete): a year added by mistake (no championship that year).
                if (edit.year != null) {
                    TextButton(onClick = onRemoveYear) { Text("Remove ${edit.year} (no championship that year)", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(year!!, venueId, name.trim()) }, enabled = year != null && name.trim().length >= 2) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (edit.venueName != null && edit.year != null) TextButton(onClick = { onSave(edit.year, null, null) }) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
