package com.manitasmagicas.app.ui.diccionario

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentDiccionarioSubcatsBinding

class DiccionarioSubcatsFragment : Fragment() {

    private var _binding: FragmentDiccionarioSubcatsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDiccionarioSubcatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.listaSubcats.layoutManager = GridLayoutManager(requireContext(), 3)
        binding.listaSubcats.adapter = SubcatAdapter(DiccionarioRepo.TODAS) { subcat ->
            findNavController().navigate(
                R.id.action_subcats_to_palabras,
                bundleOf("subcatId" to subcat.id)
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
