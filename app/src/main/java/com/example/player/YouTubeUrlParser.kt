package com.example.player

import android.net.Uri
import java.net.URLEncoder

/**
 * Resolves user input from the search bar into an embedded mobile YouTube URL
 * without requiring a YouTube Data API key.
 *
 * Supports:
 * - Full YouTube watch URLs (youtube.com, m.youtube.com, music.youtube.com)
 * - Short URLs (youtu.be/VIDEO_ID)
 * - YouTube Shorts, Live, and Embed URLs
 * - Direct 11-character YouTube video IDs
 * - Arbitrary keyword search queries (e.g., "muzică relaxantă")
 */
object YouTubeUrlParser {

    const val HOME_URL = "https://m.youtube.com"
    private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
    private val WATCH_ID_REGEX = Regex(
        "(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|live/|embed/|v/))([a-zA-Z0-9_-]{11})"
    )

    fun resolveInput(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return HOME_URL

        // 1. Direct 11-char video ID (no spaces)
        if (!trimmed.contains(" ") && VIDEO_ID_REGEX.matches(trimmed)) {
            return "https://m.youtube.com/watch?v=$trimmed"
        }

        // 2. Match known YouTube video URL patterns
        val match = WATCH_ID_REGEX.find(trimmed)
        if (match != null) {
            val videoId = match.groupValues[1]
            return "https://m.youtube.com/watch?v=$videoId"
        }

        // 3. Direct YouTube URL (channel, playlist, results, etc.)
        val normalizedCandidate =
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else if (
                trimmed.startsWith("youtube.com/", ignoreCase = true) ||
                trimmed.startsWith("www.youtube.com/", ignoreCase = true) ||
                trimmed.startsWith("m.youtube.com/", ignoreCase = true) ||
                trimmed.startsWith("youtu.be/", ignoreCase = true)
            ) {
                "https://$trimmed"
            } else {
                null
            }

        if (normalizedCandidate != null) {
            val uri = Uri.parse(normalizedCandidate)
            val host = uri.host?.lowercase().orEmpty()
            if (host.contains("youtube.com") || host.contains("youtu.be")) {
                return normalizedCandidate
                    .replace("https://www.youtube.com", "https://m.youtube.com")
                    .replace("http://www.youtube.com", "https://m.youtube.com")
                    .replace("http://m.youtube.com", "https://m.youtube.com")
            }
        }

        // 4. Keyword search directly on mobile YouTube
        val encodedQuery = URLEncoder.encode(trimmed, "UTF-8")
        return "https://m.youtube.com/results?search_query=$encodedQuery"
    }

    fun isAllowedInWebView(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase().orEmpty()
        return host.endsWith("youtube.com") ||
            host.endsWith("youtube-nocookie.com") ||
            host.endsWith("youtu.be") ||
            host.endsWith("googlevideo.com") ||
            host.endsWith("googleapis.com") ||
            host.endsWith("ggpht.com") ||
            host.endsWith("gstatic.com") ||
            host.endsWith("ytimg.com") ||
            host.endsWith("google.com") ||
            host.contains(".google.")
    }
}
