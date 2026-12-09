package uk.co.fieldarcheryscoring.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import uk.co.fieldarcheryscoring.data.LiveMethod
import uk.co.fieldarcheryscoring.data.local.GroupRole
import uk.co.fieldarcheryscoring.ui.GroupMemberDraft
import uk.co.fieldarcheryscoring.ui.components.GroupMemberDialog
import uk.co.fieldarcheryscoring.ui.components.GroupMemberRow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uk.co.fieldarcheryscoring.data.RoundRepository
import uk.co.fieldarcheryscoring.domain.AgeGroup
import uk.co.fieldarcheryscoring.domain.ArcherClass
import uk.co.fieldarcheryscoring.domain.BowStyle
import uk.co.fieldarcheryscoring.domain.RoundType
import uk.co.fieldarcheryscoring.ui.NewRoundViewModel
import uk.co.fieldarcheryscoring.ui.components.BottomActionBar
import uk.co.fieldarcheryscoring.ui.components.DateField
import uk.co.fieldarcheryscoring.ui.components.NotesField
import uk.co.fieldarcheryscoring.ui.components.NumberField
import uk.co.fieldarcheryscoring.ui.components.OptionDropdown
import uk.co.fieldarcheryscoring.ui.components.SectionCard
import uk.co.fieldarcheryscoring.ui.components.SegmentedChoice
import uk.co.fieldarcheryscoring.ui.components.EquipmentPickers

/** Quick picks for the number of targets; any number can still be typed. */
private val CommonTargetCounts = listOf(18, 20, 36, 40)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRoundScreen(
    vm: NewRoundViewModel,
    roundType: RoundType,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onStarted: (String) -> Unit,
    /** Live group made: open its lobby. */
    onLive: (groupId: String) -> Unit = {},
    /** 3.2.40 (Pete): the sign-in page. */
    onSignIn: () -> Unit = onEditProfile,
) {
    val form by vm.form.collectAsStateWithLifecycle()
    val equipment by vm.equipmentChoice.collectAsStateWithLifecycle()
    // Add / edit a friend or guest in a group round.
    // 3.2.22 (Pete): live groups hide adding friends / guests until asked, so people don't add someone who'll join on
    // their own phone.
    var onThisPhone by rememberSaveable { mutableStateOf(false) }
    var memberDialog by remember { mutableStateOf<Pair<GroupRole, GroupMemberDraft?>?>(null) }
    fun go() { if (form?.live == true) vm.startLive(onLive) else vm.start(onStarted) }
    fun startRound() = go()

    // 3.2.43 (Pete): the location is chosen here. Ask for location access when the screen opens (Android only shows the
    // prompt until it's been refused twice), then GPS fills in the nearest known location.
    val location by vm.location.collectAsStateWithLifecycle()
    var choosingLocation by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    fun granted() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.findLocation() }
    fun findLocation() {
        if (granted()) vm.findLocation()
        else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    var askedOnOpen by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!askedOnOpen && vm.signedIn) { askedOnOpen = true; findLocation() }
    }
    if (choosingLocation) {
        uk.co.fieldarcheryscoring.ui.components.ChooseSetupLocationSheet(
            state = location,
            known = remember { vm.knownPlaces() },
            onChoose = { id, name, d -> vm.chooseLocation(id, name, d); choosingLocation = false },
            onNew = { name, priv -> vm.nameNewLocation(name, priv) { choosingLocation = false } },
            onNone = { vm.clearLocation(); choosingLocation = false },
            onDismiss = { choosingLocation = false },
        )
    }
    location.similar?.let { matches ->
        uk.co.fieldarcheryscoring.ui.components.SimilarLocationsDialog(
            matches, location.similarFor?.name.orEmpty(),
            onUse = { m -> vm.settleSimilar(m) { choosingLocation = false } },
            onNew = { vm.settleSimilar(null) { choosingLocation = false } },
            onCancel = vm::cancelSimilar,
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("New round")
                        Text(roundType.displayName, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    uk.co.fieldarcheryscoring.ui.components.HelpAction("newRound")   // 3.2.56
                    IconButton(onClick = onEditProfile) { Icon(Icons.Filled.Edit, contentDescription = "Edit profile") }
                },
            )
        },
        bottomBar = {
            BottomActionBar(
                text = when {
                    form?.live == true -> if (form?.starting == true) "Creating…" else "Create live group"
                    form?.group == true -> "Start group round"
                    else -> "Start round"
                },
                enabled = form?.isValid == true && form?.starting != true,
            ) { startRound() }
        },
    ) { padding ->
        val f = form
        if (f == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard(title = "Who's scoring") {
                val mode = when { f.live -> 2; f.group -> 1; else -> 0 }
                SegmentedChoice(listOf(0, 1, 2), mode, { when (it) { 1 -> "Group"; 2 -> "Live group"; else -> "Just me" } }) { m ->
                    vm.update { it.copy(group = m > 0, live = m == 2, error = null) }
                }
                when (mode) {
                    1 -> Text(
                        "You score everyone on this phone, archer by archer on each target.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    2 -> {
                        Text(
                            "Everyone with the app joins on their own phone with the group's code or QR, once you've " +
                                "created the group. Don't add them here. Needs signing in; with no signal, phones share " +
                                "scores directly (Bluetooth).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!vm.signedIn) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Sign in to make a live group.", Modifier.weight(1f), color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = onSignIn) { Text("Sign in") }
                            }
                        }
                        LiveMethod.entries.forEach { m ->
                            Row(
                                Modifier.fillMaxWidth().selectable(selected = f.liveMethod == m, onClick = { vm.update { it.copy(liveMethod = m) } }),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = f.liveMethod == m, onClick = { vm.update { it.copy(liveMethod = m) } })
                                Column {
                                    Text(m.displayName, style = MaterialTheme.typography.bodyLarge)
                                    Text(m.description, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        val expectedError = f.liveExpectedText.isNotEmpty() && f.liveExpected == null
                        NumberField(
                            label = "Archers in the group (with you)",
                            value = f.liveExpectedText,
                            onValue = { v -> vm.update { it.copy(liveExpectedText = v) } },
                            isError = expectedError,
                            supportingText = if (expectedError) "${f.liveExpectedRange.first} to ${f.liveExpectedRange.last}"
                            else "Start waits until this many are in: everyone who joins on their own phone, plus anyone you score on this phone.",
                        )
                        if (f.liveMethod.checked) {
                            Text(
                                "Go through the group archer by archer: they call their score and both their scorers enter it. " +
                                    "Everyone moves on once the two match.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                f.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }

            // 3.2.24 (Pete): the archer's class, bow style and equipment come before the shoot details.
            SectionCard(
                title = if (f.group) "You" else "Archer",
                subtitle = "Filled in from your profile. Changes here only affect this round.",
            ) {
                SegmentedChoice(ArcherClass.entries, f.archerClass, { it.displayName }) { c ->
                    vm.update { it.copy(archerClass = c) }
                }
                OptionDropdown(
                    label = "Age group",
                    options = AgeGroup.entries,
                    selected = f.ageGroup,
                    optionLabel = { it.displayName },
                    onSelect = { g -> vm.update { it.copy(ageGroupChoice = g) } },
                    // 3.2.40 (Pete): no "Not set" under an empty box.
                    supportingText = f.ageGroupSource.takeIf { f.ageGroup != null }?.replaceFirstChar { it.uppercase() },
                )
                OptionDropdown(
                    label = "Bow style",
                    options = BowStyle.entries,
                    selected = f.bowStyle,
                    optionLabel = { it.label },
                    onSelect = { b -> vm.update { it.copy(bowStyle = b) } },
                    supportingText = if (f.bowStyle != null && f.bowStyle == f.profile.mainBowStyle) "Your main style" else null,
                )
                // 3.2.24 (Pete): your bow and arrows for this bow style (only asked with two or more).
                EquipmentPickers(equipment, onBow = vm::pickBow, onArrows = vm::pickArrows)
            }

            // 3.2.43 (Pete): where the round is shot, chosen before it starts.
            uk.co.fieldarcheryscoring.ui.components.SetupLocationCard(
                state = location, signedIn = vm.signedIn, group = f.group || f.live,
                onFind = { findLocation() }, onChange = { choosingLocation = true }, onSignIn = onSignIn,
            )

            SectionCard(title = "Shoot") {
                DateField(
                    label = "Shoot date",
                    date = f.shootDate,
                    onDate = { d -> if (d != null) vm.update { it.copy(shootDate = d) } },
                )
                val countError = f.targetCountText.isNotEmpty() && f.targetCount == null
                NumberField(
                    label = "Number of targets",
                    value = f.targetCountText,
                    onValue = { v -> vm.update { it.copy(targetCountText = v) } },
                    isError = countError,
                    supportingText = if (countError) "1 to ${RoundRepository.MAX_TARGETS}" else null,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CommonTargetCounts.forEach { n ->
                        SuggestionChip(
                            onClick = { vm.update { it.copy(targetCountText = n.toString()) } },
                            label = { Text("$n") },
                        )
                    }
                }
                val startError = f.startTargetError
                NumberField(
                    label = "Starting target (optional)",
                    value = f.startTargetText,
                    onValue = { v -> vm.update { it.copy(startTargetText = v) } },
                    isError = startError,
                    supportingText = if (startError) "1 to ${RoundRepository.MAX_START_TARGET}"
                    else "The course's number on the first target you shoot, if not 1 (e.g. 19 for the second half of a 36). Just noted on the scorecard: scoring starts at 1.",
                )
                // 3.2.21 (Pete): notes on your own card; editable later in Round details.
                NotesField(
                    value = f.notes,
                    onValue = { v -> vm.update { it.copy(notes = v) } },
                    maxLength = RoundRepository.MAX_NOTES,
                    hint = if (f.group || f.live) "On your card only. Only you can see these." else "Only you can see these.",
                )
            }

            if (f.live && !onThisPhone && f.members.isEmpty()) {
                SectionCard(
                    title = "Someone without a phone?",
                    subtitle = "Only for an archer who hasn't got the app with them: you score them on this phone. Anyone " +
                        "with the app joins with the code instead.",
                ) {
                    OutlinedButton(onClick = { onThisPhone = true }) { Text("Score someone on this phone") }
                }
            }
            if (f.group && (!f.live || onThisPhone || f.members.isNotEmpty())) {
                SectionCard(
                    title = if (f.live) "Scored on this phone" else "Group",
                    subtitle = if (f.live) "Archers without the app or a phone: you enter their scores. Anyone with the app joins " +
                        "with the code instead; don't add them here."
                    else "In scoring order. You're first; up to ${RoundRepository.MAX_GROUP} archers.",
                ) {
                    Text("You", style = MaterialTheme.typography.titleSmall)
                    f.members.forEachIndexed { i, m ->
                        GroupMemberRow(
                            m = m,
                            canUp = i > 0,
                            canDown = i < f.members.lastIndex,
                            onUp = { vm.moveMember(m.key, -1) },
                            onDown = { vm.moveMember(m.key, 1) },
                            onEdit = { memberDialog = m.role to m },
                            onRemove = { vm.removeMember(m.key) },
                        )
                    }
                    val friends = remember(f.members) { vm.friends().filter { fr -> f.members.none { it.archerId == fr.archerId } } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { memberDialog = GroupRole.FRIEND to null },
                            enabled = f.canAddMember && friends.isNotEmpty(),
                        ) { Text("Add friend") }
                        OutlinedButton(
                            onClick = { memberDialog = GroupRole.GUEST to null },
                            enabled = f.canAddMember,
                        ) { Text("Add guest") }
                    }
                    if (friends.isEmpty() && f.canAddMember) {
                        if (!vm.signedIn) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Sign in to add friends; guests can be added any time.", Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = onSignIn) { Text("Sign in") }
                        } else Text(
                            "No friends to add. Open Friends once with signal to load your list.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!f.isValid) {
                Text(
                    if (f.group && !f.live && f.members.isEmpty()) "Add at least one friend or guest to the group."
                    else "Fill in the number of targets, class, age group and bow style to start.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    memberDialog?.let { (role, existing) ->
        GroupMemberDialog(
            role = role,
            existing = existing,
            friends = vm.friends().filter { fr -> form?.members.orEmpty().none { it.archerId == fr.archerId && it.key != existing?.key } },
            onDismiss = { memberDialog = null },
            onSave = { m ->
                if (existing != null) vm.replaceMember(m) else vm.addMember(m)
                memberDialog = null
            },
        )
    }
}
