package uk.co.fieldarcheryscoring.data

import org.json.JSONArray
import org.json.JSONObject
import uk.co.fieldarcheryscoring.data.remote.ApiException
import uk.co.fieldarcheryscoring.data.remote.FieldArcheryApi
import uk.co.fieldarcheryscoring.domain.AgeGroup
import uk.co.fieldarcheryscoring.domain.ArcherClass
import uk.co.fieldarcheryscoring.domain.BowStyle
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A shoot location. [myRounds] = your finished rounds there; [rounds] = everyone's.
 * [latitude] / [longitude] null for a name-only location (3.0: no map pin, e.g. a Nationals years ago).
 */
data class MapLocation(
    val id: String,
    val name: String,
    val latitude: Double?,
    val longitude: Double?,
    val isPrivate: Boolean,
    val myRounds: Int,
    val rounds: Int,
    /** On a location page (3.0): you (its creator or an Admin) can put this name-only location on the map. */
    val canPlace: Boolean = false,
    /** On a location page (3.2.14): you're an Admin or the Owner, so you can move it on the map. */
    val canMove: Boolean = false,
    /**
     * 3.2.42 (Pete): NATIONALS or 3DS – a championship location: no map pin ever, a new venue every year (the year comes
     * from the round's shoot date). Can't be placed, renamed, made private, merged or deleted.
     */
    val championship: String? = null,
    /** 3.2.45: a championship year's venue pin on the map (its name, if it has one, in [venueName]); opens that year. */
    val venueYear: Int? = null,
    val venueName: String? = null,
    /** On a location page (3.2.48): you're an Admin or the Owner and it's someone else's public location. */
    val canTakeOwnership: Boolean = false,
    /** On a championship's page: its years (with rounds or a venue), newest first; [canSetVenue] for Admins and the Owner. */
    val years: List<ChampYear> = emptyList(),
    val canSetVenue: Boolean = false,
    /** On a location page (3.2.16): you named it, or you're the Owner, so you can delete it; [roundsHere] for the warning. */
    val canDelete: Boolean = false,
    val roundsHere: Int = 0,
    /** On a location page (3.2.12): you named it, so you can make it private or public. */
    val canChangePrivacy: Boolean = false,
    /** On a location page (3.2.32): your private location, so you can merge it into a similar public one. */
    val canMergeIntoPublic: Boolean = false,
    /**
     * 3.2.33 (Pete): your private location has a similar public one you haven't merged into or said is a different place
     * (map and name-only list); on its page, [similarPublic] are those public locations.
     */
    val checkSimilar: Boolean = false,
    val similarPublic: List<uk.co.fieldarcheryscoring.domain.PlaceMatch> = emptyList(),
    /** On a location page (3.2.12, yours and public): other archers' rounds here, for the warning before making it private. */
    val otherArchers: Int = 0,
    val otherRounds: Int = 0,
    /**
     * 3.2.31 (Pete): someone else's private location, only ever sent to the Owner: on the map in its own colour and
     * view-only; never offered for a round or kept in the phone's copy of locations.
     */
    val othersPrivate: Boolean = false,
    /** 3.2.37 (Pete): with [othersPrivate], the username of the archer who named it (the Owner looking). */
    val createdBy: String? = null,
) {
    val hasPin: Boolean get() = latitude != null && longitude != null

    /** "Name (private)", "Name (no map pin)", "Name (championship)" for a pick list. */
    val label: String get() = name + listOfNotNull(if (isPrivate) "private" else null,
        if (championship != null) "championship" else if (hasPin) null else "no map pin")
        .joinToString("") { " ($it)" }
}

/** One year of a championship (3.2.42): everyone's finished rounds there that year, and where it was held. */
/**
 * 3.2.48: one year's championship in brief – the venue's name, the published results (null: none loaded; status RESULTS
 * or PLACINGS) and the finished rounds scored in this app there that year ([perTarget]: their average score per target).
 */
data class ChampSummary(
    val venueName: String?, val resultsStatus: String?, val entries: Int?, val classes: Int?,
    val rounds: Int, val archers: Int, val perTarget: Double?,
)

/** 3.2.45: [venueName] null for a venue that's only a pin; [hasPin] / [canMovePin] for its map pin. */
data class ChampYear(
    val year: Int, val rounds: Int, val venueLocationId: String?, val venueName: String?,
    val hasPin: Boolean = false, val canMovePin: Boolean = false, val hasVenue: Boolean = venueName != null || hasPin,
)

data class LocationFriend(
    val archerId: String,
    val username: String,
    /** BIG_GAME or WOODSMAN: a friend who's shot both has a row for each. */
    val roundType: String = "BIG_GAME",
    val rounds: Int,
    val bestTotal: Int?,
    val averagePerAnimal: Double?,
    val roundsList: List<FriendRoundSummary>,
    /** Average per animal × 36 and × 40: what a whole 36- or 40-target round averages. */
    val average36: Double? = null,
    val average40: Double? = null,
)

/** Everyone's finished rounds at a location for one bow style (no names). */
data class BowStyleStats(
    val roundType: String = "BIG_GAME",
    val bowStyle: String,
    val archers: Int,
    val rounds: Int,
    val bestTotal: Int?,
    val averageTotal: Double?,
    val averagePerAnimal: Double?,
    /** Average per animal × 36 and × 40. */
    val average36: Double? = null,
    val average40: Double? = null,
    /** Set on the per-class rows (server 2.4); null on the all-classes rows. */
    val archerClass: ArcherClass? = null,
    val ageGroup: AgeGroup? = null,
)

data class LocationPage(
    val location: MapLocation,
    val myRounds: List<FriendRoundSummary>,
    val friends: List<LocationFriend>,
    val bowStyles: List<BowStyleStats>,
    /** The same per class and age group, for the class filter (empty from servers before 2.4). */
    val bowClasses: List<BowStyleStats> = emptyList(),
)

/** Map and location pages, straight from the server (nothing stored on the phone). Needs signal. */
class LocationPageRepository(
    private val api: FieldArcheryApi,
    private val accounts: AccountStore,
    /** 3.2.25: the phone's copy of the locations you can use, for Known locations with no signal. */
    private val cache: PlaceCache? = null,
    /** 3.2.42: championship venues, updated straight away when an Admin sets one. */
    private val championships: ChampionshipStore? = null,
) {

    private val _changes = MutableStateFlow(0)
    /**
     * Goes up whenever a location is added, put on the map, moved or made private / public (3.2.14), so screens still
     * open behind (the map, Admin → Shoot locations, a location page) reload instead of showing it as it was.
     */
    val changes: StateFlow<Int> = _changes.asStateFlow()
    private fun changed() { _changes.value++ }

    /**
     * A new location at a point picked on the map (not tied to a round). If the name is already used,
     * the [ApiException] (409 name_taken) says so.
     */
    suspend fun create(name: String, lat: Double, lon: Double, isPrivate: Boolean, check: Boolean = true) {
        // 3.2.25: [check] first asks about locations that might be the same one (LocationRepository.SimilarExists).
        val j = try {
            call { token -> api.createLocation(token, name.trim(), lat, lon, isPrivate, checkSimilar = check) }
        } catch (e: ApiException) {
            if (e.code == "similar_exists") {
                val all = e.body?.optJSONArray("matches")?.let { a -> (0 until a.length()).map { PendingPlaceJson.matchFrom(a.getJSONObject(it)) } }.orEmpty()
                throw LocationRepository.SimilarExists(all, offline = false)
            }
            throw e
        }
        cache?.add(uk.co.fieldarcheryscoring.domain.KnownPlace(j.getString("locationId"), j.getString("name"), lat, lon, isPrivate))
        changed()
    }

    /** The locations on the map (with a pin). */
    suspend fun map(): List<MapLocation> = call { token ->
        api.locationMap(token).getJSONArray("locations").objects().map { it.toMapLocation() }.filter { it.hasPin }
    }

    /** Name-only locations (3.0): no map pin. An older server without them gives an empty list. */
    suspend fun named(): List<MapLocation> = call { token ->
        try {
            api.namedLocations(token).getJSONArray("locations").objects().map { it.toMapLocation() }
        } catch (e: ApiException) {
            if (e.status == 404) emptyList() else throw e
        }
    }

    /** Every location you can pick for a round, by name: on the map and name-only. */
    suspend fun known(): List<MapLocation> = (map() + named()).sortedBy { it.name.lowercase() }

    /**
     * 3.2.25: [known], and the phone's copy refreshed from it; with no signal, the phone's copy. Second: whether it's the
     * copy.
     */
    suspend fun knownOrCached(): Pair<List<MapLocation>, Boolean> = try {
        val list = known()
        cache?.replace(list.map { uk.co.fieldarcheryscoring.domain.KnownPlace(it.id, it.name, it.latitude, it.longitude, it.isPrivate) })
        list to false
    } catch (e: ApiException) {
        val c = cache?.places?.value.orEmpty()
        if (!e.isNetwork || c.isEmpty()) throw e
        c.map { MapLocation(it.id, it.name, it.latitude, it.longitude, it.isPrivate, 0, 0) }.sortedBy { it.name.lowercase() } to true
    }

    /** A new name-only location (3.0). 409 name_taken as [create]. Returns its id and name. */
    suspend fun createNamed(name: String, isPrivate: Boolean): Pair<String, String> = call { token ->
        val j = api.createNamedLocation(token, name.trim(), isPrivate)
        j.getString("locationId") to j.getString("name")
    }.also { changed() }

    /** Puts a name-only location on the map (its creator or an Admin); [move] (3.2.14): moves one already on it (Admins). */
    suspend fun place(locationId: String, lat: Double, lon: Double, move: Boolean = false) {
        call { token -> api.placeLocation(token, locationId, lat, lon, move) }
        changed()
    }

    /**
     * Makes a location you named private or public (3.2.12). Private when others have shot there needs [confirm]: the
     * [ApiException] (409 others_shot_here) says so otherwise. Public can be 409 name_taken.
     */
    suspend fun setPrivate(locationId: String, isPrivate: Boolean, confirm: Boolean = false) {
        call { token -> api.setLocationPrivate(token, locationId, isPrivate, confirm) }
        changed()
    }

    /** 3.2.32 (Pete): public locations similar to your private one, to merge it into. */
    suspend fun mergeTargets(locationId: String): List<uk.co.fieldarcheryscoring.domain.PlaceMatch> = call { token ->
        api.locationMergeTargets(token, locationId).getJSONArray("locations").objects().map { PendingPlaceJson.matchFrom(it) }
    }

    /** 3.2.32: merges your private location into [intoId]; its rounds move there. Returns the kept location's name. */
    suspend fun mergeInto(locationId: String, intoId: String): String {
        val name = call { token -> api.mergeLocationInto(token, locationId, intoId).optString("name") }
        changed()
        refreshSimilarCount()
        return name
    }

    /** 3.2.33 (Pete): you say [publicIds] aren't the same place as your private location, so they stop being suggested. */
    suspend fun notSame(locationId: String, publicIds: List<String>) {
        call { token -> api.locationNotSame(token, locationId, publicIds) }
        changed()
        refreshSimilarCount()
    }

    /** 3.2.33: the Locations tile badge, straight away (it's refreshed on every sync too). */
    private suspend fun refreshSimilarCount() {
        runCatching { call { token -> api.me(token) } }.getOrNull()?.let { accounts.setSimilarLocations(it.optInt("similarLocations")) }
    }

    /** 3.2.48 (Pete): an Admin or the Owner takes ownership of a public location. */
    suspend fun takeOwnership(locationId: String) {
        call { token -> api.takeLocationOwnership(token, locationId) }
        changed()
    }

    /** 3.2.48 (Pete): one year's championship in brief, for its venue pin on the map. */
    suspend fun championshipSummary(champs: String, year: Int): ChampSummary = call { token ->
        val j = api.championshipSummary(token, champs, year)
        val r = j.optJSONObject("results")
        val a = j.optJSONObject("app")
        val v = j.optJSONObject("venue")
        ChampSummary(
            venueName = v?.takeIf { it.optBoolean("named", true) }?.optString("name"),
            resultsStatus = r?.optString("status"), entries = r?.optInt("entries"), classes = r?.optInt("classes"),
            rounds = a?.optInt("rounds") ?: 0, archers = a?.optInt("archers") ?: 0,
            perTarget = a?.takeIf { !it.isNull("perTarget") }?.optDouble("perTarget"),
        )
    }

    /** Deletes a location (3.2.16): the archer who named it, or the Owner. Rounds there (anyone's) lose it. */
    suspend fun delete(locationId: String) {
        call { token -> api.deleteLocation(token, locationId) }
        changed()
    }

    /** 3.2.42: public shoot locations on the phone's copy (not championships), to choose a championship venue from. */
    fun venueChoices(): List<uk.co.fieldarcheryscoring.domain.KnownPlace> {
        val champIds = championships?.state?.value?.locations?.keys.orEmpty()
        return cache?.places?.value.orEmpty().filter { !it.isPrivate && it.id !in champIds }.sortedBy { it.name.lowercase() }
    }

    /** 3.2.42: Admins and the Owner set where [year]'s championship was held: a shoot location, or a name. */
    suspend fun setVenue(champs: String, year: Int, locationId: String?, name: String?) {
        call { token ->
            api.setChampionshipVenue(token, champs, year, locationId, name)
            championships?.setVenues(api.championshipVenues(token))
        }
        changed()
    }

    /** 3.2.45: moves [year]'s venue pin (whoever placed it, Admins and the Owner). */
    suspend fun moveVenuePin(champs: String, year: Int, lat: Double, lon: Double) {
        call { token ->
            val v = api.moveChampionshipPin(token, champs, year, lat, lon)
            championships?.putVenue(ChampionshipStore.parseVenue(v))
        }
        changed()
    }

    /**
     * 3.2.45 (Pete): the championship venues on the map, as e.g. "NFAS Nationals 2026" at the championship's location id
     * (opening its page for that year). Refreshed from the server when it can be; the phone's copy otherwise.
     */
    suspend fun venuePins(): List<MapLocation> {
        val store = championships ?: return emptyList()
        runCatching { call { token -> api.championshipVenues(token) } }.getOrNull()?.let { store.setVenues(it) }
        val c = store.state.value
        val idOf = c.locations.entries.associate { (id, champs) -> champs to id }
        return c.venues.mapNotNull { v ->
            val id = idOf[v.champs] ?: return@mapNotNull null
            if (v.latitude == null || v.longitude == null) return@mapNotNull null
            MapLocation(
                id = id, name = "${Championships.champsName(v.champs)} ${v.year}", latitude = v.latitude, longitude = v.longitude,
                isPrivate = false, myRounds = 0, rounds = 0, championship = v.champs,
                venueYear = v.year, venueName = if (v.named) v.name else null,
            )
        }
    }

    /** 3.2.52: takes [year] off a championship (added by mistake); returns how many rounds lost the location. */
    suspend fun removeChampionshipYear(champs: String, year: Int): Int {
        val cleared = call { token ->
            val json = api.removeChampionshipYear(token, champs, year)
            championships?.setVenues(api.championshipVenues(token))
            json.optInt("roundsCleared", 0)
        }
        changed()
        return cleared
    }

    suspend fun clearVenue(champs: String, year: Int) {
        call { token ->
            api.clearChampionshipVenue(token, champs, year)
            championships?.setVenues(api.championshipVenues(token))
        }
        changed()
    }

    /** [year] (3.2.42): a championship's page for that year's championship only. */
    suspend fun page(locationId: String, year: Int? = null): LocationPage = call { token ->
        val json = api.locationPage(token, locationId, year)
        val location = json.getJSONObject("location")
        LocationPage(
            location = MapLocation(
                id = location.getString("locationId"),
                name = location.getString("name"),
                latitude = location.doubleOrNull("latitude"),
                longitude = location.doubleOrNull("longitude"),
                isPrivate = location.optBoolean("isPrivate"),
                myRounds = 0,
                rounds = 0,
                canPlace = location.optBoolean("canPlace"),
                canMove = location.optBoolean("canMove"),
                canDelete = location.optBoolean("canDelete"),
                canTakeOwnership = location.optBoolean("canTakeOwnership"),   // 3.2.48
                roundsHere = location.optInt("roundsHere"),
                canChangePrivacy = location.optBoolean("canChangePrivacy"),
                othersPrivate = location.optBoolean("othersPrivate"),   // 3.2.31: the Owner looking
                createdBy = location.optString("createdBy").takeIf { it.isNotBlank() && it != "null" },   // 3.2.37
                canMergeIntoPublic = location.optBoolean("canMergeIntoPublic"),
                similarPublic = location.optJSONArray("similarPublic")?.objects().orEmpty().map { PendingPlaceJson.matchFrom(it) },
                otherArchers = location.optInt("otherArchers"),
                otherRounds = location.optInt("otherRounds"),
                championship = location.optString("championship").takeIf { it.isNotBlank() && it != "null" },   // 3.2.42
                canSetVenue = location.optBoolean("canSetVenue"),
                years = location.optJSONArray("years")?.objects().orEmpty().map { y ->
                    val v = y.optJSONObject("venue")
                    ChampYear(y.getInt("year"), y.optInt("rounds"),
                        v?.optString("locationId")?.takeIf { it.isNotBlank() && it != "null" },
                        v?.takeIf { it.optBoolean("named", true) }?.optString("name"),
                        hasPin = v != null && v.has("latitude") && !v.isNull("latitude"),
                        canMovePin = v?.optBoolean("canMovePin") == true)
                },
            ),
            myRounds = json.getJSONArray("myRounds").objects().map { it.toRoundSummary() },
            friends = json.getJSONArray("friends").objects().map { f ->
                LocationFriend(
                    archerId = f.getString("archerId"),
                    username = f.getString("username"),
                    roundType = f.optString("roundType", "BIG_GAME"),
                    rounds = f.getInt("rounds"),
                    bestTotal = f.intOrNull("bestTotal"),
                    averagePerAnimal = f.doubleOrNull("averagePerAnimal"),
                    average36 = f.doubleOrNull("average36"),
                    average40 = f.doubleOrNull("average40"),
                    roundsList = f.getJSONArray("roundsList").objects().map { it.toRoundSummary() },
                )
            },
            bowStyles = json.getJSONArray("bowStyles").objects().map { it.toBowStats() },
            bowClasses = json.optJSONArray("bowClasses")?.objects().orEmpty().map { b ->
                b.toBowStats().copy(
                    archerClass = if (b.optString("archerClass") == "L") ArcherClass.LADIES else ArcherClass.GENTS,
                    ageGroup = runCatching { AgeGroup.valueOf(b.getString("ageGroup")) }.getOrNull(),
                )
            },
        )
    }

    private fun JSONObject.toBowStats(): BowStyleStats {
        val b = this
        return BowStyleStats(
            roundType = b.optString("roundType", "BIG_GAME"),
            bowStyle = b.getString("bowStyle"),
            archers = b.getInt("archers"),
            rounds = b.getInt("rounds"),
            bestTotal = b.intOrNull("bestTotal"),
            averageTotal = b.doubleOrNull("averageTotal"),
            averagePerAnimal = b.doubleOrNull("averagePerAnimal"),
            average36 = b.doubleOrNull("average36"),
            average40 = b.doubleOrNull("average40"),
        )
    }

    private suspend fun <T> call(block: suspend (String) -> T): T {
        val token = accounts.account.value?.token
            ?: throw ApiException(401, "not_signed_in", "Sign in to see shoot locations.")
        try {
            return block(token)
        } catch (e: ApiException) {
            if (e.status == 401) accounts.clear()
            throw e
        }
    }
}

private fun JSONObject.toMapLocation() = MapLocation(
    id = getString("locationId"),
    name = getString("name"),
    latitude = doubleOrNull("latitude"),
    longitude = doubleOrNull("longitude"),
    isPrivate = optBoolean("isPrivate"),
    myRounds = optInt("myRounds"),
    rounds = optInt("rounds"),
    othersPrivate = optBoolean("othersPrivate"),
    createdBy = optString("createdBy").takeIf { it.isNotBlank() && it != "null" },   // 3.2.37
    checkSimilar = optBoolean("checkSimilar"),   // 3.2.33
    championship = optString("championship").takeIf { it.isNotBlank() && it != "null" },   // 3.2.42
)

private fun JSONObject.toRoundSummary(): FriendRoundSummary {
    val cls = if (getString("archerClass") == "L") ArcherClass.LADIES else ArcherClass.GENTS
    val age = AgeGroup.valueOf(getString("ageGroup"))
    val bow = BowStyle.fromCode(getString("bowStyle"))?.code ?: getString("bowStyle")
    return FriendRoundSummary(
        roundId = getString("roundId"),
        shootDate = LocalDate.parse(getString("shootDate")),
        targetCount = getInt("targetCount"),
        classLine = (if (optString("roundType") == "WOODSMAN") "Woodsman · " else "") +
            "${cls.displayName} ${age.displayName} $bow",
        totalPoints = getInt("totalPoints"),
        targetsLine = targetsLine(),
    ).withHandicapFields(this)
}

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
// Missing (older server) counts as null too.
private fun JSONObject.intOrNull(name: String): Int? = if (isNull(name)) null else getInt(name)
private fun JSONObject.doubleOrNull(name: String): Double? = if (isNull(name)) null else getDouble(name)
