package org.gdgcu.tapbattle.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import org.gdgcu.tapbattle.game.DEFAULT_DURATION_SECONDS
import org.gdgcu.tapbattle.game.DURATION_RANGE
import org.gdgcu.tapbattle.game.RoomControl
import org.gdgcu.tapbattle.game.RoomStatus

/** Applies Realtime Database stream events to a local copy of the node. */
object RtdbTree {
    fun put(root: JsonElement, path: String, value: JsonElement): JsonElement =
        set(root, segments(path), value)

    /** A patch names children (possibly deep paths) of [path] to replace, leaving siblings alone. */
    fun patch(root: JsonElement, path: String, value: JsonElement): JsonElement {
        val children = value as? JsonObject ?: return put(root, path, value)
        return children.entries.fold(root) { tree, (key, child) ->
            set(tree, segments(path) + segments(key), child)
        }
    }

    private fun segments(path: String) = path.split('/').filter { it.isNotEmpty() }

    private fun set(node: JsonElement, path: List<String>, value: JsonElement): JsonElement {
        if (path.isEmpty()) return value
        val children = (node as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        val child = set(children[path.first()] ?: JsonNull, path.drop(1), value)
        if (child is JsonNull) children.remove(path.first()) else children[path.first()] = child
        return if (children.isEmpty()) JsonNull else JsonObject(children)
    }
}

/** Null when the room does not exist or its control node is unusable. */
fun parseControl(json: JsonElement): RoomControl? {
    val node = json as? JsonObject ?: return null
    val status = RoomStatus.fromWire((node["status"] as? JsonPrimitive)?.contentOrNull) ?: return null
    return RoomControl(
        status = status,
        durationSeconds = (node["durationSeconds"] as? JsonPrimitive)?.doubleOrNull?.toInt()
            ?.takeIf { it in DURATION_RANGE } ?: DEFAULT_DURATION_SECONDS,
        startedAt = (node["startedAt"] as? JsonPrimitive)?.longOrNull,
    )
}

fun parseScores(json: JsonElement): Map<String, Int> {
    val node = json as? JsonObject ?: return emptyMap()
    return buildMap {
        node.forEach { (id, player) ->
            ((player as? JsonObject)?.get("score") as? JsonPrimitive)?.doubleOrNull?.let { put(id, it.toInt()) }
        }
    }
}
