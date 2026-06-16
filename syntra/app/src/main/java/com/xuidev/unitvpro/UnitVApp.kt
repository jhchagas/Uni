package com.xuidev.unitvpro

import android.app.Application

class UnitVApp : Application() {

    lateinit var dnsManager: DnsManager
    lateinit var networkManager: NetworkManager
    lateinit var repository: DataRepository

    override fun onCreate() {
        super.onCreate()
        instance = this
        
        dnsManager = DnsManager(this)
        networkManager = NetworkManager(this, dnsManager)
        repository = DataRepository(networkManager, dnsManager)
    }

    companion object {
        lateinit var instance: UnitVApp
            private set
    }
}
