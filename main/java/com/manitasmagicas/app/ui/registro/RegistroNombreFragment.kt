package com.manitasmagicas.app.ui.registro

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentRegistroNombreBinding

class RegistroNombreFragment : Fragment() {

    private var _binding: FragmentRegistroNombreBinding? = null
    private val binding get() = _binding!!
    private val registroViewModel: RegistroViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRegistroNombreBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.inputNombre.setText(registroViewModel.nombre)

        binding.btnAtras.setOnClickListener { findNavController().popBackStack() }

        binding.inputNombre.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                actualizarBoton(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnSiguiente.setOnClickListener {
            registroViewModel.nombre = binding.inputNombre.text.toString().trim()
            findNavController().navigate(R.id.action_nombre_to_avatar)
        }
    }

    private fun actualizarBoton(texto: String) {
        val habilitado = texto.trim().isNotEmpty()
        binding.btnSiguiente.isEnabled = habilitado
        binding.btnSiguiente.setBackgroundResource(
            if (habilitado) R.drawable.bg_button_pill else R.drawable.bg_button_disabled
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
