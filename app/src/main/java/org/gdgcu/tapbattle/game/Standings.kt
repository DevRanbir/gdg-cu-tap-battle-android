package org.gdgcu.tapbattle.game

data class Standing(
    val playerId: String,
    val name: String,
    val score: Int,
    /** Equal scores share a rank: 1, 2, 2, 4. */
    val rank: Int,
    val isYou: Boolean,
)

fun rankPlayers(scores: Map<String, Int>, yourId: String): List<Standing> {
    val sorted = scores.entries
        .filter { it.value > 0 }
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    val names = Callsign.forRoom(sorted.map { it.key })
    var rank = 0
    var previous = -1
    return sorted.mapIndexed { index, (id, score) ->
        if (score != previous) rank = index + 1
        previous = score
        Standing(id, names.getValue(id), score, rank, id == yourId)
    }
}

/** Names of everyone checked in to a waiting room, in alphabetical order, by player ID. */
fun joinedPlayers(scores: Map<String, Int>): List<Pair<String, String>> =
    Callsign.forRoom(scores.keys).toList().sortedBy { it.second }

fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
        1 -> "st"
        2 -> "nd"
        3 -> "rd"
        else -> "th"
    }
    return "$n$suffix"
}
