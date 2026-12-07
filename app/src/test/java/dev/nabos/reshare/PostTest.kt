package dev.nabos.reshare

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostTest {
    @Test fun shortcodeFromSharedText() {
        assertEquals("DgX5IHeT5wZ", Links.shortcode("https://www.instagram.com/reel/DgX5IHeT5wZ/?igsh=MWx0"))
        assertEquals("DY-6VBpEgLS", Links.shortcode("Look! https://instagram.com/p/DY-6VBpEgLS"))
        assertEquals("C1a_b", Links.shortcode("https://www.instagram.com/someone/reel/C1a_b/"))
        assertEquals("Ab", Links.shortcode("https://www.instagram.com/reels/Ab/"))
        assertNull(Links.shortcode("https://www.instagram.com/someone/"))
        assertNull(Links.shortcode("https://youtube.com/watch?v=x"))
    }

    @Test fun mediaIdIsBase64OfShortcode() {
        assertEquals("63", Links.mediaId("_"))
        assertEquals("64", Links.mediaId("BA")) // 1*64 + 0
        // Cross-checked with yt-dlp's decode_base_n.
        assertEquals("482584233761418119", Links.mediaId("aye83DjauH"))
        // Private-account shortcodes carry 28 extra characters that aren't part of the id.
        assertEquals(Links.mediaId("aye83DjauH"), Links.mediaId("aye83DjauH" + "x".repeat(28)))
    }

    @Test fun reelPicksLargestVideo() {
        val json = JSONObject(
            """{"user":{"username":"cat"},"caption":{"text":"hi"},
              "video_versions":[{"url":"https://v/small","width":360,"height":640},
                                {"url":"https://v/big","width":720,"height":1280}],
              "image_versions2":{"candidates":[{"url":"https://i/thumb","width":720,"height":1280}]}}""",
        )
        val post = parsePost("C0de", json)
        assertEquals(listOf(MediaItem("https://v/big", isVideo = true)), post.items)
        assertEquals("cat", post.author)
        assertEquals("hi", post.caption)
    }

    @Test fun carouselMixesPhotosAndVideos() {
        val json = JSONObject(
            """{"user":{"username":"cat"},"caption":null,"carousel_media":[
                {"image_versions2":{"candidates":[{"url":"https://i/1s","width":320,"height":320},
                                                  {"url":"https://i/1","width":1080,"height":1080}]}},
                {"video_versions":[{"url":"https://v/2","width":720,"height":720}]}]}""",
        )
        val post = parsePost("C0de", json)
        assertEquals(
            listOf(MediaItem("https://i/1", isVideo = false), MediaItem("https://v/2", isVideo = true)),
            post.items,
        )
        assertEquals("", post.caption)
    }
}
