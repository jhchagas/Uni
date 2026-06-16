package com.xuidev.unitvpro

import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Query

interface PanelApiService {
    @GET("api.php")
    fun getConfig(
        @Query("action") action: String = "get_config"
    ): Call<ConfigResponse>

    @GET("api.php")
    fun checkMac(
        @Query("action") action: String = "check_mac",
        @Query("mac") mac: String
    ): Call<MacResponse>

    @GET("api.php")
    fun resolveProviderCode(
        @Query("action") action: String = "get_dns_by_code",
        @Query("code") code: String,
        @Query("mac") mac: String? = null,
        @Query("username") username: String? = null,
        @Query("password") password: String? = null
    ): Call<ProviderCodeResponse>
}

data class ConfigResponse(
    val dns: List<String>?,
    val status: String,
    val app_logo: String?,
    val app_background: String?,
    val message_global: String?,
    val support_whatsapp: String?,
    val events_url: String?,
    val news_banner_url: String?
)

data class MacResponse(
    val active: Boolean,
    val message: String?,
    val username: String?,
    val password: String?,
    val dns: String?
)


data class ProviderCodeResponse(
    val success: Boolean? = null,
    val active: Boolean? = null,
    val status: String? = null,
    val message: String? = null,
    val dns: String? = null,
    val dns_url: String? = null,
    val url: String? = null
)
