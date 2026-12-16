package org.gdgcu.tapbattle.data

data class PlayerScore(
    val playerId: String,
    val name: String,
    val score: Int,
    val updatedAt: Long,
)
