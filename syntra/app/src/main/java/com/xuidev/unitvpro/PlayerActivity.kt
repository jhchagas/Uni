package com.xuidev.unitvpro

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ProgressBar
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var loading: ProgressBar
    private var fallbackUrls: List<String> = emptyList()
    private var playlistUrls: List<String> = emptyList()
    private var currentFallbackIndex = 0
    private var currentPlaylistIndex = 0
    private var hasTriggeredFallback = false
    private var autoNextEnabled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_player)

        playerView = findViewById(R.id.player_view)
        loading = findViewById(R.id.loading)

        val videoUrl = intent.getStringExtra("VIDEO_URL") ?: ""
        val preferredContainer = intent.getStringExtra("PREFERRED_CONTAINER")
        autoNextEnabled = intent.getBooleanExtra("AUTO_NEXT", false)
        val receivedUrls = intent.getStringArrayListExtra("VIDEO_URLS")?.filter { it.isNotBlank() }

        if (autoNextEnabled) {
            playlistUrls = receivedUrls ?: listOf(videoUrl).filter { it.isNotBlank() }
            currentPlaylistIndex = intent.getIntExtra("VIDEO_INDEX", 0).coerceIn(0, (playlistUrls.size - 1).coerceAtLeast(0))
            fallbackUrls = listOf(playlistUrls.getOrElse(currentPlaylistIndex) { videoUrl })
        } else {
            fallbackUrls = receivedUrls ?: StreamUrlHelper.buildVodCandidates(videoUrl, preferredContainer)
            if (fallbackUrls.isEmpty() && videoUrl.isNotBlank()) fallbackUrls = listOf(videoUrl)
        }

        val startPosition = intent.getLongExtra("START_POSITION", 0L)
        initializePlayer(fallbackUrls.firstOrNull().orEmpty(), startPosition)
    }

    @OptIn(UnstableApi::class)
    private fun initializePlayer(url: String, startPosition: Long) {
        val okHttpClient = UnitVApp.instance.networkManager.streamingOkHttpClient
        val okHttpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)

        // 3. Configurar a MediaSourceFactory para usar o nosso DataSource otimizado
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(okHttpDataSourceFactory)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                playerView.player = this
                val mediaItem = MediaItem.fromUri(url)
                setMediaItem(mediaItem)
                if (startPosition > 0) {
                    seekTo(startPosition)
                }
                prepare()
                playWhenReady = true
                
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        loading.visibility = if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                        if (state == Player.STATE_ENDED && autoNextEnabled) {
                            playNextFromPlaylist()
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val recoverable = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

                        if (!autoNextEnabled && recoverable && currentFallbackIndex < fallbackUrls.lastIndex) {
                            currentFallbackIndex++
                            hasTriggeredFallback = true
                            val currentPos = currentPosition
                            val nextUrl = fallbackUrls[currentFallbackIndex]
                            setMediaItem(MediaItem.fromUri(nextUrl))
                            prepare()
                            if (currentPos > 0) seekTo(currentPos)
                            play()
                            return
                        }

                        if (!autoNextEnabled && recoverable && !hasTriggeredFallback) {
                            val currentPos = currentPosition
                            prepare()
                            if (currentPos > 0) seekTo(currentPos)
                            play()
                        }
                    }
                })
            }
    }

    private fun playNextFromPlaylist() {
        val nextIndex = currentPlaylistIndex + 1
        if (nextIndex >= playlistUrls.size) return
        currentPlaylistIndex = nextIndex
        currentFallbackIndex = 0
        val nextUrl = playlistUrls[currentPlaylistIndex]
        Toast.makeText(this, "Próximo episódio", Toast.LENGTH_SHORT).show()
        player?.setMediaItem(MediaItem.fromUri(nextUrl))
        player?.prepare()
        player?.playWhenReady = true
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
    }

    override fun onResume() {
        super.onResume()
        player?.play()
    }
}
