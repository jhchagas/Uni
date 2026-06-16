package com.xuidev.unitvpro

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class MovieCategoryActivity : AppCompatActivity() {

    private lateinit var rvCategories: RecyclerView
    private lateinit var rvMovies: RecyclerView
    private lateinit var tvPath: TextView
    private lateinit var progressBar: ProgressBar
    private var selectedCategoryId: String = "0"
    private var displayMovies = mutableListOf<VodStream>()
    
    private val repository = UnitVApp.instance.repository
    private var dns = ""
    private var user = ""
    private var pass = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_movie_category)

        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        dns = prefs.getString("DNS", "") ?: ""
        user = prefs.getString("USER", "") ?: ""
        pass = prefs.getString("PASS", "") ?: ""

        rvCategories = findViewById(R.id.rv_movie_categories)
        rvMovies = findViewById(R.id.rv_movie_list)
        tvPath = findViewById(R.id.tv_movie_category_path)
        
        // Criar um ProgressBar programaticamente se não existir no XML para feedback visual
        progressBar = ProgressBar(this)
        (rvMovies.parent as ViewGroup).addView(progressBar)
        progressBar.visibility = View.GONE

        findViewById<View>(R.id.btn_back_movies).setOnClickListener { finish() }

        selectedCategoryId = intent.getStringExtra("CATEGORY_ID") ?: "0"
        val categoryName = intent.getStringExtra("CATEGORY_NAME") ?: "Categorias"
        
        tvPath.text = "Filmes > $categoryName"

        setupCategories(DataHolder.vodCategories)
        
        if (categoryName.contains("XXX", true) || categoryName.contains("Adultos", true)) {
            showPasswordDialog(onSuccess = { loadMoviesForCategory(selectedCategoryId) }, onCancel = { finish() })
        } else {
            loadMoviesForCategory(selectedCategoryId)
        }

        rvMovies.layoutManager = GridLayoutManager(this, 5)
    }

    private fun setupCategories(categories: List<Category>) {
        rvCategories.layoutManager = LinearLayoutManager(this)
        rvCategories.adapter = MovieCategorySidebarAdapter(categories) { category ->
            if (category.categoryName.contains("XXX", true) || category.categoryName.contains("Adultos", true)) {
                showPasswordDialog(onSuccess = {
                    selectedCategoryId = category.categoryId
                    tvPath.text = "Filmes > ${category.categoryName}"
                    loadMoviesForCategory(selectedCategoryId)
                })
            } else {
                selectedCategoryId = category.categoryId
                tvPath.text = "Filmes > ${category.categoryName}"
                loadMoviesForCategory(selectedCategoryId)
            }
        }
    }

    private fun loadMoviesForCategory(categoryId: String) {
        progressBar.visibility = View.VISIBLE
        repository.loadVodStreams(dns, user, pass, categoryId) { list ->
            runOnUiThread {
                progressBar.visibility = View.GONE
                displayMovies.clear()
                displayMovies.addAll(list)
                rvMovies.adapter = MovieListAdapter(displayMovies)
            }
        }
    }

    private fun showPasswordDialog(onSuccess: () -> Unit, onCancel: (() -> Unit)? = null) {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("Área Restrita")
        builder.setMessage("Digite a senha (padrão 0000):")
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        builder.setView(input)
        builder.setPositiveButton("OK") { _, _ ->
            if (input.text.toString() == getSharedPreferences("APP_PREFS", MODE_PRIVATE).getString("ADULT_PASS", "0000")) onSuccess()
            else { Toast.makeText(this, "Senha incorreta", Toast.LENGTH_SHORT).show(); onCancel?.invoke() ?: finish() }
        }
        builder.setNegativeButton("Cancelar") { _, _ -> onCancel?.invoke() }
        builder.setOnCancelListener { onCancel?.invoke() }
        builder.show()
    }

    inner class MovieCategorySidebarAdapter(private val list: List<Category>, private val onClick: (Category) -> Unit) : RecyclerView.Adapter<MovieCategorySidebarAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) { val tv = v as TextView }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val tv = TextView(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                val d = resources.displayMetrics.density
                setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
                textSize = 16f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                isFocusable = true; isClickable = true
                background = ContextCompat.getDrawable(context, R.drawable.bg_item_selector)
            }
            return VH(tv)
        }
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.tv.text = item.categoryName
            holder.itemView.setOnClickListener { onClick(item) }
            holder.itemView.setOnFocusChangeListener { v, hasFocus ->
                holder.tv.setTextColor(ContextCompat.getColor(v.context, if (hasFocus) R.color.white else R.color.text_secondary))
            }
        }
        override fun getItemCount() = list.size
    }

    inner class MovieListAdapter(private val list: List<VodStream>) : RecyclerView.Adapter<MovieListAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val iv = v.findViewById<ImageView>(R.id.iv_poster)
            val tv = v.findViewById<TextView>(R.id.tv_name)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_kids_movie, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.tv.text = item.name
            Glide.with(holder.itemView.context).load(item.streamIcon).placeholder(android.R.drawable.ic_menu_gallery).into(holder.iv)
            holder.itemView.setOnClickListener {
                startActivity(Intent(this@MovieCategoryActivity, MovieDetailsActivity::class.java).apply {
                    putExtra("STREAM_ID", item.streamId); putExtra("MOVIE_NAME", item.name); putExtra("STREAM_ICON", item.streamIcon)
                    putExtra("CONTAINER", item.containerExtension); putExtra("CATEGORY_ID", item.categoryId)
                })
            }
        }
        override fun getItemCount() = list.size
    }
}
