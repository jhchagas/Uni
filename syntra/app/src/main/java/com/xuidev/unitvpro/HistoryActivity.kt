package com.xuidev.unitvpro

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class HistoryActivity : AppCompatActivity() {

    private lateinit var rvContent: RecyclerView
    private lateinit var tvTitle: TextView
    private lateinit var tvTotal: TextView
    private lateinit var btnHistory: TextView
    private lateinit var btnFavorites: TextView
    
    private var isShowingHistory = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)

        rvContent = findViewById(R.id.rv_history_content)
        tvTitle = findViewById(R.id.tv_page_title)
        tvTotal = findViewById(R.id.tv_total_count)
        btnHistory = findViewById(R.id.btn_side_history)
        btnFavorites = findViewById(R.id.btn_side_favorites)

        rvContent.layoutManager = GridLayoutManager(this, 5)

        btnHistory.setOnClickListener { showHistory() }
        btnFavorites.setOnClickListener { showFavorites() }
        
        findViewById<View>(R.id.btn_clear).setOnClickListener {
            if (isShowingHistory) {
                HistoryManager.clearHistory(this)
                showHistory()
            }
        }

        showHistory()
        btnHistory.requestFocus()
    }

    private fun showHistory() {
        isShowingHistory = true
        updateSideBar(btnHistory, btnFavorites)
        tvTitle.text = "Histórico"
        val list = HistoryManager.getHistory(this)
        tvTotal.text = "Total ${list.size}"
        rvContent.adapter = HistoryAdapter(list)
    }

    private fun showFavorites() {
        isShowingHistory = false
        updateSideBar(btnFavorites, btnHistory)
        tvTitle.text = "Meus Favoritos"
        val list = HistoryManager.getFavorites(this)
        tvTotal.text = "Total ${list.size}"
        rvContent.adapter = HistoryAdapter(list)
    }

    private fun updateSideBar(active: TextView, inactive: TextView) {
        active.isSelected = true
        inactive.isSelected = false
    }

    inner class HistoryAdapter(private val list: List<HistoryItem>) : RecyclerView.Adapter<HistoryAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val iv = v.findViewById<ImageView>(R.id.poster_image)
            val tv = v.findViewById<TextView>(R.id.tv_name)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_poster_grid, parent, false)
            return VH(v)
        }
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.tv?.text = item.name
            Glide.with(holder.itemView.context)
                .load(item.icon)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .into(holder.iv)
            
            holder.itemView.setOnClickListener {
                when (item.type) {
                    ContentType.VOD -> {
                        startActivity(Intent(this@HistoryActivity, MovieDetailsActivity::class.java).apply {
                            putExtra("STREAM_ID", item.id)
                            putExtra("MOVIE_NAME", item.name)
                            putExtra("STREAM_ICON", item.icon)
                            putExtra("CONTAINER", item.container ?: "mp4")
                            putExtra("CATEGORY_ID", item.categoryId)
                        })
                    }
                    ContentType.SERIES -> {
                        startActivity(Intent(this@HistoryActivity, SeriesDetailsActivity::class.java).apply {
                            putExtra("SERIES_ID", item.id)
                            putExtra("SERIES_NAME", item.name)
                            putExtra("SERIES_COVER", item.icon)
                            putExtra("CATEGORY_ID", item.categoryId)
                        })
                    }
                    ContentType.LIVE -> {
                        val intent = Intent(this@HistoryActivity, MainActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        intent.putExtra("PLAY_CHANNEL_ID", item.id)
                        startActivity(intent)
                    }
                }
            }
        }
        override fun getItemCount() = list.size
    }
}
