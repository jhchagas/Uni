package com.xuidev.unitvpro

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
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
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class SeriesDetailsActivity : AppCompatActivity() {

    private val repository = UnitVApp.instance.repository
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var ivPlaceholder: ImageView
    private lateinit var ivBg: ImageView
    private lateinit var ivPlayIcon: ImageView
    private lateinit var pbMiniLoading: ProgressBar
    private lateinit var tvTitle: TextView
    private lateinit var tvRating: TextView
    private lateinit var tvSubtitle: TextView
    private lateinit var tvSeasonCount: TextView
    private lateinit var tvGenresList: TextView
    private lateinit var tvDirector: TextView
    private lateinit var tvCast: TextView
    private lateinit var tvSynopsis: TextView
    private lateinit var btnFavorite: TextView

    private lateinit var rvSeasons: RecyclerView
    private lateinit var rvEpisodes: RecyclerView
    private lateinit var rvSuggested: RecyclerView

    private var currentSeriesId: Int = -1
    private var currentCategoryId: String? = null
    private var currentCover: String? = null
    private var currentStreamUrl: String = ""
    private var currentEpisodeId: String = ""
    private var currentEpisodeIndex: Int = -1
    private var orderedEpisodes: List<Episode> = emptyList()
    private var autoStartingNextEpisode = false
    
    private var currentDns: String = ""
    private var currentUser: String = ""
    private var currentPass: String = ""
    private var isFavorite: Boolean = false
    private var fullSynopsis: String = ""
    
    private var seasons = mutableListOf<String>()
    private var episodesMap = mapOf<String, List<Episode>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_series_details)

        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        currentDns = prefs.getString("DNS", "") ?: ""
        currentUser = prefs.getString("USER", "") ?: ""
        currentPass = prefs.getString("PASS", "") ?: ""

        initUI()
        
        currentSeriesId = intent.getIntExtra("SERIES_ID", -1)
        currentCategoryId = intent.getStringExtra("CATEGORY_ID")
        val initialName = intent.getStringExtra("SERIES_NAME") ?: ""
        currentCover = intent.getStringExtra("SERIES_COVER")
        
        isFavorite = HistoryManager.isFavorite(this, currentSeriesId, ContentType.SERIES)
        updateFavoriteUI()

        loadSeries(initialName, currentCover)
        fetchSeriesInfo()
        fetchSuggestedSeries()

        // Add to History
        HistoryManager.addToHistory(this, HistoryItem(currentSeriesId, initialName, currentCover, ContentType.SERIES, categoryId = currentCategoryId))
    }

    @OptIn(UnstableApi::class)
    private fun initUI() {
        playerView = findViewById(R.id.mini_player_view)
        ivPlaceholder = findViewById(R.id.iv_player_placeholder)
        ivPlayIcon = findViewById(R.id.iv_play_icon_center)
        pbMiniLoading = findViewById(R.id.pb_mini_loading)
        ivBg = findViewById(R.id.iv_bg_wallpaper)
        tvTitle = findViewById(R.id.tv_title)
        tvRating = findViewById(R.id.tv_rating)
        tvSubtitle = findViewById(R.id.tv_subtitle)
        tvSeasonCount = findViewById(R.id.tv_season_count)
        tvGenresList = findViewById(R.id.tv_genres_list)
        tvDirector = findViewById(R.id.tv_director)
        tvCast = findViewById(R.id.tv_cast)
        tvSynopsis = findViewById(R.id.tv_synopsis)
        btnFavorite = findViewById(R.id.btn_favorite)
        
        rvSeasons = findViewById(R.id.rv_seasons)
        rvEpisodes = findViewById(R.id.rv_episodes)
        rvSuggested = findViewById(R.id.rv_suggested)

        rvSeasons.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvEpisodes.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvSuggested.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)

        findViewById<View>(R.id.card_player).setOnClickListener { togglePlayback() }
        findViewById<View>(R.id.btn_full_screen).setOnClickListener { openFullScreen() }

        btnFavorite.setOnClickListener {
            isFavorite = !isFavorite
            updateFavoriteUI()
            HistoryManager.toggleFavorite(this, HistoryItem(currentSeriesId, tvTitle.text.toString(), currentCover, ContentType.SERIES, categoryId = currentCategoryId))
            val msg = if (isFavorite) "Adicionado aos favoritos" else "Removido dos favoritos"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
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

            override fun onPlaybackStateChanged(state: Int) {
                pbMiniLoading.visibility = if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                if (state == Player.STATE_ENDED) {
                    playNextEpisode()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(this@SeriesDetailsActivity, "Erro ao reproduzir episódio", Toast.LENGTH_SHORT).show()
                playNextEpisode()
            }
        })
    }

    private fun isAdultContent(name: String, categoryId: String?): Boolean {
        val adultKeywords = listOf("Adulto", "Adultos", "XXX", "Onlyfans", "Erotico")
        
        // Check keywords in name
        if (adultKeywords.any { name.contains(it, ignoreCase = true) }) return true
        
        // Check if category is adult
        categoryId?.let { id ->
            val cat = DataHolder.seriesCategories.find { it.categoryId == id }
            if (cat != null && adultKeywords.any { cat.categoryName.contains(it, ignoreCase = true) }) {
                return true
            }
        }
        
        return false
    }

    private fun updateFavoriteUI() {
        btnFavorite.setCompoundDrawablesWithIntrinsicBounds(
            if (isFavorite) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off,
            0, 0, 0
        )
    }

    private fun loadSeries(name: String, cover: String?) {
        tvTitle.text = name
        Glide.with(this).load(cover).centerCrop().into(ivPlaceholder)
        Glide.with(this).load(cover).centerCrop().into(ivBg)
        ivPlaceholder.visibility = View.VISIBLE
        ivPlayIcon.visibility = View.VISIBLE
    }

    private fun fetchSeriesInfo() {
        repository.getXtreamApi(currentDns).getSeriesInfo(currentUser, currentPass, action = "get_series_info", seriesId = currentSeriesId).enqueue(object : Callback<SeriesInfoResponse> {
            override fun onResponse(call: Call<SeriesInfoResponse>, response: Response<SeriesInfoResponse>) {
                if (response.isSuccessful) {
                    val info = response.body()?.info
                    tvRating.text = info?.rating ?: "0.0"
                    tvSubtitle.text = "Brazil | ${info?.releaseDate ?: "N/A"} | Series"
                    tvGenresList.text = info?.genre ?: "N/A"
                    tvDirector.text = "Director : ${info?.director ?: "N/A"}"
                    tvCast.text = "Cast : ${info?.cast ?: "N/A"}"
                    fullSynopsis = info?.plot ?: "Sem sinopse disponível."
                    tvSynopsis.text = "Synopsis : $fullSynopsis"
                    
                    episodesMap = response.body()?.episodes ?: emptyMap()
                    orderedEpisodes = getOrderedEpisodes()
                    currentEpisodeIndex = -1
                    currentEpisodeId = ""
                    currentStreamUrl = ""
                    
                    seasons.clear()
                    seasons.addAll(episodesMap.keys.sortedBy { it.toIntOrNull() ?: 0 })
                    val allEpisodes = orderedEpisodes
                    
                    tvSeasonCount.text = "S${episodesMap.size} - E${allEpisodes.size}"
                    
                    updateSeasonsAdapter()
                    if (seasons.isNotEmpty()) {
                        updateEpisodesAdapter(seasons[0])
                    }
                }
            }
            override fun onFailure(call: Call<SeriesInfoResponse>, t: Throwable) {}
        })
    }

    private fun updateSeasonsAdapter() {
        rvSeasons.adapter = SeasonsAdapter(seasons) { range ->
            updateEpisodesAdapter(range)
        }
    }

    private fun getOrderedEpisodes(): List<Episode> {
        return episodesMap.values.flatten()
            .sortedWith(compareBy<Episode> { it.season ?: 0 }.thenBy { it.episodeNum ?: 0 }.thenBy { it.id ?: "" })
    }

    private fun updateEpisodesAdapter(seasonKey: String) {
        val filteredEpisodes = episodesMap[seasonKey] ?: emptyList()

        rvEpisodes.adapter = EpisodesAdapter(filteredEpisodes) { episode ->
            playEpisode(episode)
        }
    }

    private fun buildEpisodeUrl(episode: Episode): String {
        return "$currentDns/series/$currentUser/$currentPass/${episode.id}.${episode.containerExtension ?: "mp4"}"
    }

    private fun playEpisode(episode: Episode) {
        if (episode.id.isNullOrBlank()) return
        autoStartingNextEpisode = false
        currentEpisodeId = episode.id
        currentEpisodeIndex = orderedEpisodes.indexOfFirst { it.id == episode.id }
        currentStreamUrl = buildEpisodeUrl(episode)
        val mediaItem = MediaItem.fromUri(currentStreamUrl)
        player?.setMediaItem(mediaItem)
        player?.prepare()
        player?.playWhenReady = true
        ivPlaceholder.visibility = View.GONE
        rvEpisodes.adapter?.notifyDataSetChanged()
    }

    private fun playNextEpisode() {
        if (autoStartingNextEpisode) return
        val nextIndex = currentEpisodeIndex + 1
        if (nextIndex <= 0 || nextIndex >= orderedEpisodes.size) return
        val nextEpisode = orderedEpisodes[nextIndex]
        if (nextEpisode.id.isNullOrBlank()) return

        autoStartingNextEpisode = true
        Toast.makeText(this, "Próximo episódio", Toast.LENGTH_SHORT).show()
        currentEpisodeIndex = nextIndex
        currentEpisodeId = nextEpisode.id
        currentStreamUrl = buildEpisodeUrl(nextEpisode)
        player?.setMediaItem(MediaItem.fromUri(currentStreamUrl))
        player?.prepare()
        player?.playWhenReady = true
        ivPlaceholder.visibility = View.GONE
        rvEpisodes.adapter?.notifyDataSetChanged()
        autoStartingNextEpisode = false
    }

    private fun togglePlayback() {
        player?.let {
            if (it.isPlaying) it.pause() else it.play()
        }
    }

    private fun openFullScreen() {
        if (currentStreamUrl.isEmpty()) {
            Toast.makeText(this, "Selecione um episódio primeiro", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(this, PlayerActivity::class.java)
        intent.putExtra("VIDEO_URL", currentStreamUrl)
        val preferredContainer = currentStreamUrl.substringAfterLast('.', "mp4")
        val episodeUrls = orderedEpisodes.mapNotNull { episode ->
            if (episode.id.isNullOrBlank()) null else buildEpisodeUrl(episode)
        }
        intent.putStringArrayListExtra("VIDEO_URLS", ArrayList(episodeUrls))
        intent.putExtra("VIDEO_INDEX", currentEpisodeIndex.coerceAtLeast(0))
        intent.putExtra("AUTO_NEXT", true)
        intent.putExtra("PREFERRED_CONTAINER", preferredContainer)
        intent.putExtra("START_POSITION", player?.currentPosition ?: 0L)
        startActivity(intent)
    }

    private fun fetchSuggestedSeries() {
        repository.loadSeriesCategories(currentDns, currentUser, currentPass) { cats ->
            val animeCatIds = cats.filter { it.categoryName.contains("Anime", ignoreCase = true) || it.categoryName.contains("Crunchyroll", ignoreCase = true) }.map { it.categoryId }
            val isAnimeContext = currentCategoryId != null && animeCatIds.contains(currentCategoryId)

            // Usando a assinatura correta do método loadSeries: loadSeries(dns, user, pass, categoryId, callback)
            repository.loadSeries(currentDns, currentUser, currentPass, currentCategoryId ?: "0") { allSeries ->
                val filtered = if (isAnimeContext) {
                    allSeries.filter { it.categoryId != null && animeCatIds.contains(it.categoryId) }
                } else {
                    // Filter out adult content for general recommendations
                    allSeries.filter { !isAdultContent(it.name ?: "", it.categoryId) }
                }
                val list = filtered.shuffled().take(15)
                runOnUiThread {
                    rvSuggested.adapter = SuggestedSeriesAdapter(list)
                }
            }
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

    inner class SeasonsAdapter(private val list: List<String>, val onClick: (String) -> Unit) : RecyclerView.Adapter<SeasonsAdapter.VH>() {
        private var selectedPos = 0
        inner class VH(v: View) : RecyclerView.ViewHolder(v) { val tv = v.findViewById<TextView>(R.id.tv_season_name) }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_season, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val seasonName = list[position]
            holder.tv.text = if (seasonName.all { it.isDigit() }) "Temporada $seasonName" else seasonName
            holder.tv.setTextColor(if (selectedPos == position) 0xFFB026FF.toInt() else 0xFFFFFFFF.toInt())
            holder.itemView.setOnClickListener {
                val oldPos = selectedPos
                selectedPos = holder.adapterPosition
                notifyItemChanged(oldPos)
                notifyItemChanged(selectedPos)
                onClick(list[position])
            }
        }
        override fun getItemCount() = list.size
    }

    inner class EpisodesAdapter(private val list: List<Episode>, val onClick: (Episode) -> Unit) : RecyclerView.Adapter<EpisodesAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val tv = v.findViewById<TextView>(R.id.tv_episode_num)
            val btn = v.findViewById<View>(R.id.layout_episode_item)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_episode, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val episode = list[position]
            holder.tv.text = episode.episodeNum.toString()
            
            if (episode.id == currentEpisodeId) {
                holder.btn.setBackgroundResource(R.drawable.bg_episode_selected_selector)
            } else {
                holder.btn.setBackgroundResource(R.drawable.bg_episode_normal_selector)
            }

            holder.btn.setOnClickListener { 
                onClick(episode)
                notifyDataSetChanged()
            }
        }
        override fun getItemCount() = list.size
    }

    inner class SuggestedSeriesAdapter(private val list: List<SeriesStream>) : RecyclerView.Adapter<SuggestedSeriesAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val iv = v.findViewById<ImageView>(R.id.iv_poster)
            val tv = v.findViewById<TextView>(R.id.tv_name)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_suggested_movie, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.tv.text = item.name
            Glide.with(holder.itemView.context).load(item.cover).into(holder.iv)
            holder.itemView.setOnClickListener {
                currentSeriesId = item.seriesId
                currentCategoryId = item.categoryId
                currentCover = item.cover
                isFavorite = HistoryManager.isFavorite(this@SeriesDetailsActivity, currentSeriesId, ContentType.SERIES)
                updateFavoriteUI()
                loadSeries(item.name, item.cover)
                fetchSeriesInfo()
                fetchSuggestedSeries()
                HistoryManager.addToHistory(this@SeriesDetailsActivity, HistoryItem(currentSeriesId, item.name, currentCover, ContentType.SERIES, categoryId = currentCategoryId))
            }
        }
        override fun getItemCount() = list.size
    }
}
