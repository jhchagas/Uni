package com.xuidev.unitvpro

object DataHolder {
    var liveCategories: List<Category> = emptyList()
    var liveStreams: List<LiveStream> = emptyList()
    var vodCategories: List<Category> = emptyList()
    var allMovies: List<VodStream> = emptyList()
    var seriesCategories: List<Category> = emptyList()
    var allSeries: List<SeriesStream> = emptyList()
    
    var isDataLoaded = false

    // App Customization from Panel
    var appLogoUrl: String? = null
    var appBackgroundUrl: String? = null
    var globalMessage: String? = null
    
    var supportWhatsapp: String? = null
    var eventsUrl: String? = null
    var newsBannerUrl: String? = null

    /** Listas Xtream + flag de preload; usar ao encerrar sessão ou trocar conta. */
    fun clearStreamingData() {
        liveCategories = emptyList()
        liveStreams = emptyList()
        vodCategories = emptyList()
        allMovies = emptyList()
        seriesCategories = emptyList()
        allSeries = emptyList()
        isDataLoaded = false
    }
}
