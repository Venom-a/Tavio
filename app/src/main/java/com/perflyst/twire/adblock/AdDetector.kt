package com.perflyst.twire.adblock

import java.time.Instant

/**
 * Finds the ads in a live stream. Twitch puts them into the video itself, but marks which parts of
 * it are ads. Kept apart from the player so it can be tested without one.
 */
internal object AdDetector {
    private const val AD_MARKER = "stitched-ad"
    private const val DATE_RANGE = "#EXT-X-DATERANGE:"
    private const val PROGRAM_DATE_TIME = "#EXT-X-PROGRAM-DATE-TIME:"
    private const val PREFETCH = "#EXT-X-TWITCH-PREFETCH:"
    private const val TARGET_DURATION = "#EXT-X-TARGETDURATION:"
    private const val SEGMENT = "#EXTINF:"
    private val adSources = setOf("Amazon", "Adform", "DCM")
    private val attribute = Regex("([A-Z0-9-]+)=(?:\"([^\"]*)\"|([^,]*))")

    class Segment(val title: String, val durationMs: Long)

    class Part(val isAd: Boolean, val startMs: Long, val endMs: Long)

    /** The last bit of a live stream. All times count from the start of its first part. */
    class Playlist(val parts: List<Part>, private val adEndMs: Long?) {
        val hasAds = parts.any { it.isAd }

        /** The newest part is an ad, so there is more of it to come */
        val endsWithAd = parts.lastOrNull()?.isAd == true

        fun isAdAt(positionMs: Long): Boolean {
            val part = parts.lastOrNull { it.startMs <= positionMs } ?: parts.firstOrNull()
            return part?.isAd == true
        }

        fun endsWithoutAds(parts: Int) =
            this.parts.size >= parts && this.parts.takeLast(parts).none { it.isAd }

        /** @return how long the ads that are playing at this position still take, if that is known */
        fun adTimeLeftMs(positionMs: Long): Long? {
            // The end of the ads is already here
            if (!endsWithAd) {
                val end = parts.firstOrNull { !it.isAd && it.startMs > positionMs }?.startMs
                if (end != null) return end - positionMs
            }
            return adEndMs?.minus(positionMs)?.takeIf { it > 0 }
        }
    }

    val nothing = Playlist(emptyList(), null)

    /**
     * @param tags        The lines of the playlist that start with a #
     * @param startTimeMs When the first segment was streamed, or 0 if that isn't known
     */
    fun read(segments: List<Segment>, tags: List<String>, startTimeMs: Long): Playlist {
        val ads = tags.filter { it.startsWith(DATE_RANGE) && it.contains(AD_MARKER) }
        val parts = ArrayList<Part>()
        var position = 0L
        var isAd = false
        for (segment in segments) {
            val source = segment.title.substringBefore('|').trim()
            // The newest segments have no title yet, so they are more of the same
            if (source.isNotEmpty()) {
                isAd = source in adSources || (ads.isNotEmpty() && !source.startsWith("live"))
            }
            parts.add(Part(isAd, position, position + segment.durationMs))
            position += segment.durationMs
        }

        val adEnd = if (startTimeMs == 0L) null else ads.mapNotNull(::endOfAds).maxOrNull()
        return Playlist(parts, adEnd?.minus(startTimeMs))
    }

    fun parse(text: String): Playlist {
        val segments = ArrayList<Segment>()
        val tags = ArrayList<String>()
        var startTime = 0L
        var targetDuration = 0L
        for (line in text.lineSequence().map { it.trim() }.filter { it.startsWith("#") }) {
            tags.add(line)
            when {
                line.startsWith(SEGMENT) -> {
                    val (duration, title) = line.removePrefix(SEGMENT).split(",", limit = 2)
                        .let { it[0] to it.getOrElse(1) { "" } }
                    segments.add(Segment(title, seconds(duration) ?: 0))
                }

                line.startsWith(PREFETCH) -> segments.add(Segment("", targetDuration))
                line.startsWith(TARGET_DURATION) ->
                    targetDuration = seconds(line.removePrefix(TARGET_DURATION)) ?: 0

                line.startsWith(PROGRAM_DATE_TIME) && startTime == 0L -> {
                    val time = time(line.removePrefix(PROGRAM_DATE_TIME)) ?: continue
                    startTime = time - segments.sumOf { it.durationMs }
                }
            }
        }
        return read(segments, tags, startTime)
    }

    /** Several ads can follow each other, but only the ones that started are listed */
    private fun endOfAds(tag: String): Long? {
        val attributes = attribute.findAll(tag.removePrefix(DATE_RANGE))
            .associate { it.groupValues[1] to it.groupValues[2].ifEmpty { it.groupValues[3] } }
        val start = time(attributes["START-DATE"].orEmpty()) ?: return null
        val duration = seconds(attributes["DURATION"].orEmpty()) ?: return null
        val count = attributes["X-TV-TWITCH-AD-POD-LENGTH"]?.toIntOrNull() ?: 1
        val index = attributes["X-TV-TWITCH-AD-POD-POSITION"]?.toIntOrNull() ?: 0
        return start + duration * (count - index).coerceAtLeast(1)
    }

    private fun time(text: String): Long? = runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()

    private fun seconds(text: String): Long? = text.toDoubleOrNull()?.let { (it * 1000).toLong() }
}
