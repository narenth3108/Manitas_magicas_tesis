package com.manitasmagicas.app.ui.diccionario

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentDiccionarioPalabrasBinding

class DiccionarioPalabrasFragment : Fragment() {

    private var _binding: FragmentDiccionarioPalabrasBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDiccionarioPalabrasBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val subcatId = requireArguments().getString("subcatId")!!
        val subcat = DiccionarioRepo.subcategoria(subcatId)!!

        binding.titulo.text = subcat.etiqueta
        binding.btnAtras.setOnClickListener { findNavController().popBackStack() }

        binding.listaPalabras.layoutManager = LinearLayoutManager(requireContext())
        binding.listaPalabras.adapter = PalabraAdapter(subcat.palabras, subcat.esLetras, subcat.colorClave) { palabra ->
            findNavController().navigate(
                R.id.action_palabras_to_detalle,
                bundleOf("subcatId" to subcat.id, "palabra" to palabra)
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
