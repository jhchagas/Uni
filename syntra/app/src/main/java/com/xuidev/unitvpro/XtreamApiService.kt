package com.xuidev.unitvpro

import retrofit2.Call
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

interface XtreamApiService {
    @GET("player_api.php")
    fun login(
        @Query("username") user: String,
        @Query("password") pass: String
    ): Call<LoginResponse>

    // --- Versões Suspend (Para carregamento sequencial) ---
    @GET("player_api.php")
    suspend fun getLiveCategoriesSuspend(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_live_categories"
    ): Response<List<Category>>

    @GET("player_api.php")
    suspend fun getVodCategoriesSuspend(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_vod_categories"
    ): Response<List<Category>>

    @GET("player_api.php")
    suspend fun getSeriesCategoriesSuspend(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_series_categories"
    ): Response<List<Category>>

    @GET("player_api.php")
    suspend fun getLiveStreamsSuspend(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_live_streams",
        @Query("category_id") categoryId: String? = null
    ): Response<List<LiveStream>>

    @GET("player_api.php")
    suspend fun getVodStreamsSuspend(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_vod_streams",
        @Query("category_id") categoryId: String? = null
    ): Response<List<VodStream>>

    @GET("player_api.php")
    suspend fun getSeriesSuspend(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_series",
        @Query("category_id") categoryId: String? = null
    ): Response<List<SeriesStream>>

    // --- Versões Call (Para compatibilidade com callbacks e outros componentes) ---
    @GET("player_api.php")
    fun getLiveCategories(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_live_categories"
    ): Call<List<Category>>

    @GET("player_api.php")
    fun getVodCategories(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_vod_categories"
    ): Call<List<Category>>

    @GET("player_api.php")
    fun getSeriesCategories(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_series_categories"
    ): Call<List<Category>>

    @GET("player_api.php")
    fun getLiveStreams(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_live_streams",
        @Query("category_id") categoryId: String? = null
    ): Call<List<LiveStream>>

    @GET("player_api.php")
    fun getVodStreams(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_vod_streams",
        @Query("category_id") categoryId: String? = null
    ): Call<List<VodStream>>

    @GET("player_api.php")
    fun getSeries(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_series",
        @Query("category_id") categoryId: String? = null
    ): Call<List<SeriesStream>>

    @GET("player_api.php")
    fun getShortEpg(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("stream_id") streamId: Int,
        @Query("action") action: String = "get_short_epg"
    ): Call<ShortEpgResponse>

    @GET("player_api.php")
    fun getVodInfo(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_vod_info",
        @Query("vod_id") vodId: Int
    ): Call<VodInfoResponse>

    @GET("player_api.php")
    fun getSeriesInfo(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_series_info",
        @Query("series_id") seriesId: Int
    ): Call<SeriesInfoResponse>
}
