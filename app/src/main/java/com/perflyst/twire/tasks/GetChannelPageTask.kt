package com.perflyst.twire.tasks

import com.perflyst.twire.model.ChannelPage
import com.perflyst.twire.model.SocialLink
import com.perflyst.twire.service.Service
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.Callable

/**
 * Gets the parts of a channel's page that the official Twitch API doesn't offer, like the banner and
 * the social links. Returns null if they couldn't be loaded.
 */
class GetChannelPageTask(private val userId: String) : Callable<ChannelPage?> {
    override fun call(): ChannelPage? {
        val data = Service.graphQL(QUERY, mapOf("id" to userId)) ?: return null

        return try {
            val user = data.optJSONObject("user") ?: return null
            val links = user.optJSONObject("channel")?.optJSONArray("socialMedias")

            ChannelPage(
                bannerUrl = user.stringOrNull("bannerImageURL"),
                description = user.stringOrNull("description"),
                isVerified = user.optJSONObject("roles")?.optBoolean("isPartner") == true,
                isLive = !user.isNull("stream"),
                socialLinks = (0..<(links?.length() ?: 0)).mapNotNull { i ->
                    val link = links!!.getJSONObject(i)
                    val url = link.stringOrNull("url") ?: return@mapNotNull null
                    // The streamer types these in, so only let actual web pages through
                    if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) {
                        return@mapNotNull null
                    }

                    val name = link.stringOrNull("name").orEmpty()
                    SocialLink(name, link.stringOrNull("title") ?: name.ifEmpty { url }, url)
                }
            )
        } catch (e: JSONException) {
            Timber.e(e, "Failed to read the channel page")
            null
        }
    }

    private fun JSONObject.stringOrNull(name: String): String? =
        if (isNull(name)) null else getString(name).ifBlank { null }

    companion object {
        private const val QUERY =
            "query(\$id: ID!) { user(id: \$id) { bannerImageURL description roles { isPartner } " +
                    "stream { id } channel { socialMedias { name title url } } } }"
    }
}
