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

class SeriesCategoryActivity : AppCompatActivity() {

    private lateinit var rvCategories: RecyclerView
    private lateinit var rvSeries: RecyclerView
    private lateinit var tvPath: TextView
    private lateinit var progressBar: ProgressBar
    private var selectedCategoryId: String = "0"
    
    private val repository = UnitVApp.instance.repository
    private var dns = ""
    private var user = ""
    private var pass = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_series_category)

        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        dns = prefs.getString("DNS", "") ?: ""
        user = prefs.getString("USER", "") ?: ""
        pass = prefs.getString("PASS", "") ?: ""

        rvCategories = findViewById(R.id.rv_series_categories_list)
        rvSeries = findViewById(R.id.rv_series_list)
        tvPath = findViewById(R.id.tv_series_category_path)
        
        progressBar = ProgressBar(this)
        (rvSeries.parent as ViewGroup).addView(progressBar)
        progressBar.visibility = View.GONE

        findViewById<View>(R.id.btn_back_series).setOnClickListener { finish() }

        selectedCategoryId = intent.getStringExtra("CATEGORY_ID") ?: "0"
        val categoryName = intent.getStringExtra("CATEGORY_NAME") ?: "Categorias"
        tvPath.text = "Séries > $categoryName"

        setupCategories(DataHolder.seriesCategories)
        
        if (categoryName.contains("XXX", true) || categoryName.contains("Adultos", true)) {
            showPasswordDialog(onSuccess = { loadSeriesForCategory(selectedCategoryId) }, onCancel = { finish() })
        } else {
            loadSeriesForCategory(selectedCategoryId)
        }

        rvSeries.layoutManager = GridLayoutManager(this, 5)
    }

    private fun setupCategories(categories: List<Category>) {
        rvCategories.layoutManager = LinearLayoutManager(this)
        rvCategories.adapter = SeriesCategorySidebarAdapter(categories) { category ->
            selectedCategoryId = category.categoryId
            tvPath.text = "Séries > ${category.categoryName}"
            loadSeriesForCategory(selectedCategoryId)
        }
    }

    private fun loadSeriesForCategory(categoryId: String) {
        progressBar.visibility = View.VISIBLE
        repository.loadSeries(dns, user, pass, categoryId) { list ->
            runOnUiThread {
                progressBar.visibility = View.GONE
                rvSeries.adapter = SeriesListAdapter(list)
            }
        }
    }

    private fun showPasswordDialog(onSuccess: () -> Unit, onCancel: (() -> Unit)? = null) {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("Área Restrita")
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        builder.setView(input)
        builder.setPositiveButton("OK") { _, _ ->
            if (input.text.toString() == getSharedPreferences("APP_PREFS", MODE_PRIVATE).getString("ADULT_PASS", "0000")) onSuccess()
            else { Toast.makeText(this, "Senha incorreta", Toast.LENGTH_SHORT).show(); onCancel?.invoke() ?: finish() }
        }
        builder.show()
    }

    inner class SeriesCategorySidebarAdapter(private val list: List<Category>, private val onClick: (Category) -> Unit) : RecyclerView.Adapter<SeriesCategorySidebarAdapter.VH>() {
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

    inner class SeriesListAdapter(private val list: List<SeriesStream>) : RecyclerView.Adapter<SeriesListAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val iv = v.findViewById<ImageView>(R.id.iv_poster)
            val tv = v.findViewById<TextView>(R.id.tv_name)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_kids_movie, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.tv.text = item.name
            Glide.with(holder.itemView.context).load(item.cover).placeholder(android.R.drawable.ic_menu_gallery).into(holder.iv)
            holder.itemView.setOnClickListener {
                startActivity(Intent(this@SeriesCategoryActivity, SeriesDetailsActivity::class.java).apply {
                    putExtra("SERIES_ID", item.seriesId); putExtra("SERIES_NAME", item.name); putExtra("SERIES_COVER", item.cover)
                    putExtra("CATEGORY_ID", item.categoryId)
                })
            }
        }
        override fun getItemCount() = list.size
    }
}
