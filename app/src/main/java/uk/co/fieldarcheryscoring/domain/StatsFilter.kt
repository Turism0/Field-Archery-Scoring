package uk.co.fieldarcheryscoring.domain

import java.time.LocalDate

/**
 * The Stats screen's filters (3.2, Pete): round types and bow styles (any number of each, never none) and a date range.
 * 3.2.40 (Pete): the dates are the same choice as Score history's – all time, the last 12 months, a year or chosen dates.
 * The same rules as the web app's domain/statsFilter.ts.
 */
data class StatsFilter(
    val types: Set<RoundType>,
    val bows: Set<BowStyle>,
    val period: PersonalStats.Period,
    /** 3.2.24: only rounds shot with this bow / these arrows; null = any. */
    val bowId: String? = null,
    val arrowId: String? = null,
) {

    fun matches(r: Round, today: LocalDate): Boolean = r.type in types && r.bowStyle in bows && period.contains(r.shootDate, today) &&
        (bowId == null || r.bowId == bowId) && (arrowId == null || r.arrowId == arrowId)

    /** For saving on the phone: "types=BIG_GAME,WOODSMAN;bows=CL,AFB;period=YEAR:2025". */
    fun encode(): String =
        "types=${types.joinToString(",") { it.name }};bows=${bows.joinToString(",") { it.code }};period=${encodePeriod(period)}" +
            (bowId?.let { ";bow=$it" } ?: "") + (arrowId?.let { ";arrow=$it" } ?: "")

    companion object {
        /** 3.2.40: all time, as Score history starts. */
        val DEFAULT_PERIOD: PersonalStats.Period = PersonalStats.Period.All

        /** "ALL", "12M", "YEAR:2025", "BETWEEN:2025-04-01:" (either date may be empty). */
        fun encodePeriod(p: PersonalStats.Period): String = when (p) {
            PersonalStats.Period.All -> "ALL"
            PersonalStats.Period.Last12Months -> "12M"
            is PersonalStats.Period.InYear -> "YEAR:${p.year}"
            is PersonalStats.Period.Between -> "BETWEEN:${p.from ?: ""}:${p.to ?: ""}"
        }

        /** What [encodePeriod] wrote; before 3.2.40 "ROLLING:1" (the old default) is the last 12 months, others start again. */
        fun decodePeriod(text: String): PersonalStats.Period? {
            val p = text.split(":")
            fun date(s: String?) = s?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            return when (p[0]) {
                "ALL" -> PersonalStats.Period.All
                "12M" -> PersonalStats.Period.Last12Months
                "ROLLING" -> if (p.getOrNull(1) == "1") PersonalStats.Period.Last12Months else null
                "YEAR" -> p.getOrNull(1)?.toIntOrNull()?.let { PersonalStats.Period.InYear(it) }
                "BETWEEN" -> {
                    val from = date(p.getOrNull(1)); val to = date(p.getOrNull(2))
                    if (from == null && to == null) null else PersonalStats.Period.Between(from, to)
                }
                else -> null
            }
        }

        /** What [encode] wrote, as far as it still makes sense (null parts are filled in by [resolve]). */
        fun decode(text: String?): Saved? {
            if (text.isNullOrBlank()) return null
            val parts = text.split(";").mapNotNull { p -> p.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            val types = parts["types"]?.split(",")?.mapNotNull { n -> RoundType.entries.firstOrNull { it.name == n } }?.toSet()
            val bows = parts["bows"]?.split(",")?.mapNotNull { BowStyle.fromCode(it) }?.toSet()
            val period = parts["period"]?.let { decodePeriod(it) }
            return Saved(types, bows, period, parts["bow"]?.takeIf { it.isNotBlank() }, parts["arrow"]?.takeIf { it.isNotBlank() })
        }

        /** Round types you have finished rounds of, in order. */
        fun availableTypes(rounds: List<Round>): List<RoundType> = rounds.map { it.type }.distinct().sortedBy { it.ordinal }

        /** Bow styles you have finished rounds with (the only ones offered), in order. */
        fun availableBows(rounds: List<Round>): List<BowStyle> = rounds.map { it.bowStyle }.distinct().sortedBy { it.ordinal }

        /**
         * The filter to use: the last choice ([saved]) less anything you no longer have rounds for. The first time (or when
         * nothing saved is left): every round type, your profile's bow style if you've shot with it (else the one you've
         * shot most), and all time.
         */
        fun resolve(saved: Saved?, rounds: List<Round>, profileBow: BowStyle?): StatsFilter {
            val types = availableTypes(rounds)
            val bows = availableBows(rounds)
            val keptTypes = saved?.types.orEmpty().filter { it in types }.toSet()
            val keptBows = saved?.bows.orEmpty().filter { it in bows }.toSet()
            val defaultBow = profileBow?.takeIf { it in bows }
                ?: rounds.groupingBy { it.bowStyle }.eachCount().entries
                    .sortedWith(compareByDescending<Map.Entry<BowStyle, Int>> { it.value }.thenBy { it.key.ordinal }).firstOrNull()?.key
            return StatsFilter(
                types = keptTypes.ifEmpty { types.toSet() },
                bows = keptBows.ifEmpty { setOfNotNull(defaultBow) },
                period = saved?.period ?: DEFAULT_PERIOD,
                bowId = saved?.bowId?.takeIf { id -> rounds.any { it.bowId == id } },
                arrowId = saved?.arrowId?.takeIf { id -> rounds.any { it.arrowId == id } },
            )
        }
    }

    /** A saved choice, each part null when it wasn't saved. */
    data class Saved(
        val types: Set<RoundType>?, val bows: Set<BowStyle>?, val period: PersonalStats.Period?,
        val bowId: String? = null, val arrowId: String? = null,
    )
}

/** Adds or removes [value], never leaving the set empty. */
fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) (if (size > 1) this - value else this) else this + value
