package com.manitasmagicas.app.ui.bienvenida

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentBienvenidaBinding
import com.manitasmagicas.app.ui.db.AppDatabase
import kotlinx.coroutines.launch

/**
 * Primera pantalla de la app.
 *
 * Si en el celular ya hay un perfil guardado (alguien ya se registró), no se muestra la bienvenida:
 * se entra directo a Inicio con el nombre, el personaje y todo el avance de ese niño o niña
 * (señas aprendidas y estrellas de los juegos), que están guardados en la base de datos del celular.
 * Solo la primera vez se pasa por la bienvenida y el registro.
 */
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

        // Mientras se revisa si ya hay un perfil guardado, la pantalla queda oculta (para que no "parpadee")
        view.visibility = View.INVISIBLE
        val contexto = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val perfil = AppDatabase.obtener(contexto).perfilDao().obtenerPerfilActivoSync()
            if (_binding == null) return@launch
            val nav = findNavController()
            if (perfil != null && nav.currentDestination?.id == R.id.bienvenidaFragment) {
                nav.navigate(R.id.action_bienvenida_to_inicio)   // sesión guardada: directo a Inicio
            } else {
                view.visibility = View.VISIBLE                    // primera vez: bienvenida y registro
            }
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
