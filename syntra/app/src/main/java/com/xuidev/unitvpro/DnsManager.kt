package com.xuidev.unitvpro

import android.content.Context
import android.util.Log

class DnsManager(context: Context) {
    private val prefs = context.getSharedPreferences("DNS_PREFS", Context.MODE_PRIVATE)
    private var dnsList: List<String> = emptyList()
    private var currentDns: String? = null

    init {
        val savedDns = prefs.getString("CURRENT_DNS", null)
        currentDns = savedDns
    }

    fun setDnsList(list: List<String>) {
        this.dnsList = list
        if (currentDns == null || !dnsList.contains(currentDns)) {
            currentDns = dnsList.firstOrNull()
            saveCurrentDns()
        }
    }

    fun getCurrentDns(): String? {
        return currentDns
    }
    
    fun getDnsCount(): Int = dnsList.size

    fun fallback(): Boolean {
        if (dnsList.size <= 1) return false
        
        val currentIndex = dnsList.indexOf(currentDns)
        val nextIndex = (currentIndex + 1) % dnsList.size
        
        currentDns = dnsList[nextIndex]
        saveCurrentDns()
        Log.d("DnsManager", "Fallback to DNS: $currentDns")
        return true
    }

    private fun saveCurrentDns() {
        prefs.edit().putString("CURRENT_DNS", currentDns).apply()
    }
    
    fun clear() {
        currentDns = null
        prefs.edit().remove("CURRENT_DNS").apply()
    }
}
