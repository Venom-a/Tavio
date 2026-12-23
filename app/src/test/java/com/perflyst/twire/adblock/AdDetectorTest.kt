package com.perflyst.twire.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdDetectorTest {
    private val header = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:2\n#EXT-X-MEDIA-SEQUENCE:10\n"

    private fun ad(pod: String = "") =
        "#EXT-X-DATERANGE:ID=\"stitched-ad-1798037644-30235000000\",CLASS=\"twitch-stitched-ad\"," +
                "START-DATE=\"2026-12-23T14:54:04.000Z\",DURATION=30.000,X-TV-TWITCH-AD-CLICK-TRACKING-URL=\"https://example.com/?a=1,b=2\"$pod\n"

    private fun parts(source: String, count: Int) =
        "#EXTINF:2.000,$source\nhttps://example.com/part.ts\n".repeat(count)

    private fun startingAt(second: Int) =
        "#EXT-X-PROGRAM-DATE-TIME:2026-12-23T14:54:%02d.000Z\n".format(second)

    @Test
    fun `a stream without ads has none`() {
        val playlist = AdDetector.parse(header + startingAt(0) + parts("live", 5))
        assertEquals(5, playlist.parts.size)
        assertFalse(playlist.hasAds)
        assertFalse(playlist.endsWithAd)
        assertFalse(playlist.isAdAt(3000))
        assertTrue(playlist.endsWithoutAds(3))
    }

    @Test
    fun `an ad at the start covers everything and says how long it takes`() {
        val playlist = AdDetector.parse(header + ad() + startingAt(4) + parts("Amazon|123", 4))
        assertTrue(playlist.endsWithAd)
        assertTrue(playlist.isAdAt(0))
        assertEquals(30_000L, playlist.adTimeLeftMs(0))
        assertEquals(25_000L, playlist.adTimeLeftMs(5000))
    }

    @Test
    fun `the stream is only covered while the ad is on screen`() {
        val playlist = AdDetector.parse(
            header + ad() + startingAt(0) + parts("live", 2) + parts("Amazon", 3) + parts("live", 4)
        )
        assertFalse(playlist.isAdAt(3999))
        assertTrue(playlist.isAdAt(4000))
        assertTrue(playlist.isAdAt(9999))
        assertFalse(playlist.isAdAt(10_000))
        assertFalse(playlist.endsWithAd)
        assertEquals(6000L, playlist.adTimeLeftMs(4000))
        assertTrue(playlist.endsWithoutAds(4))
        assertFalse(playlist.endsWithoutAds(5))
    }

    @Test
    fun `ads that follow are counted too`() {
        val pod = ",X-TV-TWITCH-AD-POD-LENGTH=\"3\",X-TV-TWITCH-AD-POD-POSITION=\"1\""
        val playlist = AdDetector.parse(header + ad(pod) + startingAt(4) + parts("Amazon", 4))
        assertEquals(60_000L, playlist.adTimeLeftMs(0))
    }

    @Test
    fun `an ad as Twitch really sends it is recognized`() {
        val playlist = AdDetector.parse(
            """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:5
            #EXT-X-MEDIA-SEQUENCE:0
            #EXT-X-START:TIME-OFFSET=0.000
            #EXT-X-DATERANGE:ID="playlist-session-1798039025",CLASS="twitch-session",START-DATE="2026-12-23T15:17:05.001Z",END-ON-NEXT=YES
            #EXT-X-DATERANGE:ID="stitched-ad-1798039019-30235000000",CLASS="twitch-stitched-ad",START-DATE="2026-12-23T15:16:59.165Z",DURATION=30.235,X-TV-TWITCH-AD-POD-LENGTH="1",X-TV-TWITCH-AD-POD-POSITION="0",X-TV-TWITCH-AD-LOUDNESS="-24.345860",X-TV-TWITCH-AD-ROLL-TYPE="PREROLL"
            #EXT-X-DISCONTINUITY
            #EXT-X-PROGRAM-DATE-TIME:2026-12-23T15:16:59.165Z
            #EXTINF:2.000,Amazon|2474283100495.0
            https://example.com/1.ts
            #EXT-X-PROGRAM-DATE-TIME:2026-12-23T15:17:01.165Z
            #EXTINF:2.000,Amazon|2474283100495.0
            https://example.com/2.ts
            """.trimIndent()
        )
        assertEquals(2, playlist.parts.size)
        assertTrue(playlist.isAdAt(0) && playlist.endsWithAd)
        assertEquals(30_235L, playlist.adTimeLeftMs(0))
    }

    @Test
    fun `parts that are still being streamed belong to the ones before them`() {
        val prefetch = "#EXT-X-TWITCH-PREFETCH:https://example.com/next.ts\n".repeat(2)
        val ad = AdDetector.parse(header + ad() + startingAt(4) + parts("Amazon", 2) + prefetch)
        assertEquals(4, ad.parts.size)
        assertTrue(ad.endsWithAd)

        val live = AdDetector.parse(header + startingAt(4) + parts("live", 2) + prefetch)
        assertEquals(8000L, live.parts.last().endMs)
        assertFalse(live.endsWithAd)
    }

    @Test
    fun `unknown titles are only ads if Twitch announced some`() {
        assertFalse(AdDetector.parse(header + parts("something", 3)).hasAds)
        assertTrue(AdDetector.parse(header + ad() + parts("something", 3)).hasAds)
        assertNull(AdDetector.parse(header + ad() + parts("something", 3)).adTimeLeftMs(0))
    }

    @Test
    fun `something else than a playlist has no parts`() {
        assertTrue(AdDetector.parse("{\"error\":\"not found\"}").parts.isEmpty())
        assertTrue(AdDetector.parse("").parts.isEmpty())
    }
}
