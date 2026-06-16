package com.xuidev.unitvpro

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class ChannelAdapter(
    private var channels: List<LiveStream>,
    private val onChannelClick: (LiveStream) -> Unit,
    private val onFavoriteToggle: ((LiveStream) -> Unit)? = null
) : RecyclerView.Adapter<ChannelAdapter.ChannelViewHolder>() {

    class ChannelViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivLogo: ImageView = view.findViewById(R.id.iv_channel_logo)
        val tvNumber: TextView = view.findViewById(R.id.tv_channel_number)
        val tvName: TextView = view.findViewById(R.id.tv_channel_name)
        val ivFavorite: ImageView = view.findViewById(R.id.iv_favorite)
    }

    override fun onCreateViewHolder(parent: ViewGroup, view: Int): ChannelViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false)
        return ChannelViewHolder(view)
    }

    override fun onBindViewHolder(holder: ChannelViewHolder, position: Int) {
        val channel = channels[position]
        holder.tvNumber.text = (position + 1).toString()
        holder.tvName.text = channel.name

        Glide.with(holder.itemView.context)
            .load(channel.streamIcon)
            .placeholder(android.R.drawable.ic_menu_report_image)
            .into(holder.ivLogo)

        val isFav = FavoriteManager.isFavorite(holder.itemView.context, channel.streamId)
        holder.ivFavorite.setImageResource(
            if (isFav) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off
        )

        holder.ivFavorite.setOnClickListener {
            FavoriteManager.toggleFavorite(holder.itemView.context, channel.streamId)
            notifyItemChanged(position)
            onFavoriteToggle?.invoke(channel)
        }

        holder.itemView.setOnClickListener {
            onChannelClick(channel)
        }
        
        holder.itemView.setOnFocusChangeListener { v, hasFocus ->
            if (hasFocus) {
                v.setBackgroundResource(R.drawable.bg_category_active)
            } else {
                v.setBackgroundResource(0)
            }
        }
    }

    fun updateList(newList: List<LiveStream>) {
        this.channels = newList
        notifyDataSetChanged()
    }

    override fun getItemCount() = channels.size
}
