package uk.co.fieldarcheryscoring.domain

/**
 * Types of round the app can score, offered when starting a new round. Every round records its type
 * (phone database v3, server schema v5). To add a type: add an entry here, its scoring rules (Scoring.kt),
 * its scoring panel and the server's rules (RoundValidator.cs).
 */
// 3.2.36 (Pete): the rounds are the NFAS's, so they're named as such (the app isn't affiliated with the NFAS).
enum class RoundType(val displayName: String, val description: String) {
    BIG_GAME(
        displayName = "Big Game",
        description = "The NFAS Big Game round. 3D animal targets, up to 3 arrows each: inner kill, kill or wound. " +
            "Includes predator/prey and fan targets.",
    ),
    WOODSMAN(
        displayName = "Woodsman",
        description = "The NFAS Woodsman round. One animal per target: shoot until you kill it, up to 3 arrows. " +
            "Wound 5 on any arrow; kill 30, 20 or 10 on arrow 1, 2 or 3; miss 0.",
    ),
}
