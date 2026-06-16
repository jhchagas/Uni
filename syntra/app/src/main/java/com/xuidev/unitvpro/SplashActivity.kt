package com.xuidev.unitvpro

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide

class SplashActivity : AppCompatActivity() {
    
    private val repository = UnitVApp.instance.repository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        displayAppVersion()
        applyDynamicBranding() 
        fetchPanelConfig()

        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }, 4000)
    }

    private fun displayAppVersion() {
        try {
            val pInfo = packageManager.getPackageInfo(packageName, 0)
            val version = pInfo.versionName
            findViewById<TextView>(R.id.tv_version).text = "Versão: $version"
        } catch (e: PackageManager.NameNotFoundException) {
            e.printStackTrace()
        }
    }

    private fun fetchPanelConfig() {
        repository.getPanelConfig { config ->
            if (config != null) {
                DataHolder.appLogoUrl = if (config.app_logo.isNullOrEmpty()) null else config.app_logo
                DataHolder.appBackgroundUrl = if (config.app_background.isNullOrEmpty()) null else config.app_background
                
                runOnUiThread {
                    applyDynamicBranding()
                }
            }
        }
    }

    private fun applyDynamicBranding() {
        val ivBg = findViewById<ImageView>(R.id.splash_bg)
        val ivLogo = findViewById<ImageView>(R.id.splash_logo)

        val bgUrl = DataHolder.appBackgroundUrl
        if (!bgUrl.isNullOrEmpty()) {
            Glide.with(this).load(bgUrl).centerCrop().into(ivBg)
        } else {
            ivBg.setImageResource(R.drawable.bg_main)
        }

        val logoUrl = DataHolder.appLogoUrl
        if (!logoUrl.isNullOrEmpty()) {
            ivLogo.visibility = View.VISIBLE
            Glide.with(this).load(logoUrl).into(ivLogo)
        } else {
            ivLogo.visibility = View.VISIBLE
            ivLogo.setImageResource(R.drawable.uni_logo)
        }
    }
}
