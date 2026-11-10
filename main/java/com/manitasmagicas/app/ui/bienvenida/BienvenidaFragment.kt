package com.manitasmagicas.app.ui.bienvenida

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentBienvenidaBinding

class BienvenidaFragment : Fragment() {

    private var _binding: FragmentBienvenidaBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBienvenidaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnInfo.setOnClickListener { mostrarInfo() }
        binding.logoCard.setOnClickListener { mostrarInfo() }

        binding.btnEmpezar.setOnClickListener {
            findNavController().navigate(R.id.action_bienvenida_to_registroWho)
        }
    }

    private fun mostrarInfo() {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.bienvenida_info_titulo))
            .setMessage(getString(R.string.bienvenida_info_texto))
            .setPositiveButton("Entendido", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
