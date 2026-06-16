package com.xuidev.unitvpro

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class SearchActivity : AppCompatActivity() {

    private lateinit var etSearch: EditText
    private lateinit var rvResults: RecyclerView
    private lateinit var tvTotal: TextView
    private lateinit var keyboardGrid: GridLayout
    
    private var allItems = mutableListOf<SearchItem>()
    private var filteredResults = mutableListOf<SearchItem>()

    data class SearchItem(
        val id: Int,
        val name: String,
        val icon: String?,
        val type: ContentType,
        val container: String? = null,
        val categoryId: String? = null
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)

        etSearch = findViewById(R.id.et_search)
        rvResults = findViewById(R.id.rv_search_results)
        tvTotal = findViewById(R.id.tv_total_results)
        keyboardGrid = findViewById(R.id.keyboard_grid)

        rvResults.layoutManager = GridLayoutManager(this, 5)
        
        prepareSearchData()
        setupKeyboard()

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                performSearch(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        findViewById<View>(R.id.btn_refresh).setOnClickListener {
            etSearch.text.clear()
            performSearch("")
        }
    }

    private fun isAdultContent(name: String, categoryId: String?): Boolean {
        val adultKeywords = listOf("Adulto", "Adultos", "XXX", "Onlyfans", "Erotico")
        
        // Check keywords in name
        if (adultKeywords.any { name.contains(it, ignoreCase = true) }) return true
        
        // Check if category is adult
        categoryId?.let { id ->
            val allCats = DataHolder.liveCategories + DataHolder.vodCategories + DataHolder.seriesCategories
            val cat = allCats.find { it.categoryId == id }
            if (cat != null && adultKeywords.any { cat.categoryName.contains(it, ignoreCase = true) }) {
                return true
            }
        }
        
        return false
    }

    private fun prepareSearchData() {
        allItems.clear()
        DataHolder.liveStreams.forEach { 
            val name = it.name ?: "Unknown Channel"
            if (!isAdultContent(name, it.categoryId)) {
                allItems.add(SearchItem(it.streamId, name, it.streamIcon, ContentType.LIVE, categoryId = it.categoryId))
            }
        }
        DataHolder.allMovies.forEach { 
            val name = it.name ?: "Unknown Movie"
            if (!isAdultContent(name, it.categoryId)) {
                allItems.add(SearchItem(it.streamId, name, it.streamIcon, ContentType.VOD, it.containerExtension, it.categoryId))
            }
        }
        DataHolder.allSeries.forEach { 
            val name = it.name ?: "Unknown Series"
            if (!isAdultContent(name, it.categoryId)) {
                allItems.add(SearchItem(it.seriesId, name, it.cover, ContentType.SERIES, categoryId = it.categoryId))
            }
        }
    }

    private fun setupKeyboard() {
        for (i in 0 until keyboardGrid.childCount) {
            val view = keyboardGrid.getChildAt(i)
            view.setOnClickListener {
                if (view is TextView) {
                    val text = view.text.toString()
                    when (text) {
                        "Search" -> performSearch(etSearch.text.toString())
                        "123" -> {} // Switch layout if needed
                        "___" -> etSearch.append(" ")
                        else -> etSearch.append(text)
                    }
                } else if (view is ImageView) {
                    val currentText = etSearch.text.toString()
                    if (currentText.isNotEmpty()) {
                        etSearch.setText(currentText.substring(0, currentText.length - 1))
                        etSearch.setSelection(etSearch.text.length)
                    }
                }
            }
        }
    }

    private fun performSearch(query: String) {
        if (query.isEmpty()) {
            filteredResults.clear()
        } else {
            filteredResults = allItems.filter { it.name.contains(query, ignoreCase = true) }.toMutableList()
        }
        tvTotal.text = "Total: ${filteredResults.size}"
        rvResults.adapter = SearchAdapter(filteredResults)
    }

    inner class SearchAdapter(private val list: List<SearchItem>) : RecyclerView.Adapter<SearchAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val iv = v.findViewById<ImageView>(R.id.poster_image)
            val tv = v.findViewById<TextView>(R.id.tv_name)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_poster_grid, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.tv?.text = item.name
            
            val context = holder.itemView.context
            
            if (holder.iv != null) {
                Glide.with(context)
                    .load(item.icon)
                    .placeholder(android.R.drawable.ic_menu_gallery)
                    .into(holder.iv)
            }
            
            holder.itemView.setOnClickListener {
                when (item.type) {
                    ContentType.VOD -> {
                        val intent = Intent(context, MovieDetailsActivity::class.java).apply {
                            putExtra("STREAM_ID", item.id)
                            putExtra("MOVIE_NAME", item.name)
                            putExtra("STREAM_ICON", item.icon)
                            putExtra("CONTAINER", item.container ?: "mp4")
                            putExtra("CATEGORY_ID", item.categoryId)
                        }
                        context.startActivity(intent)
                    }
                    ContentType.SERIES -> {
                        val intent = Intent(context, SeriesDetailsActivity::class.java).apply {
                            putExtra("SERIES_ID", item.id)
                            putExtra("SERIES_NAME", item.name)
                            putExtra("SERIES_COVER", item.icon)
                            putExtra("CATEGORY_ID", item.categoryId)
                        }
                        context.startActivity(intent)
                    }
                    ContentType.LIVE -> {
                        val intent = Intent(context, MainActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        intent.putExtra("PLAY_CHANNEL_ID", item.id)
                        context.startActivity(intent)
                    }
                }
            }
        }
        override fun getItemCount() = list.size
    }
}
