package app.phoneinput.gamepad

/**
 * How online games treat virtual controllers, as shown in both apps. The evidence for every entry
 * is in GAMES.md; change them together, and [CHECKED] with them.
 */
object PadGames {
    /** The rules or the anti-cheat are against virtual controllers, or players were banned over similar tools. */
    val avoid = listOf(
        "Battlefield 6", "EA SPORTS FC", "F1", "EA SPORTS WRC", "Call of Duty", "Warzone", "VALORANT", "ARC Raiders", "FACEIT",
    )

    /** Has anti-cheat, and its publisher doesn't say either way. */
    val unclear = listOf(
        "Fortnite", "Forza Horizon 6", "Rocket League", "Apex Legends", "GTA Online", "Rainbow Six Siege", "Destiny 2", "Marvel Rivals", "Genshin Impact",
    )

    /** Year and month of the last check. */
    const val CHECKED = "2026-12"

    const val INFO_URL = "https://github.com/Dr-At0mic/Phone-Input/blob/main/GAMES.md"
}
