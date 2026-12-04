package uk.co.fieldarcheryscoring.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * Where one year's championship was held (3.2.42): a shoot location ([locationId]) or just a [name]. 3.2.45 (Pete): its
 * map pin ([latitude] / [longitude], from the GPS of the first archer to start a round there when nothing was set);
 * [named] false when it's only a pin so far; [canMovePin] for whoever placed it, Admins and the Owner.
 */
data class ChampVenue(
    val champs: String, val year: Int, val locationId: String?, val name: String,
    val named: Boolean = true, val latitude: Double? = null, val longitude: Double? = null, val canMovePin: Boolean = false,
)

/**
 * 3.2.42 (Pete): the championship locations (NFAS Nationals and NFAS 3D Championships: no map pin, a new venue every
 * year) and where each year's was held, kept on the phone so a scorecard can say "NFAS Nationals 2025 · held at X" with
 * no signal. Refreshed on every sync; nothing in it is private.
 */
data class Championships(
    /** Championship location id → NATIONALS or 3DS. */
    val locations: Map<String, String> = emptyMap(),
    val venues: List<ChampVenue> = emptyList(),
) {
    fun champsOf(locationId: String?): String? = locationId?.let { locations[it] }

    fun venue(champs: String, year: Int): ChampVenue? = venues.firstOrNull { it.champs == champs && it.year == year }

    /**
     * For a round at a championship location: "NFAS Nationals 2025 · held at Bowmen of X" (the year from its shoot
     * date), or "… · venue not set yet". Null for any other location.
     */
    fun line(locationId: String?, name: String?, shootDate: LocalDate?): String? {
        val champs = champsOf(locationId) ?: return null
        val year = shootDate?.year ?: return name
        val venue = venue(champs, year)
        return "${name ?: champsName(champs)} $year · " + when {
            venue == null -> "venue not set yet"
            !venue.named -> "venue on the map, not named yet"
            else -> "held at ${venue.name}"
        }
    }

    companion object {
        fun champsName(champs: String) = if (champs == "3DS") "NFAS 3D Championships" else "NFAS Nationals"
    }
}

class ChampionshipStore(context: Context) {
    private val file = File(context.filesDir, "championships.json")
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Championships> = _state.asStateFlow()

    suspend fun replace(c: Championships) {
        _state.value = c
        withContext(Dispatchers.IO) {
            runCatching {
                val o = JSONObject()
                o.put("locations", JSONObject().apply { c.locations.forEach { (id, ch) -> put(id, ch) } })
                o.put("venues", JSONArray().apply {
                    c.venues.forEach { v ->
                        put(JSONObject().put("champs", v.champs).put("year", v.year).put("locationId", v.locationId ?: JSONObject.NULL).put("name", v.name)
                            .put("named", v.named).put("latitude", v.latitude ?: JSONObject.NULL).put("longitude", v.longitude ?: JSONObject.NULL)
                            .put("canMovePin", v.canMovePin))
                    }
                })
                file.writeText(o.toString())
            }
        }
    }

    /** The championship locations from GET /api/locations/named (only the ones marked championship). */
    suspend fun setLocations(named: List<JSONObject>) =
        replace(_state.value.copy(locations = named.mapNotNull { o ->
            o.optString("championship").takeIf { it.isNotBlank() && it != "null" }?.let { o.getString("locationId") to it }
        }.toMap()))

    /** 3.2.45: one venue changed (a pin placed or moved). */
    suspend fun putVenue(v: ChampVenue) =
        replace(_state.value.copy(venues = _state.value.venues.filterNot { it.champs == v.champs && it.year == v.year } + v))

    /** GET /api/championships/venues. */
    suspend fun setVenues(json: JSONObject) = replace(_state.value.copy(venues = parseVenues(json)))

    fun clear() {
        _state.value = Championships()
        runCatching { file.delete() }
    }

    private fun load(): Championships = runCatching {
        val o = JSONObject(file.readText())
        val locs = o.optJSONObject("locations")
        Championships(
            locations = locs?.keys()?.asSequence()?.associateWith { locs.getString(it) }.orEmpty(),
            venues = parseVenues(o),
        )
    }.getOrDefault(Championships())

    companion object {
        /** 3.2.45: one venue as the API sends it (in a pin's response). */
        fun parseVenue(v: JSONObject): ChampVenue = parseVenues(JSONObject().put("venues", JSONArray().put(v))).single()

        fun parseVenues(o: JSONObject): List<ChampVenue> {
            val arr = o.optJSONArray("venues") ?: return emptyList()
            return (0 until arr.length()).map { i ->
                val v = arr.getJSONObject(i)
                ChampVenue(v.getString("champs"), v.getInt("year"),
                    v.optString("locationId").takeIf { !v.isNull("locationId") && it.isNotBlank() }, v.optString("name"),
                    named = v.optBoolean("named", true),
                    latitude = if (v.isNull("latitude") || !v.has("latitude")) null else v.getDouble("latitude"),
                    longitude = if (v.isNull("longitude") || !v.has("longitude")) null else v.getDouble("longitude"),
                    canMovePin = v.optBoolean("canMovePin"))
            }
        }
    }
}
