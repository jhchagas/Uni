package com.xuidev.unitvpro

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * OkHttp separado para API vs streaming: um único client com maxRequestsPerHost=1
 * fazia fila infinita entre ExoPlayer (segmentos) e player_api.php (login/listas).
 */
class NetworkManager(private val context: Context, private val dnsManager: DnsManager) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val TAG = "NetworkManager"

    // API (Retrofit): concorrência moderada; preloads já são sequenciais no DataRepository
    private val apiDispatcher = Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 8
    }

    // Streaming (ExoPlayer): vários segmentos simultâneos no mesmo host
    private val streamingDispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 16
    }

    private val apiConnectionPool = ConnectionPool(10, 5, TimeUnit.MINUTES)
    private val streamingConnectionPool = ConnectionPool(20, 5, TimeUnit.MINUTES)

    // 3. Header Interceptor: Identidade completa para passar por Firewalls
    private val headerInterceptor = Interceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("Connection", "keep-alive")
            .header("Cache-Control", "no-cache")
            .build()
        chain.proceed(request)
    }

    // Retry só na API: sleeps longos (15^N s) bloqueavam threads do OkHttp por minutos
    private val apiRetryInterceptor = Interceptor { chain ->
        var request = chain.request()
        var response: Response? = null
        var tryCount = 0
        val maxRetry = 3

        while (tryCount < maxRetry) {
            try {
                response = chain.proceed(request)

                if (response.code == 429 || response.code == 503) {
                    val code = response.code
                    tryCount++
                    val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()
                    val waitMs = when {
                        retryAfterSec != null -> (retryAfterSec * 1000L).coerceIn(500L, 12_000L)
                        else -> (1000L shl (tryCount - 1).coerceAtMost(3)).coerceAtMost(8000L)
                    }
                    response.close()
                    Log.w(TAG, "Rate limit ($code). Retry $tryCount após ${waitMs}ms")
                    if (tryCount == 1) showToast("Servidor ocupado. Tentando novamente...")
                    Thread.sleep(waitMs)
                    continue
                }

                return@Interceptor response
            } catch (e: Exception) {
                tryCount++
                Log.e(TAG, "Erro de rede: ${e.message}. Tentativa $tryCount/$maxRetry")

                if (tryCount >= maxRetry) {
                    if (dnsManager.fallback()) {
                        val currentDns = dnsManager.getCurrentDns() ?: ""
                        Log.i(TAG, "DNS Failover ativado -> $currentDns")

                        normalizeBaseUrl(currentDns)?.let { parsedDns ->
                            val newUrl = request.url.newBuilder()
                                .scheme(parsedDns.scheme)
                                .host(parsedDns.host)
                                .port(parsedDns.port)
                                .build()
                            request = request.newBuilder().url(newUrl).build()
                        } ?: throw e
                        tryCount = 0
                        Thread.sleep(2000)
                        continue
                    }
                    throw e
                }
                Thread.sleep((1500L * tryCount).coerceAtMost(6000L))
            }
        }
        chain.proceed(request)
    }

    // 5. Configuração SSL Permissiva
    private fun getUnsafeOkHttpClientBuilder(): OkHttpClient.Builder {
        try {
            val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            })

            val sslContext = SSLContext.getInstance("SSL")
            sslContext.init(null, trustAllCerts, SecureRandom())
            
            return OkHttpClient.Builder()
                .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
                .hostnameVerifier { _, _ -> true }
        } catch (e: Exception) {
            return OkHttpClient.Builder()
        }
    }

    /** Retrofit / player_api / painel — não usar no ExoPlayer. */
    val okHttpClient: OkHttpClient = getUnsafeOkHttpClientBuilder()
        .dispatcher(apiDispatcher)
        .connectionPool(apiConnectionPool)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .protocols(listOf(Protocol.HTTP_1_1))
        .addInterceptor(headerInterceptor)
        .addInterceptor(apiRetryInterceptor)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    /** ExoPlayer / segmentos HLS — sem retry com sleep; dispatcher próprio. */
    val streamingOkHttpClient: OkHttpClient = getUnsafeOkHttpClientBuilder()
        .dispatcher(streamingDispatcher)
        .connectionPool(streamingConnectionPool)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .protocols(listOf(Protocol.HTTP_1_1))
        .addInterceptor(headerInterceptor)
        .build()

    private fun showToast(msg: String) {
        mainHandler.post { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun normalizeBaseUrl(baseUrl: String): HttpUrl? {
        val trimmed = baseUrl.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "http://$trimmed"
        return (if (withScheme.endsWith("/")) withScheme else "$withScheme/").toHttpUrlOrNull()
    }

    fun getXtreamApi(baseUrl: String): XtreamApiService {
        val sanitizedUrl = normalizeBaseUrl(baseUrl)?.toString() ?: "http://127.0.0.1/"
        return Retrofit.Builder()
            .baseUrl(sanitizedUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(XtreamApiService::class.java)
    }

    fun getPanelApi(baseUrl: String): PanelApiService {
        val sanitizedUrl = normalizeBaseUrl(baseUrl)?.toString() ?: "http://127.0.0.1/"
        return Retrofit.Builder()
            .baseUrl(sanitizedUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(PanelApiService::class.java)
    }
}
