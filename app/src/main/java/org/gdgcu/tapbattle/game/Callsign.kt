package org.gdgcu.tapbattle.game

import java.text.Normalizer
import java.util.Locale

/**
 * A silly name such as "Long Banana", computed from the random player ID so that every device shows
 * the same one. A player may type a name instead and becomes, say, "Rocking Ranbir": the ID is then
 * "n-ranbir-" and random characters, so names need no place of their own in the database.
 */
object Callsign {
    private val describing = listOf(
        "Long", "Wild", "Tiny", "Giant", "Sleepy", "Hungry", "Grumpy", "Happy",
        "Dizzy", "Fluffy", "Sneaky", "Speedy", "Lazy", "Crazy", "Funky", "Fancy",
        "Bouncy", "Wobbly", "Chunky", "Crispy", "Spicy", "Salty", "Sweet", "Frozen",
        "Toasty", "Sunny", "Stormy", "Cosmic", "Turbo", "Mighty", "Brave", "Clever",
        "Curious", "Dancing", "Flying", "Jumping", "Rolling", "Running", "Singing", "Laughing",
        "Giggling", "Sneezing", "Snoring", "Yawning", "Zooming", "Dramatic", "Electric", "Epic",
        "Famous", "Fearless", "Golden", "Shiny", "Silly", "Goofy", "Jolly", "Lucky",
        "Magic", "Mystery", "Noisy", "Quiet", "Polite", "Royal", "Rusty", "Swift",
    )

    /** Animals, then fruit, then vegetables. */
    private val things = listOf(
        "Monkey", "Tiger", "Panda", "Koala", "Otter", "Penguin", "Llama", "Camel",
        "Hippo", "Rhino", "Giraffe", "Zebra", "Kangaroo", "Wombat", "Badger", "Beaver",
        "Hamster", "Hedgehog", "Squirrel", "Raccoon", "Rabbit", "Fox", "Wolf", "Bear",
        "Moose", "Goat", "Sheep", "Donkey", "Horse", "Lion", "Leopard", "Cheetah",
        "Lemur", "Sloth", "Gecko", "Iguana", "Turtle", "Frog", "Shark", "Dolphin",
        "Whale", "Octopus", "Lobster", "Crab", "Parrot", "Owl", "Eagle", "Falcon",
        "Pigeon", "Peacock", "Flamingo", "Duck", "Goose", "Turkey", "Banana", "Mango",
        "Apple", "Orange", "Papaya", "Pineapple", "Coconut", "Guava", "Lychee", "Kiwi",
        "Grape", "Cherry", "Peach", "Plum", "Pear", "Apricot", "Fig", "Lemon",
        "Lime", "Melon", "Watermelon", "Strawberry", "Blueberry", "Raspberry", "Pomegranate", "Jackfruit",
        "Avocado", "Potato", "Tomato", "Carrot", "Onion", "Garlic", "Ginger", "Radish",
        "Turnip", "Beetroot", "Pumpkin", "Spinach", "Cabbage", "Cauliflower", "Broccoli", "Lettuce",
        "Celery", "Cucumber", "Mushroom", "Pepper", "Chilli", "Corn", "Pea", "Bean",
        "Lentil", "Okra", "Zucchini", "Artichoke", "Asparagus",
    )

    /** Words that sit well in front of a real person's name. */
    private val praising = listOf(
        "Rocking", "Blazing", "Dazzling", "Roaring", "Legendary", "Unstoppable", "Speedy", "Turbo",
        "Mighty", "Brave", "Clever", "Dancing", "Flying", "Jumping", "Laughing", "Zooming",
        "Electric", "Epic", "Famous", "Fearless", "Golden", "Shiny", "Jolly", "Lucky",
        "Magic", "Cosmic", "Royal", "Swift", "Sunny", "Happy",
    )

    const val MAX_NAME = 12
    private const val ID_LENGTH = 36
    private const val NAMED = "n-" // A plain ID is hexadecimal, so it never starts with an n.

    /** Keeps the letters and digits an ID may hold: "José K." becomes "JoseK". */
    fun cleanName(input: String): String = Normalizer.normalize(input, Normalizer.Form.NFD)
        .filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }.take(MAX_NAME)

    /** [deviceId] is a UUID. The result has its length and alphabet, as the database rules require. */
    fun idFor(name: String, deviceId: String): String {
        val clean = cleanName(name).lowercase(Locale.ROOT)
        if (clean.isEmpty()) return deviceId
        val start = "$NAMED$clean-"
        return start + deviceId.filter { it != '-' }.takeLast(ID_LENGTH - start.length)
    }

    fun of(playerId: String): String {
        val typed = if (playerId.startsWith(NAMED)) playerId.removePrefix(NAMED).substringBefore('-') else ""
        if (typed.isNotEmpty() && typed.length <= MAX_NAME) {
            // Only the random end counts, so the word stays the same while the name is being typed.
            val word = praising[(hash(playerId.takeLast(12)) % praising.size.toULong()).toInt()]
            return "$word ${typed.replaceFirstChar(Char::uppercaseChar)}"
        }
        val hash = hash(playerId)
        val thing = things[(hash % things.size.toULong()).toInt()]
        val word = describing[((hash / things.size.toULong()) % describing.size.toULong()).toInt()]
        return "$word $thing"
    }

    private fun hash(text: String): ULong {
        var hash = 0xcbf29ce484222325uL
        for (byte in text.encodeToByteArray()) {
            hash = (hash xor byte.toUByte().toULong()) * 0x100000001b3uL
        }
        return hash xor (hash shr 32)
    }

    /** Names for everyone in a room; a repeated name gets a number: "Long Banana 2". */
    fun forRoom(playerIds: Collection<String>): Map<String, String> {
        val used = mutableMapOf<String, Int>()
        return playerIds.sorted().associateWith { id ->
            val name = of(id)
            val count = (used[name] ?: 0) + 1
            used[name] = count
            if (count == 1) name else "$name $count"
        }
    }
}
