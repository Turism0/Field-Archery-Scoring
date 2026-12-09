package uk.co.fieldarcheryscoring.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import uk.co.fieldarcheryscoring.ui.components.HelpBlock
import uk.co.fieldarcheryscoring.ui.components.HelpStore

/** The website's full documentation (same topics, with more detail and pictures). */
private const val HELP_SITE = "https://fieldarcheryscoring.fnurble.co.uk/help/"

/** 3.2.56 (Pete): Home → Help: every topic. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpListScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val help = remember { HelpStore.load(context) }
    val uri = LocalUriHandler.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Help") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(help.topics, key = { it.id }) { t ->
                Card(
                    onClick = { onOpen(t.id) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(t.title, style = MaterialTheme.typography.titleMedium)
                            Text(t.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
            item(key = "site") {
                TextButton(onClick = { runCatching { uri.openUri(HELP_SITE) } }) {
                    Text("Full documentation, with pictures, on the website")
                }
            }
        }
    }
}

/** 3.2.56 (Pete): one help topic (opened from Help, or from a screen's ?). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpTopicScreen(topicId: String, onBack: () -> Unit, onOpen: (String) -> Unit, onAll: () -> Unit) {
    val context = LocalContext.current
    val help = remember { HelpStore.load(context) }
    val topic = help.topic(topicId)
    val uri = LocalUriHandler.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(topic?.title ?: "Help", maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                actions = { TextButton(onClick = onAll) { Text("All help") } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (topic == null) {
                item { Text("This help topic isn't in this version of the app.") }
                return@LazyColumn
            }
            item { Text(topic.summary, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(topic.body.size) { i -> HelpBlockView(topic.body[i]) }
            val see = topic.see.mapNotNull { help.topic(it) }
            if (see.isNotEmpty()) {
                item { HorizontalDivider(Modifier.padding(top = 8.dp)) }
                item { Text("See also", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                items(see.size) { i ->
                    TextButton(onClick = { onOpen(see[i].id) }) { Text(see[i].title) }
                }
            }
            item {
                TextButton(onClick = { runCatching { uri.openUri("$HELP_SITE${topic.id}/") } }) {
                    Text("More detail, with pictures, on the website")
                }
            }
        }
    }
}

@Composable
private fun HelpBlockView(b: HelpBlock) {
    val body = MaterialTheme.typography.bodyLarge
    when (b) {
        is HelpBlock.Heading -> Text(b.text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp))
        is HelpBlock.Paragraph -> Text(bold(b.text), style = body)
        is HelpBlock.Tip -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Text(bold(b.text), style = body, modifier = Modifier.padding(14.dp))
        }
        is HelpBlock.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            b.items.forEach { ListLine("•", it) }
        }
        is HelpBlock.Steps -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            b.items.forEachIndexed { i, s -> ListLine("${i + 1}.", s) }
        }
    }
}

@Composable
private fun ListLine(mark: String, text: String) {
    Row {
        Text(mark, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(24.dp))
        Text(bold(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

/** **bold** in the help text. */
private fun bold(s: String): AnnotatedString = buildAnnotatedString {
    s.split("**").forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part)
    }
}
