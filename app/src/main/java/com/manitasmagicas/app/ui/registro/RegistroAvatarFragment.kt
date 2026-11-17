package com.manitasmagicas.app.ui.registro

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentRegistroAvatarBinding
import com.manitasmagicas.app.ui.sesion.SesionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Elegir el personaje: 6 dibujos o una foto propia (se escoge de la galería; no hace falta ningún permiso).
 * Al guardar se crea el usuario nuevo o, si se está editando (RegistroViewModel.editandoId), se actualiza
 * el perfil sin tocar su avance. Luego se vuelve a Inicio.
 */
class RegistroAvatarFragment : Fragment() {

    private var _binding: FragmentRegistroAvatarBinding? = null
    private val binding get() = _binding!!

    private val registroViewModel: RegistroViewModel by activityViewModels()
    private val sesionViewModel: SesionViewModel by activityViewModels()

    private lateinit var avatares: List<TextView>

    // Abre la galería. Se registra aquí (antes de que la pantalla aparezca), como pide Android.
    private val elegirFoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && _binding != null) guardarFoto(uri)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRegistroAvatarBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        avatares = listOf(
            binding.avatar0, binding.avatar1, binding.avatar2,
            binding.avatar3, binding.avatar4, binding.avatar5
        )

        binding.btnAtras.setOnClickListener { findNavController().popBackStack() }

        if (registroViewModel.editando) {
            binding.tituloAvatar.setText(R.string.registro_avatar_editar_titulo)
            binding.btnGuardar.setText(R.string.registro_guardar_cambios)
        }

        avatares.forEach { avatarView ->
            avatarView.setOnClickListener {
                registroViewModel.avatarSeleccionado = avatarView.text.toString()
                actualizarSeleccion()
            }
        }

        // La foto: si ya subió una y no está elegida, se elige; si ya está elegida (o no hay), se abre la galería.
        binding.avatarFoto.setOnClickListener {
            val pendiente = registroViewModel.fotoPendiente
            if (pendiente != null && registroViewModel.avatarSeleccionado != pendiente) {
                registroViewModel.avatarSeleccionado = pendiente
                actualizarSeleccion()
            } else {
                elegirFoto.launch("image/*")
            }
        }

        binding.btnGuardar.setOnClickListener {
            val nombre = registroViewModel.nombre
            val apellido = registroViewModel.apellido
            val avatar = registroViewModel.avatarSeleccionado ?: return@setOnClickListener
            val contexto = requireContext()
            // Si había subido una foto pero se quedó con otro personaje, se borra la foto que sobra
            val pendiente = registroViewModel.fotoPendiente
            val original = registroViewModel.fotoOriginal
            if (pendiente != null && pendiente != avatar && pendiente != original) {
                FotoPerfil.borrar(contexto, pendiente)
            }
            // Al editar: si cambió la foto que ya tenía por otro personaje, la foto vieja ya no sirve
            if (original != null && original != avatar) FotoPerfil.borrar(contexto, original)

            val editandoId = registroViewModel.editandoId
            if (editandoId != null) {
                sesionViewModel.editarPerfil(editandoId, nombre, apellido, avatar)
            } else {
                sesionViewModel.crearPerfil(nombre, apellido, avatar)
            }
            registroViewModel.reiniciar()

            // Si se llegó desde Inicio (crear otro usuario o editar), se vuelve allá;
            // si es el primer registro (desde la bienvenida), se abre Inicio
            val nav = findNavController()
            if (!nav.popBackStack(R.id.inicioFragment, false)) {
                nav.navigate(R.id.action_avatar_to_inicio)
            }
        }

        actualizarSeleccion()
    }

    private fun guardarFoto(uri: Uri) {
        val contexto = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val avatar = withContext(Dispatchers.IO) { FotoPerfil.guardar(contexto, uri) }
            if (_binding == null) return@launch
            if (avatar == null) {
                Toast.makeText(contexto, R.string.registro_foto_error, Toast.LENGTH_LONG).show()
                return@launch
            }
            // La foto anterior subida en esta pantalla ya no sirve (la del perfil que se edita se conserva
            // hasta guardar, por si se arrepiente)
            registroViewModel.fotoPendiente
                ?.takeIf { it != registroViewModel.fotoOriginal }
                ?.let { FotoPerfil.borrar(contexto, it) }
            registroViewModel.fotoPendiente = avatar
            registroViewModel.avatarSeleccionado = avatar
            actualizarSeleccion()
        }
    }

    private fun actualizarSeleccion() {
        val elegido = registroViewModel.avatarSeleccionado
        avatares.forEach { avatarView ->
            val estaElegido = avatarView.text.toString() == elegido
            avatarView.setBackgroundResource(
                if (estaElegido) R.drawable.bg_avatar_seleccionado else R.drawable.bg_avatar_normal
            )
        }

        // La casilla de la foto
        val pendiente = registroViewModel.fotoPendiente
        val fotoElegida = pendiente != null && elegido == pendiente
        val foto = if (pendiente != null) FotoPerfil.cargar(requireContext(), pendiente) else null
        if (foto != null) {
            binding.fotoVista.setImageDrawable(foto)
            binding.fotoVista.visibility = View.VISIBLE
            binding.textoFoto.setText(R.string.registro_foto_cambiar)
        } else {
            binding.fotoVista.visibility = View.GONE
            binding.textoFoto.setText(R.string.registro_foto_subir)
        }
        binding.avatarFoto.setBackgroundResource(
            if (fotoElegida) R.drawable.bg_avatar_seleccionado else R.drawable.bg_avatar_normal
        )

        val habilitado = elegido != null
        binding.btnGuardar.isEnabled = habilitado
        binding.btnGuardar.setBackgroundResource(
            if (habilitado) R.drawable.bg_button_pill else R.drawable.bg_button_disabled
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
