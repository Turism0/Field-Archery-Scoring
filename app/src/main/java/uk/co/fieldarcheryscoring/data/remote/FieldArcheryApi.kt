package uk.co.fieldarcheryscoring.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONArray
import org.json.JSONObject
import uk.co.fieldarcheryscoring.data.NetworkStatus
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object ApiConfig {
    /** The Field Archery Scoring API on Odin, through Nginx Proxy Manager. */
    const val BASE_URL = "https://fieldarchery.fnurble.co.uk"
}

/**
 * A failed API call. [message] is written to show to the archer.
 * [status] 0 means the server couldn't be reached (no signal, server down).
 */
class ApiException(
    val status: Int,
    val code: String,
    override val message: String,
    /** The error reply, for extra details (e.g. the existing location on name_taken). */
    val body: JSONObject? = null,
) : Exception(message) {
    val isNetwork: Boolean get() = status == 0
}

data class UsernameCheck(val username: String, val exists: Boolean)

data class AuthResult(
    val archerId: String,
    val username: String,
    val token: String,
    val expiresUtc: String,
    /** A new recovery code to show once (after creating an account or a reset, server 2.4). */
    val recoveryCode: String? = null,
)

/**
 * Small client for the API using the platform's HttpURLConnection and org.json,
 * so the app needs no extra libraries. All calls run on the IO dispatcher.
 */
class FieldArcheryApi(
    private val baseUrl: String = ApiConfig.BASE_URL,
    /** Told whether each call reached the server, for the home screen notices and error wording. */
    private val network: NetworkStatus? = null,
    /** 3.2.05: "android/66", sent with every call so the server can say when this version is too old for it. */
    private val appVersion: String? = null,
) {

    /** Checks the server is up (no sign-in needed). Throws [ApiException] if it isn't. */
    suspend fun health(): JSONObject = request("GET", "/health", body = null)


    suspend fun checkUsername(username: String): UsernameCheck {
        val json = request("POST", "/api/auth/check", JSONObject().put("username", username))
        return UsernameCheck(json.getString("username"), json.getBoolean("exists"))
    }

    suspend fun register(username: String, password: String, deviceName: String): AuthResult =
        request("POST", "/api/auth/register", credentials(username, password, deviceName)).toAuthResult()

    suspend fun login(username: String, password: String, deviceName: String): AuthResult =
        request("POST", "/api/auth/login", credentials(username, password, deviceName)).toAuthResult()

    /** Forgotten password (server 2.4): [code] is the recovery code or a reset code from an Admin. */
    suspend fun resetPassword(username: String, code: String, newPassword: String, deviceName: String): AuthResult =
        request(
            "POST", "/api/auth/reset",
            JSONObject().put("username", username).put("code", code).put("newPassword", newPassword).put("deviceName", deviceName),
        ).toAuthResult()

    /** Deletes the account and everything the server keeps about it (server 2.4.02); needs the password. */
    suspend fun deleteAccount(token: String, password: String) {
        request("POST", "/api/me/delete", JSONObject().put("password", password), token)
    }

    /** A new recovery code (the old one stops working); needs the password again. → the code. */
    suspend fun newRecoveryCode(token: String, password: String): String =
        request("POST", "/api/auth/recovery-code", JSONObject().put("password", password), token).getString("recoveryCode")

    /** Owner / Admin: a one-off reset code for an archer (24 hours). → { username, code, expiresUtc } */
    suspend fun adminResetCode(token: String, archerId: String): JSONObject =
        request("POST", "/api/admin/archers/$archerId/reset-code", JSONObject(), token)

    suspend fun logout(token: String) {
        request("POST", "/api/auth/logout", body = null, token = token)
    }

    /** Uploads a whole round. Safe to repeat: the server keeps the copy with the latest clientUpdatedUtc. */
    suspend fun uploadRound(token: String, roundId: String, round: JSONObject) {
        request("PUT", "/api/rounds/$roundId", round, token)
    }

    /** Marks a round deleted on the server (fine if it was never uploaded). */
    suspend fun deleteRound(token: String, roundId: String) {
        request("DELETE", "/api/rounds/$roundId", body = null, token = token)
    }

    /**
     * One page of this archer's rounds changed after the cursor (oldest change first, deletions included):
     * { rounds: [ { roundId, ..., isDeleted, serverUpdatedUtc, targets: [...] } ], more: true|false }.
     */
    /** 3.2.09: the ids of every round the server has for this account (deleted ones too). */
    /** 3.2.17: { weather: [{ roundId, updatedUtc, weather|null }], more } changed after the cursor. */
    suspend fun roundWeather(token: String, since: String?, afterId: String?): JSONObject {
        val q = listOfNotNull(
            since?.let { "since=" + java.net.URLEncoder.encode(it, "UTF-8") },
            afterId?.let { "afterId=$it" },
        ).joinToString("&")
        return request("GET", "/api/rounds/weather" + if (q.isEmpty()) "" else "?$q", body = null, token = token)
    }

    /** 3.2.17: compared with others. [groups] = { roundType, bowStyle, archerClass (G/L), ageGroup, average }. */
    suspend fun compareStats(token: String, groups: org.json.JSONArray): JSONObject =
        request("POST", "/api/stats/compare", JSONObject().put("groups", groups), token)

    /** 3.2.24: every bow and arrow set on this account, deleted ones too. */
    suspend fun equipment(token: String): JSONObject = request("GET", "/api/equipment", body = null, token = token)

    suspend fun putBow(token: String, bowId: String, bow: JSONObject): JSONObject = request("PUT", "/api/equipment/bows/$bowId", bow, token)

    suspend fun putArrows(token: String, arrowId: String, arrows: JSONObject): JSONObject =
        request("PUT", "/api/equipment/arrows/$arrowId", arrows, token)

    suspend fun roundIds(token: String): Set<String> {
        val ids = request("GET", "/api/rounds/ids", body = null, token = token).getJSONArray("ids")
        return (0 until ids.length()).map { ids.getString(it) }.toSet()
    }

    suspend fun changedRounds(token: String, since: String?, afterId: String?): JSONObject {
        val query = listOfNotNull(
            since?.let { "since=" + URLEncoder.encode(it, "UTF-8") },
            afterId?.let { "afterId=$it" },
            "limit=50",
        ).joinToString("&")
        return request("GET", "/api/rounds?$query", body = null, token = token)
    }

    /** { archerId, username, createdUtc, role, duplicateLocations, roundOffers } for the signed-in account. */
    suspend fun me(token: String): JSONObject = request("GET", "/api/me", body = null, token = token)

    // ---- Admin (the server checks the role on every call) ----

    /** Admins and Owner: { archers: [ { archerId, username, role, createdUtc, lastLoginUtc } ] } */
    suspend fun adminArchers(token: String): JSONObject = request("GET", "/api/admin/archers", body = null, token = token)

    /** Owner only: role "ADMIN" or "USER". */
    suspend fun setRole(token: String, archerId: String, role: String) {
        request("PUT", "/api/admin/archers/$archerId/role", JSONObject().put("role", role), token)
    }

    // ---- Shoot locations ----

    /** { locations: [ { locationId, name, latitude, longitude, isPrivate, myRounds, rounds } ] } for the map. */
    suspend fun locationMap(token: String): JSONObject = request("GET", "/api/locations/map", body = null, token = token)

    /** { location, myRounds, friends: [ { archerId, username, rounds, bestTotal, averagePerAnimal, roundsList } ], bowStyles } */
    suspend fun locationPage(token: String, locationId: String, year: Int? = null): JSONObject =
        request("GET", "/api/locations/$locationId/page" + (year?.let { "?year=$it" } ?: ""), body = null, token = token)

    /** Admins and Owner: { locations: [ { locationId, name, latitude, longitude, createdUtc, createdBy, rounds } ] } */
    suspend fun adminLocations(token: String): JSONObject = request("GET", "/api/admin/locations", body = null, token = token)

    /** Admins and Owner: 409 name_taken if another live location has that name. */
    suspend fun renameLocation(token: String, locationId: String, name: String, isPrivate: Boolean? = null): JSONObject =
        request(
            "PUT", "/api/admin/locations/$locationId",
            JSONObject().put("name", name).apply { isPrivate?.let { put("isPrivate", it) } }, token,
        )

    /** Admins and Owner: { pairs: [ { a: {...}, b: {...}, distanceMetres, reasons: [...] } ] } (distanceMetres null when one has no pin, 3.0) */
    suspend fun duplicateLocations(token: String): JSONObject =
        request("GET", "/api/admin/locations/duplicates?all=true", body = null, token = token)   // 3.2.54: approved pairs too

    /** Admins and Owner: the two are different places; stop flagging them. */
    suspend fun approveLocationPair(token: String, aId: String, bId: String) {
        request("POST", "/api/admin/locations/duplicates/approve", JSONObject().put("aId", aId).put("bId", bId), token)
    }

    /** Admins and Owner: { locationId, name, roundsMoved }; the duplicate's rounds move to [intoId]. */
    suspend fun mergeLocation(token: String, locationId: String, intoId: String): JSONObject =
        request("POST", "/api/admin/locations/$locationId/merge", JSONObject().put("intoId", intoId), token)

    /** { locations: [ { locationId, name, distanceMetres } ], catchmentMetres }, nearest first. Position isn't stored. */
    suspend fun nearbyLocations(token: String, lat: Double, lon: Double, radiusMetres: Int? = null): JSONObject {
        // In the body (server 2.4.02), so the position isn't written to the web server's logs as part of the address.
        val body = JSONObject().put("latitude", lat).put("longitude", lon).put("radiusMetres", radiusMetres ?: JSONObject.NULL)
        return request("POST", "/api/locations/nearby", body, token)
    }

    /** 201 { locationId, name }; 409 name_taken with { existing: { locationId, name } } in [ApiException.body]. */
    suspend fun createLocation(token: String, name: String, lat: Double, lon: Double, isPrivate: Boolean = false, checkSimilar: Boolean = false): JSONObject =
        request(
            "POST", "/api/locations",
            JSONObject().put("name", name).put("latitude", lat).put("longitude", lon).put("isPrivate", isPrivate)
                .apply { if (checkSimilar) put("checkSimilar", true) },   // 3.2.25: 409 similar_exists with the matches
            token,
        )

    /** 3.0: a name-only location (no map pin). 201 { locationId, name, noPin }; 409 name_taken as [createLocation]. */
    suspend fun createNamedLocation(token: String, name: String, isPrivate: Boolean = false, checkSimilar: Boolean = false): JSONObject =
        request(
            "POST", "/api/locations",
            JSONObject().put("name", name).put("noPin", true).put("isPrivate", isPrivate).apply { if (checkSimilar) put("checkSimilar", true) },
            token,
        )

    /** 3.0: { locations: [ { locationId, name, isPrivate, myRounds, rounds } ] } name-only locations you can see. */
    suspend fun namedLocations(token: String): JSONObject = request("GET", "/api/locations/named", body = null, token = token)

    /** 3.0: puts a name-only location on the map (its creator or an Admin). 409 already_placed; 403 not_creator. */
    suspend fun placeLocation(token: String, locationId: String, lat: Double, lon: Double, move: Boolean = false): JSONObject =
        request("PUT", "/api/locations/$locationId/position",
            JSONObject().put("latitude", lat).put("longitude", lon).apply { if (move) put("move", true) }, token)

    /**
     * 3.2.12: makes a location you named private or public. Private when others have shot there needs [confirm]
     * (409 others_shot_here { archers, rounds } otherwise); public can be 409 name_taken.
     */
    suspend fun setLocationPrivate(token: String, locationId: String, isPrivate: Boolean, confirm: Boolean): JSONObject =
        request("PUT", "/api/locations/$locationId/private", JSONObject().put("isPrivate", isPrivate).put("confirm", confirm), token)

    /** 3.2.32: { locations: [ { locationId, name, isPrivate, distanceMetres, reasons } ] }: public ones your private one could merge into. */
    suspend fun locationMergeTargets(token: String, locationId: String): JSONObject =
        request("GET", "/api/locations/$locationId/merge-targets", body = null, token = token)

    /** 3.2.32: merges your private location into a similar public one: { locationId, name, roundsMoved }; 409 not_similar. */
    suspend fun mergeLocationInto(token: String, locationId: String, intoId: String): JSONObject =
        request("POST", "/api/locations/$locationId/merge-into", JSONObject().put("intoId", intoId), token)

    /** 3.2.33: you say these public locations aren't the same place as your private one (204), so they stop being suggested. */
    suspend fun locationNotSame(token: String, locationId: String, publicIds: List<String>): JSONObject =
        request("POST", "/api/locations/$locationId/not-same", JSONObject().put("publicIds", org.json.JSONArray(publicIds)), token)

    /** 3.2.16: deletes a location (the archer who named it, or the Owner). Rounds there lose it. */
    suspend fun deleteLocation(token: String, locationId: String): JSONObject =
        request("DELETE", "/api/locations/$locationId", body = null, token = token)

    /** { locations: [ { requestedId, locationId, name } ] }: current id and name for ids this phone holds. */
    suspend fun resolveLocations(token: String, ids: List<String>): JSONObject =
        request("POST", "/api/locations/resolve", JSONObject().put("ids", org.json.JSONArray(ids)), token)

    // ---- Friends ----

    /** { friends: [...], incoming: [...], outgoing: [...] } */
    suspend fun friends(token: String): JSONObject = request("GET", "/api/friends", body = null, token = token)

    /** { result: "requested" | "accepted", message } */
    suspend fun sendFriendRequest(token: String, username: String): JSONObject =
        request("POST", "/api/friends/requests", JSONObject().put("username", username), token)

    suspend fun acceptFriend(token: String, archerId: String) {
        request("POST", "/api/friends/$archerId/accept", body = null, token = token)
    }

    /** Decline, cancel or unfriend. */
    suspend fun removeFriend(token: String, archerId: String) {
        request("DELETE", "/api/friends/$archerId", body = null, token = token)
    }

    /** { rounds: [ { roundId, shootDate, targetCount, archerClass, ageGroup, bowStyle, totalPoints } ] } */
    suspend fun friendRounds(token: String, archerId: String): JSONObject =
        request("GET", "/api/friends/$archerId/rounds", body = null, token = token)

    /** One of a friend's finished rounds, same shape as the download list. */
    suspend fun friendRound(token: String, archerId: String, roundId: String): JSONObject =
        request("GET", "/api/friends/$archerId/rounds/$roundId", body = null, token = token)

    // ---- Live groups (several phones; app 2.1) ----

    /** Host: create or update the group (id and code made by this phone). 409 code_taken if the code is in use. */
    suspend fun putGroup(token: String, groupId: String, group: JSONObject): JSONObject =
        request("PUT", "/api/groups/$groupId", group, token)

    /** Join with a code: { code, memberId, archerClass, ageGroup, bowStyle, roundId }. 404 no_such_group. */
    suspend fun joinGroup(token: String, body: JSONObject): JSONObject = request("POST", "/api/groups/join", body, token)

    /** The group as this archer sees it: members, scorers, entries, cells (waiting / matched / mismatch), totals. */
    suspend fun group(token: String, groupId: String): JSONObject = request("GET", "/api/groups/$groupId", body = null, token = token)

    /** This phone's scores: { entries: [{ targetNo, cardMemberId, scorerMemberId, target, enteredUtc }] }. */
    suspend fun putEntries(token: String, groupId: String, entries: JSONArray): JSONObject =
        request("PUT", "/api/groups/$groupId/entries", JSONObject().put("entries", entries), token)

    /** Groups you're in (last 30 days): { groups: [{ groupId, code, status, myMemberId, myKind, … }] }. */
    suspend fun groups(token: String): JSONObject = request("GET", "/api/groups", body = null, token = token)

    /** A joined archer takes over as host (API 2.3.01). → the group. */
    suspend fun takeOverGroup(token: String, groupId: String): JSONObject =
        request("POST", "/api/groups/$groupId/host", JSONObject(), token)

    /** Leave the group (a joined archer), or the host removes someone. */
    suspend fun removeGroupMember(token: String, groupId: String, memberId: String) {
        request("DELETE", "/api/groups/$groupId/members/$memberId", body = null, token = token)
    }

    // ---- Rounds scored for a friend (requests they accept or decline) ----

    /** Sends (or corrects) a finished round scored for a friend. 409 round_exists once they've accepted it. */
    suspend fun offerRound(token: String, roundId: String, forArcherId: String, groupId: String?, round: JSONObject) {
        val body = JSONObject().put("forArcherId", forArcherId).put("groupId", groupId ?: JSONObject.NULL).put("round", round)
        request("PUT", "/api/offers/$roundId", body, token)
    }

    /** Takes back a request not yet answered (404 if it was already answered or never sent). */
    suspend fun withdrawOffer(token: String, roundId: String) {
        request("DELETE", "/api/offers/$roundId", body = null, token = token)
    }

    /** { received: [...], sent: [...] } */
    suspend fun offers(token: String): JSONObject = request("GET", "/api/offers", body = null, token = token)

    /** { offer: {...}, round: {...} } */
    suspend fun offer(token: String, roundId: String): JSONObject = request("GET", "/api/offers/$roundId", body = null, token = token)

    suspend fun acceptOffer(token: String, roundId: String) {
        request("POST", "/api/offers/$roundId/accept", body = null, token = token)
    }

    suspend fun declineOffer(token: String, roundId: String) {
        request("POST", "/api/offers/$roundId/decline", body = null, token = token)
    }

    // ---- Handicap (server 2.2.01) ----

    /** The active handicap model (no sign-in needed). 404 no_handicap until the server has fitted one. */
    suspend fun handicap(): JSONObject = request("GET", "/api/handicap", body = null)

    /** Admin → Handicap: championships, models, job runs. */
    suspend fun adminHandicap(token: String): JSONObject = request("GET", "/api/admin/handicap", body = null, token = token)

    /** Targets per day for a championship (36 / 40), or null to let the server job work it out. */
    suspend fun setHandicapTargets(token: String, champs: String, year: Int, targetsPerDay: Int?): JSONObject =
        request("PUT", "/api/admin/handicap/events/$champs/$year",
            JSONObject().put("targetsPerDay", targetsPerDay ?: JSONObject.NULL), token)

    /** 3.2.34: the Owner's System tile (403 not_owner for anyone else). */
    suspend fun systemStatus(token: String): JSONObject = request("GET", "/api/admin/system", body = null, token = token)

    /** 3.2.34: Nationals and 3D Championships statistics (no names). */
    suspend fun championships(token: String): JSONObject = request("GET", "/api/championships", body = null, token = token)

    /** 3.2.42: { venues: [{ champs, year, locationId, name }] } – where each year's championship was held. */
    suspend fun championshipVenues(token: String): JSONObject = request("GET", "/api/championships/venues", body = null, token = token)

    /** 3.2.42: Admins and the Owner set a championship's venue for a year: a shoot location ([locationId]) or a [name]. */
    suspend fun setChampionshipVenue(token: String, champs: String, year: Int, locationId: String?, name: String?): JSONObject =
        request("PUT", "/api/championships/venues/$champs/$year",
            JSONObject().apply { if (locationId != null) put("locationId", locationId) else put("name", name) }, token)

    /** 3.2.52: Admins / Owner take a year off a championship (venue, pin, and the location on that year's rounds) → { roundsCleared }. */
    suspend fun removeChampionshipYear(token: String, champs: String, year: Int): JSONObject =
        request("DELETE", "/api/championships/$champs/$year", body = null, token = token)

    suspend fun clearChampionshipVenue(token: String, champs: String, year: Int): JSONObject =
        request("DELETE", "/api/championships/venues/$champs/$year", body = null, token = token)

    /** 3.2.45: the GPS position becomes the venue's pin if nothing's set for that year → { placed, venue }. */
    suspend fun placeChampionshipPin(token: String, champs: String, year: Int, lat: Double, lon: Double): JSONObject =
        request("POST", "/api/championships/venues/$champs/$year/pin", JSONObject().put("latitude", lat).put("longitude", lon), token)

    /** 3.2.48: one year's championship in brief (its venue pin): venue, published results, rounds scored in the app. */
    suspend fun championshipSummary(token: String, champs: String, year: Int): JSONObject =
        request("GET", "/api/championships/$champs/$year/summary", body = null, token = token)

    /** 3.2.48: an Admin or the Owner takes ownership of a public location (becomes the archer who named it). */
    suspend fun takeLocationOwnership(token: String, locationId: String): JSONObject =
        request("POST", "/api/locations/$locationId/take-ownership", JSONObject(), token)

    /** 3.2.45: moves a venue's pin (whoever placed it, Admins and the Owner) → the venue. */
    suspend fun moveChampionshipPin(token: String, champs: String, year: Int, lat: Double, lon: Double): JSONObject =
        request("PUT", "/api/championships/venues/$champs/$year/pin", JSONObject().put("latitude", lat).put("longitude", lon), token)

    suspend fun requestHandicapFetch(token: String): JSONObject = request("POST", "/api/admin/handicap/fetch", JSONObject(), token)

    suspend fun activateHandicapModel(token: String, modelId: Int): JSONObject =
        request("POST", "/api/admin/handicap/models/$modelId/activate", JSONObject(), token)

    private fun credentials(username: String, password: String, deviceName: String) =
        JSONObject().put("username", username).put("password", password).put("deviceName", deviceName)

    private fun JSONObject.toAuthResult() = AuthResult(
        archerId = getString("archerId"),
        username = getString("username"),
        token = getString("token"),
        expiresUtc = getString("expiresUtc"),
        recoveryCode = if (isNull("recoveryCode")) null else optString("recoveryCode").ifEmpty { null },
    )

    private suspend fun request(method: String, path: String, body: JSONObject?, token: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val conn = try {
                URL(baseUrl + path).openConnection() as HttpURLConnection
            } catch (e: IOException) {
                throw networkError()
            }
            try {
                conn.requestMethod = method
                conn.connectTimeout = 15_000
                conn.readTimeout = 15_000
                conn.setRequestProperty("Accept", "application/json")
                appVersion?.let { conn.setRequestProperty("X-App-Version", it) }
                token?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }

                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

                // Nginx Proxy Manager answers 502/504 when the API on Odin is down; the API says 503 if SQL is.
                if (status in 502..504) network?.serverFailed() else network?.serverAnswered()
                if (status == 426) network?.updateRequired()

                if (status in 200..299) {
                    if (text.isBlank()) JSONObject() else JSONObject(text)
                } else {
                    val err = try { JSONObject(text) } catch (e: JSONException) { null }
                    throw ApiException(
                        status = status,
                        code = err?.optString("error").orEmpty().ifBlank { "http_$status" },
                        message = err?.optString("message").orEmpty().ifBlank { defaultMessage(status) },
                        body = err,
                    )
                }
            } catch (e: IOException) {
                throw networkError()
            } catch (e: JSONException) {
                throw ApiException(-1, "bad_response", "The server sent an unexpected reply. Try again later.")
            } finally {
                conn.disconnect()
            }
        }

    /** Couldn't connect: either this device is offline, or it's online and the server isn't answering. */
    private fun networkError(): ApiException {
        network?.serverFailed()
        return if (network?.online?.value == false) {
            ApiException(0, "offline", "Your device is offline. It'll catch up when you have signal.")
        } else {
            ApiException(0, "network", "The server isn't available at the moment. Try again later.")
        }
    }

    private fun defaultMessage(status: Int) = when (status) {
        401 -> "Your sign-in has expired. Please sign in again."
        429 -> "Too many attempts. Wait a minute and try again."
        in 502..504 -> "The server isn't available at the moment. Try again later."
        in 500..599 -> "The server had a problem. Try again later."
        else -> "Something went wrong ($status). Try again."
    }
}
