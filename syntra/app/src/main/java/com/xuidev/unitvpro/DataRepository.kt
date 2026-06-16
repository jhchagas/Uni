package com.xuidev.unitvpro

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.*
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class DataRepository(private val networkManager: NetworkManager, private val dnsManager: DnsManager) {

    private val PANEL_URL = "https://testes1.painelmaster.lol/"
    private val gson = Gson()
    private val TAG = "DataRepository"
    private val CACHE_PREFS = "app_cache_unitv"
    private val KEY_CACHE_ACCOUNT = "cache_account_key"

    private fun cacheAccountKey(dns: String, user: String, pass: String) =
        "${dns.trimEnd('/')}|$user|$pass"

    /** Remove cache local de listas + memória; favoritos/histórico ficam em outros prefs (limpar no logout da UI). */
    fun clearLocalSessionCache(context: Context) {
        try {
            context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao limpar prefs de cache: ${e.message}")
        }
        DataHolder.clearStreamingData()
    }

    fun getXtreamApi(dns: String): XtreamApiService {
        return networkManager.getXtreamApi(dns)
    }

    /**
     * Sincronização Estilo P2P Americano (Cache Total).
     * Carrega TUDO no login com delays de segurança para evitar o erro 429.
     */
    suspend fun preloadAllDataSequentially(dns: String, user: String, pass: String, onProgress: (Int, Int) -> Unit) {
        val context = UnitVApp.instance.applicationContext
        
        // 1. Tenta carregar do disco só se for o mesmo login (evita perfil anterior após trocar usuário/MAC)
        if (loadFromCache(context, dns, user, pass)) {
            Log.d(TAG, "Dados carregados do cache local.")
            onProgress(6, 6)
            DataHolder.isDataLoaded = true
            
            // Atualiza em background silencioso com delays longos
            CoroutineScope(Dispatchers.IO).launch {
                delay(10000) // Espera 10s após abrir para não dar lag
                refreshCacheSilently(dns, user, pass)
            }
            return
        }

        // 2. Se não houver cache, faz o download completo (Primeiro Acesso)
        val tasks = 6 
        var completed = 0

        withContext(Dispatchers.IO) {
            // Categorias (Leves)
            loadLiveCategoriesSuspend(dns, user, pass)
            onProgress(++completed, tasks)
            delay(1500)

            loadVodCategoriesSuspend(dns, user, pass)
            onProgress(++completed, tasks)
            delay(1500)

            loadSeriesCategoriesSuspend(dns, user, pass)
            onProgress(++completed, tasks)
            delay(2000)

            // Listas Pesadas (Intervalo de 5 segundos para evitar bloqueio)
            loadLiveStreamsSuspend(dns, user, pass)
            onProgress(++completed, tasks)
            delay(5000)

            loadVodStreamsSuspend(dns, user, pass)
            onProgress(++completed, tasks)
            delay(5000)

            loadSeriesSuspend(dns, user, pass)
            onProgress(++completed, tasks)
            
            saveToCache(context, dns, user, pass)
            DataHolder.isDataLoaded = true
        }
    }

    private suspend fun refreshCacheSilently(dns: String, user: String, pass: String) {
        try {
            val api = networkManager.getXtreamApi(dns)
            
            val lCat = api.getLiveCategoriesSuspend(user, pass)
            if (lCat.isSuccessful) DataHolder.liveCategories = lCat.body() ?: emptyList()
            delay(5000)

            val vCat = api.getVodCategoriesSuspend(user, pass)
            if (vCat.isSuccessful) DataHolder.vodCategories = vCat.body() ?: emptyList()
            delay(5000)

            val sCat = api.getSeriesCategoriesSuspend(user, pass)
            if (sCat.isSuccessful) DataHolder.seriesCategories = sCat.body() ?: emptyList()
            delay(8000)

            val lStr = api.getLiveStreamsSuspend(user, pass)
            if (lStr.isSuccessful) DataHolder.liveStreams = lStr.body() ?: emptyList()
            delay(8000)

            val vStr = api.getVodStreamsSuspend(user, pass)
            if (vStr.isSuccessful) DataHolder.allMovies = vStr.body() ?: emptyList()
            delay(8000)

            val sStr = api.getSeriesSuspend(user, pass)
            if (sStr.isSuccessful) DataHolder.allSeries = sStr.body() ?: emptyList()

            saveToCache(UnitVApp.instance.applicationContext, dns, user, pass)
            Log.d(TAG, "Cache atualizado em background silencioso.")
        } catch (e: Exception) {
            Log.e(TAG, "Erro na atualização silenciosa: ${e.message}")
        }
    }

    // --- SISTEMA DE CACHE (LÓGICA P2P AMERICANO) ---

    private fun saveToCache(context: Context, dns: String, user: String, pass: String) {
        try {
            val prefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            editor.putString(KEY_CACHE_ACCOUNT, cacheAccountKey(dns, user, pass))
            editor.putString("live_cat", gson.toJson(DataHolder.liveCategories))
            editor.putString("vod_cat", gson.toJson(DataHolder.vodCategories))
            editor.putString("series_cat", gson.toJson(DataHolder.seriesCategories))
            
            editor.putString("live_streams", gson.toJson(DataHolder.liveStreams))
            editor.putString("vod_streams", gson.toJson(DataHolder.allMovies))
            editor.putString("series_streams", gson.toJson(DataHolder.allSeries))
            
            editor.putLong("last_update", System.currentTimeMillis())
            editor.apply()
            Log.i(TAG, "Dados salvos no cache local.")
        } catch (e: Exception) { Log.e(TAG, "Erro ao salvar cache: ${e.message}") }
    }

    private fun loadFromCache(context: Context, dns: String, user: String, pass: String): Boolean {
        return try {
            val prefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            if (!prefs.contains("live_streams")) return false
            val expected = cacheAccountKey(dns, user, pass)
            val stored = prefs.getString(KEY_CACHE_ACCOUNT, null)
            if (stored == null || stored != expected) {
                Log.d(TAG, "Cache ignorado: conta diferente da sessão atual.")
                return false
            }
            
            DataHolder.liveCategories = gson.fromJson(prefs.getString("live_cat", "[]"), object : TypeToken<List<Category>>() {}.type)
            DataHolder.vodCategories = gson.fromJson(prefs.getString("vod_cat", "[]"), object : TypeToken<List<Category>>() {}.type)
            DataHolder.seriesCategories = gson.fromJson(prefs.getString("series_cat", "[]"), object : TypeToken<List<Category>>() {}.type)
            
            DataHolder.liveStreams = gson.fromJson(prefs.getString("live_streams", "[]"), object : TypeToken<List<LiveStream>>() {}.type)
            DataHolder.allMovies = gson.fromJson(prefs.getString("vod_streams", "[]"), object : TypeToken<List<VodStream>>() {}.type)
            DataHolder.allSeries = gson.fromJson(prefs.getString("series_streams", "[]"), object : TypeToken<List<SeriesStream>>() {}.type)
            
            DataHolder.liveStreams.isNotEmpty()
        } catch (e: Exception) { 
            Log.e(TAG, "Erro ao carregar cache: ${e.message}")
            false 
        }
    }

    // --- MÉTODOS DE REDE (SUSPEND) ---

    private suspend fun loadLiveCategoriesSuspend(dns: String, user: String, pass: String) {
        try {
            val r = networkManager.getXtreamApi(dns).getLiveCategoriesSuspend(user, pass)
            if (r.isSuccessful) DataHolder.liveCategories = r.body() ?: emptyList()
        } catch (e: Exception) { e.printStackTrace() }
    }

    private suspend fun loadVodCategoriesSuspend(dns: String, user: String, pass: String) {
        try {
            val r = networkManager.getXtreamApi(dns).getVodCategoriesSuspend(user, pass)
            if (r.isSuccessful) DataHolder.vodCategories = r.body() ?: emptyList()
        } catch (e: Exception) { e.printStackTrace() }
    }

    private suspend fun loadSeriesCategoriesSuspend(dns: String, user: String, pass: String) {
        try {
            val r = networkManager.getXtreamApi(dns).getSeriesCategoriesSuspend(user, pass)
            if (r.isSuccessful) DataHolder.seriesCategories = r.body() ?: emptyList()
        } catch (e: Exception) { e.printStackTrace() }
    }

    private suspend fun loadLiveStreamsSuspend(dns: String, user: String, pass: String) {
        try {
            val r = networkManager.getXtreamApi(dns).getLiveStreamsSuspend(user, pass)
            if (r.isSuccessful) DataHolder.liveStreams = r.body() ?: emptyList()
        } catch (e: Exception) { e.printStackTrace() }
    }

    private suspend fun loadVodStreamsSuspend(dns: String, user: String, pass: String) {
        try {
            val r = networkManager.getXtreamApi(dns).getVodStreamsSuspend(user, pass)
            if (r.isSuccessful) DataHolder.allMovies = r.body() ?: emptyList()
        } catch (e: Exception) { e.printStackTrace() }
    }

    private suspend fun loadSeriesSuspend(dns: String, user: String, pass: String) {
        try {
            val r = networkManager.getXtreamApi(dns).getSeriesSuspend(user, pass)
            if (r.isSuccessful) DataHolder.allSeries = r.body() ?: emptyList()
        } catch (e: Exception) { e.printStackTrace() }
    }

    // --- MÉTODOS DE CALLBACK (COMPATIBILIDADE) ---

    fun loadLiveCategories(dns: String, user: String, pass: String, callback: (List<Category>) -> Unit) {
        if (DataHolder.liveCategories.isNotEmpty()) { callback(DataHolder.liveCategories); return }
        networkManager.getXtreamApi(dns).getLiveCategories(user, pass).enqueue(object : Callback<List<Category>> {
            override fun onResponse(call: Call<List<Category>>, response: Response<List<Category>>) {
                val list = response.body() ?: emptyList()
                DataHolder.liveCategories = list; callback(list)
            }
            override fun onFailure(call: Call<List<Category>>, t: Throwable) { callback(DataHolder.liveCategories) }
        })
    }

    fun loadLiveStreams(dns: String, user: String, pass: String, callback: (List<LiveStream>) -> Unit) {
        if (DataHolder.liveStreams.isNotEmpty()) { callback(DataHolder.liveStreams); return }
        networkManager.getXtreamApi(dns).getLiveStreams(user, pass).enqueue(object : Callback<List<LiveStream>> {
            override fun onResponse(call: Call<List<LiveStream>>, response: Response<List<LiveStream>>) {
                val list = response.body() ?: emptyList()
                DataHolder.liveStreams = list; callback(list)
            }
            override fun onFailure(call: Call<List<LiveStream>>, t: Throwable) { callback(emptyList()) }
        })
    }

    fun loadVodStreams(dns: String, user: String, pass: String, categoryId: String, callback: (List<VodStream>) -> Unit) {
        // Se já temos a lista completa, filtramos localmente para não fazer requisição
        if (DataHolder.allMovies.isNotEmpty()) {
            val filtered = if (categoryId == "0") DataHolder.allMovies else DataHolder.allMovies.filter { it.categoryId == categoryId }
            callback(filtered)
            return
        }
        networkManager.getXtreamApi(dns).getVodStreams(user, pass, "get_vod_streams", if(categoryId == "0") null else categoryId).enqueue(object : Callback<List<VodStream>> {
            override fun onResponse(call: Call<List<VodStream>>, response: Response<List<VodStream>>) { callback(response.body() ?: emptyList()) }
            override fun onFailure(call: Call<List<VodStream>>, t: Throwable) { callback(emptyList()) }
        })
    }

    fun loadSeries(dns: String, user: String, pass: String, categoryId: String, callback: (List<SeriesStream>) -> Unit) {
        if (DataHolder.allSeries.isNotEmpty()) {
            val filtered = if (categoryId == "0") DataHolder.allSeries else DataHolder.allSeries.filter { it.categoryId == categoryId }
            callback(filtered)
            return
        }
        networkManager.getXtreamApi(dns).getSeries(user, pass, "get_series", if(categoryId == "0") null else categoryId).enqueue(object : Callback<List<SeriesStream>> {
            override fun onResponse(call: Call<List<SeriesStream>>, response: Response<List<SeriesStream>>) { callback(response.body() ?: emptyList()) }
            override fun onFailure(call: Call<List<SeriesStream>>, t: Throwable) { callback(emptyList()) }
        })
    }

    fun loadSeriesCategories(dns: String, user: String, pass: String, callback: (List<Category>) -> Unit) {
        if (DataHolder.seriesCategories.isNotEmpty()) { callback(DataHolder.seriesCategories); return }
        networkManager.getXtreamApi(dns).getSeriesCategories(user, pass).enqueue(object : Callback<List<Category>> {
            override fun onResponse(call: Call<List<Category>>, response: Response<List<Category>>) {
                val list = response.body() ?: emptyList()
                DataHolder.seriesCategories = list; callback(list)
            }
            override fun onFailure(call: Call<List<Category>>, t: Throwable) { callback(DataHolder.seriesCategories) }
        })
    }

    // --- GERAIS ---

    fun getPanelConfig(callback: (ConfigResponse?) -> Unit) {
        networkManager.getPanelApi(PANEL_URL).getConfig().enqueue(object : Callback<ConfigResponse> {
            override fun onResponse(call: Call<ConfigResponse>, response: Response<ConfigResponse>) {
                if (response.isSuccessful) {
                    val config = response.body()
                    config?.dns?.let { dnsManager.setDnsList(it) }
                    DataHolder.globalMessage = config?.message_global
                    DataHolder.supportWhatsapp = config?.support_whatsapp
                    DataHolder.eventsUrl = config?.events_url
                    DataHolder.newsBannerUrl = config?.news_banner_url
                    callback(config)
                } else callback(null)
            }
            override fun onFailure(call: Call<ConfigResponse>, t: Throwable) { callback(null) }
        })
    }

    fun checkMac(mac: String, callback: (MacResponse?) -> Unit) {
        networkManager.getPanelApi(PANEL_URL).checkMac(mac = mac).enqueue(object : Callback<MacResponse> {
            override fun onResponse(call: Call<MacResponse>, response: Response<MacResponse>) {
                callback(response.body())
            }
            override fun onFailure(call: Call<MacResponse>, t: Throwable) { callback(null) }
        })
    }

    fun resolveProviderCode(code: String, mac: String? = null, username: String? = null, password: String? = null, callback: (ProviderCodeResponse?) -> Unit) {
        networkManager.getPanelApi(PANEL_URL).resolveProviderCode(code = code, mac = mac, username = username, password = password).enqueue(object : Callback<ProviderCodeResponse> {
            override fun onResponse(call: Call<ProviderCodeResponse>, response: Response<ProviderCodeResponse>) {
                callback(response.body())
            }
            override fun onFailure(call: Call<ProviderCodeResponse>, t: Throwable) { callback(null) }
        })
    }

    fun login(dns: String, user: String, pass: String, callback: (LoginResponse?) -> Unit) {
        networkManager.getXtreamApi(dns).login(user, pass).enqueue(object : Callback<LoginResponse> {
            override fun onResponse(call: Call<LoginResponse>, response: Response<LoginResponse>) { callback(response.body()) }
            override fun onFailure(call: Call<LoginResponse>, t: Throwable) { callback(null) }
        })
    }
    
    fun getShortEpg(dns: String, user: String, pass: String, streamId: Int, callback: (ShortEpgResponse?) -> Unit) {
        networkManager.getXtreamApi(dns).getShortEpg(user, pass, streamId).enqueue(object : Callback<ShortEpgResponse> {
            override fun onResponse(call: Call<ShortEpgResponse>, response: Response<ShortEpgResponse>) { callback(response.body()) }
            override fun onFailure(call: Call<ShortEpgResponse>, t: Throwable) { callback(null) }
        })
    }
}
