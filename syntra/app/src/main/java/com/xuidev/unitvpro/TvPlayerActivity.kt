package com.xuidev.unitvpro

import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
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
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TvPlayerActivity : AppCompatActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var overlayLayout: View
    private lateinit var rvCategories: RecyclerView
    private lateinit var rvChannels: RecyclerView
    private lateinit var tvClock: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var tvCategoryTitle: TextView
    
    private val repository = UnitVApp.instance.repository
    private var dns = ""
    private var user = ""
    private var pass = ""
    
    private var allChannels = mutableListOf<LiveStream>()
    private var categories = mutableListOf<Category>()
    private var currentCategoryId = "0"
    private var liveCandidates: List<String> = emptyList()
    private var liveCandidateIndex = 0
    
    private val handler = Handler(Looper.getMainLooper())
    private val hideOverlayRunnable = Runnable { 
        overlayLayout.visibility = View.GONE 
    }
    
    private var lastTotalRxBytes = 0L
    private var lastTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_tv_player)

        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        dns = prefs.getString("DNS", "") ?: ""
        user = prefs.getString("USER", "") ?: ""
        pass = prefs.getString("PASS", "") ?: ""

        initUI()
        initPlayer()
        
        val startStreamId = intent.getIntExtra("STREAM_ID", -1)
        loadData(startStreamId)
        
        startClockUpdates()
        startSpeedUpdates()
    }

    private fun initUI() {
        playerView = findViewById(R.id.player_view)
        overlayLayout = findViewById(R.id.overlay_layout)
        rvCategories = findViewById(R.id.rv_full_categories)
        rvChannels = findViewById(R.id.rv_full_channels)
        tvClock = findViewById(R.id.tv_full_clock)
        tvSpeed = findViewById(R.id.tv_full_speed)
        tvCategoryTitle = findViewById(R.id.tv_category_title)

        rvCategories.layoutManager = LinearLayoutManager(this)
        rvChannels.layoutManager = LinearLayoutManager(this)
        
        overlayLayout.visibility = View.GONE

        playerView.setOnClickListener {
            if (overlayLayout.visibility == View.GONE) {
                showOverlay()
            } else {
                overlayLayout.visibility = View.GONE
                handler.removeCallbacks(hideOverlayRunnable)
            }
        }

        // Configuração dos botões da Sidebar
        findViewById<View>(R.id.btn_full_search).setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
            overlayLayout.visibility = View.GONE
            handler.removeCallbacks(hideOverlayRunnable)
        }

        findViewById<View>(R.id.btn_full_favorites).setOnClickListener {
            updateChannelList("-1")
            resetHideTimer()
        }

        findViewById<View>(R.id.menu_channel_list).setOnClickListener {
            tvCategoryTitle.text = "Todos os Canais"
            updateChannelList("0")
            resetHideTimer()
        }
    }

    @OptIn(UnstableApi::class)
    private fun initPlayer() {
        val okHttpClient = UnitVApp.instance.networkManager.streamingOkHttpClient
        val okHttpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)

        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(okHttpDataSourceFactory)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
        playerView.player = player
        
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                handler.postDelayed({
                    if (!isDestroyed) {
                        if (!tryNextLiveCandidate()) {
                            player.prepare()
                            player.play()
                        }
                    }
                }, 1200)
            }
        })
    }

    private fun loadData(startStreamId: Int) {
        repository.loadLiveCategories(dns, user, pass) { list ->
            categories.clear()
            categories.add(Category("-1", "Favoritos ⭐"))
            categories.add(Category("0", "Todos os Canais"))
            categories.addAll(list)
            runOnUiThread {
                rvCategories.adapter = CategoryAdapter(categories) { category ->
                    tvCategoryTitle.text = category.categoryName
                    updateChannelList(category.categoryId)
                    resetHideTimer()
                }
            }
        }

        repository.loadLiveStreams(dns, user, pass) { list ->
            allChannels.clear()
            allChannels.addAll(list)
            runOnUiThread {
                if (startStreamId != -1) {
                    val startChannel = allChannels.find { it.streamId == startStreamId }
                    startChannel?.let { 
                        playChannel(it)
                        // Tenta encontrar a categoria do canal iniciado
                        val cat = categories.find { c -> c.categoryId == it.categoryId }
                        tvCategoryTitle.text = cat?.categoryName ?: "Todos os Canais"
                        updateChannelList(it.categoryId ?: "0")
                    }
                } else {
                    updateChannelList("0")
                }
            }
        }
    }

    private fun updateChannelList(categoryId: String) {
        currentCategoryId = categoryId
        val filtered = when (categoryId) {
            "-1" -> {
                tvCategoryTitle.text = "Favoritos"
                FavoriteManager.getFavoriteChannels(this, allChannels)
            }
            "0" -> {
                tvCategoryTitle.text = "Todos os Canais"
                allChannels
            }
            else -> allChannels.filter { it.categoryId == categoryId }
        }
        
        val sorted = filtered.sortedBy { it.name }
        rvChannels.adapter = ChannelAdapter(sorted, { channel ->
            playChannel(channel)
            resetHideTimer() // Mantém aberto por 10s após escolher o canal conforme solicitado
        }, { toggledChannel ->
            if (currentCategoryId == "-1") {
                updateChannelList("-1")
            }
        })
    }

    private fun playChannel(channel: LiveStream) {
        liveCandidates = StreamUrlHelper.buildLiveCandidates(dns, user, pass, channel.streamId)
        liveCandidateIndex = 0
        startLiveCandidate(0)
        HistoryManager.addToHistory(this, HistoryItem(channel.streamId, channel.name, channel.streamIcon, ContentType.LIVE, categoryId = channel.categoryId))
    }

    private fun startLiveCandidate(index: Int) {
        if (index !in liveCandidates.indices) return
        liveCandidateIndex = index
        player.setMediaItem(MediaItem.fromUri(liveCandidates[index]))
        player.prepare()
        player.play()
    }

    private fun tryNextLiveCandidate(): Boolean {
        val next = liveCandidateIndex + 1
        if (next !in liveCandidates.indices) return false
        startLiveCandidate(next)
        return true
    }

    private fun showOverlay() {
        overlayLayout.visibility = View.VISIBLE
        resetHideTimer()
        // Se a lista de canais tiver foco, ela impede o fechamento indesejado durante a navegação
        rvChannels.requestFocus()
    }

    private fun resetHideTimer() {
        handler.removeCallbacks(hideOverlayRunnable)
        handler.postDelayed(hideOverlayRunnable, 10000) // Aumentado para 10 segundos
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (overlayLayout.visibility == View.GONE) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || 
                keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                showOverlay()
                return true
            }
        } else {
            // Se o menu está aberto, qualquer tecla pressionada reseta o timer de 10 segundos
            resetHideTimer()
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                overlayLayout.visibility = View.GONE
                handler.removeCallbacks(hideOverlayRunnable)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun startClockUpdates() {
        handler.post(object : Runnable {
            override fun run() {
                tvClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                handler.postDelayed(this, 10000)
            }
        })
    }
    
    private fun startSpeedUpdates() {
        lastTotalRxBytes = TrafficStats.getTotalRxBytes()
        lastTime = System.currentTimeMillis()
        handler.postDelayed(object : Runnable {
            override fun run() {
                val currentTotalRxBytes = TrafficStats.getTotalRxBytes()
                val currentTime = System.currentTimeMillis()
                val bytesReceived = currentTotalRxBytes - lastTotalRxBytes
                val timeDiff = currentTime - lastTime
                if (timeDiff > 0) {
                    val speedKbps = (bytesReceived * 1000.0) / (timeDiff * 1024.0)
                    runOnUiThread {
                        tvSpeed.text = if (speedKbps < 1024) String.format("%.0f KB/S", speedKbps) else String.format("%.1f MB/S", speedKbps / 1024.0)
                    }
                }
                lastTotalRxBytes = currentTotalRxBytes
                lastTime = currentTime
                handler.postDelayed(this, 2000)
            }
        }, 2000)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        player.release()
    }
}
