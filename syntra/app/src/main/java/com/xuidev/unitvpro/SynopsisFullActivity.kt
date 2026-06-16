package com.xuidev.unitvpro

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class SynopsisFullActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_synopsis_full)

        val title = intent.getStringExtra("TITLE") ?: ""
        val synopsis = intent.getStringExtra("SYNOPSIS") ?: ""
        val meta = intent.getStringExtra("META") ?: ""

        findViewById<TextView>(R.id.tv_full_title).text = title
        findViewById<TextView>(R.id.tv_full_meta).text = meta
        findViewById<TextView>(R.id.tv_full_synopsis).text = synopsis

        findViewById<TextView>(R.id.btn_back_synopsis).setOnClickListener {
            finish()
        }
    }
}