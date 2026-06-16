package com.xuidev.unitvpro

import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Query

interface TmdbApiService {
    @GET("movie/now_playing")
    fun getNowPlaying(
        @Query("api_key") apiKey: String,
        @Query("language") language: String = "pt-BR",
        @Query("page") page: Int = 1
    ): Call<TmdbResponse>
}

data class TmdbResponse(
    val results: List<TmdbMovie>
)

data class TmdbMovie(
    val title: String,
    val backdrop_path: String?,
    val poster_path: String?,
    val overview: String?
)
