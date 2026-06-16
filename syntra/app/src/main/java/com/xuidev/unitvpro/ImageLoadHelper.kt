package com.xuidev.unitvpro

import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy

object ImageLoadHelper {
    fun loadPoster(view: ImageView, url: String?) {
        Glide.with(view.context)
            .load(url?.takeIf { it.isNotBlank() })
            .placeholder(android.R.drawable.ic_menu_gallery)
            .error(android.R.drawable.ic_menu_report_image)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .centerCrop()
            .into(view)
    }
}
