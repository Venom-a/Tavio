package com.perflyst.twire.tasks

import com.perflyst.twire.TwireApplication
import com.perflyst.twire.model.StreamInfo
import timber.log.Timber

/**
 * Looks up the profile picture of every streamer in the list. The streams endpoint doesn't include
 * them, so this needs one extra request per 100 streams. Must not be called on the main thread.
 * A failure only means that the placeholder picture is shown.
 */
fun List<StreamInfo>.withAvatars(): MutableList<StreamInfo> {
    try {
        for (streams in chunked(100)) {
            val avatars = TwireApplication.helix
                .getUsers(null, streams.map { it.userInfo.userId }, null)
                .execute().users
                .associate { it.id to it.profileImageUrl }

            for (stream in streams) {
                stream.avatarUrl = avatars[stream.userInfo.userId]
            }
        }
    } catch (e: Exception) {
        Timber.e(e, "Failed to fetch avatars")
    }

    return toMutableList()
}
