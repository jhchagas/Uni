package com.xuidev.unitvpro

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class KidsCategoryActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_kids_category)

        findViewById<View>(R.id.btn_back_kids).setOnClickListener { finish() }

        val rv = findViewById<RecyclerView>(R.id.rv_kids_movies)
        // Adjusting to 5 columns for a better fit with the new larger posters on landscape
        rv.layoutManager = GridLayoutManager(this, 5) 

        if (DataHolder.isDataLoaded) {
            val catKids = DataHolder.vodCategories.find { 
                it.categoryName.contains("INFANTIL", ignoreCase = true) || it.categoryName.contains("KIDS", ignoreCase = true) 
            }
            val kidsMovies = if (catKids != null) {
                DataHolder.allMovies.filter { it.categoryId == catKids.categoryId }
            } else {
                DataHolder.allMovies.filter { it.name.contains("Desenho", ignoreCase = true) }
            }
            rv.adapter = KidsMoviesAdapter(kidsMovies)
        }
    }

    inner class KidsMoviesAdapter(private val list: List<VodStream>) : RecyclerView.Adapter<KidsMoviesAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val iv = v.findViewById<ImageView>(R.id.iv_poster)
            val tv = v.findViewById<TextView>(R.id.tv_name)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(
            LayoutInflater.from(parent.context).inflate(R.layout.item_kids_movie, parent, false)
        )
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.tv.text = item.name
            Glide.with(holder.itemView.context)
                .load(item.streamIcon)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .into(holder.iv)
            
            holder.itemView.setOnClickListener {
                val intent = Intent(this@KidsCategoryActivity, MovieDetailsActivity::class.java)
                intent.putExtra("STREAM_ID", item.streamId)
                intent.putExtra("MOVIE_NAME", item.name)
                intent.putExtra("STREAM_ICON", item.streamIcon)
                intent.putExtra("CONTAINER", item.containerExtension)
                intent.putExtra("CATEGORY_ID", item.categoryId)
                startActivity(intent)
            }
        }
        override fun getItemCount() = list.size
    }
}
