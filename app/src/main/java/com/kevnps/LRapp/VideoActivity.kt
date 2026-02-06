package com.kevnps.LRapp

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.kevnps.LRapp.api.Video
import com.kevnps.LRapp.api.VideoApiService
import com.kevnps.LRapp.databinding.ActivityVideoBinding
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class VideoActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "VideoActivity"
        /** Desktop Chrome user-agent so YouTube serves the full desktop page with in-page HTML5 player; avoids embed restriction (error 152-4). */
        private const val DESKTOP_CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        const val EXTRA_VIDEO_ID = "video_id"
        const val EXTRA_USERNAME = "username"
        const val EXTRA_TITLE = "video_title"
        const val EXTRA_VIDEO_URL = "video_url"
        const val EXTRA_CATEGORY = "video_category"
        const val EXTRA_UPLOADED_BY = "uploaded_by"
        const val EXTRA_UPLOAD_DATE = "upload_date"
        const val EXTRA_DESCRIPTION = "description"
        const val EXTRA_YOUTUBE_URL = "youtube_url"
    }

    private lateinit var binding: ActivityVideoBinding
    private var videoApi: VideoApiService? = null
    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVideoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val username = intent.getStringExtra(EXTRA_USERNAME) ?: ""
        val videoId = intent.getIntExtra(EXTRA_VIDEO_ID, -1)

        binding.tvWelcome.text = "Welcome, $username"
        binding.btnDashboard.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.btnLogout.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            finish()
        }

        if (videoId != -1) {
            videoApi = ApiClient.create()
            binding.progressLoading.visibility = View.VISIBLE
            videoApi!!.getVideoById(videoId).enqueue(object : Callback<com.kevnps.LRapp.api.VideoDetailResponse> {
                override fun onResponse(
                    call: Call<com.kevnps.LRapp.api.VideoDetailResponse>,
                    response: Response<com.kevnps.LRapp.api.VideoDetailResponse>
                ) {
                    binding.progressLoading.visibility = View.GONE
                    val video = response.body()?.item
                    if (video != null) {
                        applyVideoToUi(video, username)
                        startPlayback(video.videoUrl, video.id)
                    } else {
                        Toast.makeText(this@VideoActivity, "Video not found", Toast.LENGTH_SHORT).show()
                    }
                }
                override fun onFailure(call: Call<com.kevnps.LRapp.api.VideoDetailResponse>, t: Throwable) {
                    binding.progressLoading.visibility = View.GONE
                    Toast.makeText(this@VideoActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                }
            })
        } else {
            val title = intent.getStringExtra(EXTRA_TITLE) ?: ""
            val videoUrl = intent.getStringExtra(EXTRA_VIDEO_URL) ?: ""
            val category = intent.getStringExtra(EXTRA_CATEGORY) ?: "Educational Video"
            val uploadedBy = intent.getStringExtra(EXTRA_UPLOADED_BY) ?: ""
            val uploadDate = intent.getStringExtra(EXTRA_UPLOAD_DATE) ?: ""
            val description = intent.getStringExtra(EXTRA_DESCRIPTION) ?: ""
            applyVideoToUi(title, videoUrl, category, uploadedBy, uploadDate, description)
            if (videoUrl.isNotEmpty()) {
                startPlayback(videoUrl, null)
            } else {
                Toast.makeText(this, "No video URL", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }

    private fun applyVideoToUi(v: Video, username: String) {
        val category = v.categoryName ?: "Educational Video"
        val uploadDate = v.createdAt ?: ""
        applyVideoToUi(v.title, v.videoUrl, category, v.uploaderName ?: "", uploadDate, v.description ?: "")
    }

    private fun applyVideoToUi(
        title: String,
        videoUrl: String,
        category: String,
        uploadedBy: String,
        uploadDate: String,
        description: String
    ) {
        binding.tvCategoryTitle.text = category.uppercase()
        binding.tvMetadata.text = buildString {
            append("Category: $category")
            if (uploadedBy.isNotEmpty()) append("  •  Uploaded by: $uploadedBy")
            if (uploadDate.isNotEmpty()) append("  •  $uploadDate")
        }
        binding.tvVideoTitle.text = title
        binding.tvDescription.text = description.ifEmpty { "No description available." }
    }

    /**
     * YouTube: load the watch page (https://www.youtube.com/watch?v=ID) in the WebView with a
     * desktop Chrome user-agent. The watch page is not subject to embed restrictions, so error
     * 152-4 (video unavailable for embedding) is avoided; playback stays in the app.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun playYouTubeWatchPageInApp(url: String) {
        val videoId = getYouTubeVideoId(url) ?: run {
            Toast.makeText(this, "Unsupported YouTube URL", Toast.LENGTH_SHORT).show()
            return
        }
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"

        binding.playerView.visibility = View.GONE
        binding.webViewEmbed.visibility = View.VISIBLE
        binding.webViewEmbed.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = DESKTOP_CHROME_UA
        }
        binding.webViewEmbed.webChromeClient = WebChromeClient()
        binding.webViewEmbed.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val loadUrl = request?.url?.toString() ?: return false
                if (loadUrl.contains("youtube.com") || loadUrl.contains("youtu.be") || loadUrl.contains("vimeo.com")) {
                    return false
                }
                return true
            }
        }
        binding.webViewEmbed.loadUrl(watchUrl)
        setVideoContainerHeight16_9()
    }

    /** Vimeo: unchanged — still use the embed iframe. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun playVimeoEmbedInApp(url: String) {
        val embedUrl = getVimeoEmbedUrl(url) ?: run {
            Toast.makeText(this, "Unsupported Vimeo URL", Toast.LENGTH_SHORT).show()
            return
        }
        binding.playerView.visibility = View.GONE
        binding.webViewEmbed.visibility = View.VISIBLE
        binding.webViewEmbed.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        binding.webViewEmbed.webChromeClient = WebChromeClient()
        binding.webViewEmbed.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val loadUrl = request?.url?.toString() ?: return false
                if (loadUrl.contains("youtube.com") || loadUrl.contains("youtu.be") || loadUrl.contains("vimeo.com")) {
                    return false
                }
                return true
            }
        }
        val html = """
            <!DOCTYPE html>
            <html>
            <head><meta name="viewport" content="width=device-width,initial-scale=1"></head>
            <body style="margin:0;background:#000;">
            <iframe width="100%" height="100%" src="$embedUrl" frameborder="0"
                allow="accelerometer;autoplay;clipboard-write;encrypted-media;gyroscope;picture-in-picture"
                allowfullscreen></iframe>
            </body>
            </html>
        """.trimIndent()
        binding.webViewEmbed.loadDataWithBaseURL("https://vimeo.com", html, "text/html", "UTF-8", null)
        setVideoContainerHeight16_9()
    }

    private fun setVideoContainerHeight16_9() {
        binding.videoContainer.post {
            val w = binding.videoContainer.width
            if (w > 0) {
                binding.videoContainer.layoutParams = binding.videoContainer.layoutParams.apply {
                    height = w * 9 / 16
                }
            }
        }
    }

    private fun getYouTubeVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val u = url.trim().lowercase()
        when {
            u.contains("youtube.com/watch") || u.contains("youtube.com/v/") -> {
                val m = Regex("[?&]v=([^&]+)").find(url)
                return m?.groupValues?.get(1)
            }
            u.contains("youtu.be/") -> {
                val m = Regex("youtu\\.be/([^/?&]+)").find(url)
                return m?.groupValues?.get(1)
            }
            u.contains("youtube.com/embed/") -> {
                val m = Regex("youtube\\.com/embed/([^/?&]+)").find(url)
                return m?.groupValues?.get(1)
            }
            else -> return null
        }
    }

    private fun getVimeoEmbedUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val u = url.trim().lowercase()
        if (!u.contains("vimeo.com/")) return null
        val m = Regex("vimeo\\.com/(?:video/)?(\\d+)").find(url) ?: return null
        val id = m.groupValues[1]
        return "https://player.vimeo.com/video/$id?autoplay=1"
    }

    private fun isYouTubeUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val u = url.trim().lowercase()
        return u.contains("youtube.com") || u.contains("youtu.be")
    }

    private fun isVimeoUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.trim().lowercase().contains("vimeo.com")
    }

    // -------------------------------------------------------------------------
    // Direct video playback (ExoPlayer)
    // -------------------------------------------------------------------------

    private fun videoUrlCandidates(videoUrl: String, videoId: Int?): List<String> {
        val candidates = mutableListOf<String>()
        val isExternal = isYouTubeUrl(videoUrl) || isVimeoUrl(videoUrl)
        if (videoId != null) {
            if (isExternal) {
                candidates.add(ApiConfig.streamProxyUrlForVideoId(videoId))
            }
            candidates.add(ApiConfig.streamUrlForVideoId(videoId))
        }
        val resolved = ApiConfig.resolveMediaUrl(videoUrl)
        if (resolved != null && resolved !in candidates) {
            candidates.add(resolved)
        }
        return candidates
    }

    private fun startPlayback(videoUrl: String, videoId: Int? = null) {
        Log.d(TAG, "Raw video_url from API: $videoUrl, videoId: $videoId")
        val candidates = videoUrlCandidates(videoUrl, videoId)
        if (candidates.isEmpty()) {
            Toast.makeText(this, "No video URL", Toast.LENGTH_SHORT).show()
            return
        }
        val fallbackExternalUrl = if (isYouTubeUrl(videoUrl) || isVimeoUrl(videoUrl)) videoUrl else null
        binding.progressLoading.visibility = View.VISIBLE
        binding.webViewEmbed.visibility = View.GONE
        binding.playerView.visibility = View.VISIBLE
        Log.d(TAG, "Playback URL: ${candidates[0]}")
        startExoPlayback(candidates, 0, fallbackExternalUrl)
    }

    private fun startExoPlayback(candidates: List<String>, index: Int, fallbackExternalUrl: String? = null) {
        val resolvedUrl = candidates[index]
        val dataSourceFactory = OkHttpDataSource.Factory(ApiClient.okHttpClientForMedia)
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)
        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
        player = exoPlayer
        binding.playerView.player = exoPlayer

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> binding.progressLoading.visibility = View.GONE
                    Player.STATE_ENDED, Player.STATE_IDLE -> { }
                    else -> { }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                binding.progressLoading.visibility = View.GONE
                val causeMsg = error.cause?.message ?: ""
                Log.e(TAG, "Playback error: code=${error.errorCode} msg=${error.message} cause=$causeMsg url=$resolvedUrl", error.cause)
                if (index + 1 < candidates.size) {
                    player?.release()
                    player = null
                    binding.progressLoading.visibility = View.VISIBLE
                    startExoPlayback(candidates, index + 1, fallbackExternalUrl)
                    return
                }
                if (!fallbackExternalUrl.isNullOrEmpty()) {
                    player?.release()
                    player = null
                    when {
                        isYouTubeUrl(fallbackExternalUrl) -> playYouTubeWatchPageInApp(fallbackExternalUrl)
                        isVimeoUrl(fallbackExternalUrl) -> playVimeoEmbedInApp(fallbackExternalUrl)
                        else -> {
                            val msg = error.message ?: "Video couldn't load. Try again."
                            Toast.makeText(this@VideoActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                    return
                }
                val msg = when {
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
                        "Can't connect. Check network and server address."
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                        "Connection timed out."
                    causeMsg.contains("401", ignoreCase = true) -> "Please log in again."
                    causeMsg.contains("403", ignoreCase = true) -> "Access denied. Log in again."
                    causeMsg.contains("404", ignoreCase = true) -> "Video not found."
                    else -> error.message ?: "Video couldn't load. Try again."
                }
                Toast.makeText(this@VideoActivity, msg, Toast.LENGTH_LONG).show()
            }
        })

        val mediaItem = buildMediaItem(resolvedUrl)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    private fun buildMediaItem(url: String): MediaItem {
        val ext = url.substringAfterLast('.').lowercase().substringBefore('?')
        val mime = when (ext) {
            "mp4", "m4v" -> MimeTypes.VIDEO_MP4
            "webm" -> MimeTypes.VIDEO_WEBM
            "ogg", "ogv" -> MimeTypes.VIDEO_OGG
            else -> null
        }
        return if (mime != null) {
            MediaItem.Builder().setUri(url).setMimeType(mime).build()
        } else {
            MediaItem.fromUri(url)
        }
    }
}
