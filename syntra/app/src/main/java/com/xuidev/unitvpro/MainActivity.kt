package com.xuidev.unitvpro

import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private var dns = ""
    private var user = ""
    private var pass = ""
    
    private val repository = UnitVApp.instance.repository

    private lateinit var categoryContainer: LinearLayout
    private lateinit var mainGrid: LinearLayout
    private lateinit var moviesGrid: View
    private lateinit var seriesGrid: View
    private lateinit var animeGrid: View
    private lateinit var kidsGrid: View
    private lateinit var tvLayout: ConstraintLayout
    
    private lateinit var ivBanner: ImageView
    private lateinit var tvBannerTitle: TextView
    private lateinit var ivCinema1: ImageView
    private lateinit var tvCinema1Title: TextView
    private lateinit var ivCinema2: ImageView
    private lateinit var tvCinema2Title: TextView
    private lateinit var bannerDots: LinearLayout

    private lateinit var ivKidsMain: ImageView
    private lateinit var tvKidsMainTitle: TextView
    private lateinit var ivKidsSmall2: ImageView
    private lateinit var tvKidsSmall2Title: TextView
    private lateinit var ivKidsSmall3: ImageView
    private lateinit var tvKidsSmall3Title: TextView
    private lateinit var ivKidsSmall4: ImageView
    private lateinit var tvKidsSmall4Title: TextView
    private lateinit var ivKidsSmall5: ImageView
    private lateinit var tvKidsSmall5Title: TextView
    private lateinit var ivKidsRect1: ImageView
    private lateinit var tvKidsRect1Title: TextView
    private lateinit var ivKidsRect2: ImageView
    private lateinit var tvKidsRect2Title: TextView

    private lateinit var ivSeriesBanner: ImageView
    private lateinit var tvSeriesBannerTitle: TextView
    private lateinit var ivSeriesNovelas: ImageView
    private lateinit var tvSeriesNovelasTitle: TextView
    private lateinit var ivSeriesGloboplay: ImageView
    private lateinit var tvSeriesGloboplayTitle: TextView

    private lateinit var ivAnime1: ImageView
    private lateinit var tvAnime1Title: TextView
    private lateinit var ivAnime2: ImageView
    private lateinit var tvAnime2Title: TextView
    private lateinit var ivAnime3: ImageView
    private lateinit var tvAnime3Title: TextView
    private lateinit var ivAnime4: ImageView
    private lateinit var tvAnime4Title: TextView
    private lateinit var ivAnime5: ImageView
    private lateinit var tvAnime5Title: TextView

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var rvChannels: RecyclerView
    private lateinit var rvCategories: RecyclerView
    private lateinit var playerLoading: View
    private lateinit var tvLoadingSpeed: TextView
    private lateinit var tvSelectedCategory: TextView
    private lateinit var tvChannelNameEPG: TextView
    private lateinit var notificationBadge: View
    
    private var categories = mutableListOf<Category>()
    private var allChannels = mutableListOf<LiveStream>()
    private var lastPlayedChannel: LiveStream? = null
    private var currentCategoryId = "0"

    private val handler = Handler(Looper.getMainLooper())
    private var lastTotalRxBytes = 0L
    private var lastTime = 0L

    private var activeTabId: Int = R.id.tab_live

    companion object {
        fun getMacAddress(context: Context): String {
            try {
                val all = Collections.list(NetworkInterface.getNetworkInterfaces())
                for (nif in all) {
                    if (!nif.name.equals("wlan0", ignoreCase = true) && !nif.name.equals("eth0", ignoreCase = true)) continue
                    val res1 = nif.hardwareAddress ?: continue
                    val res = StringBuilder()
                    for (b in res1) res.append(String.format("%02X:", b))
                    if (res.isNotEmpty()) res.deleteCharAt(res.length - 1)
                    val mac = res.toString().uppercase()
                    if (mac != "02:00:00:00:00:00" && mac.isNotEmpty()) return mac
                }
            } catch (ex: Exception) {}

            return try {
                val androidId = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
                if (!androidId.isNullOrEmpty()) {
                    val cleanId = androidId.replace("[^A-Fa-f0-9]".toRegex(), "").padEnd(12, '0').takeLast(12).uppercase()
                    cleanId.chunked(2).joinToString(":")
                } else {
                    "02:00:00:00:00:00"
                }
            } catch (e: Exception) {
                "02:00:00:00:00:00"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        initUI()
        applyBranding()

        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        dns = prefs.getString("DNS", "") ?: ""
        user = prefs.getString("USER", "") ?: ""
        pass = prefs.getString("PASS", "") ?: ""

        if (dns.isEmpty() || user.isEmpty() || pass.isEmpty()) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        
        showMoviesLayout()
        selectTab(findViewById(R.id.tab_highlights))
        
        if (DataHolder.isDataLoaded) {
            usePreloadedData()
        } else {
            loadCategoriesAndChannels()
        }
        
        startClockUpdates()
        startSpeedUpdates()
        setupCategoryClickListeners()
        setupTopBarListeners()
        checkNotifications()
    }

    override fun onPause() {
        super.onPause()
        player?.playWhenReady = false
    }

    override fun onResume() {
        super.onResume()
        if (activeTabId == R.id.tab_live) {
            player?.playWhenReady = true
        }
    }

    private fun setupTopBarListeners() {
        findViewById<View>(R.id.iv_search).setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }
        findViewById<View>(R.id.iv_history).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        findViewById<View>(R.id.btn_messages).setOnClickListener {
            showGlobalMessage()
        }
        findViewById<View>(R.id.iv_profile).setOnClickListener {
            showProfileDialog()
        }
        findViewById<View>(R.id.iv_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun checkNotifications() {
        if (!DataHolder.globalMessage.isNullOrBlank()) {
            notificationBadge.visibility = View.VISIBLE
        } else {
            notificationBadge.visibility = View.GONE
        }
    }

    private fun showGlobalMessage() {
        val message = DataHolder.globalMessage
        if (message.isNullOrBlank()) {
            Toast.makeText(this, "Nenhuma mensagem nova", Toast.LENGTH_SHORT).show()
            notificationBadge.visibility = View.GONE
            return
        }

        val view = LayoutInflater.from(this).inflate(R.layout.layout_dialog_message, null)
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen)
            .setView(view)
            .create()

        val btnClose = view.findViewById<Button>(R.id.btn_dialog_close)
        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
        btnClose.requestFocus()
    }

    private fun showProfileDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.layout_profile_dialog, null)
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen).setView(view).create()
        
        view.findViewById<TextView>(R.id.tv_profile_user).text = user
        view.findViewById<TextView>(R.id.tv_profile_mac).text = getMacAddress(this)
        
        val btnLogout = view.findViewById<Button>(R.id.btn_logout)
        btnLogout.setOnClickListener {
            dialog.dismiss()
            logout()
        }
        
        view.findViewById<Button>(R.id.btn_close_profile).setOnClickListener {
            dialog.dismiss()
        }
        
        dialog.show()
        btnLogout.requestFocus()
    }

    private fun logout() {
        UnitVApp.instance.repository.clearLocalSessionCache(this)
        UnitVApp.instance.dnsManager.clear()
        FavoriteManager.clearAll(this)
        HistoryManager.clearAllSessionData(this)

        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
        
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun applyBranding() {
        val ivBg = findViewById<ImageView>(R.id.main_bg)
        val ivLogo = findViewById<ImageView>(R.id.iv_logo_top)

        val bgUrl = DataHolder.appBackgroundUrl
        if (!bgUrl.isNullOrEmpty() && ivBg != null) {
            ivBg.visibility = View.VISIBLE
            Glide.with(this).load(bgUrl).centerCrop().into(ivBg)
        } else if (ivBg != null) {
            ivBg.visibility = View.VISIBLE
            ivBg.setImageResource(R.drawable.bg_main)
        }

        val logoUrl = DataHolder.appLogoUrl
        if (!logoUrl.isNullOrEmpty() && ivLogo != null) {
            Glide.with(this).load(logoUrl).into(ivLogo)
        } else if (ivLogo != null) {
            ivLogo.setImageResource(R.drawable.uni_logo)
        }
    }

    private fun initUI() {
        categoryContainer = findViewById(R.id.category_container)
        mainGrid = findViewById(R.id.main_grid)
        moviesGrid = findViewById(R.id.movies_grid)
        seriesGrid = findViewById(R.id.series_grid)
        animeGrid = findViewById(R.id.anime_grid)
        kidsGrid = findViewById(R.id.kids_grid)
        tvLayout = findViewById(R.id.tv_layout)
        playerLoading = findViewById(R.id.player_loading)
        tvLoadingSpeed = findViewById(R.id.tv_loading_speed)
        notificationBadge = findViewById(R.id.notification_badge)
        
        playerView = findViewById(R.id.player_view)
        rvChannels = findViewById(R.id.rv_channels)
        rvCategories = findViewById(R.id.rv_categories)
        tvSelectedCategory = findViewById(R.id.tv_selected_category)
        tvChannelNameEPG = findViewById(R.id.tv_channel_name)

        ivBanner = findViewById(R.id.iv_banner)
        tvBannerTitle = findViewById(R.id.tv_banner_title)
        ivCinema1 = findViewById(R.id.iv_cinema1)
        tvCinema1Title = findViewById(R.id.tv_cinema1_title)
        ivCinema2 = findViewById(R.id.iv_cinema2)
        tvCinema2Title = findViewById(R.id.tv_cinema2_title)
        bannerDots = findViewById(R.id.banner_dots)

        findViewById<View>(R.id.btn_genre).setOnClickListener {
            startActivity(Intent(this, MovieCategoryActivity::class.java).apply {
                putExtra("CATEGORY_ID", "0")
                putExtra("CATEGORY_NAME", "Categorias")
            })
        }
        
        findViewById<View>(R.id.btn_2026).setOnClickListener {
            val cat = DataHolder.vodCategories.find { it.categoryName.contains("2026", ignoreCase = true) || it.categoryName.contains("Lançamentos", ignoreCase = true) }
            startActivity(Intent(this, MovieCategoryActivity::class.java).apply {
                putExtra("CATEGORY_ID", cat?.categoryId ?: "0")
                putExtra("CATEGORY_NAME", cat?.categoryName ?: "Lançamentos")
            })
        }

        findViewById<View>(R.id.btn_cinema).setOnClickListener {
            val cat = DataHolder.vodCategories.find { it.categoryName.contains("Cinema", ignoreCase = true) }
            startActivity(Intent(this, MovieCategoryActivity::class.java).apply {
                putExtra("CATEGORY_ID", cat?.categoryId ?: "0")
                putExtra("CATEGORY_NAME", cat?.categoryName ?: "Cinema")
            })
        }

        findViewById<View>(R.id.btn_all).setOnClickListener {
            showParentalLockDialog {
                val cat = DataHolder.vodCategories.find { isAdultCategory(it.categoryName) }
                startActivity(Intent(this, MovieCategoryActivity::class.java).apply {
                    putExtra("CATEGORY_ID", cat?.categoryId ?: "0")
                    putExtra("CATEGORY_NAME", cat?.categoryName ?: "Adultos")
                })
            }
        }

        ivKidsMain = findViewById(R.id.iv_kids_main)
        tvKidsMainTitle = findViewById(R.id.tv_kids_main_title)
        ivKidsSmall2 = findViewById(R.id.iv_kids_small2)
        tvKidsSmall2Title = findViewById(R.id.tv_kids_small2_title)
        ivKidsSmall3 = findViewById(R.id.iv_kids_small3)
        tvKidsSmall3Title = findViewById(R.id.tv_kids_small3_title)
        ivKidsSmall4 = findViewById(R.id.iv_kids_small4)
        tvKidsSmall4Title = findViewById(R.id.tv_kids_small4_title)
        ivKidsSmall5 = findViewById(R.id.iv_kids_small5)
        tvKidsSmall5Title = findViewById(R.id.tv_kids_small5_title)
        ivKidsRect1 = findViewById(R.id.iv_kids_rect1)
        tvKidsRect1Title = findViewById(R.id.tv_kids_rect1_title)
        ivKidsRect2 = findViewById(R.id.iv_kids_rect2)
        tvKidsRect2Title = findViewById(R.id.tv_kids_rect2_title)

        findViewById<View>(R.id.card_kids_category).setOnClickListener {
            startActivity(Intent(this, KidsCategoryActivity::class.java))
        }

        ivSeriesBanner = findViewById(R.id.iv_series_banner)
        tvSeriesBannerTitle = findViewById(R.id.tv_series_banner_title)
        ivSeriesNovelas = findViewById(R.id.iv_series_novelas)
        tvSeriesNovelasTitle = findViewById(R.id.tv_series_novelas_title)
        ivSeriesGloboplay = findViewById(R.id.iv_series_globoplay)
        tvSeriesGloboplayTitle = findViewById(R.id.tv_series_globoplay_title)

        findViewById<View>(R.id.btn_series_genre).setOnClickListener {
            startActivity(Intent(this, SeriesCategoryActivity::class.java).apply {
                putExtra("CATEGORY_ID", "0")
                putExtra("CATEGORY_NAME", "Categorias")
            })
        }

        findViewById<View>(R.id.btn_series_national).setOnClickListener {
            val cat = DataHolder.seriesCategories.find { it.categoryName.contains("Novela", ignoreCase = true) }
            startActivity(Intent(this, SeriesCategoryActivity::class.java).apply {
                putExtra("CATEGORY_ID", cat?.categoryId ?: "0")
                putExtra("CATEGORY_NAME", cat?.categoryName ?: "Novelas")
            })
        }

        findViewById<View>(R.id.btn_series_air).setOnClickListener {
            val cat = DataHolder.seriesCategories.find { it.categoryName.contains("Netflix", ignoreCase = true) }
            startActivity(Intent(this, SeriesCategoryActivity::class.java).apply {
                putExtra("CATEGORY_ID", cat?.categoryId ?: "0")
                putExtra("CATEGORY_NAME", cat?.categoryName ?: "Netflix")
            })
        }

        findViewById<View>(R.id.btn_series_top).setOnClickListener {
            val cat = DataHolder.seriesCategories.find { it.categoryName.contains("Dorama", ignoreCase = true) || it.categoryName.contains("Coreano", ignoreCase = true) }
            startActivity(Intent(this, SeriesCategoryActivity::class.java).apply {
                putExtra("CATEGORY_ID", cat?.categoryId ?: "0")
                putExtra("CATEGORY_NAME", cat?.categoryName ?: "Doramas")
            })
        }

        ivAnime1 = findViewById(R.id.iv_anime1)
        tvAnime1Title = findViewById(R.id.tv_anime1_title)
        ivAnime2 = findViewById(R.id.iv_anime2)
        tvAnime2Title = findViewById(R.id.tv_anime2_title)
        ivAnime3 = findViewById(R.id.iv_anime3)
        tvAnime3Title = findViewById(R.id.tv_anime3_title)
        ivAnime4 = findViewById(R.id.iv_anime4)
        tvAnime4Title = findViewById(R.id.tv_anime4_title)
        ivAnime5 = findViewById(R.id.iv_anime5)
        tvAnime5Title = findViewById(R.id.tv_anime5_title)

        rvChannels.layoutManager = LinearLayoutManager(this)
        rvCategories.layoutManager = LinearLayoutManager(this)
        
        playerLoading.visibility = View.GONE

        findViewById<View>(R.id.btn_select_category).setOnClickListener {
            if (rvCategories.visibility == View.VISIBLE) setCategoryPickerOpen(false)
            else setCategoryPickerOpen(true)
        }

        // Configuração do Mini Player para Expandir
        findViewById<View>(R.id.player_container).setOnClickListener {
            lastPlayedChannel?.let { openTvPlayer(it) }
        }
        findViewById<View>(R.id.player_container).isFocusable = true
        findViewById<View>(R.id.player_container).isClickable = true
    }

    private fun isAdultCategory(name: String): Boolean {
        val adultKeywords = listOf("Adulto", "Adultos", "XXX", "Onlyfans", "Erotico")
        return adultKeywords.any { name.contains(it, ignoreCase = true) }
    }

    /** Abre/fecha lista de categorias no miniplayer: esconde a lista de canais por baixo para o foco D-pad ir às categorias, não ao fundo/player. */
    private fun setCategoryPickerOpen(open: Boolean) {
        val playerContainer = findViewById<View>(R.id.player_container)
        if (open) {
            rvCategories.visibility = View.VISIBLE
            rvChannels.visibility = View.GONE
            playerContainer.isFocusable = false
            rvCategories.post {
                rvCategories.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
            }
        } else {
            rvCategories.visibility = View.GONE
            rvChannels.visibility = View.VISIBLE
            playerContainer.isFocusable = true
            rvChannels.post { rvChannels.requestFocus() }
        }
    }

    private fun usePreloadedData() {
        categories.clear()
        categories.add(Category("-1", "Favoritos ⭐"))
        categories.add(Category("0", "Todos os Canais"))
        categories.addAll(DataHolder.liveCategories)
        
        rvCategories.adapter = CategoryAdapter(categories) { category ->
            if (isAdultCategory(category.categoryName)) {
                showParentalLockDialog(onSuccess = {
                    tvSelectedCategory.text = category.categoryName
                    setCategoryPickerOpen(false)
                    updateChannelList(category.categoryId)
                })
            } else {
                tvSelectedCategory.text = category.categoryName
                setCategoryPickerOpen(false)
                updateChannelList(category.categoryId)
            }
        }

        allChannels.clear()
        allChannels.addAll(DataHolder.liveStreams)
        
        val nonAdultCategories = categories.filter { !isAdultCategory(it.categoryName) }
        val globoCategory = nonAdultCategories.find { it.categoryName.contains("Globo", ignoreCase = true) }
        
        if (globoCategory != null) {
            tvSelectedCategory.text = globoCategory.categoryName
            updateChannelList(globoCategory.categoryId)
            allChannels.find { it.categoryId == globoCategory.categoryId }?.let { playChannel(it) }
        } else {
            tvSelectedCategory.text = "Todos os Canais"
            updateChannelList("0")
            allChannels.find { ch -> !isAdultCategory(categories.find { it.categoryId == ch.categoryId }?.categoryName ?: "") }?.let { playChannel(it) }
        }
    }

    private fun hideAllGrids() {
        mainGrid.visibility = View.GONE
        moviesGrid.visibility = View.GONE
        seriesGrid.visibility = View.GONE
        animeGrid.visibility = View.GONE
        kidsGrid.visibility = View.GONE
        tvLayout.visibility = View.GONE
    }

    @OptIn(UnstableApi::class)
    private fun showTvLayout() {
        hideAllGrids()
        tvLayout.visibility = View.VISIBLE
        
        if (player == null) {
            val okHttpClient = UnitVApp.instance.networkManager.streamingOkHttpClient
            val okHttpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)

            val mediaSourceFactory = DefaultMediaSourceFactory(this)
                .setDataSourceFactory(okHttpDataSourceFactory)

            player = ExoPlayer.Builder(this)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
            playerView.player = player
            
            player?.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_BUFFERING -> playerLoading.visibility = View.VISIBLE
                        Player.STATE_READY -> playerLoading.visibility = View.GONE
                        Player.STATE_ENDED -> playerLoading.visibility = View.GONE
                        else -> {}
                    }
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    playerLoading.visibility = View.VISIBLE
                    if (!tryNextLivePreviewCandidate()) {
                        playerLoading.visibility = View.GONE
                    }
                }
            })
        }
        
        player?.playWhenReady = true
        lastPlayedChannel?.let { playChannel(it) }
        handler.removeCallbacks(bannerRotationRunnable)
        rvChannels.requestFocus()
    }

    private fun showGridLayout() {
        hideAllGrids()
        mainGrid.visibility = View.VISIBLE
        
        player?.playWhenReady = false
        handler.removeCallbacks(bannerRotationRunnable)
        findViewById<View>(R.id.card1).requestFocus()
    }

    private fun showMoviesLayout() {
        hideAllGrids()
        moviesGrid.visibility = View.VISIBLE
        player?.playWhenReady = false
        fetchMoviesDesignContent()
        findViewById<View>(R.id.card_banner)?.requestFocus()
    }

    private fun showKidsLayout() {
        hideAllGrids()
        kidsGrid.visibility = View.VISIBLE
        player?.playWhenReady = false
        fetchKidsDesignContent()
        findViewById<View>(R.id.card_kids_main)?.requestFocus()
    }

    private fun showSeriesLayout() {
        hideAllGrids()
        seriesGrid.visibility = View.VISIBLE
        player?.playWhenReady = false
        fetchSeriesDesignContent()
        findViewById<View>(R.id.card_series_banner)?.requestFocus()
    }

    private fun showAnimeLayout() {
        hideAllGrids()
        animeGrid.visibility = View.VISIBLE
        player?.playWhenReady = false
        fetchAnimeDesignContent()
        findViewById<View>(R.id.card_anime1)?.requestFocus()
    }

    private var bannerMovies = listOf<VodStream>()
    private var bannerIndex = 0
    private val bannerRotationRunnable = object : Runnable {
        override fun run() {
            if (bannerMovies.isNotEmpty()) {
                bannerIndex = (bannerIndex + 1) % bannerMovies.size
                updateBannerView(bannerMovies[bannerIndex], bannerIndex)
            }
            handler.postDelayed(this, 5000)
        }
    }

    private fun fetchMoviesDesignContent() {
        if (DataHolder.isDataLoaded) {
            val vodCategories = DataHolder.vodCategories
            val restrictedIds = vodCategories.filter { isAdultCategory(it.categoryName) }.map { it.categoryId }
            val cat2026 = vodCategories.find { it.categoryName.contains("2026", ignoreCase = true) }
            val catCinema = vodCategories.find { it.categoryName.contains("Cinema", ignoreCase = true) }
            val allMovies = DataHolder.allMovies.filter { !restrictedIds.contains(it.categoryId) }
            
            bannerMovies = (if (cat2026 != null) allMovies.filter { it.categoryId == cat2026.categoryId } else allMovies).take(4)
            if (bannerMovies.isNotEmpty()) {
                bannerIndex = 0
                updateBannerView(bannerMovies[0], 0)
                handler.removeCallbacks(bannerRotationRunnable)
                handler.postDelayed(bannerRotationRunnable, 5000)
            }
            
            val cinemaMovies = if (catCinema != null) allMovies.filter { it.categoryId == catCinema.categoryId } else allMovies
            if (cinemaMovies.size >= 1) {
                tvCinema1Title.text = cinemaMovies[0].name
                loadImage(cinemaMovies[0].streamIcon, ivCinema1)
                findViewById<View>(R.id.card_cinema1).setOnClickListener { openMovieDetails(cinemaMovies[0]) }
            }
            if (cinemaMovies.size >= 2) {
                tvCinema2Title.text = cinemaMovies[1].name
                loadImage(cinemaMovies[1].streamIcon, ivCinema2)
                findViewById<View>(R.id.card_cinema2).setOnClickListener { openMovieDetails(cinemaMovies[1]) }
            }
        }
    }

    private fun fetchKidsDesignContent() {
        if (DataHolder.isDataLoaded) {
            val categories = DataHolder.vodCategories
            val catKids = categories.find { it.categoryName.contains("INFANTIL", ignoreCase = true) || it.categoryName.contains("KIDS", ignoreCase = true) }
            val allMovies = DataHolder.allMovies
            val kidsMovies = if (catKids != null) allMovies.filter { it.categoryId == catKids.categoryId } else allMovies.filter { it.name.contains("Desenho", ignoreCase = true) }

            val posterIds = listOf(R.id.iv_kids_main, R.id.iv_kids_small2, R.id.iv_kids_small3, R.id.iv_kids_small4, R.id.iv_kids_small5, R.id.iv_kids_rect1, R.id.iv_kids_rect2)
            val titleIds = listOf(R.id.tv_kids_main_title, R.id.tv_kids_small2_title, R.id.tv_kids_small3_title, R.id.tv_kids_small4_title, R.id.tv_kids_small5_title, R.id.tv_kids_rect1_title, R.id.tv_kids_rect2_title)
            val cardIds = listOf(R.id.card_kids_main, R.id.card_kids_small2, R.id.card_kids_small3, R.id.card_kids_small4, R.id.card_kids_small5, R.id.card_kids_rect1, R.id.card_kids_rect2)

            kidsMovies.forEachIndexed { index, movie ->
                if (index < posterIds.size) {
                    findViewById<TextView>(titleIds[index]).text = movie.name
                    loadImage(movie.streamIcon, findViewById(posterIds[index]))
                    findViewById<View>(cardIds[index]).setOnClickListener { openMovieDetails(movie) }
                }
            }
        }
    }

    private fun fetchSeriesDesignContent() {
        if (DataHolder.isDataLoaded) {
            val categoriesList = DataHolder.seriesCategories
            val restrictedIds = categoriesList.filter { isAdultCategory(it.categoryName) }.map { it.categoryId }
            val allSeries = DataHolder.allSeries.filter { !restrictedIds.contains(it.categoryId) }
            
            val catNetflix = categoriesList.find { it.categoryName.contains("Netflix", ignoreCase = true) }
            val catNovelas = categoriesList.find { it.categoryName.contains("Novelas", ignoreCase = true) }
            val catGlobo = categoriesList.find { it.categoryName.contains("Globo", ignoreCase = true) }

            catNetflix?.let { cat ->
                allSeries.find { it.categoryId == cat.categoryId }?.let { item ->
                    tvSeriesBannerTitle.text = item.name.uppercase()
                    loadImage(item.cover, ivSeriesBanner)
                    findViewById<View>(R.id.card_series_banner).setOnClickListener { openSeriesDetails(item) }
                }
            }
            catNovelas?.let { cat ->
                allSeries.find { it.categoryId == cat.categoryId }?.let { item ->
                    tvSeriesNovelasTitle.text = item.name
                    loadImage(item.cover, ivSeriesNovelas)
                    findViewById<View>(R.id.card_series_novelas).setOnClickListener { openSeriesDetails(item) }
                }
            }
            catGlobo?.let { cat ->
                allSeries.find { it.categoryId == cat.categoryId }?.let { item ->
                    tvSeriesGloboplayTitle.text = item.name
                    loadImage(item.cover, ivSeriesGloboplay)
                    findViewById<View>(R.id.card_series_globoplay).setOnClickListener { openSeriesDetails(item) }
                }
            }
        }
    }

    private fun fetchAnimeDesignContent() {
        if (DataHolder.isDataLoaded) {
            val cats = DataHolder.seriesCategories
            val animeCatIds = cats.filter { it.categoryName.contains("Anime", ignoreCase = true) }.map { it.categoryId }
            val filtered = DataHolder.allSeries.filter { it.categoryId != null && animeCatIds.contains(it.categoryId) }.shuffled()
            populateAnimeGrid(if (filtered.isNotEmpty()) filtered else DataHolder.allSeries.shuffled())
        }
    }

    private fun populateAnimeGrid(items: List<SeriesStream>) {
        val posters = listOf(ivAnime1, ivAnime2, ivAnime3, ivAnime4, ivAnime5)
        val titles = listOf(tvAnime1Title, tvAnime2Title, tvAnime3Title, tvAnime4Title, tvAnime5Title)
        val cardIds = listOf(R.id.card_anime1, R.id.card_anime2, R.id.card_anime3, R.id.card_anime4, R.id.card_anime5)

        items.forEachIndexed { index, item ->
            if (index < posters.size) {
                loadImage(item.cover, posters[index])
                titles[index].text = item.name
                findViewById<View>(cardIds[index]).setOnClickListener { openSeriesDetails(item) }
            }
        }
    }

    private fun openSeriesDetails(item: SeriesStream) {
        startActivity(Intent(this, SeriesDetailsActivity::class.java).apply {
            putExtra("SERIES_ID", item.seriesId)
            putExtra("SERIES_NAME", item.name)
            putExtra("SERIES_COVER", item.cover)
            putExtra("CATEGORY_ID", item.categoryId)
        })
    }

    private fun updateBannerView(movie: VodStream, index: Int) {
        tvBannerTitle.text = movie.name.uppercase()
        loadImage(if (!movie.backdropPath.isNullOrEmpty()) movie.backdropPath[0] else movie.streamIcon, ivBanner)
        findViewById<View>(R.id.card_banner).setOnClickListener { openMovieDetails(movie) }
        for (i in 0 until bannerDots.childCount) {
            val dot = bannerDots.getChildAt(i)
            val params = dot.layoutParams as LinearLayout.LayoutParams
            if (i == index) {
                dot.setBackgroundResource(R.drawable.bg_dot_active)
                params.width = (16 * resources.displayMetrics.density).toInt()
            } else {
                dot.setBackgroundResource(R.drawable.bg_dot_inactive)
                params.width = (8 * resources.displayMetrics.density).toInt()
            }
            dot.layoutParams = params
        }
    }

    private fun openMovieDetails(item: VodStream) {
        startActivity(Intent(this, MovieDetailsActivity::class.java).apply {
            putExtra("STREAM_ID", item.streamId)
            putExtra("MOVIE_NAME", item.name)
            putExtra("STREAM_ICON", item.streamIcon)
            putExtra("CONTAINER", item.containerExtension)
            putExtra("CATEGORY_ID", item.categoryId)
        })
    }

    private fun loadCategoriesAndChannels() {
        val user = user; val pass = pass
        repository.loadLiveCategories(dns, user, pass) { list ->
            categories.clear()
            categories.add(Category("-1", "Favoritos ⭐"))
            categories.add(Category("0", "Todos os Canais"))
            categories.addAll(list)
            runOnUiThread {
                rvCategories.adapter = CategoryAdapter(categories) { category ->
                    if (isAdultCategory(category.categoryName)) {
                        showParentalLockDialog(onSuccess = {
                            tvSelectedCategory.text = category.categoryName
                            setCategoryPickerOpen(false)
                            updateChannelList(category.categoryId)
                        })
                    } else {
                        tvSelectedCategory.text = category.categoryName
                        setCategoryPickerOpen(false)
                        updateChannelList(category.categoryId)
                    }
                }
            }
        }

        repository.loadLiveStreams(dns, user, pass) { list ->
            allChannels.clear(); allChannels.addAll(list)
            runOnUiThread {
                updateChannelList("0")
                allChannels.find { ch -> !isAdultCategory(categories.find { it.categoryId == ch.categoryId }?.categoryName ?: "") }?.let { playChannel(it) }
            }
        }
    }

    private fun updateChannelList(categoryId: String) {
        currentCategoryId = categoryId
        val filtered = when (categoryId) {
            "-1" -> FavoriteManager.getFavoriteChannels(this, allChannels)
            "0" -> allChannels
            else -> allChannels.filter { it.categoryId == categoryId }
        }
        
        rvChannels.adapter = ChannelAdapter(filtered.sortedBy { it.name }, { channel ->
            playChannel(channel)
        }, { toggledChannel ->
            // Se estivermos na categoria de favoritos, removemos da lista visualmente ao desmarcar
            if (currentCategoryId == "-1") {
                updateChannelList("-1")
            }
        })
    }

    private var livePreviewCandidates: List<String> = emptyList()
    private var livePreviewIndex: Int = 0

    private fun playChannel(channel: LiveStream) {
        if (player == null) return
        lastPlayedChannel = channel
        livePreviewCandidates = StreamUrlHelper.buildLiveCandidates(dns, user, pass, channel.streamId)
        livePreviewIndex = 0
        startLivePreviewCandidate(0)
        tvChannelNameEPG.text = channel.name
        fetchEpg(channel.streamId)
        HistoryManager.addToHistory(this, HistoryItem(channel.streamId, channel.name, channel.streamIcon, ContentType.LIVE, categoryId = channel.categoryId))
    }

    private fun startLivePreviewCandidate(index: Int) {
        if (player == null || index !in livePreviewCandidates.indices) return
        livePreviewIndex = index
        player?.setMediaItem(MediaItem.fromUri(livePreviewCandidates[index]))
        player?.prepare()
        player?.play()
    }

    private fun tryNextLivePreviewCandidate(): Boolean {
        val next = livePreviewIndex + 1
        if (next !in livePreviewCandidates.indices) return false
        startLivePreviewCandidate(next)
        return true
    }

    private fun fetchEpg(streamId: Int) {
        val tvCurrent = findViewById<TextView>(R.id.tv_current_program)
        val tvTime = findViewById<TextView>(R.id.tv_program_time)
        tvCurrent.text = "Buscando programação..."
        repository.getShortEpg(dns, user, pass, streamId) { response ->
            runOnUiThread {
                val epg = response?.epgListings?.firstOrNull()
                if (epg != null) {
                    tvCurrent.text = try { String(Base64.decode(epg.title, Base64.DEFAULT)) } catch (e: Exception) { epg.title ?: "Sem título" }
                    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
                    val start = if (epg.startTimestamp != null) sdf.format(Date(epg.startTimestamp * 1000)) else ""
                    val end = if (epg.stopTimestamp != null) sdf.format(Date(epg.stopTimestamp * 1000)) else ""
                    tvTime.text = if (start.isNotEmpty()) "$start - $end" else ""
                } else { tvCurrent.text = "Programação indisponível"; tvTime.text = "" }
            }
        }
    }

    private fun setupCategoryClickListeners() {
        val tabLive = findViewById<TextView>(R.id.tab_live)
        val tabMovies = findViewById<TextView>(R.id.tab_movies)
        val tabSeries = findViewById<TextView>(R.id.tab_series)
        val tabHighlights = findViewById<TextView>(R.id.tab_highlights)
        val tabKids = findViewById<View>(R.id.tab_kids_container)
        val tabAnime = findViewById<TextView>(R.id.tab_anime)
        val tabExplore = findViewById<TextView>(R.id.tab_explore)

        tabLive.setOnClickListener { activeTabId = R.id.tab_live; showTvLayout(); selectTab(tabLive) }
        tabMovies.setOnClickListener { activeTabId = R.id.tab_movies; showMoviesLayout(); selectTab(tabMovies) }
        tabSeries.setOnClickListener { activeTabId = R.id.tab_series; showSeriesLayout(); selectTab(tabSeries) }
        tabAnime.setOnClickListener { activeTabId = R.id.tab_anime; showAnimeLayout(); selectTab(tabAnime) }
        tabHighlights.setOnClickListener { activeTabId = R.id.tab_highlights; showMoviesLayout(); selectTab(tabHighlights) }
        tabKids.setOnClickListener { activeTabId = R.id.tab_kids_container; showKidsLayout(); selectTab(tabKids) }
        tabExplore.setOnClickListener { activeTabId = R.id.tab_explore; showGridLayout(); selectTab(tabExplore); fetchExploreSpecialContent() }
    }

    private fun startClockUpdates() {
        handler.post(object : Runnable {
            override fun run() {
                findViewById<TextView>(R.id.tv_clock)?.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                handler.postDelayed(this, 10000)
            }
        })
    }

    private fun startSpeedUpdates() {
        lastTotalRxBytes = TrafficStats.getTotalRxBytes(); lastTime = System.currentTimeMillis()
        handler.postDelayed(object : Runnable {
            override fun run() {
                val currentRx = TrafficStats.getTotalRxBytes(); val currentTime = System.currentTimeMillis()
                val diff = currentRx - lastTotalRxBytes; val timeDiff = currentTime - lastTime
                if (timeDiff > 0) {
                    val speed = (diff * 1000.0) / (timeDiff * 1024.0)
                    val speedText = if (speed < 1024) String.format(Locale.getDefault(), "%.0f KB/S", speed) 
                                   else String.format(Locale.getDefault(), "%.1f MB/S", speed / 1024.0)
                    tvLoadingSpeed.text = speedText
                }
                lastTotalRxBytes = currentRx; lastTime = currentTime
                handler.postDelayed(this, 2000)
            }
        }, 2000)
    }

    private fun selectTab(selectedTab: View) {
        for (i in 0 until categoryContainer.childCount) {
            val v = categoryContainer.getChildAt(i)
            v.isSelected = false
            if (v is ViewGroup) {
                for (j in 0 until v.childCount) {
                    v.getChildAt(j).isSelected = false
                }
            }
        }
        selectedTab.isSelected = true
        if (selectedTab.parent is View) {
            (selectedTab.parent as View).isSelected = true
        }
    }

    private fun fetchHighlightsContent() {
        if (DataHolder.isDataLoaded) {
            val vodCats = DataHolder.vodCategories
            val restricted = vodCats.filter { isAdultCategory(it.categoryName) }.map { it.categoryId }
            val cat2026 = vodCats.find { it.categoryName.contains("2026", ignoreCase = true) }
            val items = if (cat2026 != null) DataHolder.allMovies.filter { it.categoryId == cat2026.categoryId && !restricted.contains(it.categoryId) }.take(5)
                        else DataHolder.allMovies.filter { !restricted.contains(it.categoryId) }.take(5)
            populateFromVod(items)
        }
    }

    private fun fetchExploreSpecialContent() {
        if (DataHolder.isDataLoaded) {
            val vodCats = DataHolder.vodCategories
            val items = DataHolder.allMovies.filter { !isAdultCategory(vodCats.find { c -> c.categoryId == it.categoryId }?.categoryName ?: "") }.shuffled().take(3)
            val posters = getPosterViews(); val cards = getCardViews(); val titles = getTitleViews()
            items.forEachIndexed { index, item ->
                if (index < 3) { loadImage(item.streamIcon, posters[index]); titles[index].text = item.name; cards[index].setOnClickListener { openMovieDetails(item) } }
            }
            posters[3].setImageResource(R.drawable.seriesbanner); titles[3].text = "Séries"
            cards[3].setOnClickListener { startActivity(Intent(this, SeriesCategoryActivity::class.java).apply { putExtra("CATEGORY_ID", "0"); putExtra("CATEGORY_NAME", "Categorias") }) }
            posters[4].setImageResource(R.drawable.adultos); titles[4].text = "Adultos"
            cards[4].setOnClickListener { showParentalLockDialog {
                val cat = vodCats.find { isAdultCategory(it.categoryName) }
                startActivity(Intent(this, MovieCategoryActivity::class.java).apply { putExtra("CATEGORY_ID", cat?.categoryId ?: "-1"); putExtra("CATEGORY_NAME", "Adultos") })
            } }
        }
    }

    private fun showParentalLockDialog(onSuccess: () -> Unit) {
        val view = LayoutInflater.from(this).inflate(R.layout.layout_parental_control, null)
        val dialog = AlertDialog.Builder(this).setView(view).setCancelable(false).create()
        val pins = listOf<EditText>(view.findViewById(R.id.pin_1), view.findViewById(R.id.pin_2), view.findViewById(R.id.pin_3), view.findViewById(R.id.pin_4))
        pins.forEachIndexed { i, et -> et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { if (s?.length == 1 && i < 3) pins[i+1].requestFocus() }
            override fun afterTextChanged(s: Editable?) {}
        })}
        view.findViewById<Button>(R.id.btn_confirm).setOnClickListener {
            if (pins.joinToString("") { it.text.toString() } == getSharedPreferences("APP_PREFS", MODE_PRIVATE).getString("ADULT_PASS", "0000")) { dialog.dismiss(); onSuccess() }
            else { Toast.makeText(this, "Senha incorreta", Toast.LENGTH_SHORT).show(); pins.forEach { it.text.clear() }; pins[0].requestFocus() }
        }
        view.findViewById<Button>(R.id.btn_cancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun populateFromVod(items: List<VodStream>) {
        val posters = getPosterViews(); val cards = getCardViews(); val titles = getTitleViews()
        items.forEachIndexed { index, item -> if (index < posters.size) { loadImage(if (index >= 3 && !item.backdropPath.isNullOrEmpty()) item.backdropPath[0] else item.streamIcon, posters[index]); titles[index].text = item.name; cards[index].setOnClickListener { openMovieDetails(item) } } }
    }

    private fun loadImage(url: String?, iv: ImageView) =
        Glide.with(this)
            .load(url?.takeIf { it.isNotBlank() })
            .placeholder(android.R.drawable.ic_menu_gallery)
            .error(android.R.drawable.ic_menu_report_image)
            .centerCrop()
            .transition(DrawableTransitionOptions.withCrossFade())
            .into(iv)
    private fun getPosterViews() = listOf<ImageView>(findViewById(R.id.poster1), findViewById(R.id.poster2), findViewById(R.id.poster3), findViewById(R.id.poster4), findViewById(R.id.poster5))
    private fun getCardViews() = listOf<CardView>(findViewById(R.id.card1), findViewById(R.id.card2), findViewById(R.id.card3), findViewById(R.id.card4), findViewById(R.id.card5))
    private fun getTitleViews() = listOf<TextView>(findViewById(R.id.tv_title1), findViewById(R.id.tv_title2), findViewById(R.id.tv_title3), findViewById(R.id.tv_title4), findViewById(R.id.tv_title5))
    override fun onDestroy() { super.onDestroy(); handler.removeCallbacksAndMessages(null); player?.release() }
    
    private fun openTvPlayer(channel: LiveStream) { 
        player?.playWhenReady = false
        startActivity(Intent(this, TvPlayerActivity::class.java).apply { 
            putExtra("STREAM_ID", channel.streamId)
            putExtra("CHANNEL_NAME", channel.name) 
        }) 
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        val channelId = intent?.getIntExtra("PLAY_CHANNEL_ID", -1) ?: -1
        if (channelId != -1) {
            val ch = allChannels.find { it.streamId == channelId }
            if (ch != null) {
                activeTabId = R.id.tab_live
                showTvLayout()
                selectTab(findViewById(R.id.tab_live))
                playChannel(ch)
            }
        }
    }
}
