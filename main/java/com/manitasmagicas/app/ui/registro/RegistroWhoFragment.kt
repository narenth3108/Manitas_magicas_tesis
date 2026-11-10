package com.manitasmagicas.app.ui.registro

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentRegistroWhoBinding

class RegistroWhoFragment : Fragment() {

    private var _binding: FragmentRegistroWhoBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRegistroWhoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tarjetaNino.setOnClickListener {
            findNavController().navigate(R.id.action_who_to_nombre)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
