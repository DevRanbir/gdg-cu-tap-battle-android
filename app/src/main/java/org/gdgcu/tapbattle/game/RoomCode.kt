package org.gdgcu.tapbattle.game

import java.security.SecureRandom

/**
 * Six letters or digits, as the database rules require. Random codes skip look-alikes (0/O, 1/I/L),
 * which leaves about 887 million; a host may pick any letters and digits for a code of their own.
 */
object RoomCode {
    const val LENGTH = 6
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private val random = SecureRandom()

    fun generate(): String = buildString {
        repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
    }

    /** Keeps what a person could have meant while typing or pasting a code. */
    fun clean(input: String): String =
        input.uppercase(java.util.Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }.take(LENGTH)

    fun isValid(code: String) = code.length == LENGTH && code.all { it in 'A'..'Z' || it in '0'..'9' }

    fun display(code: String) = if (code.length == LENGTH) "${code.take(3)} ${code.drop(3)}" else code
}
