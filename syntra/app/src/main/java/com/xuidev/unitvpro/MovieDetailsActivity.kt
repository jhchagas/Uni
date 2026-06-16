package com.xuidev.unitvpro

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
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
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class MovieDetailsActivity : AppCompatActivity() {

    private val repository = UnitVApp.instance.repository
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var ivPlaceholder: ImageView
    private lateinit var ivBg: ImageView
    private lateinit var ivPlayIcon: ImageView
    private lateinit var tvTitle: TextView
    private lateinit var tvRating: TextView
    private lateinit var tvSubtitle: TextView
    private lateinit var tvGenresList: TextView
    private lateinit var tvDirector: TextView
    private lateinit var tvCast: TextView
    private lateinit var tvSynopsis: TextView
    
    private lateinit var btnLanguage: TextView
    private lateinit var btnResolution: TextView
    private lateinit var btnFavorite: TextView
    
    private var currentStreamId: Int = -1
    private var currentStreamUrl: String = ""
    private var currentDns: String = ""
    private var currentUser: String = ""
    private var currentPass: String = ""
    private var isFavorite: Boolean = false
    private var fullSynopsis: String = ""
    private var isKidsContent: Boolean = false
    private var currentIcon: String? = null
    private var currentContainer: String = "mp4"
    private var currentCategoryId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_movie_details)

        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        currentDns = prefs.getString("DNS", "") ?: ""
        currentUser = prefs.getString("USER", "") ?: ""
        currentPass = prefs.getString("PASS", "") ?: ""

        initUI()
        
        currentStreamId = intent.getIntExtra("STREAM_ID", -1)
        val initialName = intent.getStringExtra("MOVIE_NAME") ?: ""
        currentIcon = intent.getStringExtra("STREAM_ICON")
        currentContainer = intent.getStringExtra("CONTAINER") ?: "mp4"
        currentCategoryId = intent.getStringExtra("CATEGORY_ID") ?: ""

        isKidsContent = isKidsCategory(currentCategoryId)
        isFavorite = HistoryManager.isFavorite(this, currentStreamId, ContentType.VOD)
        updateFavoriteUI()

        loadMovie(currentStreamId, initialName, currentIcon, currentContainer)
        fetchSuggestedMovies()
        
        // Add to History
        HistoryManager.addToHistory(this, HistoryItem(currentStreamId, initialName, currentIcon, ContentType.VOD, container = currentContainer, categoryId = currentCategoryId))
    }

    private fun isKidsCategory(categoryId: String): Boolean {
        if (categoryId.isEmpty()) return false
        val kidsCat = DataHolder.vodCategories.find { 
            it.categoryId == categoryId && 
            (it.categoryName.contains("INFANTIL", ignoreCase = true) || it.categoryName.contains("KIDS", ignoreCase = true)) 
        }
        return kidsCat != null
    }

    private fun isAdultContent(name: String, categoryId: String?): Boolean {
        val adultKeywords = listOf("Adulto", "Adultos", "XXX", "Onlyfans", "Erotico")
        
        // Check keywords in name
        if (adultKeywords.any { name.contains(it, ignoreCase = true) }) return true
        
        // Check if category is adult
        categoryId?.let { id ->
            val cat = DataHolder.vodCategories.find { it.categoryId == id }
            if (cat != null && adultKeywords.any { cat.categoryName.contains(it, ignoreCase = true) }) {
                return true
            }
        }
        
        return false
    }

    @OptIn(UnstableApi::class)
    private fun initUI() {
        playerView = findViewById(R.id.mini_player_view)
        ivPlaceholder = findViewById(R.id.iv_player_placeholder)
        ivPlayIcon = findViewById(R.id.iv_play_icon_center)
        ivBg = findViewById(R.id.iv_bg_wallpaper)
        tvTitle = findViewById(R.id.tv_title)
        tvRating = findViewById(R.id.tv_rating)
        tvSubtitle = findViewById(R.id.tv_subtitle)
        tvGenresList = findViewById(R.id.tv_genres_list)
        tvDirector = findViewById(R.id.tv_director)
        tvCast = findViewById(R.id.tv_cast)
        tvSynopsis = findViewById(R.id.tv_synopsis)

        btnLanguage = findViewById(R.id.btn_language)
        btnResolution = findViewById(R.id.btn_resolution)
        btnFavorite = findViewById(R.id.btn_favorite)

        findViewById<View>(R.id.card_player).setOnClickListener { togglePlayback() }
        findViewById<View>(R.id.btn_full_screen).setOnClickListener { openFullScreen() }

        btnLanguage.setOnClickListener { Toast.makeText(this, "Linguagem: Pt", Toast.LENGTH_SHORT).show() }
        btnResolution.setOnClickListener { Toast.makeText(this, "Resolução: 720p", Toast.LENGTH_SHORT).show() }
        
        btnFavorite.setOnClickListener { 
            isFavorite = !isFavorite
            updateFavoriteUI()
            HistoryManager.toggleFavorite(this, HistoryItem(currentStreamId, tvTitle.text.toString(), currentIcon, ContentType.VOD, container = currentContainer, categoryId = currentCategoryId))
        }

        val okHttpClient = UnitVApp.instance.networkManager.streamingOkHttpClient
        val okHttpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/119.0.0.0 Safari/537.36")

        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(okHttpDataSourceFactory)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
        playerView.player = player
        
        player?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                ivPlayIcon.visibility = if (isPlaying) View.GONE else View.VISIBLE
            }
        })
    }

    private fun updateFavoriteUI() {
        btnFavorite.setCompoundDrawablesWithIntrinsicBounds(
            if (isFavorite) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off,
            0, 0, 0
        )
    }

    private fun loadMovie(streamId: Int, name: String, icon: String?, container: String) {
        currentStreamId = streamId
        currentStreamUrl = "$currentDns/movie/$currentUser/$currentPass/$streamId.$container"
        
        tvTitle.text = name
        ImageLoadHelper.loadPoster(ivPlaceholder, icon)
        ImageLoadHelper.loadPoster(ivBg, icon)
        ivPlaceholder.visibility = View.VISIBLE
        ivPlayIcon.visibility = View.VISIBLE

        val mediaItem = MediaItem.fromUri(currentStreamUrl)
        player?.setMediaItem(mediaItem)
        player?.prepare()
        player?.setVolume(1f)
        player?.playWhenReady = false 

        fetchMovieDetails()
    }

    private fun togglePlayback() {
        player?.let {
            if (it.isPlaying) {
                it.pause()
            } else {
                it.play()
                ivPlaceholder.visibility = View.GONE
            }
        }
    }

    private fun openFullScreen() {
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra("VIDEO_URL", currentStreamUrl)
            putStringArrayListExtra("VIDEO_URLS", ArrayList(StreamUrlHelper.buildVodCandidates(currentStreamUrl, currentContainer)))
            putExtra("PREFERRED_CONTAINER", currentContainer)
            putExtra("START_POSITION", player?.currentPosition ?: 0L)
        })
    }

    private fun fetchMovieDetails() {
        repository.getXtreamApi(currentDns).getVodInfo(currentUser, currentPass, action = "get_vod_info", vodId = currentStreamId).enqueue(object : Callback<VodInfoResponse> {
            override fun onResponse(call: Call<VodInfoResponse>, response: Response<VodInfoResponse>) {
                if (response.isSuccessful) {
                    val info = response.body()?.info
                    tvRating.text = info?.rating ?: "0.0"
                    tvSubtitle.text = "United States | ${info?.releaseDate ?: "N/A"} | Movie"
                    tvGenresList.text = info?.genre ?: "N/A"
                    tvDirector.text = "Director : ${info?.director ?: "N/A"}"
                    tvCast.text = "Cast : ${info?.cast ?: "N/A"}"
                    fullSynopsis = info?.plot ?: "Sem sinopse disponível."
                    tvSynopsis.text = "Synopsis : $fullSynopsis"
                }
            }
            override fun onFailure(call: Call<VodInfoResponse>, t: Throwable) {}
        })
    }

    private fun fetchSuggestedMovies() {
        val rv = findViewById<RecyclerView>(R.id.rv_suggested)
        rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        
        if (DataHolder.isDataLoaded) {
            val allMovies = DataHolder.allMovies
            val suggested = if (isKidsContent) {
                val catKidsIds = DataHolder.vodCategories
                    .filter { it.categoryName.contains("INFANTIL", ignoreCase = true) || it.categoryName.contains("KIDS", ignoreCase = true) }
                    .map { it.categoryId }
                allMovies.filter { catKidsIds.contains(it.categoryId) }.shuffled().take(15)
            } else {
                // Filter out adult content for general recommendations
                allMovies.filter { !isAdultContent(it.name ?: "", it.categoryId) }.shuffled().take(15)
            }
            rv.adapter = SuggestedAdapter(suggested)
        }
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
    }

    inner class SuggestedAdapter(private val list: List<VodStream>) : RecyclerView.Adapter<SuggestedAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val iv = v.findViewById<ImageView>(R.id.iv_poster)
            val tv = v.findViewById<TextView>(R.id.tv_name)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_suggested_movie, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.tv.text = item.name
            ImageLoadHelper.loadPoster(holder.iv, item.streamIcon)
            holder.itemView.setOnClickListener {
                currentStreamId = item.streamId
                currentIcon = item.streamIcon
                currentContainer = item.containerExtension ?: "mp4"
                currentCategoryId = item.categoryId ?: ""
                isFavorite = HistoryManager.isFavorite(this@MovieDetailsActivity, currentStreamId, ContentType.VOD)
                updateFavoriteUI()
                loadMovie(item.streamId, item.name, item.streamIcon, currentContainer)
                HistoryManager.addToHistory(this@MovieDetailsActivity, HistoryItem(currentStreamId, item.name, currentIcon, ContentType.VOD, container = currentContainer, categoryId = currentCategoryId))
            }
        }
        override fun getItemCount() = list.size
    }
}
