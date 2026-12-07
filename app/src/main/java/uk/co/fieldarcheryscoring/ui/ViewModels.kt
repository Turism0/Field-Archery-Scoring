package uk.co.fieldarcheryscoring.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import uk.co.fieldarcheryscoring.data.EquipmentRepository
import uk.co.fieldarcheryscoring.domain.Equipment
import uk.co.fieldarcheryscoring.domain.EquipmentChoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uk.co.fieldarcheryscoring.AppContainer
import uk.co.fieldarcheryscoring.FieldArcheryApp
import uk.co.fieldarcheryscoring.data.Account
import uk.co.fieldarcheryscoring.data.AccountStore
import uk.co.fieldarcheryscoring.data.AdminArcher
import uk.co.fieldarcheryscoring.data.AdminLocation
import uk.co.fieldarcheryscoring.data.DuplicatePair
import uk.co.fieldarcheryscoring.data.AdminRepository
import uk.co.fieldarcheryscoring.data.FriendRequest
import uk.co.fieldarcheryscoring.data.FriendRoundSummary
import uk.co.fieldarcheryscoring.data.FriendsOverview
import uk.co.fieldarcheryscoring.data.FriendsRepository
import uk.co.fieldarcheryscoring.data.HandicapRepository
import uk.co.fieldarcheryscoring.data.HomeLayoutStore
import uk.co.fieldarcheryscoring.domain.ScoringDisplay
import uk.co.fieldarcheryscoring.domain.HomeLayout
import uk.co.fieldarcheryscoring.domain.makePrivateWarning
import uk.co.fieldarcheryscoring.domain.deleteLocationWarning
import uk.co.fieldarcheryscoring.domain.HomeTileId
import uk.co.fieldarcheryscoring.data.ResetCode
import uk.co.fieldarcheryscoring.data.GroupMember
import uk.co.fieldarcheryscoring.data.LiveGroupRepository
import uk.co.fieldarcheryscoring.data.LiveGroupState
import uk.co.fieldarcheryscoring.data.LiveMethod
import uk.co.fieldarcheryscoring.data.LivePoll
import uk.co.fieldarcheryscoring.data.NewGroupMember
import uk.co.fieldarcheryscoring.data.RoundOffer
import uk.co.fieldarcheryscoring.data.SignInStep
import uk.co.fieldarcheryscoring.data.CachedFriend
import uk.co.fieldarcheryscoring.data.local.GroupRole
import uk.co.fieldarcheryscoring.data.LocationPage
import uk.co.fieldarcheryscoring.data.LocationPageRepository
import uk.co.fieldarcheryscoring.data.LocationRepository
import uk.co.fieldarcheryscoring.data.MapLocation
import uk.co.fieldarcheryscoring.data.NetworkStatus
import uk.co.fieldarcheryscoring.data.ServerState
import uk.co.fieldarcheryscoring.data.AccountRepository
import uk.co.fieldarcheryscoring.data.Profile
import uk.co.fieldarcheryscoring.data.ProfileRepository
import uk.co.fieldarcheryscoring.data.StatsFilterStore
import uk.co.fieldarcheryscoring.data.RoundRepository
import uk.co.fieldarcheryscoring.data.RoundSummary
import uk.co.fieldarcheryscoring.data.remote.ApiException
import uk.co.fieldarcheryscoring.domain.Weather
import uk.co.fieldarcheryscoring.data.CompareResult
import uk.co.fieldarcheryscoring.data.CompareKey
import uk.co.fieldarcheryscoring.data.CompareRepository
import uk.co.fieldarcheryscoring.data.AppUpdates
import uk.co.fieldarcheryscoring.data.sync.RoundSyncer
import uk.co.fieldarcheryscoring.domain.AccountRole
import uk.co.fieldarcheryscoring.domain.AccountRules
import uk.co.fieldarcheryscoring.domain.AgeGroup
import uk.co.fieldarcheryscoring.domain.AnimalResult
import uk.co.fieldarcheryscoring.domain.ArcherClass
import uk.co.fieldarcheryscoring.domain.BowStyle
import uk.co.fieldarcheryscoring.domain.NearbyLocation
import uk.co.fieldarcheryscoring.domain.PlaceMatch
import uk.co.fieldarcheryscoring.domain.PendingPlace
import uk.co.fieldarcheryscoring.domain.LocationMatch
import uk.co.fieldarcheryscoring.domain.HandicapModel
import uk.co.fieldarcheryscoring.domain.PersonalHandicap
import uk.co.fieldarcheryscoring.domain.handicapEntry
import uk.co.fieldarcheryscoring.domain.BestAverage
import uk.co.fieldarcheryscoring.domain.PersonalBest
import uk.co.fieldarcheryscoring.domain.HistorySort
import uk.co.fieldarcheryscoring.domain.PersonalStats
import uk.co.fieldarcheryscoring.domain.Round
import uk.co.fieldarcheryscoring.domain.RoundStatus
import uk.co.fieldarcheryscoring.domain.RoundType
import uk.co.fieldarcheryscoring.domain.StatsFilter
import uk.co.fieldarcheryscoring.domain.TargetScore
import uk.co.fieldarcheryscoring.domain.describe
import uk.co.fieldarcheryscoring.domain.LiveRules
import uk.co.fieldarcheryscoring.domain.LiveCheckQr
import uk.co.fieldarcheryscoring.domain.TargetType
import uk.co.fieldarcheryscoring.domain.WoodsmanArrow
import uk.co.fieldarcheryscoring.domain.resolveAgeGroup
import java.time.Instant
import java.time.LocalDate

/** Creates a ViewModel with access to the app container and the nav arguments. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    crossinline create: (AppContainer, SavedStateHandle) -> VM,
): VM = viewModel(
    factory = viewModelFactory {
        initializer {
            val app = this[APPLICATION_KEY] as FieldArcheryApp
            create(app.container, createSavedStateHandle())
        }
    },
)

// ---------------- Home ----------------

/**
 * Pull-to-refresh sync shared by the home and history screens: runs the sync now and
 * turns the result into a short message for a snackbar.
 */
abstract class SyncingViewModel(
    private val syncer: RoundSyncer,
    accountStore: AccountStore,
    accounts: AccountRepository,
) : ViewModel() {
    /** Upload labels and "last synced" are only shown when signed in. */
    val signedIn: StateFlow<Boolean> = accounts.account.map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), accounts.account.value != null)

    val username: StateFlow<String?> = accounts.account.map { it?.username }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), accounts.account.value?.username)

    val lastSync: StateFlow<Instant?> = accountStore.lastSync

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    /** One-off message for a snackbar after pulling to refresh. */
    val message: StateFlow<String?> = _message.asStateFlow()

    fun messageShown() { _message.value = null }

    /** Pull to refresh: upload anything waiting and download changes now, then say how it went. */
    fun refresh() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            val report = try {
                syncer.syncAll()
            } catch (e: Exception) {
                // Anything unexpected (e.g. a reply the app can't read): report it rather than crash.
                if (e is kotlinx.coroutines.CancellationException) throw e
                RoundSyncer.Report(RoundSyncer.Outcome.FAILED, e.message ?: e.javaClass.simpleName)
            } finally {
                _refreshing.value = false
            }
            _message.value = when (report.outcome) {
                RoundSyncer.Outcome.DONE ->
                    if (report.skipped > 0) "Synced, but ${report.skipped} round(s) couldn't be read. Update the app?"
                    else "Up to date"
                RoundSyncer.Outcome.NOT_SIGNED_IN -> "Sign in to back up and sync your rounds."
                RoundSyncer.Outcome.RETRY_LATER -> report.message ?: "The server isn't available at the moment. It'll try again."
                RoundSyncer.Outcome.SIGNED_OUT -> "Your sign-in has expired. Sign in again in Profile."
                RoundSyncer.Outcome.FAILED -> "Sync problem: ${report.message}"
            }
        }
    }
}

/** Figures for the home screen tiles. */
data class HomeSummary(val inProgress: Int, val finished: Int, val best: Int?)

/** Home: tiles for Score a round, Score history and Friends, plus account / sync status. */
class HomeViewModel(
    roundRepo: RoundRepository,
    accounts: AccountRepository,
    syncer: RoundSyncer,
    accountStore: AccountStore,
    network: NetworkStatus,
    private val serverCheck: suspend () -> Unit,
    handicap: HandicapRepository? = null,
    private val layoutStore: HomeLayoutStore? = null,
    private val appUpdates: AppUpdates? = null,
    /** 3.2.15: shown small at the bottom of Home. */
    val versionName: String = "",
) : SyncingViewModel(syncer, accountStore, accounts) {
    // ---- Update available (3.2.15): Google Play has a newer version ----

    private val _updateDismissed = MutableStateFlow(false)
    /** True when Play has a newer version and it hasn't been put off ("Later") since the app opened. */
    val updateAvailable: StateFlow<Boolean> = (appUpdates?.available ?: MutableStateFlow(false))
        .combine(_updateDismissed) { available, dismissed -> available && !dismissed }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    fun dismissUpdate() { _updateDismissed.value = true }
    fun checkForUpdate() { appUpdates?.let { u -> viewModelScope.launch { u.check() } } }

    // ---- Arranging the tiles (2.4.01) ----

    /** The order and hidden tiles as saved. */
    val layout: StateFlow<HomeLayout> = layoutStore?.layout ?: MutableStateFlow(HomeLayout())

    private val _editing = MutableStateFlow<HomeLayout?>(null)
    /** While arranging: the layout being changed (saved on Done); null otherwise. */
    val editing: StateFlow<HomeLayout?> = _editing.asStateFlow()

    fun startArranging() { _editing.value = layout.value }
    fun moveTile(id: HomeTileId, by: Int, shown: Collection<HomeTileId>) = _editing.update { it?.move(id, by, shown) }
    fun setTileHidden(id: HomeTileId, hide: Boolean) = _editing.update { it?.setHidden(id, hide) }
    fun resetTiles() { _editing.value = HomeLayout() }
    fun doneArranging() {
        _editing.value?.let { layoutStore?.save(it) }
        _editing.value = null
    }

    /** Your personal handicaps (2.9), for the Handicaps tile: one per bow style, most rounds first. */
    val handicaps: StateFlow<List<PersonalHandicap.Handicap>> = roundRepo.finishedRounds
        .map { rounds -> PersonalHandicap.all(rounds.mapNotNull { it.handicapEntry() }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** For the "Device offline" / "Server unavailable" notices. */
    val online: StateFlow<Boolean> = network.online
    val server: StateFlow<ServerState> = network.server
    /** 3.2.05: this version is too old for the server. */
    val updateRequired: StateFlow<Boolean> = network.updateRequired

    fun checkServer() {
        viewModelScope.launch { serverCheck() }
    }

    val summary: StateFlow<HomeSummary?> = roundRepo.rounds.map { list ->
        val finished = list.filter { it.status == RoundStatus.COMPLETED }
        HomeSummary(
            inProgress = list.count { it.status == RoundStatus.IN_PROGRESS },
            finished = finished.size,
            best = finished.maxOfOrNull { it.totalPoints },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Admins and the Owner get the Admin tile. */
    val role: StateFlow<AccountRole> = accountStore.role
    /** Possible duplicate locations waiting (badge on the Admin tile). */
    val duplicateLocations: StateFlow<Int> = accountStore.duplicateLocations
    /** Rounds friends have scored for you, waiting for an answer (badge on the Friends tile). */
    val roundOffers: StateFlow<Int> = accountStore.roundOffers
    /** Friend requests waiting for an answer (3.2.27: also on the Friends tile badge). */
    val friendRequests: StateFlow<Int> = accountStore.friendRequests
    /** 3.2.33: private locations with a similar public one to look at (badge on the Locations tile). */
    val similarLocations: StateFlow<Int> = accountStore.similarLocations

    init {
        // Guests' scores in group rounds are only kept for 30 days.
        viewModelScope.launch { roundRepo.deleteOldGuests() }
        // The handicap model: downloaded when there's signal, at most daily (works offline after that).
        handicap?.let { viewModelScope.launch { it.refreshIfStale() } }
    }
}

/** History filters (2.2): null = any. */
data class HistoryFilter(
    val type: RoundType? = null,
    val bowStyle: BowStyle? = null,
    /** Location name as shown on the round. */
    val location: String? = null,
    val period: PersonalStats.Period = PersonalStats.Period.All,
    /** 3.2.21 (Pete): words to find in the round's notes ("" = any round). */
    val search: String = "",
    /** 3.2.24 (Pete): rounds shot with this bow / these arrows. */
    val bowId: String? = null,
    val arrowId: String? = null,
) {
    val isActive: Boolean get() = this.copy(search = search.trim()) != HistoryFilter()

    fun matches(r: RoundSummary, today: LocalDate): Boolean =
        (type == null || r.roundType == type) &&
            (bowStyle == null || r.bowStyle == bowStyle) &&
            (bowId == null || r.bowId == bowId) &&
            (arrowId == null || r.arrowId == arrowId) &&
            (location == null || r.locationName == location) &&
            period.contains(r.shootDate, today) &&
            uk.co.fieldarcheryscoring.domain.RoundNotes.matches(r.notes, search)
}

/** What the history filters can offer: only things that are in your rounds. */
data class HistoryChoices(
    val types: List<RoundType> = emptyList(),
    val bowStyles: List<BowStyle> = emptyList(),
    val locations: List<String> = emptyList(),
    val years: List<Int> = emptyList(),
    /** 3.2.21: any of your rounds have notes (the notes search only shows then). */
    val hasNotes: Boolean = false,
    /** 3.2.24: the bows and arrows your rounds were shot with (deleted ones too). */
    val bows: List<uk.co.fieldarcheryscoring.domain.Bow> = emptyList(),
    val arrows: List<uk.co.fieldarcheryscoring.domain.ArrowSet> = emptyList(),
)

/** Score history: finished rounds only, newest first, with filters and personal-best marks. */
class HistoryViewModel(
    roundRepo: RoundRepository,
    accounts: AccountRepository,
    syncer: RoundSyncer,
    accountStore: AccountStore,
    equipment: EquipmentRepository? = null,
) : SyncingViewModel(syncer, accountStore, accounts) {
    private val finished = roundRepo.rounds.map { list -> list.filter { it.status == RoundStatus.COMPLETED } }

    private val _filter = MutableStateFlow(HistoryFilter())
    val filter: StateFlow<HistoryFilter> = _filter.asStateFlow()
    fun setFilter(change: (HistoryFilter) -> HistoryFilter) = _filter.update(change)
    fun clearFilter() { _filter.value = HistoryFilter() }

    private val _sort = MutableStateFlow(HistorySort.DATE_DESC)
    /** The order (3.2.01): newest first, oldest first, or by average per animal either way. */
    val sort: StateFlow<HistorySort> = _sort.asStateFlow()
    fun setSort(s: HistorySort) { _sort.value = s }

    private val averageById = roundRepo.finishedRounds
        .map { rounds -> rounds.mapNotNull { r -> r.stats.averagePerAnimal?.let { r.id to it } }.toMap() }

    /** Finished rounds matching the filters, in the chosen order. */
    val rounds: StateFlow<List<RoundSummary>?> = combine(finished, _filter, _sort, averageById) { list, f, sort, avgs ->
        val today = LocalDate.now()
        sort.sort(list.filter { f.matches(it, today) }) { avgs[it.id] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** How many finished rounds there are before filtering. */
    val totalCount: StateFlow<Int> = finished.map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val choices: StateFlow<HistoryChoices> = combine(finished, equipment?.bows ?: flowOf(emptyList()), equipment?.arrows ?: flowOf(emptyList())) { list, bows, arrows ->
        val bowIds = list.mapNotNull { it.bowId }.toSet()
        val arrowIds = list.mapNotNull { it.arrowId }.toSet()
        HistoryChoices(
            bows = bows.filter { it.id in bowIds }.sortedBy { Equipment.label(it).lowercase() },
            arrows = arrows.filter { it.id in arrowIds }.sortedBy { Equipment.label(it).lowercase() },
            types = list.map { it.roundType }.distinct().sortedBy { it.ordinal },
            bowStyles = list.mapNotNull { it.bowStyle }.distinct().sortedBy { it.ordinal },
            locations = list.mapNotNull { it.locationName?.takeIf { n -> n.isNotBlank() } }.distinct().sortedBy { it.lowercase() },
            years = PersonalStats.years(list.map { it.shootDate }),
            hasNotes = list.any { it.notes != null },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryChoices())

    /** Your current personal bests (marked "PB", 3.1.08): the best average per animal for each round type and bow style. */
    /** 3.2.17: weather icons in the list. */
    val weather: StateFlow<Map<String, Weather>> = roundRepo.weather
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val personalBests: StateFlow<Set<String>> = roundRepo.finishedRounds.map { PersonalStats.personalBestIds(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Each round's average per animal (Woodsman: per target), fun shots left out (3.1.08): round id → average. */
    val averages: StateFlow<Map<String, Double>> = averageById
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    // 3.1.09 (Pete): no handicap or net score on the Score history tiles; they're on the scorecard.
}

/** Each Big Game round's net score with the personal handicap you had before it (2.9): round id → (net, handicap). */
internal fun netScores(rounds: List<Round>): Map<String, Pair<Int, Int>> {
    val entries = rounds.mapNotNull { it.handicapEntry() }
    return rounds.filter { it.type == RoundType.BIG_GAME }.mapNotNull { r ->
        // Fun shots (3.1) left out.
        val here = PersonalHandicap.Entry(r.shootDate, r.createdAtMillis, r.bowStyle, r.statsPoints, r.statsTargetCount)
        PersonalHandicap.of(entries, r.bowStyle, before = here)?.let { h -> r.id to (PersonalHandicap.net(r.statsPoints, r.statsTargetCount, h.handicap) to h.handicap) }
    }.toMap()
}

/** Stats (2.2): personal bests, trends and season summaries from your finished rounds. */
class StatsViewModel(
    roundRepo: RoundRepository,
    handicap: HandicapRepository? = null,
    profiles: ProfileRepository? = null,
    private val filterStore: StatsFilterStore? = null,
    private val compareRepo: CompareRepository? = null,
    equipmentRepo: EquipmentRepository? = null,
) : ViewModel() {
    val handicapModel: StateFlow<HandicapModel?> = handicap?.model ?: MutableStateFlow(null)

    /** 3.2.24: your bows and arrows (deleted ones too), for the filters and Analysis → By equipment. */
    val equipment: StateFlow<Pair<List<uk.co.fieldarcheryscoring.domain.Bow>, List<uk.co.fieldarcheryscoring.domain.ArrowSet>>> =
        combine(equipmentRepo?.bows ?: flowOf(emptyList()), equipmentRepo?.arrows ?: flowOf(emptyList())) { b, a -> b to a }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<uk.co.fieldarcheryscoring.domain.Bow>() to emptyList())

    /** 3.2.24 (Pete): your handicap over time for each bow style that has one (always all your rounds, like the handicap). */
    val handicapHistory: StateFlow<Map<BowStyle, List<PersonalHandicap.HistoryPoint>>> = roundRepo.finishedRounds
        .map { rounds ->
            val entries = rounds.mapNotNull { it.handicapEntry() }
            PersonalHandicap.all(entries).associate { h -> h.bowStyle to PersonalHandicap.history(entries, h.bowStyle) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** 3.2.17: weather for rounds, by round id (for the Analysis tab). */
    val weather: StateFlow<Map<String, Weather>> = roundRepo.weather
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    // ---- Compared with others (3.2.17): from the server, for the kinds of round shown ----

    private val _compare = MutableStateFlow<Load<List<CompareResult>>?>(null)
    /** Null: not asked (signed out); Loading; Failed (no signal); Ready. */
    val compare: StateFlow<Load<List<CompareResult>>?> = _compare.asStateFlow()
    private var compareAsked: Map<CompareKey, Double>? = null

    fun loadCompare(groups: Map<CompareKey, Double>) {
        val repo = compareRepo ?: return
        if (groups == compareAsked && _compare.value is Load.Ready) return
        compareAsked = groups
        viewModelScope.launch {
            _compare.value = Load.Loading
            _compare.value = try {
                Load.Ready(repo.compare(groups))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            }
        }
    }

    /** Your personal handicaps (2.9): one per bow style, most rounds first. Always from all your rounds, whatever the filters. */
    val handicaps: StateFlow<List<PersonalHandicap.Handicap>> = roundRepo.finishedRounds
        .map { rounds -> PersonalHandicap.all(rounds.mapNotNull { it.handicapEntry() }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Every finished round (null while loading). */
    val rounds: StateFlow<List<Round>?> = roundRepo.finishedRounds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- Filters (3.2, Pete): round types, bow styles and dates; the last choice is remembered on this phone ----

    private val profileBow = profiles?.profile?.map { it.mainBowStyle } ?: flowOf(null)
    private val savedFilter = filterStore?.saved ?: MutableStateFlow(null)

    /** The filters in use (null while loading). */
    val filter: StateFlow<StatsFilter?> = combine(roundRepo.finishedRounds, savedFilter, profileBow) { list, saved, bow ->
        StatsFilter.resolve(saved, list, bow)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setFilter(f: StatsFilter) { filterStore?.save(f) }

    /** The rounds that match the filters. */
    private val shown = combine(roundRepo.finishedRounds, filter) { list, f ->
        if (f == null) emptyList() else LocalDate.now().let { today -> list.filter { f.matches(it, today) } }
    }

    /** 3.2.17: the rounds that match the filters, for the Analysis tab. */
    val shownRounds: StateFlow<List<Round>> = shown.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val bests: StateFlow<List<PersonalBest>> = shown.map { PersonalStats.bests(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val bestAverages: StateFlow<List<BestAverage>> = shown.map { PersonalStats.bestAverages(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val seasons: StateFlow<List<PersonalStats.Season>> = shown.map { PersonalStats.seasons(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** A trend for each round type chosen, the chosen bows together. */
    val trends: StateFlow<Map<RoundType, List<PersonalStats.TrendPoint>>> = combine(shown, filter) { list, f ->
        f?.types.orEmpty().sortedBy { it.ordinal }.associateWith { PersonalStats.trend(list, it, null) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

/** Score a round: continue an unfinished round or start a new one. */
class ScoreRoundViewModel(profiles: ProfileRepository, roundRepo: RoundRepository) : ViewModel() {
    val inProgress: StateFlow<List<RoundSummary>?> = roundRepo.rounds
        .map { list -> list.filter { it.status == RoundStatus.IN_PROGRESS } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** True once class and main bow style are set, so a round can be started. */
    val profileReady: StateFlow<Boolean> = profiles.profile.map { p ->
        p.archerClass != null && p.mainBowStyle != null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
}

// ---------------- Admin ----------------

/**
 * Admin menu (Admins and the Owner): every account with its role. Only the Owner can switch Admin
 * on or off; the server enforces that too.
 */
class AdminViewModel(private val admin: AdminRepository, accountStore: AccountStore) : ViewModel() {
    val role: StateFlow<AccountRole> = accountStore.role
    /** This account (no reset code for yourself). */
    val myArcherId: String? = accountStore.account.value?.archerId

    private val _resetCode = MutableStateFlow<ResetCode?>(null)
    /** A reset code just made, to show (2.4). */
    val resetCode: StateFlow<ResetCode?> = _resetCode.asStateFlow()
    fun resetCodeShown() { _resetCode.value = null }

    /** Owner / Admin: a one-off password reset code for [archer] (check it's them first). */
    fun makeResetCode(archer: AdminArcher) {
        if (_changing.value != null) return
        _changing.value = archer.archerId
        viewModelScope.launch {
            try {
                _resetCode.value = admin.resetCode(archer.archerId)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _changing.value = null
            }
        }
    }
    val duplicateLocations: StateFlow<Int> = accountStore.duplicateLocations

    private val _archers = MutableStateFlow<Load<List<AdminArcher>>>(Load.Loading)
    val archers: StateFlow<Load<List<AdminArcher>>> = _archers.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Account currently being changed, so only its switch shows as busy. */
    private val _changing = MutableStateFlow<String?>(null)
    val changing: StateFlow<String?> = _changing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun messageShown() { _message.value = null }

    init { load() }

    fun load(showSpinner: Boolean = false) {
        viewModelScope.launch {
            if (showSpinner) _refreshing.value = true
            _archers.value = try {
                Load.Ready(admin.archers())
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (_archers.value is Load.Ready) {
                    _message.value = e.friendlyMessage()
                    _archers.value
                } else {
                    Load.Failed(e.friendlyMessage())
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    /** Owner only: switch Admin on or off for [archer]. */
    fun setAdmin(archer: AdminArcher, makeAdmin: Boolean) {
        if (_changing.value != null) return
        _changing.value = archer.archerId
        viewModelScope.launch {
            try {
                admin.setAdmin(archer.archerId, makeAdmin)
                _archers.update { current ->
                    if (current is Load.Ready) {
                        Load.Ready(current.value.map {
                            if (it.archerId == archer.archerId) it.copy(role = if (makeAdmin) AccountRole.ADMIN else AccountRole.USER) else it
                        })
                    } else current
                }
                _message.value = if (makeAdmin) "${archer.username} is now an admin." else "${archer.username} is no longer an admin."
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _changing.value = null
            }
        }
    }
}

/** Admin → Shoot locations: rename, and merge duplicates into the location to keep. */
class AdminLocationsViewModel(
    private val admin: AdminRepository,
    private val locations: LocationRepository,
    accountStore: AccountStore,
    /** 3.2.14: the map / location page repository's change count, so the list reloads after putting one on the map. */
    locationChanges: StateFlow<Int>? = null,
) : ViewModel() {
    init {
        locationChanges?.let { changes -> viewModelScope.launch { changes.drop(1).collect { load() } } }
    }

    val role: StateFlow<AccountRole> = accountStore.role

    private val _list = MutableStateFlow<Load<List<AdminLocation>>>(Load.Loading)
    val list: StateFlow<Load<List<AdminLocation>>> = _list.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun messageShown() { _message.value = null }

    init { load() }

    fun load(showSpinner: Boolean = false) {
        viewModelScope.launch {
            if (showSpinner) _refreshing.value = true
            _list.value = try {
                Load.Ready(admin.locations())
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (_list.value is Load.Ready) { _message.value = e.friendlyMessage(); _list.value }
                else Load.Failed(e.friendlyMessage())
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun rename(location: AdminLocation, name: String, isPrivate: Boolean, onDone: () -> Unit) = act {
        admin.renameLocation(location.id, name, isPrivate)
        _message.value = "Saved ${name.trim()}" + if (isPrivate) " (private)." else "."
        onDone()
    }

    /** 3.2.16: the Owner deletes a location; rounds there lose it. */
    fun delete(location: AdminLocation, onDone: () -> Unit) = act {
        admin.deleteLocation(location.id)
        _message.value = "${location.name} deleted."
        onDone()
    }

    fun merge(duplicate: AdminLocation, keep: AdminLocation, onDone: () -> Unit) = act {
        val moved = admin.mergeLocation(duplicate.id, keep.id)
        _message.value = "${duplicate.name} merged into ${keep.name} ($moved round${if (moved == 1) "" else "s"} moved)."
        onDone()
    }

    /** Runs a change, updates this phone's own rounds to the new names, then reloads the list. */
    private fun act(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
                runCatching { locations.refreshNames() }
                load()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _busy.value = false
            }
        }
    }
}

/** Admin → Possible duplicates: merge one into the other, or approve them as different places. */
class AdminDuplicatesViewModel(
    private val admin: AdminRepository,
    private val locations: LocationRepository,
    accountStore: AccountStore,
) : ViewModel() {
    val role: StateFlow<AccountRole> = accountStore.role

    private val _pairs = MutableStateFlow<Load<List<DuplicatePair>>>(Load.Loading)
    val pairs: StateFlow<Load<List<DuplicatePair>>> = _pairs.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun messageShown() { _message.value = null }

    init { load() }

    fun load(showSpinner: Boolean = false) {
        viewModelScope.launch {
            if (showSpinner) _refreshing.value = true
            _pairs.value = try {
                Load.Ready(admin.duplicates())
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (_pairs.value is Load.Ready) { _message.value = e.friendlyMessage(); _pairs.value }
                else Load.Failed(e.friendlyMessage())
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun approve(pair: DuplicatePair) = act {
        admin.approve(pair)
        _message.value = "${pair.a.name} and ${pair.b.name} marked as different places."
    }

    /** Merges [duplicate] into [keep]; its rounds move across. */
    fun merge(duplicate: AdminLocation, keep: AdminLocation) = act {
        val moved = admin.mergeLocation(duplicate.id, keep.id)
        runCatching { locations.refreshNames() }
        _message.value = "${duplicate.name} merged into ${keep.name} ($moved round${if (moved == 1) "" else "s"} moved)."
    }

    private fun act(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
                load()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _busy.value = false
            }
        }
    }
}

// ---------------- Shoot location map and page ----------------

/** Map of shoot locations: public ones plus your own private ones; ones you've shot at are highlighted. */
class LocationMapViewModel(
    private val repo: LocationPageRepository,
    accounts: AccountRepository,
    private val locationsRepo: LocationRepository? = null,
) : ViewModel() {
    private val _taken = MutableStateFlow<NearbyLocation?>(null)
    /** Pick mode: the name typed for a new location is already used; offer that one instead. */
    val taken: StateFlow<NearbyLocation?> = _taken.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }
    fun clearTaken() { _taken.value = null; _similar.value = null }

    private val _similar = MutableStateFlow<List<PlaceMatch>?>(null)
    /** 3.2.25: the new name might be a location already known: these are offered instead ("Add anyway" goes ahead). */
    val similar: StateFlow<List<PlaceMatch>?> = _similar.asStateFlow()

    /** "New location" on the map screen: a location at a tapped point, then the map reloads. [check] false: "Add anyway". */
    fun createNew(name: String, lat: Double, lon: Double, isPrivate: Boolean, check: Boolean = true, onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                repo.create(name, lat, lon, isPrivate, check)
                _similar.value = null
                _message.value = "${name.trim()} added" + if (isPrivate) " (private)." else "."
                onDone()
                load()
            } catch (e: LocationRepository.SimilarExists) {
                _similar.value = e.matches
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            }
        }
    }

    /** Pick mode: a new location at a point tapped on the map, given to [roundId]. */
    fun createAt(roundId: String, name: String, lat: Double, lon: Double, isPrivate: Boolean, check: Boolean = true, onDone: () -> Unit) {
        val repo = locationsRepo ?: return
        viewModelScope.launch {
            try {
                repo.nameAt(roundId, name, lat, lon, isPrivate, check, skip = _similar.value.orEmpty().map { it.id }.toSet())
                _similar.value = null
                onDone()
            } catch (e: LocationRepository.NameTaken) {
                _taken.value = e.existing
            } catch (e: LocationRepository.SimilarExists) {
                _similar.value = e.matches
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            }
        }
    }

    /** Pick mode: use the existing location offered after a name clash. */
    fun chooseExisting(roundId: String, location: NearbyLocation, onDone: () -> Unit) {
        val repo = locationsRepo ?: return
        viewModelScope.launch { repo.choose(roundId, location); onDone() }
    }

    /** Pick mode: sets [roundId]'s location to [location] (counts as an edit, so it re-uploads), then [onDone]. */
    fun choose(roundId: String, location: MapLocation, onDone: () -> Unit) {
        val repo = locationsRepo ?: return
        viewModelScope.launch {
            repo.choose(roundId, NearbyLocation(location.id, location.name, -1))
            onDone()
        }
    }

    val signedIn: StateFlow<Boolean> = accounts.account.map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), accounts.account.value != null)

    private val _locations = MutableStateFlow<Load<List<MapLocation>>>(Load.Loading)
    val locations: StateFlow<Load<List<MapLocation>>> = _locations.asStateFlow()

    private val _named = MutableStateFlow<List<MapLocation>>(emptyList())
    /** Name-only locations (3.0): not on the map, listed beside it. */
    val named: StateFlow<List<MapLocation>> = _named.asStateFlow()

    init {
        // 3.2.14: reload when a location changes elsewhere (put on the map from its page, moved by an Admin …).
        viewModelScope.launch { repo.changes.drop(1).collect { if (signedIn.value) load() } }
    }

    /** Place mode (3.0): puts a name-only location on the map at the point tapped, then [onDone]. [move] (3.2.14): Admins. */
    fun place(locationId: String, lat: Double, lon: Double, move: Boolean = false, onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                repo.place(locationId, lat, lon, move)
                _message.value = if (move) "It's moved." else "It's on the map."
                onDone()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            }
        }
    }

    // ---- 3.2.48 (Pete): a championship venue pin tapped – that year's shoot in brief, and your rounds there ----

    data class VenueInfo(
        val location: MapLocation,
        val summary: Load<uk.co.fieldarcheryscoring.data.ChampSummary>,
        val mine: List<uk.co.fieldarcheryscoring.data.local.RoundEntity>,
    )
    private val _venue = MutableStateFlow<VenueInfo?>(null)
    val venue: StateFlow<VenueInfo?> = _venue.asStateFlow()

    fun openVenue(loc: MapLocation) {
        val champs = loc.championship ?: return
        val year = loc.venueYear ?: return
        _venue.value = VenueInfo(loc, Load.Loading, emptyList())
        viewModelScope.launch {
            val mine = runCatching { locationsRepo?.myRoundsAt(loc.id, year) }.getOrNull().orEmpty()
            _venue.value = _venue.value?.takeIf { it.location == loc }?.copy(mine = mine)
        }
        viewModelScope.launch {
            val s = try {
                Load.Ready(repo.championshipSummary(champs, year))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            }
            _venue.value = _venue.value?.takeIf { it.location == loc }?.copy(summary = s)
        }
    }

    fun closeVenue() { _venue.value = null }

    /** 3.2.45: moves a championship year's venue pin to the point tapped, then [onDone]. */
    fun moveVenuePin(champs: String, year: Int, lat: Double, lon: Double, onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                repo.moveVenuePin(champs, year, lat, lon)
                _message.value = "It's moved."
                onDone()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            }
        }
    }

    fun load() {
        viewModelScope.launch { runCatching { repo.named() }.onSuccess { _named.value = it } }
        viewModelScope.launch {
            if (_locations.value !is Load.Ready) _locations.value = Load.Loading
            _locations.value = try {
                Load.Ready(repo.map() + runCatching { repo.venuePins() }.getOrDefault(emptyList()))   // 3.2.45: championship venues
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            }
        }
    }
}

/** One location: your rounds there, friends' rounds and stats there, all-archer stats per bow style. Nav arg "locationId". */
class LocationPageViewModel(private val repo: LocationPageRepository, saved: SavedStateHandle, handicap: HandicapRepository? = null) : ViewModel() {
    /** For handicap points of each bow style's averages (null until downloaded). */
    val handicapModel: StateFlow<HandicapModel?> = handicap?.model ?: MutableStateFlow(null)

    private val locationId: String = checkNotNull(saved["locationId"])

    private val _page = MutableStateFlow<Load<LocationPage>>(Load.Loading)
    val page: StateFlow<Load<LocationPage>> = _page.asStateFlow()

    init {
        // 3.2.14: reload after it's put on the map or moved (from this page's map screen) or changed elsewhere.
        viewModelScope.launch { repo.changes.drop(1).collect { load() } }
    }

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    // ---- 3.2.42 (Pete): a championship's page – one year's championship, or all years (null) ----
    private val _year = MutableStateFlow<Int?>(saved.get<Int>("champYear")?.takeIf { it > 0 })   // 3.2.45: 0 from the map = all years
    val year: StateFlow<Int?> = _year.asStateFlow()
    private val savedState = saved

    fun setYear(y: Int?) {
        if (y == _year.value) return
        _year.value = y
        savedState["champYear"] = y
        load()
    }

    /** Public shoot locations the phone knows (not championships), to choose a venue from. */
    fun venueChoices(): List<uk.co.fieldarcheryscoring.domain.KnownPlace> = repo.venueChoices()

    /** Admins and the Owner: where [y]'s championship was held – a shoot location ([venueId]) or a [name]; both null clears it. */
    fun setVenue(y: Int, venueId: String?, name: String?) {
        val champs = (_page.value as? Load.Ready)?.value?.location?.championship ?: return
        viewModelScope.launch {
            try {
                if (venueId == null && name.isNullOrBlank()) repo.clearVenue(champs, y) else repo.setVenue(champs, y, venueId, name?.trim())
                _message.value = if (venueId == null && name.isNullOrBlank()) "Venue for $y cleared." else "Venue for $y saved."
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            }
        }
    }

    /** 3.2.52 (Pete): Admins and the Owner take [y] off this championship (e.g. added for a year there wasn't one). */
    fun removeYear(y: Int) {
        val champs = (_page.value as? Load.Ready)?.value?.location?.championship ?: return
        viewModelScope.launch {
            try {
                val cleared = repo.removeChampionshipYear(champs, y)
                _message.value = "$y removed" + if (cleared > 0) " ($cleared round${if (cleared == 1) "" else "s"} no longer here)." else "."
                if (_year.value == y) setYear(null) else load()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            }
        }
    }

    init { load() }

    fun load(showSpinner: Boolean = false) {
        viewModelScope.launch {
            if (showSpinner) _refreshing.value = true
            _page.value = try {
                Load.Ready(repo.page(locationId, _year.value))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            } finally {
                _refreshing.value = false
            }
        }
    }

    /** The warning before making it private (3.2.12), while it's showing; null when not asking. */
    private val _askPrivate = MutableStateFlow<String?>(null)
    val askPrivate: StateFlow<String?> = _askPrivate.asStateFlow()

    private val _privacyBusy = MutableStateFlow(false)
    val privacyBusy: StateFlow<Boolean> = _privacyBusy.asStateFlow()

    /** One-off messages ("It's private now.", errors) for a snackbar. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    /** The Private switch (3.2.12): asks first when other archers have shot here. */
    fun togglePrivate(makePrivate: Boolean) {
        val loc = (_page.value as? Load.Ready)?.value?.location ?: return
        val warning = if (makePrivate) makePrivateWarning(loc.name, loc.otherArchers, loc.otherRounds) else null
        if (warning != null) _askPrivate.value = warning else changePrivate(makePrivate, confirm = false)
    }

    fun cancelPrivate() { _askPrivate.value = null }

    // ---- Merge into a public location (3.2.32, Pete): your private location, into a similar public one ----

    /** The public locations offered (null: not choosing). */
    private val _mergeTargets = MutableStateFlow<List<uk.co.fieldarcheryscoring.domain.PlaceMatch>?>(null)
    val mergeTargets: StateFlow<List<uk.co.fieldarcheryscoring.domain.PlaceMatch>?> = _mergeTargets.asStateFlow()
    /** The one picked, waiting for "Merge" to be confirmed. */
    private val _mergeInto = MutableStateFlow<uk.co.fieldarcheryscoring.domain.PlaceMatch?>(null)
    val mergeInto: StateFlow<uk.co.fieldarcheryscoring.domain.PlaceMatch?> = _mergeInto.asStateFlow()

    fun startMerge() {
        viewModelScope.launch {
            _privacyBusy.value = true
            try {
                _mergeTargets.value = repo.mergeTargets(locationId)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _privacyBusy.value = false
            }
        }
    }

    fun pickMerge(m: uk.co.fieldarcheryscoring.domain.PlaceMatch) { _mergeInto.value = m }
    fun cancelMerge() { _mergeTargets.value = null; _mergeInto.value = null }

    /** Merges it; the page then shows the public location (the server sends the kept one for a merged id). */
    fun merge() {
        val into = _mergeInto.value ?: return
        viewModelScope.launch {
            _privacyBusy.value = true
            try {
                val name = repo.mergeInto(locationId, into.id)
                cancelMerge()
                _message.value = "Merged into ${name.ifBlank { into.name }}. Your rounds there moved with it."
                load()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                cancelMerge()
                _message.value = e.friendlyMessage()
            } finally {
                _privacyBusy.value = false
            }
        }
    }

    /**
     * 3.2.33 (Pete): "It's a different place" on the banner: the similar public locations shown stop being suggested
     * (on every phone and the web) – a new similar one would still be.
     */
    fun notSame() {
        val shown = (_page.value as? Load.Ready)?.value?.location?.similarPublic.orEmpty()
        if (shown.isEmpty()) return
        viewModelScope.launch {
            _privacyBusy.value = true
            try {
                repo.notSame(locationId, shown.map { it.id })
                _message.value = if (shown.size == 1) "OK, ${shown[0].name} won't be suggested again." else "OK, they won't be suggested again."
                load()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _privacyBusy.value = false
            }
        }
    }

    // ---- 3.2.48 (Pete): Admins and the Owner take ownership of a public location ----

    fun takeOwnership() {
        viewModelScope.launch {
            _privacyBusy.value = true
            try {
                repo.takeOwnership(locationId)
                _message.value = "It's yours now."
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _privacyBusy.value = false
            }
        }
    }

    // ---- Delete (3.2.16): the archer who named it, or the Owner ----

    private val _askDelete = MutableStateFlow<String?>(null)
    /** The warning before deleting it, while asking; null otherwise. */
    val askDelete: StateFlow<String?> = _askDelete.asStateFlow()

    fun startDelete() {
        val loc = (_page.value as? Load.Ready)?.value?.location ?: return
        _askDelete.value = deleteLocationWarning(loc.name, loc.roundsHere)
    }

    fun cancelDelete() { _askDelete.value = null }

    /** Deletes it, then [onDeleted] (go back: the page has gone). */
    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _privacyBusy.value = true
            try {
                repo.delete(locationId)
                _askDelete.value = null
                onDeleted()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _askDelete.value = null
                _message.value = e.friendlyMessage()
            } finally {
                _privacyBusy.value = false
            }
        }
    }

    fun changePrivate(makePrivate: Boolean, confirm: Boolean) {
        val loc = (_page.value as? Load.Ready)?.value?.location ?: return
        viewModelScope.launch {
            _privacyBusy.value = true
            try {
                repo.setPrivate(locationId, makePrivate, confirm)
                _askPrivate.value = null
                _message.value = if (makePrivate) "It's private now." else "It's public now."
                load()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Someone shot there since the page loaded: ask with the server's numbers.
                if (e is ApiException && e.code == "others_shot_here") {
                    _askPrivate.value = makePrivateWarning(loc.name, e.body?.optInt("archers", 1) ?: 1, e.body?.optInt("rounds", 1) ?: 1)
                } else {
                    _message.value = e.friendlyMessage()
                }
            } finally {
                _privacyBusy.value = false
            }
        }
    }
}

// ---------------- Friends ----------------

/** A class and age group, for the location page's class filter (2.4). */
data class ClassChoice(val archerClass: ArcherClass, val ageGroup: AgeGroup) {
    val label: String get() = if (ageGroup == AgeGroup.ADULT) archerClass.displayName else "${ageGroup.displayName} ${archerClass.displayName}"
}

/** Something loaded from the server: still loading, failed with a message, or ready. */
/** 3.2.34: a page that's one server call ([fetch]): the Owner's System tile, Championships. */
class JsonPageViewModel(autoLoad: Boolean = true, private val fetch: suspend () -> org.json.JSONObject) : ViewModel() {
    private val _page = MutableStateFlow<Load<org.json.JSONObject>>(Load.Loading)
    val page: StateFlow<Load<org.json.JSONObject>> = _page.asStateFlow()
    private var started = false
    init { if (autoLoad) load() }
    /** 3.2.35: the first time it's shown (the Championships tab needs signal; the rest of Handicaps doesn't). */
    fun loadOnce() { if (!started) load() }
    fun load() {
        started = true
        viewModelScope.launch {
            _page.value = Load.Loading
            _page.value = try { Load.Ready(fetch()) } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            }
        }
    }
}

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Failed(val message: String) : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

private fun Throwable.friendlyMessage(): String = when (this) {
    is ApiException -> message
    else -> message ?: "Something went wrong. Try again."
}

/** Friends screen: add by username, incoming / outgoing requests, friends with summaries. */
class FriendsViewModel(
    private val friends: FriendsRepository,
    accounts: AccountRepository,
    handicap: HandicapRepository? = null,
    /** 3.2.23: names you give friends (this phone only). */
    private val names: uk.co.fieldarcheryscoring.data.ArcherNamesStore? = null,
) : ViewModel() {
    /** 3.2.23: what you call each friend on this phone (account id → name). */
    val localNames: StateFlow<Map<String, String>> = names?.names ?: MutableStateFlow(emptyMap())
    fun setName(archerId: String, name: String?) { names?.setName(archerId, name) }

    /** For each friend's handicap rating on the list (2.4; null until downloaded). */
    val handicapModel: StateFlow<HandicapModel?> = handicap?.model ?: MutableStateFlow(null)

    init { handicap?.let { viewModelScope.launch { it.refreshIfStale() } } }

    val signedIn: StateFlow<Boolean> = accounts.account.map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), accounts.account.value != null)

    private val _overview = MutableStateFlow<Load<FriendsOverview>>(Load.Loading)
    val overview: StateFlow<Load<FriendsOverview>> = _overview.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _offers = MutableStateFlow<List<RoundOffer>>(emptyList())
    /** Rounds friends have scored for you, waiting for an answer. */
    val offers: StateFlow<List<RoundOffer>> = _offers.asStateFlow()

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    /** One-off result message for a snackbar (request sent, accepted, errors). */
    val message: StateFlow<String?> = _message.asStateFlow()

    fun messageShown() { _message.value = null }
    fun onUsername(v: String) { _username.value = v.trim() }

    /** Pull to refresh, or reload after a change. */
    fun load(showSpinner: Boolean = false) {
        viewModelScope.launch {
            if (showSpinner) _refreshing.value = true
            _overview.value = try {
                val o = friends.overview()
                // Requests for rounds too (an older server without them just shows none).
                _offers.value = try {
                    friends.offers()
                } catch (e: ApiException) {
                    if (e.status == 404) emptyList() else throw e
                }
                Load.Ready(o)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (_overview.value is Load.Ready) {
                    _message.value = e.friendlyMessage()   // keep showing the last good list
                    _overview.value
                } else {
                    Load.Failed(e.friendlyMessage())
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun sendRequest() {
        val name = _username.value
        if (name.isEmpty()) return
        act {
            _message.value = friends.sendRequest(name)
            _username.value = ""
        }
    }

    fun accept(request: FriendRequest) = act {
        friends.accept(request.archerId)
        _message.value = "You and ${request.username} are now friends."
    }

    fun decline(request: FriendRequest) = act {
        friends.remove(request.archerId)
        _message.value = "Request from ${request.username} declined."
    }

    fun cancel(request: FriendRequest) = act {
        friends.remove(request.archerId)
        _message.value = "Request to ${request.username} cancelled."
    }

    fun acceptOffer(offer: RoundOffer) = act {
        friends.acceptOffer(offer.roundId)
        _message.value = "Round from ${offer.fromUsername} added to your history."
    }

    fun declineOffer(offer: RoundOffer) = act {
        friends.declineOffer(offer.roundId)
        _message.value = "Round from ${offer.fromUsername} declined."
    }

    /** Runs a change on the server, then reloads the list. */
    private fun act(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
                load()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _busy.value = false
            }
        }
    }
}

/** A friend's finished rounds, newest first. */
class FriendRoundsViewModel(
    private val friends: FriendsRepository,
    saved: SavedStateHandle,
    handicap: HandicapRepository? = null,
    names: uk.co.fieldarcheryscoring.data.ArcherNamesStore? = null,
) : ViewModel() {
    /** For handicap points and the friend's rating (null until downloaded). */
    val handicapModel: StateFlow<HandicapModel?> = handicap?.model ?: MutableStateFlow(null)

    val archerId: String = checkNotNull(saved["archerId"])
    val username: String = checkNotNull(saved["username"])
    /** 3.2.23: what you call them on this phone, if you've named them. */
    val localName: String? = names?.names?.value?.get(archerId)

    private val _rounds = MutableStateFlow<Load<List<FriendRoundSummary>>>(Load.Loading)
    val rounds: StateFlow<Load<List<FriendRoundSummary>>> = _rounds.asStateFlow()

    /** Their personal handicaps (2.9), from the friends overview; empty if it can't be had. */
    private val _handicaps = MutableStateFlow<List<PersonalHandicap.Handicap>>(emptyList())
    val handicaps: StateFlow<List<PersonalHandicap.Handicap>> = _handicaps.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init { load() }

    fun messageShown() { _message.value = null }

    fun load(showSpinner: Boolean = false) {
        viewModelScope.launch {
            if (showSpinner) _refreshing.value = true
            _rounds.value = try {
                Load.Ready(friends.rounds(archerId))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            } finally {
                _refreshing.value = false
            }
            _handicaps.value = try {
                PersonalHandicap.all(friends.overview().friends.firstOrNull { it.archerId == archerId }?.recent.orEmpty())
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                emptyList()
            }
        }
    }

    fun removeFriend(onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                friends.remove(archerId)
                onDone()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            }
        }
    }
}

/** One of a friend's scorecards, read-only. */
class FriendScorecardViewModel(private val friends: FriendsRepository, saved: SavedStateHandle, handicap: HandicapRepository? = null) : ViewModel() {
    /** For the round's handicap points (null until downloaded). */
    val handicapModel: StateFlow<HandicapModel?> = handicap?.model ?: MutableStateFlow(null)

    private val archerId: String = checkNotNull(saved["archerId"])
    private val roundId: String = checkNotNull(saved["roundId"])
    val username: String = checkNotNull(saved["username"])

    private val _round = MutableStateFlow<Load<Round>>(Load.Loading)
    val round: StateFlow<Load<Round>> = _round.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _round.value = Load.Loading
            _round.value = try {
                Load.Ready(friends.round(archerId, roundId))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            }
        }
    }
}

/** A round a friend scored for you, to look at before accepting or declining. Nav args "roundId", "username". */
class OfferViewModel(private val friends: FriendsRepository, saved: SavedStateHandle) : ViewModel() {
    private val roundId: String = checkNotNull(saved["roundId"])
    val username: String = checkNotNull(saved["username"])

    private val _round = MutableStateFlow<Load<Round>>(Load.Loading)
    val round: StateFlow<Load<Round>> = _round.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun messageShown() { _message.value = null }

    init { load() }

    fun load() {
        viewModelScope.launch {
            _round.value = Load.Loading
            _round.value = try {
                Load.Ready(friends.offerRound(roundId))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            }
        }
    }

    fun accept(onDone: () -> Unit) = act(onDone) { friends.acceptOffer(roundId) }

    fun decline(onDone: () -> Unit) = act(onDone) { friends.declineOffer(roundId) }

    private fun act(onDone: () -> Unit, block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
                onDone()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _busy.value = false
            }
        }
    }
}

// ---------------- Live groups (2.1) ----------------

/**
 * The lobby of a live group: the join code and QR, who's joined, and (host) Start. Nav arg "groupId".
 * Follows the group every few seconds; when the host starts, every phone goes to scoring.
 */
class LobbyViewModel(
    private val live: LiveGroupRepository,
    private val rounds: RoundRepository,
    saved: SavedStateHandle,
    /** 3.2.23: names you give other archers (this phone only). */
    private val names: uk.co.fieldarcheryscoring.data.ArcherNamesStore? = null,
) : ViewModel() {
    val groupId: String = checkNotNull(saved["groupId"])

    /** 3.2.23: what you call [archerId] on this phone; blank goes back to their username. */
    fun setName(archerId: String, name: String?) { names?.setName(archerId, name) }

    val poll: StateFlow<LivePoll?> = live.poll(groupId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    /** This phone's round in the group (scoring opens on it). */
    val myRoundId: String? get() = live.myMemberId(groupId)

    fun start() = act { live.start(groupId) }

    /** The host's phone has gone: this phone takes over as host (2.3.01). */
    fun takeOver() = act { live.takeOver(groupId) }

    /** Host: close the group and delete it here. A joined archer: leave it and delete the copy here. */
    fun cancel(onDone: () -> Unit) = act {
        val mine = myRoundId
        if (poll.value?.state?.isHost == true) live.close(groupId) else live.leave(groupId)
        mine?.let { rounds.deleteGroup(it) }
        onDone()
    }

    private fun act(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: ApiException) {
                _message.value = e.message
            } finally {
                _busy.value = false
            }
        }
    }
}

data class JoinForm(
    val code: String = "",
    val archerClass: ArcherClass? = null,
    val ageGroup: AgeGroup? = null,
    val bowStyle: BowStyle? = null,
    /** 3.2.24: the bow and arrows picked (null = the last used or only one; Equipment.NONE = none). */
    val bowId: String? = null,
    val arrowId: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
) {
    val isValid: Boolean get() = code.length == 6 && archerClass != null && ageGroup != null && bowStyle != null
}

/** Join a live group: type or scan the code, check class / age group / bow, join. */
class JoinViewModel(
    profiles: ProfileRepository,
    private val live: LiveGroupRepository,
    private val rounds: RoundRepository? = null,
    equipment: EquipmentRepository? = null,
) : ViewModel() {
    private val _form = MutableStateFlow(JoinForm())
    val form: StateFlow<JoinForm> = _form.asStateFlow()

    /** 3.2.24: the bows and arrows for the bow style picked (only shown with two or more). */
    val equipmentChoice: StateFlow<EquipmentChoice?> =
        equipmentChoices(equipment, rounds?.rounds ?: flowOf(emptyList()), _form.map { Triple(it.bowStyle, it.bowId, it.arrowId) }.distinctUntilChanged())
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun pickBow(id: String) = _form.update { it.copy(bowId = id, arrowId = null) }
    fun pickArrows(id: String) = _form.update { it.copy(arrowId = id) }

    init {
        viewModelScope.launch {
            val p = profiles.get()
            _form.update {
                it.copy(
                    archerClass = it.archerClass ?: p.archerClass,
                    ageGroup = it.ageGroup ?: resolveAgeGroup(p.ageGroupManual, p.dateOfBirth, LocalDate.now()),
                    bowStyle = it.bowStyle ?: p.mainBowStyle,
                )
            }
        }
    }

    fun update(change: (JoinForm) -> JoinForm) = _form.update(change)

    /** Typed or scanned text: keeps the code characters (a scanned QR holds more than the code). */
    fun onCode(text: String) = _form.update { it.copy(code = LiveGroupRepository.cleanCode(text), error = null) }

    fun join(onJoined: (String) -> Unit) {
        val f = _form.value
        if (!f.isValid || f.busy) return
        _form.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val groupId = live.join(f.code, f.archerClass!!, f.ageGroup!!, f.bowStyle!!)
                // 3.2.24: your bow and arrows on your round in the group.
                equipmentChoice.value?.let { c -> rounds?.useEquipmentInGroup(groupId, c.bowId, c.arrowId) }
                _form.update { it.copy(busy = false) }
                onJoined(groupId)
            } catch (e: ApiException) {
                _form.update { it.copy(busy = false, error = e.message) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // 3.2.22: anything else (phone-to-phone, an odd reply) says what went wrong instead of closing the app.
                android.util.Log.e("JoinViewModel", "Join failed", e)
                _form.update { it.copy(busy = false, error = "Couldn't join (${e.javaClass.simpleName}: ${e.message}). Try again, or type the code.") }
            }
        }
    }
}

// ---------------- Profile ----------------

data class RecoveryState(val busy: Boolean = false, val code: String? = null, val error: String? = null)

class ProfileViewModel(
    private val repo: ProfileRepository,
    private val accounts: AccountRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<Profile?>(null)
    val state: StateFlow<Profile?> = _state.asStateFlow()

    /** Signed-in account, or null when using the app offline only. */
    val account: StateFlow<Account?> = accounts.account

    /** What signing out would lose, for the dialog (null: nothing). */
    suspend fun signOutWarning(): String? = accounts.signOutWarning()

    /** Signs out (3.2.09: rounds put away, or with [remove] deleted from the phone), then [onDone]. */
    fun signOut(remove: Boolean, onDone: () -> Unit) = viewModelScope.launch {
        accounts.signOut(remove)
        _state.value = Profile()
        onDone()
    }

    private val _recovery = MutableStateFlow<RecoveryState>(RecoveryState())
    /** Making a new recovery code (2.4): busy, the code to show, or a problem. */
    val recovery: StateFlow<RecoveryState> = _recovery.asStateFlow()

    fun newRecoveryCode(password: String) {
        if (_recovery.value.busy) return
        _recovery.value = RecoveryState(busy = true)
        viewModelScope.launch {
            _recovery.value = try {
                RecoveryState(code = accounts.newRecoveryCode(password))
            } catch (e: ApiException) {
                RecoveryState(error = e.message)
            }
        }
    }

    fun recoveryDone() { _recovery.value = RecoveryState() }

    private val _deleting = MutableStateFlow(RecoveryState())
    /** Deleting the account (2.4.02): busy, or a problem (code unused). */
    val deleting: StateFlow<RecoveryState> = _deleting.asStateFlow()
    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    fun deleteAccount(password: String) {
        if (_deleting.value.busy) return
        _deleting.value = RecoveryState(busy = true)
        viewModelScope.launch {
            _deleting.value = try {
                accounts.deleteAccount(password)
                _deleted.value = true
                RecoveryState()
            } catch (e: ApiException) {
                RecoveryState(error = e.message)
            }
        }
    }

    fun deletedShown() { _deleted.value = false }

    init {
        viewModelScope.launch { _state.value = repo.get() }
    }

    fun update(change: (Profile) -> Profile) = _state.update { it?.let(change) }

    fun save(onDone: () -> Unit) {
        val p = _state.value ?: return
        viewModelScope.launch {
            repo.save(p)
            onDone()
        }
    }
}

// ---------------- Account (sign in / create account) ----------------

enum class AccountStep { USERNAME, EXISTING_USER, NEW_USER, RESET }

data class AccountUiState(
    val step: AccountStep = AccountStep.USERNAME,
    val username: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    /** Forgotten password (2.4): the recovery code or a reset code from an Admin. */
    val code: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val signedIn: Boolean = false,
    /** A recovery code to show once (after creating the account or a reset); the screen closes once it's been seen. */
    val recoveryCode: String? = null,
    /** 3.2.02: rounds on this phone that aren't on the account: how many, and the question to ask (3.2.09). */
    val askRounds: Int? = null,
    val askText: String? = null,
)

/**
 * Enter a username → the server says whether it exists →
 *  exists: "that username already exists" + password to sign in;
 *  new:    choose a password (typed twice) to create the account.
 */
class AccountViewModel(
    private val accounts: AccountRepository,
    profiles: ProfileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AccountUiState())
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    init {
        // Pre-fill any username typed into the old profile field.
        viewModelScope.launch {
            val saved = profiles.get().username.orEmpty()
            _state.update { if (it.username.isEmpty()) it.copy(username = saved) else it }
        }
    }

    fun onUsername(v: String) = _state.update { it.copy(username = v.trim(), error = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, error = null) }
    fun onConfirmPassword(v: String) = _state.update { it.copy(confirmPassword = v, error = null) }
    fun onCode(v: String) = _state.update { it.copy(code = v, error = null) }

    /** "Forgot your password?" (2.4). */
    fun forgotPassword() = _state.update { it.copy(step = AccountStep.RESET, password = "", confirmPassword = "", code = "", error = null) }

    /** The recovery code has been written down. */
    fun recoveryCodeSeen() = _state.update { it.copy(recoveryCode = null) }

    /** A sign-in waiting on [AccountUiState.askRounds]. */
    private var pending: SignInStep? = null

    /** Signed in, or a question first about rounds scored here while nobody was signed in (3.2.02). */
    private fun signedIn(step: SignInStep) {
        val ask = step.pending
        if (ask != null) {
            pending = step
            _state.update { it.copy(askRounds = ask.roundCount, askText = ask.question) }
        } else {
            _state.update { it.copy(signedIn = true, password = "", confirmPassword = "", code = "", recoveryCode = step.recoveryCode) }
        }
    }

    /** The answer: true adds the rounds to this account, false removes them, null cancels signing in. */
    fun answerRounds(keep: Boolean?) {
        val step = pending ?: return
        val ask = step.pending ?: return
        pending = null
        _state.update { it.copy(askRounds = null, askText = null) }
        if (keep == null) {
            viewModelScope.launch { accounts.cancelSignIn(ask) }
            return
        }
        launchCall {
            accounts.finishSignIn(ask, keep)
            signedIn(step.copy(pending = null))
        }
    }

    fun resetPassword() {
        val s = _state.value
        if (s.code.isBlank()) {
            _state.update { it.copy(error = "Enter your recovery code (or a reset code from an admin).") }
            return
        }
        AccountRules.newPasswordProblem(s.password, s.confirmPassword)?.let { problem ->
            _state.update { it.copy(error = problem) }
            return
        }
        launchCall {
            signedIn(accounts.resetPassword(s.username, s.code, s.password))
        }
    }

    /** Back to the username step (e.g. "use a different username"). */
    fun changeUsername() = _state.update {
        it.copy(step = AccountStep.USERNAME, password = "", confirmPassword = "", error = null)
    }

    fun continueWithUsername() {
        val username = _state.value.username
        if (!AccountRules.isValidUsername(username)) {
            _state.update { it.copy(error = AccountRules.USERNAME_HELP) }
            return
        }
        launchCall {
            val check = accounts.checkUsername(username)
            _state.update {
                it.copy(
                    username = check.username,
                    step = if (check.exists) AccountStep.EXISTING_USER else AccountStep.NEW_USER,
                )
            }
        }
    }

    fun signIn() {
        val s = _state.value
        if (s.password.isEmpty()) {
            _state.update { it.copy(error = "Enter your password.") }
            return
        }
        launchCall {
            signedIn(accounts.login(s.username, s.password))
        }
    }

    fun createAccount() {
        val s = _state.value
        AccountRules.newPasswordProblem(s.password, s.confirmPassword)?.let { problem ->
            _state.update { it.copy(error = problem) }
            return
        }
        launchCall {
            try {
                signedIn(accounts.register(s.username, s.password))
            } catch (e: ApiException) {
                if (e.code == "username_taken") {
                    // Someone took it in the meantime: switch to signing in.
                    _state.update { it.copy(step = AccountStep.EXISTING_USER, confirmPassword = "") }
                }
                throw e
            }
        }
    }

    /** Runs a server call with a busy spinner, turning failures into a message on screen. */
    private fun launchCall(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: ApiException) {
                _state.update { it.copy(error = e.message) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}

// ---------------- New round ----------------

data class NewRoundForm(
    val shootDate: LocalDate = LocalDate.now(),
    val targetCountText: String = "",
    /** Optional (2.7): the target the archer starts on, e.g. 12 on a 36-target course. Just noted on the scorecard. */
    val startTargetText: String = "",
    /** Optional (3.2.21, Pete): the archer's notes on their own round, only ever shown to them. */
    val notes: String = "",
    /** 3.2.24: the bow and arrows picked (null = not picked: the last used or only one; Equipment.NONE = none). */
    val bowId: String? = null,
    val arrowId: String? = null,
    val archerClass: ArcherClass? = null,
    /** Manual choice for this round; null = use the profile (manual or from date of birth). */
    val ageGroupChoice: AgeGroup? = null,
    val bowStyle: BowStyle? = null,
    val profile: Profile = Profile(),
    /** Group round scored on this phone (app 2.0): you plus [members]. */
    val group: Boolean = false,
    val members: List<GroupMemberDraft> = emptyList(),
    /** Live group (app 2.1): others join on their own phones with a code (no signal: phone to phone, 2.3). */
    val live: Boolean = false,
    val liveMethod: LiveMethod = LiveMethod.SINGLE,
    /** Live group: how many archers in all, including you and anyone added here (Start waits for them, 2.3.01). */
    val liveExpectedText: String = "",
    val starting: Boolean = false,
    val error: String? = null,
) {
    val targetCount: Int? get() = targetCountText.toIntOrNull()?.takeIf { it in 1..RoundRepository.MAX_TARGETS }

    /** The start target, if one was typed and it's a target on this round. */
    // 3.1.03 (Pete): any target on the course (an 18-target half can start at 19), not just up to the number shot.
    val startTarget: Int? get() = startTargetText.toIntOrNull()?.takeIf { n -> n in 1..RoundRepository.MAX_START_TARGET }
    val startTargetError: Boolean get() = startTargetText.isNotEmpty() && startTarget == null

    /** At least you and whoever's been added here; at most the group limit. */
    val liveExpectedRange: IntRange get() = (members.size + 1)..RoundRepository.MAX_GROUP
    val liveExpected: Int? get() = liveExpectedText.toIntOrNull()?.takeIf { it in liveExpectedRange }

    /** Room for more archers (the limit includes you). */
    val canAddMember: Boolean get() = members.size + 1 < RoundRepository.MAX_GROUP

    /** Age group from the profile for the shoot date. */
    val profileAgeGroup: AgeGroup?
        get() = resolveAgeGroup(profile.ageGroupManual, profile.dateOfBirth, shootDate)

    val ageGroup: AgeGroup? get() = ageGroupChoice ?: profileAgeGroup

    val ageGroupSource: String
        get() = when {
            ageGroupChoice != null -> "chosen for this round"
            profile.ageGroupManual != null -> "from profile"
            profile.dateOfBirth != null -> "from date of birth"
            else -> "not set"
        }

    val isValid: Boolean
        get() = targetCount != null && archerClass != null && ageGroup != null && bowStyle != null &&
            (!group || live || members.isNotEmpty()) && (!live || liveExpected != null) && !startTargetError
}

/** Someone being added to a group round: a friend (from your friends list) or a guest (name only). */
data class GroupMemberDraft(
    val key: String = java.util.UUID.randomUUID().toString(),
    val role: GroupRole,
    val name: String,
    val archerId: String? = null,
    val archerClass: ArcherClass,
    val ageGroup: AgeGroup,
    val bowStyle: BowStyle,
)

/**
 * 3.2.24: the bows and arrows to offer for a bow style and what's been picked ([pick]: bow style, bow id, arrows id),
 * starting on the last ones used with that bow style (your most recent round with it that had a bow, not [skipRound]).
 */
internal fun equipmentChoices(
    equipment: EquipmentRepository?,
    rounds: kotlinx.coroutines.flow.Flow<List<RoundSummary>>,
    pick: kotlinx.coroutines.flow.Flow<Triple<BowStyle?, String?, String?>>,
    skipRound: String? = null,
): kotlinx.coroutines.flow.Flow<EquipmentChoice> =
    combine(equipment?.bows ?: flowOf(emptyList()), equipment?.arrows ?: flowOf(emptyList()), rounds, pick) { b, a, rs, p ->
        val (style, bowId, arrowId) = p
        val last = rs.firstOrNull { it.id != skipRound && it.bowStyle == style && it.bowId != null }
        Equipment.choose(b, a, style, bowId, arrowId, last?.bowId, last?.arrowId)
    }

/**
 * 3.2.43 (Pete): the shoot location on the new round screen. GPS fills in the nearest known location within the
 * catchment; the archer can change it, name a new one, or have none (it can be set later in Round details).
 */
data class SetupLocation(
    /** Taking a position / asking the server. */
    val finding: Boolean = false,
    /** Tried: no position (no permission, GPS off or no fix). */
    val noFix: Boolean = false,
    val fixLat: Double? = null,
    val fixLon: Double? = null,
    /** Known locations near the position, nearest first; [offline]: from the phone's copy. */
    val nearby: List<NearbyLocation> = emptyList(),
    val offline: Boolean = false,
    /** The location chosen (null: none). */
    val id: String? = null,
    val name: String? = null,
    val distanceMetres: Int? = null,
    /** Filled in from GPS (not picked by hand). */
    val auto: Boolean = false,
    /** Picked by hand (GPS no longer changes it). */
    val manual: Boolean = false,
    /** A new name with no signal: made when there's signal. */
    val pending: PendingPlace? = null,
    /** A new name that might be a location already known: pick one, or say it's new. */
    val similar: List<PlaceMatch>? = null,
    val similarFor: PendingPlace? = null,
    val busy: Boolean = false,
    val error: String? = null,
) {
    val label: String? get() = name ?: pending?.let { "${it.name} (added when there's signal)" }
}

class NewRoundViewModel(
    private val profiles: ProfileRepository,
    private val rounds: RoundRepository,
    private val locations: LocationRepository,
    private val type: RoundType = RoundType.BIG_GAME,
    private val accountStore: AccountStore? = null,
    private val live: LiveGroupRepository? = null,
    private val equipment: EquipmentRepository? = null,
) : ViewModel() {
    private val _form = MutableStateFlow<NewRoundForm?>(null)
    val form: StateFlow<NewRoundForm?> = _form.asStateFlow()

    /** 3.2.24: the bows and arrows for the bow style picked (only shown with two or more). */
    val equipmentChoice: StateFlow<EquipmentChoice?> =
        equipmentChoices(equipment, rounds.rounds, _form.map { Triple(it?.bowStyle, it?.bowId, it?.arrowId) }.distinctUntilChanged())
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun pickBow(id: String) = update { it.copy(bowId = id, arrowId = null) }
    fun pickArrows(id: String) = update { it.copy(arrowId = id) }

    /** Signed in: friends can be added to a group (else guests only). */
    val signedIn: Boolean get() = accountStore?.account?.value != null

    /** Your friends as last fetched (works with no signal), for adding to a group. */
    fun friends(): List<CachedFriend> = accountStore?.cachedFriends().orEmpty().sortedBy { it.username.lowercase() }

    fun addMember(m: GroupMemberDraft) = update { f ->
        if (!f.canAddMember || (m.archerId != null && f.members.any { it.archerId == m.archerId })) f
        else f.copy(members = f.members + m)
    }

    fun replaceMember(m: GroupMemberDraft) = update { f -> f.copy(members = f.members.map { if (it.key == m.key) m else it }) }

    fun removeMember(key: String) = update { f -> f.copy(members = f.members.filterNot { it.key == key }) }

    /** Scoring order: move someone up or down the list (you're always first). */
    fun moveMember(key: String, by: Int) = update { f ->
        val i = f.members.indexOfFirst { it.key == key }
        val j = i + by
        if (i < 0 || j !in f.members.indices) f
        else f.copy(members = f.members.toMutableList().apply { add(j, removeAt(i)) })
    }

    init {
        // Follow profile changes (e.g. after "Edit profile"), filling anything not yet chosen.
        viewModelScope.launch {
            profiles.profile.collect { p ->
                _form.update { f ->
                    (f ?: NewRoundForm()).let {
                        it.copy(
                            profile = p,
                            archerClass = it.archerClass ?: p.archerClass,
                            bowStyle = it.bowStyle ?: p.mainBowStyle,
                        )
                    }
                }
            }
        }
    }

    fun update(change: (NewRoundForm) -> NewRoundForm) = _form.update { it?.let(change) }

    // ---- 3.2.43 (Pete): the shoot location, chosen here ----

    private val _location = MutableStateFlow(SetupLocation())
    val location: StateFlow<SetupLocation> = _location.asStateFlow()

    /** Takes a position and fills in the nearest known location (unless one was picked by hand). Needs an account. */
    fun findLocation() {
        if (!signedIn || _location.value.finding) return
        _location.update { it.copy(finding = true, noFix = false, error = null) }
        viewModelScope.launch {
            val fix = locations.fixNow()
            if (fix == null) { _location.update { it.copy(finding = false, noFix = true) }; return@launch }
            _location.update { it.copy(fixLat = fix.latitude, fixLon = fix.longitude) }
            try {
                val (list, offline) = locations.nearbyAt(fix.latitude, fix.longitude)
                val nearest = list.firstOrNull { it.distanceMetres <= LocationMatch.CATCHMENT_METRES }
                _location.update { l ->
                    val fill = !l.manual && nearest != null
                    l.copy(finding = false, nearby = list, offline = offline,
                        id = if (fill) nearest!!.id else l.id, name = if (fill) nearest!!.name else l.name,
                        distanceMetres = if (fill) nearest!!.distanceMetres else l.distanceMetres, auto = fill || l.auto)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _location.update { it.copy(finding = false, error = e.friendlyMessage()) }
            }
        }
    }

    /** Every location the phone knows, by name, to choose from. */
    fun knownPlaces(): List<uk.co.fieldarcheryscoring.domain.KnownPlace> = locations.knownPlaces()

    fun chooseLocation(id: String, name: String, distanceMetres: Int? = null) = _location.update {
        it.copy(id = id, name = name, distanceMetres = distanceMetres, auto = false, manual = true, pending = null, similar = null, similarFor = null, error = null)
    }

    fun clearLocation() = _location.update {
        it.copy(id = null, name = null, distanceMetres = null, auto = false, manual = true, pending = null, similar = null, similarFor = null)
    }

    /**
     * A new location: at the phone's position (no position: name only). With signal it's made now, asking first about
     * similar ones; with none it's kept and made when there's signal. [onDone] when it's chosen.
     */
    fun nameNewLocation(name: String, isPrivate: Boolean, skip: Set<String> = emptySet(), onDone: () -> Unit = {}) {
        val l = _location.value
        val p = PendingPlace(name.trim(), isPrivate, l.fixLat == null, l.fixLat, l.fixLon, skip)
        _location.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val made = locations.createPlace(p.name, isPrivate, p.latitude, p.longitude, check = true, skip = skip)
                chooseLocation(made.id, made.name)
                onDone()
            } catch (e: LocationRepository.SimilarExists) {
                _location.update { it.copy(similar = e.matches, similarFor = p) }
            } catch (e: LocationRepository.NameTaken) {
                chooseLocation(e.existing.id, e.existing.name)
                _location.update { it.copy(error = "There's already a location called ${e.existing.name}, so that's used.") }
                onDone()
            } catch (e: ApiException) {
                if (!e.isNetwork) {
                    _location.update { it.copy(error = e.message) }
                } else {
                    // No signal: check the phone's copy, then keep the name for later.
                    val local = LocationMatch.matches(p.name, p.latitude, p.longitude, locations.knownPlaces(), skip)
                    if (local.isNotEmpty()) _location.update { it.copy(similar = local, similarFor = p) }
                    else {
                        _location.update { it.copy(id = null, name = null, distanceMetres = null, auto = false, manual = true, pending = p) }
                        onDone()
                    }
                }
            } finally {
                _location.update { it.copy(busy = false) }
            }
        }
    }

    /** The answer to "Is it one of these?": [use] one, or null: it's a new place after all. */
    fun settleSimilar(use: PlaceMatch?, onDone: () -> Unit = {}) {
        val p = _location.value.similarFor ?: return
        if (use != null) { chooseLocation(use.id, use.name, use.distanceMetres); onDone(); return }
        val skip = p.skip + _location.value.similar.orEmpty().map { it.id }
        _location.update { it.copy(similar = null, similarFor = null) }
        nameNewLocation(p.name, p.isPrivate, skip, onDone)
    }

    fun cancelSimilar() = _location.update { it.copy(similar = null, similarFor = null) }

    private suspend fun applyLocation(roundId: String) {
        val l = _location.value
        locations.applySetup(roundId, l.id, l.name, l.pending, l.fixLat, l.fixLon)
    }

    /**
     * Live group: makes the group on this phone (with a join code), then [onLive] opens the lobby. With no signal the
     * others join phone to phone and the server is told later (2.3); nothing is kept if the server turns the group down.
     */
    fun startLive(onLive: (String) -> Unit) {
        val f = _form.value ?: return
        val repo = live ?: return
        if (!f.isValid || f.starting) return
        update { it.copy(starting = true, error = null) }
        viewModelScope.launch {
            val groupId = java.util.UUID.randomUUID().toString()
            val ownId = rounds.createGroupRound(
                f.shootDate, f.targetCount!!, f.archerClass!!, f.ageGroup!!, f.bowStyle!!, type,
                f.members.map { NewGroupMember(it.role, it.name, it.archerId, it.archerClass, it.ageGroup, it.bowStyle) },
                groupId = groupId, live = true, startTarget = f.startTarget, notes = f.notes,
                bowId = equipmentChoice.value?.bowId, arrowId = equipmentChoice.value?.arrowId,
            )
            try {
                repo.create(groupId, f.liveMethod, f.liveExpected ?: 0)
                applyLocation(ownId)   // 3.2.43: chosen on this screen (the host's, for everyone)
                update { it.copy(starting = false) }
                onLive(groupId)
            } catch (e: ApiException) {
                rounds.deleteGroup(ownId)
                update { it.copy(starting = false, error = e.message) }
            }
        }
    }

    fun start(onCreated: (String) -> Unit) {
        val f = _form.value ?: return
        if (!f.isValid) return
        viewModelScope.launch {
            val id = if (f.group) {
                rounds.createGroupRound(
                    f.shootDate, f.targetCount!!, f.archerClass!!, f.ageGroup!!, f.bowStyle!!, type,
                    f.members.map { NewGroupMember(it.role, it.name, it.archerId, it.archerClass, it.ageGroup, it.bowStyle) },
                    startTarget = f.startTarget, notes = f.notes,
                    bowId = equipmentChoice.value?.bowId, arrowId = equipmentChoice.value?.arrowId,
                )
            } else {
                rounds.createRound(
                    f.shootDate, f.targetCount!!, f.archerClass!!, f.ageGroup!!, f.bowStyle!!, type, f.startTarget, f.notes,
                    bowId = equipmentChoice.value?.bowId, arrowId = equipmentChoice.value?.arrowId,
                )
            }
            // 3.2.43 (Pete): the location chosen on this screen (a group: every card).
            applyLocation(id)
            onCreated(id)
        }
    }
}

// ---------------- Shoot location (scoring screen and scorecard) ----------------

/**
 * The location sheet for one of this archer's rounds: "Not here?" list, naming a new location, or
 * taking a position now for a round that has none. Nav argument "roundId".
 */
class RoundLocationViewModel(
    private val locations: LocationRepository,
    accounts: AccountRepository,
    saved: SavedStateHandle,
    private val pages: LocationPageRepository? = null,
) : ViewModel() {
    private val roundId: String = checkNotNull(saved["roundId"])

    private val _known = MutableStateFlow<List<MapLocation>>(emptyList())
    /** Every location you can use (public ones, your own private ones and name-only ones), by name, for the drop-down. */
    val known: StateFlow<List<MapLocation>> = _known.asStateFlow()

    fun chooseKnown(location: MapLocation, onDone: () -> Unit) =
        choose(NearbyLocation(location.id, location.name, -1), onDone)

    val signedIn: StateFlow<Boolean> = accounts.account.map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), accounts.account.value != null)

    private val _nearby = MutableStateFlow<Load<List<NearbyLocation>>>(Load.Loading)
    val nearby: StateFlow<Load<List<NearbyLocation>>> = _nearby.asStateFlow()

    private val _hasFix = MutableStateFlow(true)
    /** False when the round has no GPS position, so the sheet offers "Get position now". */
    val hasFix: StateFlow<Boolean> = _hasFix.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Set when the name typed is already used: offer that location instead. */
    private val _taken = MutableStateFlow<NearbyLocation?>(null)
    val taken: StateFlow<NearbyLocation?> = _taken.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun messageShown() { _message.value = null }

    val hasPermission: Boolean get() = locations.hasPermission()

    /**
     * 3.2.25: a new name that might be a location already known: the suggestions, and what was being named (to go ahead
     * with "It's a new place").
     */
    data class Similar(val matches: List<PlaceMatch>, val offline: Boolean, val name: String, val isPrivate: Boolean, val noPin: Boolean)

    private val _similar = MutableStateFlow<Similar?>(null)
    val similar: StateFlow<Similar?> = _similar.asStateFlow()

    private val _offline = MutableStateFlow(false)
    /** 3.2.25: Nearby / Known locations came from the phone's copy (no signal). */
    val offline: StateFlow<Boolean> = _offline.asStateFlow()

    /** Called when the sheet opens. */
    fun load() {
        _taken.value = null
        _similar.value = null
        pages?.let { repo ->
            viewModelScope.launch {
                runCatching { repo.knownOrCached() }.onSuccess { (list, cached) -> _known.value = list; if (cached) _offline.value = true }
            }
        }
        viewModelScope.launch {
            _hasFix.value = locations.hasFix(roundId)
            if (!_hasFix.value) { _nearby.value = Load.Ready(emptyList()); return@launch }
            _nearby.value = Load.Loading
            _nearby.value = try {
                val (list, cached) = locations.nearbyOrCached(roundId)
                _offline.value = cached
                Load.Ready(list)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendlyMessage())
            }
        }
    }

    /** 3.2.25: "It's a new place": makes the new location after all (or keeps it for when there's signal). */
    fun nameAnyway(onDone: () -> Unit) {
        val s = _similar.value ?: return
        val skip = s.matches.map { it.id }.toSet()
        act {
            _similar.value = null
            if (s.noPin) locations.nameOnly(roundId, s.name, s.isPrivate, check = false, skip = skip)
            else locations.name(roundId, s.name, s.isPrivate, check = false, skip = skip)
            onDone()
        }
    }

    /** 3.2.25: use a suggested location instead. */
    fun useMatch(m: PlaceMatch, onDone: () -> Unit) {
        _similar.value = null
        choose(NearbyLocation(m.id, m.name, m.distanceMetres ?: -1), onDone)
    }

    /** 3.2.25: the archer's answer for a location they named with no signal ([use] null: keep their own). */
    fun settlePending(use: PlaceMatch?, onDone: () -> Unit) = act {
        locations.settlePending(roundId, use)
        onDone()
    }

    fun clearSimilar() { _similar.value = null }

    fun captureNow() = act {
        if (locations.captureNow(roundId)) load()
        else _message.value = "Couldn't get a GPS position. Check location is on and try again outside."
    }

    fun choose(location: NearbyLocation, onDone: () -> Unit) = act {
        locations.choose(roundId, location)
        onDone()
    }

    fun name(name: String, isPrivate: Boolean, onDone: () -> Unit) = act {
        try {
            locations.name(roundId, name, isPrivate)
            onDone()
        } catch (e: LocationRepository.NameTaken) {
            _taken.value = e.existing
        } catch (e: LocationRepository.SimilarExists) {
            _similar.value = Similar(e.matches, e.offline, name.trim(), isPrivate, noPin = false)
        }
    }

    /** 3.0: a new location with a name and no map pin. */
    fun nameOnly(name: String, isPrivate: Boolean, onDone: () -> Unit) = act {
        try {
            locations.nameOnly(roundId, name, isPrivate)
            onDone()
        } catch (e: LocationRepository.NameTaken) {
            _taken.value = e.existing
        } catch (e: LocationRepository.SimilarExists) {
            _similar.value = Similar(e.matches, e.offline, name.trim(), isPrivate, noPin = true)
        }
    }

    fun clearTaken() { _taken.value = null }

    private fun act(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.friendlyMessage()
            } finally {
                _busy.value = false
            }
        }
    }
}

// ---------------- Edit round details ----------------

data class EditRoundForm(
    val shootDate: LocalDate,
    val targetCountText: String,
    val archerClass: ArcherClass,
    val ageGroup: AgeGroup,
    val bowStyle: BowStyle,
    /** Optional (2.7): the target the round started on. */
    val startTargetText: String = "",
    /** As the round is now, to warn about removing scored targets. */
    val original: Round,
    /** In a group: whose round this is ("You", a friend or a guest); null when it's not a group round. */
    val groupName: String? = null,
    /** 3.2.21: notes, on the archer's own round only ([canNote]: not a friend's, a guest's or another phone's card). */
    val notes: String = "",
    val canNote: Boolean = true,
    /** 3.2.24: the bow and arrows (own round only, like notes); Equipment.NONE = none. */
    val bowId: String? = null,
    val arrowId: String? = null,
) {
    val targetCount: Int? get() = targetCountText.toIntOrNull()?.takeIf { it in 1..RoundRepository.MAX_TARGETS }

    /** Scored targets that a lower target count would remove. */
    val scoredRemoved: List<Int>
        get() = targetCount?.let { n -> original.targets.filter { it.targetNo > n && it.isComplete }.map { it.targetNo } }.orEmpty()

    /** More targets on a finished round reopens it. */
    val reopens: Boolean get() = (targetCount ?: 0) > original.targetCount && original.status == RoundStatus.COMPLETED

    // 3.1.03 (Pete): any target on the course (an 18-target half can start at 19), not just up to the number shot.
    val startTarget: Int? get() = startTargetText.toIntOrNull()?.takeIf { n -> n in 1..RoundRepository.MAX_START_TARGET }
    val startTargetError: Boolean get() = startTargetText.isNotEmpty() && startTarget == null

    val changed: Boolean
        get() = shootDate != original.shootDate || targetCount != original.targetCount || archerClass != original.archerClass ||
            ageGroup != original.ageGroup || bowStyle != original.bowStyle || startTarget != original.startTarget ||
            notesChanged

    val notesChanged: Boolean get() = canNote && RoundRepository.cleanNotes(notes) != original.notes
}

/** Edit a round's details: date, number of targets, class, age group, bow style. Nav arg "roundId". */
class EditRoundViewModel(
    private val rounds: RoundRepository,
    saved: SavedStateHandle,
    equipment: EquipmentRepository? = null,
) : ViewModel() {
    private val roundId: String = checkNotNull(saved["roundId"])

    private val _form = MutableStateFlow<EditRoundForm?>(null)
    val form: StateFlow<EditRoundForm?> = _form.asStateFlow()

    /** 3.2.43: the round as it is now, for its location (changed from here, saved straight away). */
    val liveRound: StateFlow<Round?> = rounds.round(roundId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 3.2.24: the bows and arrows for the bow style, starting on the round's own (own round only). */
    val equipmentChoice: StateFlow<EquipmentChoice?> =
        equipmentChoices(equipment, rounds.rounds, _form.map { Triple(it?.bowStyle, it?.bowId, it?.arrowId) }.distinctUntilChanged(), skipRound = roundId)
            .map { c -> c.takeIf { _form.value?.canNote == true } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun pickBow(id: String) = update { it.copy(bowId = id, arrowId = null) }
    fun pickArrows(id: String) = update { it.copy(arrowId = id) }

    init {
        viewModelScope.launch {
            val r = rounds.round(roundId).first { it != null }!!
            val member = rounds.group(roundId).first().firstOrNull { it.roundId == roundId }
            _form.value = EditRoundForm(r.shootDate, r.targetCount.toString(), r.archerClass, r.ageGroup, r.bowStyle,
                r.startTarget?.toString().orEmpty(), r, member?.name,
                notes = r.notes.orEmpty(), canNote = member == null || member.role == GroupRole.SCORER,
                bowId = r.bowId ?: Equipment.NONE, arrowId = r.arrowId ?: Equipment.NONE)
        }
    }

    fun update(change: (EditRoundForm) -> EditRoundForm) = _form.update { it?.let(change) }

    fun save(onDone: () -> Unit) {
        val f = _form.value ?: return
        val count = f.targetCount ?: return
        if (f.startTargetError) return
        viewModelScope.launch {
            rounds.updateDetails(roundId, f.shootDate, count, f.archerClass, f.ageGroup, f.bowStyle, f.startTarget)
            if (f.notesChanged) rounds.setNotes(roundId, f.notes)
            equipmentChoice.value?.let { c -> rounds.setEquipment(roundId, c.bowId, c.arrowId) }
            onDone()
        }
    }
}

// ---------------- Scoring ----------------

/** A check by hand (2.3): five targets to compare aloud with the other scorer, card by card. */
data class ManualCheck(val targets: List<Int>, val cards: List<Card>, val others: List<String>) {
    /** [points] for each of [targets] (null: not entered here for this card). */
    data class Card(val memberId: String, val name: String, val points: List<Int?>) {
        val total: Int get() = points.sumOf { it ?: 0 }
    }
}

/**
 * What scanning the other scorer's check QR found (2.8). [problem]: the QR couldn't be used. Otherwise [matched]
 * scores were the same and are saved here as checked; [differences] and [notInTheirs] are lines to show.
 */
data class QrCheckOutcome(
    val problem: String? = null,
    val other: String = "",
    val matched: Int = 0,
    val differences: List<String> = emptyList(),
    val notInTheirs: List<String> = emptyList(),
)

class ScoringViewModel(
    private val rounds: RoundRepository,
    private val saved: SavedStateHandle,
    private val liveRepo: LiveGroupRepository? = null,
    private val options: uk.co.fieldarcheryscoring.data.ScoringOptionsStore? = null,
    /** 3.2.23: names you give other archers (this phone only). */
    private val names: uk.co.fieldarcheryscoring.data.ArcherNamesStore? = null,
) : ViewModel() {
    val localNames: StateFlow<Map<String, String>> = names?.names ?: MutableStateFlow(emptyMap())
    fun setName(archerId: String, name: String?) { names?.setName(archerId, name) }

    /** 3.2.20: which figures to show for your card and other archers' cards (⋮ → Display options, kept on the phone). */
    val display: StateFlow<ScoringDisplay> = options?.display ?: MutableStateFlow(ScoringDisplay())
    fun setDisplay(d: ScoringDisplay) { options?.setDisplay(d) }

    /** The round opened from the nav route (in a group, whoever was tapped; usually the scorer's own round). */
    val startRoundId: String = checkNotNull(saved["roundId"])

    // ---- Editing a finished round (3.2.07, Pete): Save keeps the changes, Cancel puts the scores back ----

    /** The scores as they were when the screen opened, if the round was finished (otherwise this isn't editing). */
    private var before: List<Round>? = null
    private val _editing = MutableStateFlow(false)
    /** Editing a finished round: Cancel / Save in the top bar, and Back asks first if anything changed. */
    val editing: StateFlow<Boolean> = _editing.asStateFlow()

    init {
        viewModelScope.launch {
            if (rounds.get(startRoundId)?.status == RoundStatus.COMPLETED) {
                before = rounds.snapshot(startRoundId)
                _editing.value = true
            }
        }
    }

    /** Anything changed since the screen opened? */
    suspend fun hasChanges(): Boolean = before?.let { rounds.changedSince(it) } ?: false

    /** Save: the changes are already kept as they're made; just finish editing. */
    fun saveEdits(onDone: () -> Unit) {
        before = null
        _editing.value = false
        onDone()
    }

    /** Cancel: every score back as it was when the screen opened, then [onDone]. */
    fun cancelEdits(onDone: () -> Unit) {
        val b = before
        before = null
        _editing.value = false
        viewModelScope.launch {
            b?.let { rounds.restore(it) }
            onDone()
        }
    }

    /** The round being scored now: in a group this moves from archer to archer. */
    private val _roundId = MutableStateFlow(saved.get<String>(KEY_CURRENT) ?: startRoundId)
    val roundId: StateFlow<String> = _roundId.asStateFlow()

    /** Everyone in the group, in scoring order (empty when it's not a group round). */
    val group: StateFlow<List<GroupMember>> = rounds.group(startRoundId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- Live groups (2.1): scores go to the server, other phones' scores come back every few seconds ----

    private var liveGroupId: String? = null
    private val _live = MutableStateFlow<LivePoll?>(null)
    /** The live group, if this is one (null otherwise). */
    val live: StateFlow<LivePoll?> = _live.asStateFlow()

    /** Double / 3+ scorers: this phone's own entries by (target, card), shown until both scorers match. */
    private val _mineHere = MutableStateFlow<Map<Pair<Int, String>, TargetScore>>(emptyMap())

    /**
     * The round on screen. Double / 3+ scorers: for a card this phone scores, its own entries are shown on top of the
     * saved (matched) scores, so you see what you entered while waiting for the other scorer.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val round: StateFlow<Round?> = combine(_roundId.flatMapLatest { rounds.round(it) }, _mineHere, _live) { r, mine, poll ->
        val s = poll?.state
        if (r == null || s == null || !s.checked || !s.canScore(r.id)) return@combine r
        val entered = mine.filterKeys { it.second == r.id }.mapKeys { it.key.first }
        if (entered.isEmpty()) r
        else r.copy(targets = (r.targets.associateBy { it.targetNo } + entered).values.sortedBy { it.targetNo })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Double / 3+ scorers: where the card on screen has got to on this target (waiting, doesn't match, saved). */
    fun checkText(): String? {
        val s = _live.value?.state ?: return null
        val n = _targetNo.value
        val id = _roundId.value
        return s.checkText(n, id, iEntered = s.canScore(id) && _mineHere.value.containsKey(n to id))
    }

    /** True when the two scorers' entries for the card on screen differ. */
    fun checkMismatch(): Boolean = _live.value?.state?.cells?.get(_targetNo.value to _roundId.value) == "MISMATCH"

    /** Targets put off with "Not now" (asked again once the next target is scored). */
    private val _snoozed = MutableStateFlow<Pair<List<Int>, Int>?>(null)

    /**
     * Double / 3+ scorers with no way to the other scorer (2.3, Pete): every five targets entered here that haven't been
     * compared, a prompt to compare them by hand. Null when none is due.
     */
    val manualCheck: StateFlow<ManualCheck?> = combine(_live, _snoozed) { poll, snoozed ->
        val s = poll?.state ?: return@combine null
        if (poll.inTouch) return@combine null
        val mine = s.entries.count { it.scorerMemberId == s.myMemberId }
        val due = s.dueManualCheck().takeIf { it.isNotEmpty() } ?: return@combine null
        if (snoozed != null && snoozed.first == due && snoozed.second >= mine) return@combine null
        val waiting = s.myWaiting(due)
        if (waiting.isEmpty()) return@combine null
        val cards = waiting.keys.map { it.second }.distinct().sortedBy { s.member(it)?.sortOrder ?: 0 }
        ManualCheck(
            targets = due,
            cards = cards.map { card ->
                val name = s.member(card)?.let { if (it.memberId == s.myMemberId) "${it.name} (you)" else s.nameOf(it) } ?: "?"
                ManualCheck.Card(card, name, due.map { waiting[it to card] })
            },
            others = s.otherScorerNames(cards),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The scorers agree on the targets in the prompt: saved here (compared again when the other phone is back). */
    fun manualCheckAgreed() {
        val c = manualCheck.value ?: return
        val gid = liveGroupId ?: return
        val cells = c.cards.flatMap { card -> c.targets.filterIndexed { i, _ -> card.points[i] != null }.map { it to card.memberId } }.toSet()
        viewModelScope.launch { liveRepo?.markChecked(gid, cells) }
    }

    /**
     * Checking by QR (2.8): this phone's own complete entries for cards shared with another scorer that are still
     * waiting for the other scorer's, as (target, card) → score. [includeChecked]: also those already checked by hand
     * (the other phone may not have checked them yet).
     */
    private fun waitingForCheck(s: LiveGroupState, includeChecked: Boolean): Map<Pair<Int, String>, TargetScore> = s.entries
        .filter { it.scorerMemberId == s.myMemberId && s.member(it.cardMemberId)?.scorers.orEmpty().size >= 2 && it.target.isComplete }
        .filter { s.cells[it.targetNo to it.cardMemberId] == LiveRules.WAITING }
        .filter { includeChecked || (it.targetNo to it.cardMemberId) !in s.manualChecks }
        .associate { (it.targetNo to it.cardMemberId) to it.target }

    /** Double / 3+ scorers with no way to the other scorer: checking by QR is offered (2.8). */
    fun canCheckByQr(): Boolean {
        val poll = _live.value ?: return false
        val s = poll.state ?: return false
        return s.checked && s.started && !poll.inTouch
    }

    /** The QR the other scorer scans: this phone's entries waiting to be compared (null when there's no group). */
    fun checkQrText(): String? {
        val s = _live.value?.state ?: return null
        return LiveCheckQr.encode(s.groupId, s.myMemberId, waitingForCheck(s, includeChecked = true).map { (k, t) -> k.second to t })
    }

    /** How many scores [checkQrText] holds. */
    fun checkQrCount(): Int = _live.value?.state?.let { waitingForCheck(it, includeChecked = true).size } ?: 0

    /** The other scorer's check QR was scanned: compare, and save the ones that match as checked (as "They agree"). */
    fun checkScanned(text: String): QrCheckOutcome {
        val s = _live.value?.state ?: return QrCheckOutcome(problem = "The group isn't loaded yet.")
        val gid = liveGroupId ?: return QrCheckOutcome(problem = "The group isn't loaded yet.")
        val p = LiveCheckQr.decode(text) ?: return QrCheckOutcome(
            problem = if (text.trim().startsWith("fieldarchery:join:")) "That's a group's join QR. Scan the QR the other scorer shows with Show my QR."
            else "That isn't a score check QR. Scan the QR the other scorer shows with Show my QR.",
        )
        val mine = waitingForCheck(s, includeChecked = false)
        if (mine.isEmpty()) return QrCheckOutcome(problem = "Nothing on this phone is waiting to be checked.")
        LiveCheckQr.problem(p, s.groupId, s.myMemberId, mine.keys.map { it.second }.distinct()) { s.member(it)?.scorers.orEmpty() }
            ?.let { return QrCheckOutcome(problem = it) }
        val r = LiveCheckQr.compare(mine, p)
        if (r.matched.isNotEmpty()) viewModelScope.launch { liveRepo?.markChecked(gid, r.matched) }
        val other = s.members.firstOrNull { LiveCheckQr.short(it.memberId) == p.scorer }?.name ?: "the other scorer"
        fun card(id: String) = s.member(id)?.let { if (it.memberId == s.myMemberId) "you" else s.nameOf(it) } ?: "?"
        fun what(t: TargetScore) = when {
            t.isOverridden -> "overridden"
            t.isWoodsman -> t.arrows.describe()
            else -> t.animals.joinToString("; ") { it.describe() }
        }
        return QrCheckOutcome(
            other = other,
            matched = r.matched.size,
            differences = r.differences.map {
                "Target ${it.targetNo}, ${card(it.cardMemberId)}: you ${it.mine.totalPoints} (${what(it.mine)}), " +
                    "$other ${it.theirs.totalPoints} (${what(it.theirs)})"
            },
            notInTheirs = r.notInTheirs.map { "Target ${it.first}, ${card(it.second)}" },
        )
    }

    /** "Not now": asked again after the next target. */
    fun manualCheckLater() {
        val c = manualCheck.value ?: return
        val s = _live.value?.state ?: return
        _snoozed.value = c.targets to s.entries.count { it.scorerMemberId == s.myMemberId }
    }

    private val _message = MutableStateFlow<String?>(null)
    /** One-off note, e.g. "Dave is scoring this card". */
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    /** Was the target on screen scored the last time the group changed? (A change to scored moves everyone on.) */
    private var viewedWasComplete: Boolean? = null
    /** 3.2.40: which card and target that was, so opening an already scored archer doesn't count as "just scored". */
    private var viewedKey: String? = null

    /**
     * Live groups move on automatically: when the archer on screen has just been scored on this target, go to the next
     * archer still to score on it (scoring order), on every phone. 3.2.40 (Pete): only through the group – once everyone
     * is scored, the phone stays on this target until Next target is tapped.
     */
    private fun followGroup(members: List<GroupMember>) {
        val viewing = members.firstOrNull { it.roundId == _roundId.value } ?: return
        val n = _targetNo.value
        if (n == 0) return
        val complete = viewing.round.target(n).isComplete
        val key = "${viewing.roundId}|$n"
        val justScored = viewedKey == key && viewedWasComplete == false && complete
        viewedWasComplete = complete
        viewedKey = key
        if (!justScored) return
        val next = members.firstOrNull { n <= it.round.targetCount && !it.round.target(n).isComplete } ?: return
        setRound(next.roundId)
        viewedWasComplete = false
        viewedKey = "${next.roundId}|$n"
    }

    /** In a live group: can this phone score the card on screen? (Always true otherwise.) */
    fun canScoreHere(): Boolean {
        val s = _live.value?.state ?: return liveGroupId == null
        return s.canScore(_roundId.value)
    }

    /** Why this card can't be scored here, for the banner. */
    fun whyNotHere(): String? {
        if (liveGroupId == null) return null
        val s = _live.value?.state ?: return "Connecting to the group…"
        return when {
            s.closed -> "The group is closed."
            !s.started -> "Waiting for the host to start."
            s.canScore(_roundId.value) -> null
            else -> s.scorerNames(_roundId.value).takeIf { it.isNotEmpty() }?.joinToString(" and ")
                ?.let { "$it ${if (it.contains(" and ")) "score" else "scores"} this card." } ?: "Someone else scores this card."
        }
    }

    /** Restored target, else the one asked for in the nav route (e.g. "Edit target 7" on the scorecard). */
    private val _targetNo = MutableStateFlow(saved.get<Int>(KEY_TARGET) ?: saved.get<Int>(ARG_START_TARGET) ?: 0)

    /** Current target number; 0 until the round has loaded and we pick the first unscored target. */
    val targetNo: StateFlow<Int> = _targetNo.asStateFlow()

    init {
        viewModelScope.launch {
            val gid = rounds.groupIdOf(startRoundId) ?: return@launch
            if (liveRepo?.isLive(gid) != true) return@launch
            liveGroupId = gid
            launch { liveRepo.poll(gid).collect { _live.value = it } }
            launch { liveRepo.myEntries(gid).collect { _mineHere.value = it } }
            group.collect { members -> followGroup(members) }
        }
    }


    fun ensureTargetSelected(r: Round) {
        if (_targetNo.value == 0 || !r.canGoTo(_targetNo.value)) {
            setTarget(r.firstUnscoredTargetNo ?: 1)
        }
    }

    /** Opens a target, unless it's ahead of the next unscored one (no skipping ahead). */
    fun goTo(n: Int) {
        val r = round.value ?: return
        if (r.canGoTo(n)) setTarget(n)
    }

    private fun setTarget(n: Int) {
        _targetNo.value = n
        saved[KEY_TARGET] = n
    }

    private fun setRound(id: String) {
        _roundId.value = id
        saved[KEY_CURRENT] = id
    }

    /** Group: score someone else on this target (or their next unscored one if they're behind). */
    fun selectMember(m: GroupMember) {
        val n = _targetNo.value
        setRound(m.roundId)
        setTarget(if (m.round.canGoTo(n)) n else m.round.firstUnscoredTargetNo ?: n)
    }

    /**
     * Group (3.2.19, Pete): Prev / Next only move between targets, and Next waits until every archer is scored on this
     * target (switch archers with the names strip). True outside a group when this round's target is scored.
     */
    fun allScoredHere(): Boolean {
        val n = _targetNo.value
        val g = group.value.takeIf { it.size > 1 } ?: return round.value?.target(n)?.isComplete == true
        return g.all { it.round.target(n).isComplete }
    }

    fun next() = moveTo(_targetNo.value + 1)

    fun prev() = moveTo(_targetNo.value - 1)

    /** Another target: a group starts it on the first archer this phone scores (any archer if it scores none). */
    private fun moveTo(n: Int) {
        val r = round.value ?: return
        if (n < 1 || n > r.targetCount) return
        val g = group.value.takeIf { it.size > 1 }
        if (g == null) { goTo(n); return }
        if (n > _targetNo.value && !allScoredHere()) return
        val live = _live.value?.state
        val first = g.firstOrNull { liveGroupId == null || live?.canScore(it.roundId) == true } ?: g.first()
        setRound(first.roundId)
        setTarget(n)
    }

    private fun edit(change: (TargetScore) -> TargetScore) {
        val r = round.value ?: return
        val id = _roundId.value
        if (!canScoreHere()) {
            _message.value = whyNotHere()
            return
        }
        val current = r.target(_targetNo.value)
        val updated = runCatching { change(current) }.getOrNull() ?: return
        // Double / 3+ scorers: the round only gets the score once both scorers match (the poll copies it in).
        val checked = _live.value?.state?.checked == true
        viewModelScope.launch {
            if (!checked) rounds.saveTarget(id, updated)
            liveGroupId?.let { liveRepo?.send(it, id, updated) }
        }
    }

    /** In a group, everyone not yet scored on this target gets the same target type. */
    fun setType(type: TargetType, fanAnimals: Int = TargetScore.MIN_FAN) {
        edit { it.withType(type, fanAnimals) }
        // Live groups only copy the type to others when this phone scores everyone (one scorer).
        val s = _live.value?.state
        val scoresAll = s == null || (!s.checked && s.members.all { s.canScore(it.memberId) })
        if (group.value.size > 1 && scoresAll && canScoreHere()) {
            val id = _roundId.value
            val n = _targetNo.value
            viewModelScope.launch { rounds.setTypeForGroup(id, n, type, fanAnimals) }
        }
    }

    /** Tapping the selected result again clears it. */
    fun toggleResult(animalIndex: Int, result: AnimalResult) = edit { t ->
        val next = if (t.animals[animalIndex] == result) AnimalResult.Pending else result
        t.withAnimalResult(animalIndex, next)
    }

    fun setOverride(points: Int?) = edit { it.withOverride(points) }

    /** Woodsman: the next arrow (wound, kill or miss). */
    fun addArrow(arrow: WoodsmanArrow) = edit { it.withArrow(arrow) }

    /** Woodsman: takes back the last arrow. */
    fun undoArrow() = edit { it.withoutLastArrow() }

    fun clearTarget() = edit { it.cleared() }

    /** Finishes the round (in a group, everyone's). A live group's host also closes it for every phone. */
    fun finish(onDone: () -> Unit) = viewModelScope.launch {
        val gid = liveGroupId
        if (gid != null && _live.value?.state?.isHost == true) {
            try {
                liveRepo?.close(gid)
            } catch (e: ApiException) {
                _message.value = "Couldn't close the group (${e.message}). Your rounds are finished here."
            }
        }
        rounds.setGroupStatus(_roundId.value, RoundStatus.COMPLETED)
        onDone()
    }

    fun reopen() = viewModelScope.launch { rounds.setGroupStatus(_roundId.value, RoundStatus.IN_PROGRESS) }

    /** Live group: the host's phone has gone, so this phone takes over as host (2.3.01). */
    fun takeOver() {
        val gid = liveGroupId ?: return
        viewModelScope.launch {
            try {
                liveRepo?.takeOver(gid)
                _message.value = "You're the host now. Other phones follow yours when they're in range or have signal."
            } catch (e: ApiException) {
                _message.value = e.message
            }
        }
    }

    /** Deletes the round (in a group, everyone's). A live group: the host closes it; others leave (and can join again). */
    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        val gid = liveGroupId
        if (gid != null && liveRepo != null) {
            runCatching { if (_live.value?.state?.isHost == true) liveRepo.close(gid) else liveRepo.leave(gid) }
        }
        rounds.deleteGroup(_roundId.value)
        onDone()
    }

    companion object {
        private const val KEY_TARGET = "targetNo"
        private const val KEY_CURRENT = "currentRoundId"

        /** Optional nav argument: target to open first (0 = next unscored). */
        const val ARG_START_TARGET = "target"
    }
}

// ---------------- Scorecard (end of round / reviewing a past round) ----------------

/** Your personal handicap before one of your own rounds (2.9); [handicap] null when you didn't have one yet. */
data class OwnHandicap(val handicap: PersonalHandicap.Handicap?)

class ScorecardViewModel(
    private val rounds: RoundRepository,
    saved: SavedStateHandle,
    handicap: HandicapRepository? = null,
    /** 3.2.23: to offer adding archers you named in a group as friends. */
    private val friends: FriendsRepository? = null,
    private val names: uk.co.fieldarcheryscoring.data.ArcherNamesStore? = null,
    equipment: EquipmentRepository? = null,
) : ViewModel() {
    /** For the round's handicap points (null until downloaded). */
    val handicapModel: StateFlow<HandicapModel?> = handicap?.model ?: MutableStateFlow(null)

    val roundId: String = checkNotNull(saved["roundId"])

    val round: StateFlow<Round?> =
        rounds.round(roundId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 3.2.24: "Border Hex 7 (45 lb) · Port Orford Cedar (45-50)" for the round's bow and arrows (deleted ones too). */
    val equipmentLine: StateFlow<String?> = combine(round, equipment?.bows ?: flowOf(emptyList()), equipment?.arrows ?: flowOf(emptyList())) { r, b, a ->
        r?.let { Equipment.roundLine(it, b, a) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 3.2.17: the round's weather, once the server has looked it up and it's downloaded. */
    val weather: StateFlow<Weather?> = rounds.weatherFor(roundId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Everyone in the group, for the group scorecard (empty when it's not a group round). */
    val group: StateFlow<List<GroupMember>> = rounds.group(roundId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- 3.2.23 (Pete): archers you named in this group who aren't your friends yet: offer to add them ----

    /** Account ids of your friends and requests either way (null until known: needs signal and a sign-in). */
    private val _known = MutableStateFlow<Set<String>?>(null)
    /** Requests sent from here, by account id. */
    private val _sent = MutableStateFlow<Set<String>>(emptySet())
    val sent: StateFlow<Set<String>> = _sent.asStateFlow()

    /** Named archers in this finished group who aren't friends (or asked either way). Empty until that's known. */
    val suggestFriends: StateFlow<List<GroupMember>> = combine(group, round, _known) { g, r, known ->
        if (known == null || r?.status != RoundStatus.COMPLETED) emptyList()
        else g.filter { it.archerId != null && it.usernameUnder != null && it.archerId !in known }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        friends?.let { f ->
            viewModelScope.launch {
                _known.value = runCatching { f.overview() }.getOrNull()?.let { o ->
                    (o.friends.map { it.archerId } + o.incoming.map { it.archerId } + o.outgoing.map { it.archerId }).toSet()
                }
            }
        }
    }

    private val _friendMessage = MutableStateFlow<String?>(null)
    val friendMessage: StateFlow<String?> = _friendMessage.asStateFlow()

    /** Sends a friend request to [m] (by their username). */
    fun addFriend(m: GroupMember) {
        val id = m.archerId ?: return
        val username = m.usernameUnder ?: return
        viewModelScope.launch {
            _friendMessage.value = try {
                friends?.sendRequest(username)
                _sent.value = _sent.value + id
                "Friend request sent to ${m.name}."
            } catch (e: ApiException) {
                e.message
            }
        }
    }
    fun friendMessageShown() { _friendMessage.value = null }

    /** A new personal best (your own finished rounds only): this round and the one it beat. */
    val personalBest: StateFlow<Pair<Round, Round>?> = rounds.finishedRounds.map { all ->
        val me = all.firstOrNull { it.id == roundId } ?: return@map null
        if (me.id !in PersonalStats.personalBestIds(all)) return@map null
        PersonalStats.previousBest(me, all)?.let { me to it }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Your own finished round (2.9): the personal handicap with its bow before it was shot (null inside when there
     * wasn't one yet). Null for anyone else's round in a group.
     */
    val handicapBefore: StateFlow<OwnHandicap?> = rounds.finishedRounds.map { all ->
        val me = all.firstOrNull { it.id == roundId } ?: return@map null
        val here = PersonalHandicap.Entry(me.shootDate, me.createdAtMillis, me.bowStyle, me.statsPoints, me.statsTargetCount)
        OwnHandicap(PersonalHandicap.of(all.mapNotNull { it.handicapEntry() }, me.bowStyle, before = here))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun reopen() = viewModelScope.launch { rounds.setGroupStatus(roundId, RoundStatus.IN_PROGRESS) }

    /** Deletes the round; in a group, everyone's. */
    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        rounds.deleteGroup(roundId)
        onDone()
    }
}
