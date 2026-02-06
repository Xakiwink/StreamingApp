package com.kevnps.LRapp

/**
 * Server config. Matches streaming PHP project:
 * - Server path: /var/www/html/streaming/
 * - API: /streaming/api/ (categories, videos, auth)
 * - Uploads: upload.php returns url = /streaming/uploads/videos/{filename}; files at streaming/uploads/videos/
 *
 * Change HOST: physical device = PC IP; emulator = 10.0.2.2
 */
object ApiConfig {
    private const val HOST = "192.168.1.19"
    private const val SCHEME = "http"
    private const val STREAMING_PATH = "/streaming"
    private const val API_PATH = "$STREAMING_PATH/api"
    private const val VIDEOS_PATH = "$API_PATH/videos"

    /** Base origin (no path). Used to resolve video_url that starts with /. */
    val BASE_ORIGIN: String get() = "$SCHEME://$HOST"

    /** API base URL for Retrofit. */
    val BASE_URL: String get() = "$SCHEME://$HOST$API_PATH/"

    /** Uploads folder: /streaming/uploads/videos/ (upload.php returns this path). */
    val UPLOADS_VIDEOS_PATH: String get() = "$SCHEME://$HOST$STREAMING_PATH/uploads/videos"

    /** Stream by id (local file or redirect for external URL). */
    fun streamUrlForVideoId(id: Int): String = "$SCHEME://$HOST$VIDEOS_PATH/stream.php?id=$id"

    /** Proxy that resolves YouTube/Vimeo to direct stream for ExoPlayer (optional server support). */
    fun streamProxyUrlForVideoId(id: Int): String = "$SCHEME://$HOST$VIDEOS_PATH/stream_proxy.php?id=$id"

    /**
     * Resolve video_url or thumbnail_url from API to a full URL the app can use.
     * - Same as web: origin + path for relative URLs.
     * - Full URLs with localhost/127.0.0.1 are rewritten to HOST so the device can reach the server.
     */
    fun resolveMediaUrl(url: String?): String? {
        val t = url?.trim() ?: return null
        if (t.isEmpty()) return null
        val origin = BASE_ORIGIN
        if (t.startsWith("http://") || t.startsWith("https://")) {
            val rewritten = rewriteLocalhostUrl(t)
            return rewritten
        }
        return if (t.startsWith("/")) {
            origin + t
        } else {
            val path = t.removePrefix("/")
            "$origin/streaming/$path".replace("//", "/")
        }
    }

    /** If URL points to localhost/127.0.0.1, rewrite to this server so the device can reach it. */
    private fun rewriteLocalhostUrl(fullUrl: String): String {
        val origin = BASE_ORIGIN
        val lower = fullUrl.lowercase()
        if (!lower.contains("127.0.0.1") && !lower.contains("localhost")) return fullUrl
        return try {
            val uri = java.net.URI(fullUrl)
            val path = uri.rawPath.ifEmpty { "/" }
            val query = uri.rawQuery?.let { "?$it" } ?: ""
            "$origin$path$query"
        } catch (_: Exception) {
            fullUrl
        }
    }
}
