package com.manitasmagicas.app.ui.voz

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.ItemPalabraRowBinding
import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo

class ResultadoVozAdapter(
    private val items: List<ResultadoVoz>,
    private val onClick: (ResultadoVoz) -> Unit
) : RecyclerView.Adapter<ResultadoVozAdapter.VH>() {

    inner class VH(val binding: ItemPalabraRowBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPalabraRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.binding.badge.text = DiccionarioRepo.icono(item.palabra, item.subcat.esLetras)
        holder.binding.badge.setBackgroundResource(
            if (item.subcat.colorClave == "coral") R.drawable.bg_card_coral else R.drawable.bg_card_sky
        )
        holder.binding.textoPalabra.text = item.palabra
        holder.binding.root.setOnClickListener { onClick(item) }
    }
}
