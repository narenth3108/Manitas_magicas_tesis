package com.manitasmagicas.app.ui.diccionario

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.ItemPalabraRowBinding

class PalabraAdapter(
    private val palabras: List<String>,
    private val esLetras: Boolean,
    private val colorClave: String,
    private val onClick: (String) -> Unit
) : RecyclerView.Adapter<PalabraAdapter.VH>() {

    inner class VH(val binding: ItemPalabraRowBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPalabraRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun getItemCount(): Int = palabras.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val palabra = palabras[position]
        holder.binding.badge.text = DiccionarioRepo.icono(palabra, esLetras)
        holder.binding.textoPalabra.text = palabra

        val fondoBadge = if (colorClave == "coral") R.drawable.bg_card_coral else R.drawable.bg_card_sky
        holder.binding.badge.setBackgroundResource(fondoBadge)

        holder.binding.root.setOnClickListener { onClick(palabra) }
    }
}
