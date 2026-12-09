package uk.co.fieldarcheryscoring.ui.components

import android.content.Context
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/**
 * 3.2.56 (Pete): help, built into the app so it works with no signal. The text is `assets/help.json`, made by
 * `node help/build.mjs` from `help/content.mjs` (the same source as the web app's help and the website's /help pages):
 * edit that, not the JSON.
 */
sealed interface HelpBlock {
    data class Paragraph(val text: String) : HelpBlock
    data class Heading(val text: String) : HelpBlock
    data class Tip(val text: String) : HelpBlock
    data class Bullets(val items: List<String>) : HelpBlock
    data class Steps(val items: List<String>) : HelpBlock
}

data class HelpTopic(val id: String, val title: String, val summary: String, val body: List<HelpBlock>, val see: List<String>)

data class HelpContent(val topics: List<HelpTopic>, val screens: Map<String, String>) {
    fun topic(id: String?): HelpTopic? = topics.firstOrNull { it.id == id }
    /** The topic a screen's ? opens (the first topic if the screen isn't listed). */
    fun topicFor(screen: String): String = screens[screen] ?: topics.firstOrNull()?.id.orEmpty()
}

object HelpStore {
    @Volatile private var cached: HelpContent? = null

    fun load(context: Context): HelpContent = cached ?: synchronized(this) {
        cached ?: runCatching {
            parse(context.assets.open("help.json").bufferedReader().use { it.readText() })
        }.getOrElse { HelpContent(emptyList(), emptyMap()) }.also { cached = it }
    }

    fun parse(json: String): HelpContent {
        val o = JSONObject(json)
        val screens = o.optJSONObject("screens")?.let { s -> s.keys().asSequence().associateWith { s.getString(it) } }.orEmpty()
        val topics = o.getJSONArray("topics").objects().map { t ->
            HelpTopic(
                id = t.getString("id"),
                title = t.getString("title"),
                summary = t.optString("summary"),
                body = t.getJSONArray("body").objects().mapNotNull { b ->
                    when {
                        b.has("p") -> HelpBlock.Paragraph(b.getString("p"))
                        b.has("h") -> HelpBlock.Heading(b.getString("h"))
                        b.has("tip") -> HelpBlock.Tip(b.getString("tip"))
                        b.has("ul") -> HelpBlock.Bullets(b.getJSONArray("ul").strings())
                        b.has("ol") -> HelpBlock.Steps(b.getJSONArray("ol").strings())
                        else -> null
                    }
                },
                see = t.optJSONArray("see")?.strings().orEmpty(),
            )
        }
        return HelpContent(topics, screens)
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings() = (0 until length()).map { getString(it) }
}

/** Opens a help topic by id (provided by the nav host). */
val LocalOpenHelp = staticCompositionLocalOf<(String) -> Unit> { {} }

/** The ? at the top of a screen: opens that screen's help topic. */
@Composable
fun HelpAction(screen: String) {
    val open = LocalOpenHelp.current
    val context = androidx.compose.ui.platform.LocalContext.current
    IconButton(onClick = { open(HelpStore.load(context).topicFor(screen)) }) {
        Icon(HelpIcon, contentDescription = "Help")
    }
}

/** Material's "help" icon (a ? in a circle); the app only has the core icon set. */
val HelpIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Help", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes(
                "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM13,19h-2v-2h2v2zM15.07,11.25l-0.9,0.92" +
                    "C13.45,12.9 13,13.5 13,15h-2v-0.5c0,-1.1 0.45,-2.1 1.17,-2.83l1.24,-1.26c0.37,-0.36 0.59,-0.86 0.59,-1.41 " +
                    "0,-1.1 -0.9,-2 -2,-2s-2,0.9 -2,2L8,9c0,-2.21 1.79,-4 4,-4s4,1.79 4,4c0,0.88 -0.36,1.68 -0.93,2.25z",
            ),
            fill = SolidColor(Color.Black),
        )
        .build()
}
