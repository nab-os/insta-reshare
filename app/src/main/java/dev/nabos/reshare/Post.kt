package dev.nabos.reshare

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger

/** One downloadable file of a post (a reel is one item, a carousel several). */
data class MediaItem(val url: String, val isVideo: Boolean)

data class Post(
    val code: String,
    val author: String,
    val caption: String,
    val items: List<MediaItem>,
) {
    val link get() = "https://www.instagram.com/p/$code/"
}

object Links {
    private val POST = Regex("""instagram\.com/(?:[\w.]+/)?(?:p|reels?|tv)/([\w-]+)""")
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /** Shortcode of the first Instagram post/reel link in [text] (shares often add a sentence). */
    fun shortcode(text: String): String? = POST.find(text)?.groupValues?.get(1)

    /**
     * Numeric media id ("pk") of a shortcode: the shortcode is the id in base 64.
     * Posts of private accounts carry 28 extra characters, which are not part of the id.
     */
    fun mediaId(shortcode: String): String {
        val code = if (shortcode.length > 28) shortcode.dropLast(28) else shortcode
        var n = BigInteger.ZERO
        val base = BigInteger.valueOf(64)
        for (c in code) {
            val digit = ALPHABET.indexOf(c)
            require(digit >= 0) { "not a shortcode: $shortcode" }
            n = n * base + BigInteger.valueOf(digit.toLong())
        }
        return n.toString()
    }

    fun isPrivateShortcode(shortcode: String) = shortcode.length > 28
}

/**
 * Parses Instagram's media object. The logged-in API (/api/v1/media/<pk>/info/ → items[0])
 * and the logged-out GraphQL query (xig_polaris_media.if_not_gated_logged_out) share this shape.
 */
fun parsePost(code: String, media: JSONObject): Post {
    val parts = media.optJSONArray("carousel_media")?.objects() ?: listOf(media)
    val items = parts.mapNotNull { part ->
        part.optJSONArray("video_versions")?.largest()?.let { MediaItem(it, isVideo = true) }
            ?: part.optJSONObject("image_versions2")?.optJSONArray("candidates")?.largest()
                ?.let { MediaItem(it, isVideo = false) }
    }
    return Post(
        code = code,
        author = media.optJSONObject("user")?.optString("username").orEmpty(),
        caption = media.optJSONObject("caption")?.optString("text").orEmpty(),
        items = items,
    )
}

private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

/** URL of the highest-resolution entry of a video_versions / candidates array. */
private fun JSONArray.largest(): String? = objects()
    .filter { it.optString("url").startsWith("http") }
    .maxByOrNull { it.optLong("width") * it.optLong("height") }
    ?.getString("url")
