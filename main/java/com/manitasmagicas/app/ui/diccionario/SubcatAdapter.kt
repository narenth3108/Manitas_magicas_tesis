package com.manitasmagicas.app.ui.diccionario

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.ItemSubcatTileBinding

class SubcatAdapter(
    private val items: List<SubCategoria>,
    private val onClick: (SubCategoria) -> Unit
) : RecyclerView.Adapter<SubcatAdapter.VH>() {

    inner class VH(val binding: ItemSubcatTileBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemSubcatTileBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val primeraPalabra = item.palabras.first()

        holder.binding.icono.text = DiccionarioRepo.icono(primeraPalabra, item.esLetras)
        holder.binding.etiqueta.text = item.etiqueta

        val fondo = if (item.colorClave == "coral") R.drawable.bg_card_coral else R.drawable.bg_card_sky
        val colorTexto = if (item.colorClave == "coral") R.color.coral_dark else R.color.sky_dark
        holder.binding.root.setBackgroundResource(fondo)
        holder.binding.etiqueta.setTextColor(
            androidx.core.content.ContextCompat.getColor(holder.itemView.context, colorTexto)
        )

        holder.binding.root.setOnClickListener { onClick(item) }
    }
}
