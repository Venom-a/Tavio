package com.perflyst.twire.tasks

import com.perflyst.twire.service.Service

/**
 * Looks up which game was played in each video, by video id. The videos endpoint doesn't include it.
 * Must not be called on the main thread. Videos without a known game are left out.
 */
fun getVideoGames(videoIds: List<String>): Map<String, String> {
    val ids = videoIds.filter { id -> id.isNotEmpty() && id.all { it in '0'..'9' } }
    if (ids.isEmpty()) return emptyMap()

    val query = ids.joinToString(" ", "query { ", " }") {
        "v$it: video(id: \"$it\") { game { displayName } }"
    }
    val data = Service.graphQL(query) ?: return emptyMap()

    return ids.mapNotNull { id ->
        val game = data.optJSONObject("v$id")?.optJSONObject("game") ?: return@mapNotNull null
        id to game.optString("displayName")
    }.toMap()
}
