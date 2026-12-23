package com.perflyst.twire.model

/**
 * A channel with what it is doing at the moment
 *
 * @param avatarUrl The current profile picture. The one that is stored in [channel] can be outdated.
 * @param stream    Null if the channel is offline
 * @param newVideos How many videos were added since the user last looked at the channel
 * @param followers Null if it is not known
 */
class ChannelStatus(
    val channel: ChannelInfo,
    val avatarUrl: String? = channel.logoURL?.toString(),
    val isVerified: Boolean = false,
    val stream: StreamInfo? = null,
    val newVideos: Int = 0,
    val followers: Int? = null
)

/**
 * One line in a list of channels
 */
sealed class ChannelRow {
    /** Lists use this to recognize something they already show */
    protected abstract val key: String

    class Header(val title: Int, val isSortable: Boolean) : ChannelRow() {
        override val key get() = "header:$title"
    }

    class Channel(val status: ChannelStatus) : ChannelRow() {
        override val key get() = status.channel.userId
    }

    override fun equals(other: Any?): Boolean = other is ChannelRow && key == other.key

    override fun hashCode(): Int = key.hashCode()
}
