package com.perflyst.twire.model

/**
 * What the page of a channel shows on top of its [ChannelInfo]
 */
class ChannelPage(
    val bannerUrl: String?,
    val description: String?,
    val isVerified: Boolean,
    val isLive: Boolean,
    val socialLinks: List<SocialLink>
)

/**
 * @param name  The kind of website, like "youtube"
 * @param title What the streamer named the link
 */
class SocialLink(val name: String, val title: String, val url: String)
