package com.xuidev.unitvpro

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import kotlinx.coroutines.launch
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class LoginActivity : AppCompatActivity() {

    private val TMDB_API_KEY = "9c9cb34f4459dc4c8de0276cf67044c3"
    
    private val repository = UnitVApp.instance.repository
    private val dnsManager = UnitVApp.instance.dnsManager

    private var movieList: List<TmdbMovie> = emptyList()
    private var currentMovieIndex = 0
    private val handler = Handler(Looper.getMainLooper())
    private val bannerRunnable = object : Runnable {
        override fun run() {
            updateBanner()
            handler.postDelayed(this, 8000)
        }
    }

    private val autoCheckHandler = Handler(Looper.getMainLooper())
    private val autoCheckRunnable = object : Runnable {
        override fun run() {
            if (isMacMode && !isAuthenticating) {
                checkMacStatusSilently(getMacAddress())
            }
            autoCheckHandler.postDelayed(this, 10000)
        }
    }

    private lateinit var progress: ProgressBar
    private lateinit var tvLoadingInfo: TextView
    private var isAuthenticating = false
    private var isMacMode = false
    private var triedDnsCount = 0

    private lateinit var rvHighlights: RecyclerView
    private lateinit var modalSynopsis: View
    private lateinit var tvModalTitle: TextView
    private lateinit var tvModalOverview: TextView
    
    private lateinit var modalGeneric: View
    private lateinit var tvGenericTitle: TextView
    private lateinit var ivGenericContent: ImageView
    private lateinit var tvGenericInfo: TextView

    private lateinit var modalWebView: View
    private lateinit var webViewEvents: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        initViews()
        setupListeners()
        
        applyDynamicTheme()

        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        val savedUser = prefs.getString("USER", "") ?: ""
        val savedPass = prefs.getString("PASS", "") ?: ""
        val savedDns = prefs.getString("DNS", "") ?: ""
        val savedProviderCode = prefs.getString("PROVIDER_CODE", "") ?: ""
        val savedMode = prefs.getString("LOGIN_MODE", "CODE")
        
        isMacMode = savedMode == "MAC"
        updateUiMode(findViewById(R.id.layout_user_login), findViewById(R.id.layout_mac_login), findViewById(R.id.btn_switch_mode), findViewById(R.id.btn_login), findViewById(R.id.et_mac))

        fetchTmdbMovies()
        fetchPanelConfig()

        findViewById<EditText>(R.id.et_provider_code).setText(savedProviderCode)
        findViewById<EditText>(R.id.et_user).setText(savedUser)
        findViewById<EditText>(R.id.et_password).setText(savedPass)

        if (savedUser.isNotEmpty() && savedPass.isNotEmpty()) {
            handler.postDelayed({
                triedDnsCount = 0
                if (savedProviderCode.isNotEmpty()) {
                    performCodeLogin(savedProviderCode, savedUser, savedPass)
                } else if (savedDns.isNotEmpty()) {
                    performLogin(savedDns, savedUser, savedPass)
                }
            }, 1000)
        }
    }
    
    @SuppressLint("SetJavaScriptEnabled")
    private fun initViews() {
        rvHighlights = findViewById(R.id.rv_highlights_login)
        rvHighlights.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        
        modalSynopsis = findViewById(R.id.modal_synopsis_login)
        tvModalTitle = findViewById(R.id.tv_modal_title_login)
        tvModalOverview = findViewById(R.id.tv_modal_overview_login)
        
        modalGeneric = findViewById(R.id.modal_generic_login)
        tvGenericTitle = findViewById(R.id.tv_generic_title_login)
        ivGenericContent = findViewById(R.id.iv_generic_content_login)
        tvGenericInfo = findViewById(R.id.tv_generic_info_login)

        modalWebView = findViewById(R.id.modal_webview_events)
        webViewEvents = findViewById(R.id.wv_events_login)
        
        val settings: WebSettings = webViewEvents.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = true
        
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        try {
            val methodAllowFile = settings.javaClass.getMethod("setAllowFileAccessFromFileURLs", Boolean::class.javaPrimitiveType)
            methodAllowFile.invoke(settings, true)
            val methodAllowUniversal = settings.javaClass.getMethod("setAllowUniversalAccessFromFileURLs", Boolean::class.javaPrimitiveType)
            methodAllowUniversal.invoke(settings, true)
        } catch (e: Exception) {}

        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        settings.blockNetworkImage = false
        settings.blockNetworkLoads = false
        settings.loadsImagesAutomatically = true
        
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webViewEvents, true)
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        
        settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
        
        webViewEvents.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                return false
            }

            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                handler?.proceed() 
            }
        }
        webViewEvents.webChromeClient = WebChromeClient()
        
        webViewEvents.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        
        progress = findViewById(R.id.login_progress)
        tvLoadingInfo = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 12f
            gravity = android.view.Gravity.CENTER
            setPadding(0, 10, 0, 0)
        }
        (progress.parent as LinearLayout).addView(tvLoadingInfo)
    }
    
    private fun setupListeners() {
        findViewById<Button>(R.id.btn_close_modal_login).setOnClickListener { modalSynopsis.visibility = View.GONE }
        findViewById<Button>(R.id.btn_close_generic_login).setOnClickListener { modalGeneric.visibility = View.GONE }
        findViewById<Button>(R.id.btn_close_webview_events).setOnClickListener { 
            webViewEvents.loadUrl("about:blank")
            modalWebView.visibility = View.GONE 
        }
        
        findViewById<Button>(R.id.btn_switch_mode).setOnClickListener {
            isMacMode = !isMacMode
            updateUiMode(findViewById(R.id.layout_user_login), findViewById(R.id.layout_mac_login), findViewById(R.id.btn_switch_mode), findViewById(R.id.btn_login), findViewById(R.id.et_mac))
            getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE).edit().putString("LOGIN_MODE", if (isMacMode) "MAC" else "CODE").apply()
        }

        findViewById<Button>(R.id.btn_login).setOnClickListener {
            if (isAuthenticating) return@setOnClickListener
            triedDnsCount = 0
            if (isMacMode) {
                performMacLogin(getMacAddress())
            } else {
                val code = findViewById<EditText>(R.id.et_provider_code).text.toString().trim()
                val user = findViewById<EditText>(R.id.et_user).text.toString().trim()
                val pass = findViewById<EditText>(R.id.et_password).text.toString().trim()
                if (code.isEmpty()) { Toast.makeText(this, "Digite o código do provedor.", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                if (user.isEmpty() || pass.isEmpty()) { Toast.makeText(this, "Digite usuário e senha.", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                performCodeLogin(code, user, pass)
            }
        }

        findViewById<View>(R.id.card_banner_login).setOnClickListener {
            if (movieList.isNotEmpty()) showMovieSynopsis(movieList[currentMovieIndex % movieList.size])
        }
        
        findViewById<View>(R.id.card_support_login).setOnClickListener { showSupportModal() }
        findViewById<View>(R.id.card_news_login).setOnClickListener { showNewsModal() }
        
        findViewById<View>(R.id.card_events_login).setOnClickListener { 
            val url = DataHolder.eventsUrl
            if (!url.isNullOrEmpty()) {
                webViewEvents.loadUrl(url)
                modalWebView.visibility = View.VISIBLE
                findViewById<View>(R.id.btn_close_webview_events).requestFocus()
            } else {
                Toast.makeText(this, "Programação de eventos indisponível", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showSupportModal() {
        val whatsapp = DataHolder.supportWhatsapp
        if (whatsapp.isNullOrEmpty()) {
            Toast.makeText(this, "Suporte indisponível no momento", Toast.LENGTH_SHORT).show()
            return
        }
        tvGenericTitle.text = "Suporte WhatsApp"
        tvGenericInfo.text = "Escaneie o QR Code ou clique abaixo para falar com o suporte"
        
        val qrUrl = "https://api.qrserver.com/v1/create-qr-code/?size=250x250&data=https://wa.me/$whatsapp"
        Glide.with(this).load(qrUrl).into(ivGenericContent)
        
        ivGenericContent.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$whatsapp")))
        }
        modalGeneric.visibility = View.VISIBLE
        findViewById<View>(R.id.btn_close_generic_login).requestFocus()
    }

    private fun showNewsModal() {
        val banner = DataHolder.newsBannerUrl
        if (banner.isNullOrEmpty()) {
            Toast.makeText(this, "Nenhuma novidade no momento", Toast.LENGTH_SHORT).show()
            return
        }
        tvGenericTitle.text = "Novidades e Promoções"
        tvGenericInfo.text = ""
        Glide.with(this).load(banner).transition(DrawableTransitionOptions.withCrossFade()).into(ivGenericContent)
        modalGeneric.visibility = View.VISIBLE
        findViewById<View>(R.id.btn_close_generic_login).requestFocus()
    }

    private fun showMovieSynopsis(movie: TmdbMovie) {
        tvModalTitle.text = movie.title
        tvModalOverview.text = movie.overview
        modalSynopsis.visibility = View.VISIBLE
        findViewById<View>(R.id.btn_close_modal_login).requestFocus()
    }

    private fun updateUiMode(userLayout: View, macLayout: View, switchBtn: Button, loginBtn: Button, etMac: EditText) {
        if (isMacMode) {
            userLayout.visibility = View.GONE
            macLayout.visibility = View.VISIBLE
            switchBtn.text = "Acessar via Código"
            loginBtn.text = "Solicitar Acesso"
            etMac.setText(getMacAddress())
            startAutoCheck()
        } else {
            userLayout.visibility = View.VISIBLE
            macLayout.visibility = View.GONE
            switchBtn.text = "Acessar via MAC"
            loginBtn.text = "Entrar"
            stopAutoCheck()
        }
    }

    private fun startAutoCheck() {
        autoCheckHandler.removeCallbacks(autoCheckRunnable)
        autoCheckHandler.postDelayed(autoCheckRunnable, 5000)
    }

    private fun stopAutoCheck() {
        autoCheckHandler.removeCallbacks(autoCheckRunnable)
    }

    private fun checkMacStatusSilently(mac: String) {
        repository.checkMac(mac) { data ->
            if (data != null && data.active) {
                val dns = if (!data.dns.isNullOrBlank()) data.dns else dnsManager.getCurrentDns()
                if (dns != null && data.username != null && data.password != null) {
                    stopAutoCheck()
                    triedDnsCount = 0
                    performLogin(dns, data.username, data.password)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (isMacMode) startAutoCheck()
    }

    override fun onPause() {
        super.onPause()
        stopAutoCheck()
    }

    private fun fetchPanelConfig() {
        repository.getPanelConfig { config ->
            if (config != null) {
                DataHolder.appLogoUrl = if (config.app_logo.isNullOrEmpty()) null else config.app_logo
                DataHolder.appBackgroundUrl = if (config.app_background.isNullOrEmpty()) null else config.app_background
                applyDynamicTheme()
            }
        }
    }

    private fun applyDynamicTheme() {
        runOnUiThread {
            val ivBg = findViewById<ImageView>(R.id.login_bg)
            val ivLogo = findViewById<ImageView>(R.id.login_logo)

            val bgUrl = DataHolder.appBackgroundUrl
            if (!bgUrl.isNullOrEmpty()) {
                Glide.with(this).load(bgUrl).centerCrop().into(ivBg)
            } else {
                ivBg.setImageResource(R.drawable.bg_main)
            }

            val logoUrl = DataHolder.appLogoUrl
            if (!logoUrl.isNullOrEmpty()) {
                Glide.with(this).load(logoUrl).into(ivLogo)
            } else {
                ivLogo.setImageResource(R.drawable.uni_logo)
            }
        }
    }

    private fun performMacLogin(mac: String) {
        isAuthenticating = true
        progress.visibility = View.VISIBLE
        tvLoadingInfo.text = "Verificando MAC..."

        repository.checkMac(mac) { data ->
            if (data != null && data.active) {
                val dns = if (!data.dns.isNullOrBlank()) data.dns else dnsManager.getCurrentDns()
                if (dns != null && data.username != null && data.password != null) {
                    performLogin(dns, data.username, data.password)
                } else {
                    resetLoginState("MAC registrado! Aguarde ativação no painel.")
                }
            } else {
                resetLoginState(data?.message ?: "MAC solicitado com sucesso.")
            }
        }
    }

    private fun performCodeLogin(code: String, user: String, pass: String) {
        isAuthenticating = true
        triedDnsCount = 0
        runOnUiThread {
            progress.visibility = View.VISIBLE
            tvLoadingInfo.text = "Validando código do provedor..."
            findViewById<LinearLayout>(R.id.layout_user_login).visibility = View.GONE
            findViewById<LinearLayout>(R.id.layout_mac_login).visibility = View.GONE
            findViewById<Button>(R.id.btn_switch_mode).visibility = View.GONE
        }

        val deviceMac = MainActivity.getMacAddress(this)
        repository.resolveProviderCode(code, mac = deviceMac, username = user, password = pass) { data ->
            val dns = data?.dns ?: data?.dns_url ?: data?.url
            val status = data?.status?.lowercase()?.trim()
            val statusOk = data != null && data.success != false && data.active != false && status != "inactive" && status != "inativo" && status != "blocked" && status != "bloqueado"
            if (statusOk && !dns.isNullOrBlank()) {
                saveProviderCode(code)
                performLogin(dns, user, pass, allowFallback = false)
            } else {
                resetLoginState(data?.message ?: "Código do provedor inválido ou inativo.")
            }
        }
    }

    private fun performLogin(dns: String, user: String, pass: String, allowFallback: Boolean = true) {
        isAuthenticating = true
        triedDnsCount++
        
        runOnUiThread {
            progress.visibility = View.VISIBLE
            tvLoadingInfo.text = "Conectando: $dns..."
            findViewById<LinearLayout>(R.id.layout_user_login).visibility = View.GONE
            findViewById<LinearLayout>(R.id.layout_mac_login).visibility = View.GONE
            findViewById<Button>(R.id.btn_switch_mode).visibility = View.GONE
        }
        
        repository.login(dns, user, pass) { response ->
            if (response?.userInfo?.status == "Active") {
                saveCredentials(dns, user, pass)
                preloadEverything(dns, user, pass)
            } else {
                if (allowFallback && triedDnsCount < dnsManager.getDnsCount()) {
                    if (dnsManager.fallback()) {
                        val nextDns = dnsManager.getCurrentDns()
                        if (nextDns != null) {
                            performLogin(nextDns, user, pass)
                            return@login
                        }
                    }
                }
                resetLoginState("Falha na conexão com todos os servidores.")
            }
        }
    }

    private fun resetLoginState(message: String) {
        isAuthenticating = false
        runOnUiThread {
            progress.visibility = View.GONE
            tvLoadingInfo.text = ""
            val mode = if (isMacMode) View.VISIBLE else View.GONE
            findViewById<LinearLayout>(R.id.layout_user_login).visibility = if (isMacMode) View.GONE else View.VISIBLE
            findViewById<LinearLayout>(R.id.layout_mac_login).visibility = mode
            findViewById<Button>(R.id.btn_switch_mode).visibility = View.VISIBLE
            Toast.makeText(this@LoginActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun fetchTmdbMovies() {
        val retrofit = Retrofit.Builder()
            .baseUrl("https://api.themoviedb.org/3/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val tmdbApi = retrofit.create(TmdbApiService::class.java)
        tmdbApi.getNowPlaying(TMDB_API_KEY).enqueue(object : Callback<TmdbResponse> {
            override fun onResponse(call: Call<TmdbResponse>, response: Response<TmdbResponse>) {
                if (response.isSuccessful) {
                    movieList = response.body()?.results ?: emptyList()
                    if (movieList.isNotEmpty()) {
                        handler.post(bannerRunnable)
                        rvHighlights.adapter = HighlightsAdapter(movieList) { showMovieSynopsis(it) }
                    }
                }
            }
            override fun onFailure(call: Call<TmdbResponse>, t: Throwable) {}
        })
    }

    private fun updateBanner() {
        if (movieList.isEmpty()) return
        val movie = movieList[currentMovieIndex % movieList.size]
        val bannerImg = findViewById<ImageView>(R.id.banner_tmdb)
        val titleTxt = findViewById<TextView>(R.id.tv_movie_title)
        val overviewTxt = findViewById<TextView>(R.id.tv_movie_overview_banner)
        
        titleTxt.text = movie.title
        overviewTxt.text = movie.overview
        Glide.with(this)
            .load("https://image.tmdb.org/t/p/w1280${movie.backdrop_path}")
            .transition(DrawableTransitionOptions.withCrossFade())
            .centerCrop()
            .into(bannerImg)

        currentMovieIndex++
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        stopAutoCheck()
    }

    private fun getMacAddress(): String {
        return MainActivity.getMacAddress(this)
    }

    private fun preloadEverything(dns: String, user: String, pass: String) {
        lifecycleScope.launch {
            repository.preloadAllDataSequentially(dns, user, pass) { completed, total ->
                runOnUiThread {
                    tvLoadingInfo.text = "Sincronizando... ($completed/$total)"
                    if (completed >= total) {
                        DataHolder.isDataLoaded = true
                        startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                        finish()
                    }
                }
            }
        }
    }

    private fun saveProviderCode(code: String) {
        getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE).edit()
            .putString("PROVIDER_CODE", code)
            .apply()
    }

    private fun saveCredentials(dns: String, user: String, pass: String) {
        val prefs = getSharedPreferences("XTREAM_PREFS", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("DNS", dns)
            putString("USER", user)
            putString("PASS", pass)
            putString("LOGIN_MODE", if (isMacMode) "MAC" else "CODE")
            apply()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (modalSynopsis.visibility == View.VISIBLE) {
            modalSynopsis.visibility = View.GONE
        } else if (modalGeneric.visibility == View.VISIBLE) {
            modalGeneric.visibility = View.GONE
        } else if (modalWebView.visibility == View.VISIBLE) {
            if (webViewEvents.canGoBack()) {
                webViewEvents.goBack()
            } else {
                webViewEvents.loadUrl("about:blank")
                modalWebView.visibility = View.GONE
            }
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    inner class HighlightsAdapter(private val movies: List<TmdbMovie>, private val onClick: (TmdbMovie) -> Unit) : RecyclerView.Adapter<HighlightsAdapter.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_movie_poster_login, parent, false)
            return ViewHolder(view)
        }
        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val movie = movies[position]
            Glide.with(holder.itemView.context).load("https://image.tmdb.org/t/p/w500${movie.poster_path}").centerCrop().into(holder.ivPoster)
            holder.itemView.setOnClickListener { onClick(movie) }
        }
        override fun getItemCount() = movies.size
        inner class ViewHolder(v: View) : RecyclerView.ViewHolder(v) { val ivPoster: ImageView = v.findViewById(R.id.iv_poster_item) }
    }
}
