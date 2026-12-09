package uk.co.fieldarcheryscoring.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import uk.co.fieldarcheryscoring.ui.JsonPageViewModel
import uk.co.fieldarcheryscoring.ui.Load
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
private fun JSONObject.intOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else optInt(k)
private val whenFormat = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm").withZone(ZoneId.systemDefault())
private fun utc(s: String?): String = s?.takeIf { it.isNotBlank() && it != "null" }
    ?.let { runCatching { whenFormat.format(Instant.parse(if (it.endsWith("Z")) it else it + "Z")) }.getOrDefault(it) } ?: "–"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JsonPage(title: String, vm: JsonPageViewModel, onBack: () -> Unit, content: @Composable (JSONObject) -> Unit) {
    val page by vm.page.collectAsState()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            actions = { IconButton(onClick = vm::load) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh") } },
        )
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (val p = page) {
                Load.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                is Load.Failed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.message, color = MaterialTheme.colorScheme.error)
                    FilledTonalButton(onClick = vm::load) { Text("Try again") }
                }
                is Load.Ready -> content(p.value)
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, rows: List<Pair<String, String>>, warn: Boolean = false) {
    Card(colors = CardDefaults.cardColors(containerColor = if (warn) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(v, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** 3.2.34 (Pete): the Owner's System tile – versions, database, server, counts, apps calling, jobs. */
@Composable
fun SystemScreen(vm: JsonPageViewModel, onBack: () -> Unit) = JsonPage("System", vm, onBack) { j ->
    val c = j.optJSONObject("counts") ?: JSONObject()
    val jobs = j.optJSONObject("jobs") ?: JSONObject()
    val started = runCatching { Instant.parse(j.getString("startedUtc").let { if (it.endsWith("Z")) it else it + "Z" }) }.getOrNull()
    val up = started?.let { Duration.between(it, Instant.now()) }?.let { "${it.toDays()} d ${it.toHours() % 24} h ${it.toMinutes() % 60} min" } ?: "–"
    val schemaOk = j.optBoolean("schemaOk", true)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            InfoCard("Versions", listOf(
                "API" to j.optString("apiVersion"),
                ".NET" to j.optString("dotnetVersion").ifBlank { "–" },   // 3.2.55
                "Server OS" to j.optString("os").ifBlank { "–" },
                "Database schema" to "${j.optString("schemaVersion")} (needs ${j.optInt("requiredSchema")})",
                "SQL Server" to j.optString("sqlServerVersion"),
            ), warn = !schemaOk)
        }
        item {
            InfoCard("Server", listOf(
                "Database answered in" to "${j.optInt("databaseMs")} ms",
                "Server time" to utc(j.optString("serverTimeUtc")),
                "API started" to utc(j.optString("startedUtc")),
                "Up for" to up,
                "Your IP (as the rate limits see it)" to j.optString("yourIp", "–"),
            ))
        }
        item {
            InfoCard("Counts", listOf(
                "Archers" to "${c.optInt("archers")} (${c.optInt("activeArchers30d")} active in 30 days)",
                "Signed-in devices (30 days)" to "${c.optInt("signedInDevices")}",
                "Rounds" to "${c.optInt("rounds")} (${c.optInt("finishedRounds")} finished)",
                "Rounds changed in 7 days" to "${c.optInt("roundsLast7d")}",
                "Locations" to "${c.optInt("publicLocations")} public, ${c.optInt("privateLocations")} private",
                "Live groups" to "${c.optInt("liveGroups")}",
            ))
        }
        item {
            val apps = j.optJSONArray("apps")?.objects().orEmpty()
            InfoCard("Apps calling since the API started", if (apps.isEmpty()) listOf("None yet" to "")
            else apps.map { it.optString("app") to utc(it.optString("lastSeenUtc")) })
        }
        item {
            InfoCard("Weekly jobs", listOf(
                "Championship results last checked" to utc(jobs.optString("resultsCheckedUtc")),
                "Handicaps last fitted" to utc(jobs.optString("handicapFittedUtc")),
            ))
        }
    }
}

private val styleNames: Map<String, String> = uk.co.fieldarcheryscoring.domain.BowStyle.entries.associate { it.code to it.displayName }
private val classNames = mapOf("G" to "Gents", "L" to "Ladies", "JB" to "Junior Boys", "JG" to "Junior Girls", "CB" to "U12 Boys", "CG" to "U12 Girls")

private data class ClassRow(val year: Int, val style: String, val cls: String, val entries: Int, val first: Int?, val second: Int?, val third: Int?, val average: Double?)

/**
 * 3.2.34 (Pete): Nationals and 3D Championships, statistics only (no names or clubs): each year's entries, winning and
 * podium scores and the average by bow style and class, how they've changed over the years, and entries by bow style.
 */
/** 3.2.35 (Pete): the Handicaps screen's Championships tab (was its own Home tile in 3.2.34). */
@Composable
fun ChampionshipsTab(vm: JsonPageViewModel, onMultipliers: () -> Unit, initialChamps: String? = null) {
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadOnce() }
    val page by vm.page.collectAsState()
    Text("Championships", style = MaterialTheme.typography.titleLarge)
    Text(
        "The class multipliers are worked out from these results: a typical archer of each bow style and class at the " +
            "NFAS Nationals and 3D Championships. Statistics only – no names.",
        style = MaterialTheme.typography.bodyMedium,
    )
    androidx.compose.material3.TextButton(onClick = onMultipliers) { Text("See the multipliers") }
    when (val p = page) {
        Load.Loading -> CircularProgressIndicator()
        is Load.Failed -> {
            Text(p.message, color = MaterialTheme.colorScheme.error)
            FilledTonalButton(onClick = vm::load) { Text("Try again") }
        }
        is Load.Ready -> ChampionshipsStats(p.value, initialChamps)
    }
}

@Composable
private fun ChampionshipsStats(j: JSONObject, initialChamps: String? = null) {
    var champs by rememberSaveable { mutableStateOf(initialChamps ?: "NATIONALS") }
    var style by rememberSaveable { mutableStateOf("") }
    var cls by rememberSaveable { mutableStateOf("G") }
    val events = j.optJSONArray("events")?.objects().orEmpty().filter { it.optString("champs") == champs }
    val rows = j.optJSONArray("classes")?.objects().orEmpty().filter { it.optString("champs") == champs }.map {
        ClassRow(it.optInt("year"), it.optString("style"), it.optString("cls"), it.optInt("entries"),
            it.intOrNull("first"), it.intOrNull("second"), it.intOrNull("third"), if (it.isNull("average")) null else it.optDouble("average"))
    }
    val styles = rows.groupBy { it.style }.mapValues { e -> e.value.sumOf { it.entries } }.entries.sortedByDescending { it.value }.map { it.key }
    val chosenStyle = style.takeIf { it in styles } ?: styles.firstOrNull().orEmpty()
    val classes = rows.filter { it.style == chosenStyle }.map { it.cls }.distinct().sortedBy { classNames.keys.indexOf(it) }
    val chosenClass = cls.takeIf { it in classes } ?: classes.firstOrNull().orEmpty()
    val chosen = rows.filter { it.style == chosenStyle && it.cls == chosenClass }.sortedByDescending { it.year }
    val targets = events.associate { it.optInt("year") to it.intOrNull("targetsPerDay") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(champs == "NATIONALS", onClick = { champs = "NATIONALS" }, label = { Text("NFAS Nationals") })
            FilterChip(champs == "3DS", onClick = { champs = "3DS" }, label = { Text("NFAS 3D Championships") })
        }
        if (events.isEmpty()) {
            Text("No results yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
        run {
            Text("Totals are over both days; check the targets per day before comparing years.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Winning and podium scores for one bow style and class.
        run {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Winning scores", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    styles.forEach { s -> FilterChip(s == chosenStyle, onClick = { style = s }, label = { Text(s) }) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    classes.forEach { k -> FilterChip(k == chosenClass, onClick = { cls = k }, label = { Text(classNames[k] ?: k) }) }
                }
                Text("${styleNames[chosenStyle] ?: chosenStyle} · ${classNames[chosenClass] ?: chosenClass}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        run {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TableRow(listOf("Year", "1st", "2nd", "3rd", "Avg", "Archers"), header = true)
                    chosen.forEach { r ->
                        TableRow(listOf(r.year.toString() + (targets[r.year]?.let { " (${it * 2})" } ?: ""),
                            r.first?.toString() ?: "–", r.second?.toString() ?: "–", r.third?.toString() ?: "–",
                            r.average?.let { "%.0f".format(it) } ?: "–", r.entries.toString()))
                    }
                    Text("(n) = targets over the two days. – = positions only published that year.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // Trend: winner and average by year, per target so years with different course sizes compare.
        val trend = chosen.filter { it.first != null && targets[it.year] != null }.sortedBy { it.year }
        if (trend.size >= 2) run {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Over the years (points per target)", style = MaterialTheme.typography.titleMedium)
                TrendChart(trend.map { r -> Triple(r.year, r.first!! / (2.0 * targets[r.year]!!), r.average?.div(2.0 * targets[r.year]!!)) })
                Text("Line: winner · dots: average. ${trend.first().year}–${trend.last().year}.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Entries: per year, and by bow style over all years.
        run {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Entries each year", style = MaterialTheme.typography.titleMedium)
                val max = events.maxOf { it.optInt("entries") }.coerceAtLeast(1)
                events.forEach { e -> Bar("${e.optInt("year")}", e.optInt("entries"), max) }
            }
        }
        run {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Entries by bow style (all years)", style = MaterialTheme.typography.titleMedium)
                val byStyle = rows.groupBy { it.style }.mapValues { e -> e.value.sumOf { it.entries } }.entries.sortedByDescending { it.value }
                val max = byStyle.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
                byStyle.forEach { (s, n) -> Bar(styleNames[s] ?: s, n, max) }
            }
        }
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, header: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        cells.forEachIndexed { i, c ->
            Text(c, Modifier.weight(if (i == 0) 1.6f else 1f), style = MaterialTheme.typography.bodySmall,
                fontWeight = if (header) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

@Composable
private fun Bar(label: String, value: Int, max: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.width(140.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        LinearProgressIndicator(progress = { value / max.toFloat() }, modifier = Modifier.weight(1f).height(8.dp))
        Text("$value", Modifier.width(40.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TrendChart(points: List<Triple<Int, Double, Double?>>) {
    val line = MaterialTheme.colorScheme.primary
    val dot = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val values = points.flatMap { listOfNotNull(it.second, it.third) }
    val lo = values.min() - 0.5
    val hi = values.max() + 0.5
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val x = { i: Int -> if (points.size == 1) size.width / 2 else i * size.width / (points.size - 1) }
        val y = { v: Double -> (size.height * (1 - (v - lo) / (hi - lo))).toFloat() }
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height))
        for (i in 1 until points.size) drawLine(line, Offset(x(i - 1), y(points[i - 1].second)), Offset(x(i), y(points[i].second)), strokeWidth = 4f)
        points.forEachIndexed { i, p ->
            drawCircle(line, 5f, Offset(x(i), y(p.second)))
            p.third?.let { drawCircle(dot, 5f, Offset(x(i), y(it))) }
        }
    }
}

