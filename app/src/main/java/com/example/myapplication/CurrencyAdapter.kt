package com.example.myapplication

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load

class CurrencyAdapter : ListAdapter<CurrencyInfo, CurrencyAdapter.VH>(DIFF) {

    companion object {
        private val NEUTRAL_COLOR = Color.parseColor("#9AA0A6")

        private val DIFF = object : DiffUtil.ItemCallback<CurrencyInfo>() {
            override fun areItemsTheSame(oldItem: CurrencyInfo, newItem: CurrencyInfo) =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: CurrencyInfo, newItem: CurrencyInfo) =
                oldItem == newItem
        }
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val symbol: TextView = view.findViewById(R.id.symbolText)
        val name: TextView = view.findViewById(R.id.nameText)
        val coinIcon: ImageView = view.findViewById(R.id.coinIcon)
        val change: TextView = view.findViewById(R.id.changePercentText)
        val usdtPrice: TextView = view.findViewById(R.id.usdtPriceText)
        val irtPrice: TextView = view.findViewById(R.id.irtPriceText)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_currency, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        holder.symbol.text = item.symbol
        holder.name.text = item.representationName
        holder.usdtPrice.text = "${item.usdtPriceText} $"
        holder.irtPrice.text = "${item.irtPriceText} تومان"

        val sign = if (item.changePercent > 0) "+" else ""
        holder.change.text = "$sign${item.changePercentText}%"
        holder.change.setTextColor(item.changeColor ?: NEUTRAL_COLOR)

        if (holder.coinIcon.tag != item.iconUrl) {
            holder.coinIcon.tag = item.iconUrl
            holder.coinIcon.load(item.iconUrl)
        }
    }
}
