package uk.co.fieldarcheryscoring.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.co.fieldarcheryscoring.domain.KnownPlace
import uk.co.fieldarcheryscoring.domain.PlaceMatch
import uk.co.fieldarcheryscoring.ui.SetupLocation

private fun distanceText(m: Int) = if (m < 1000) "$m m away" else String.format(java.util.Locale.UK, "%.1f km away", m / 1000.0)

/**
 * 3.2.43 (Pete): the shoot location on the new round screen – filled in from GPS when you're at a known location,
 * changed with "Change" (or "Choose" when there's none). Optional: it can be set later in Round details.
 */
@Composable
fun SetupLocationCard(
    state: SetupLocation,
    signedIn: Boolean,
    group: Boolean,
    onFind: () -> Unit,
    onChange: () -> Unit,
    onSignIn: () -> Unit,
) {
    SectionCard(title = "Location") {
        if (!signedIn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sign in to add the shoot location.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onSignIn) { Text("Sign in") }
            }
            return@SectionCard
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.finding) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                val label = state.label
                Text(
                    when {
                        label != null -> label
                        state.finding -> "Finding where you are…"
                        else -> "No location"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                val sub = when {
                    state.label != null && state.auto -> "Nearest known location" + (state.distanceMetres?.let { " (${distanceText(it)})" } ?: "")
                    state.label != null -> null
                    state.finding -> null
                    state.noFix -> "Couldn't get your position. Choose the location, or start without one."
                    state.fixLat != null -> "No known location near you. Choose one or add it."
                    else -> null
                }
                (sub ?: state.error)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (state.offline) Text("No signal: from the locations on this phone.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onChange, enabled = !state.busy) { Text(if (state.label != null) "Change" else "Choose") }
        }
        if (state.noFix && !state.finding) TextButton(onClick = onFind) { Text("Try my position again") }
        Text(
            (if (group) "For everyone in the group. " else "") + "You can change it later in Round details.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 3.2.43: choose the location for a new round – nearby, search every known one, add a new one, or none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChooseSetupLocationSheet(
    state: SetupLocation,
    known: List<KnownPlace>,
    onChoose: (id: String, name: String, distanceMetres: Int?) -> Unit,
    onNew: (name: String, isPrivate: Boolean) -> Unit,
    onNone: () -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    var private by remember { mutableStateOf(false) }
    val champs = LocalChampionships.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            Modifier.padding(horizontal = 16.dp).heightIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Text("Shoot location", style = MaterialTheme.typography.headlineSmall) }
            if (state.nearby.isNotEmpty()) {
                item { Text("Near you", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                items(state.nearby.take(8), key = { "n" + it.id }) { n ->
                    ListItem(
                        headlineContent = { Text(n.name) },
                        supportingContent = { Text(distanceText(n.distanceMetres)) },
                        modifier = Modifier.clickable { onChoose(n.id, n.name, n.distanceMetres) },
                    )
                    HorizontalDivider()
                }
            }
            item { LocationSearchDropdown(known, champs, onPick = { k -> onChoose(k.id, k.name, null) }) }
            item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Not listed? Add it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        if (state.fixLat != null) "It's pinned on the map where you are now." else "No position, so it's added by name only (no map pin).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(60) }, singleLine = true,
                        label = { Text("Club or ground name") }, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Private", style = MaterialTheme.typography.bodyLarge)
                            Text("Other archers can't see it, e.g. your garden.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = private, onCheckedChange = { private = it })
                    }
                    FilledTonalButton(onClick = { onNew(newName, private) }, enabled = newName.trim().length >= 2 && !state.busy) {
                        Text("Add new location")
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
            item {
                TextButton(onClick = onNone, modifier = Modifier.padding(bottom = 24.dp)) { Text("No location for now") }
            }
        }
    }
}

/**
 * 3.2.44 (Pete): type to search or open the list – every known location, the championships first (Nationals, then
 * the 3Ds), the rest A to Z. Typing narrows the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocationSearchDropdown(known: List<KnownPlace>, champs: uk.co.fieldarcheryscoring.data.Championships, onPick: (KnownPlace) -> Unit) {
    var text by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    val ordered = remember(known, champs) {
        known.sortedWith(
            compareBy<KnownPlace>({ when (champs.champsOf(it.id)) { "NATIONALS" -> 0; "3DS" -> 1; else -> 2 } }, { it.name.lowercase() }),
        )
    }
    val term = text.trim()
    val shown = if (term.isEmpty()) ordered else ordered.filter { it.name.contains(term, ignoreCase = true) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(60); open = true },
            singleLine = true,
            label = { Text("Search or pick a location") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (shown.isEmpty()) DropdownMenuItem(text = { Text("No known location matches \"$term\".") }, onClick = { open = false }, enabled = false)
            shown.forEach { k ->
                val extra = when {
                    champs.champsOf(k.id) != null -> "Championship: the year comes from the round's date"
                    k.isPrivate -> "Private"
                    k.latitude == null -> "No map pin"
                    else -> null
                }
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(k.name)
                            if (extra != null) Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { open = false; text = ""; onPick(k) },
                )
            }
        }
    }
}

/** 3.2.25 / 3.2.43: a new name that might be a location already known. */
@Composable
fun SimilarLocationsDialog(matches: List<PlaceMatch>, name: String, onUse: (PlaceMatch) -> Unit, onNew: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Is it one of these?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("These are already known and might be \"$name\".", style = MaterialTheme.typography.bodyMedium)
                matches.forEach { m ->
                    TextButton(onClick = { onUse(m) }) {
                        Text(m.name + (m.distanceMetres?.let { " (${distanceText(it)})" } ?: ""))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onNew) { Text("It's a new place") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}
