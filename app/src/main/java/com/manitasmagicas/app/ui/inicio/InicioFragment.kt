package com.manitasmagicas.app.ui.inicio

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentInicioBinding
import com.manitasmagicas.app.ui.diccionario.VideosSenas
import com.manitasmagicas.app.ui.practica.Desbloqueo
import com.manitasmagicas.app.ui.practica.Etapa
import com.manitasmagicas.app.ui.db.PerfilEntity
import com.manitasmagicas.app.ui.db.nombreCompleto
import com.manitasmagicas.app.ui.registro.RegistroViewModel
import com.manitasmagicas.app.ui.sesion.SesionViewModel

class InicioFragment : Fragment() {

    private var _binding: FragmentInicioBinding? = null
    private val binding get() = _binding!!
    private val sesionViewModel: SesionViewModel by activityViewModels()
    private val registroViewModel: RegistroViewModel by activityViewModels()

    private var perfilActual: PerfilEntity? = null
    private var todosLosPerfiles: List<PerfilEntity> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInicioBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        sesionViewModel.perfilActivo.observe(viewLifecycleOwner) { perfil ->
            perfilActual = perfil
            if (perfil != null) {
                binding.saludo.text = getString(R.string.perfil_hola, perfil.nombre)
                PanelPerfiles.ponerAvatar(requireContext(), perfil.avatar, binding.avatarBadge, binding.avatarFoto)
                binding.avatarContenedor.visibility = View.VISIBLE
            } else {
                binding.saludo.text = "¡Hola! 👋"
                binding.avatarContenedor.visibility = View.GONE
            }
        }
        sesionViewModel.perfiles.observe(viewLifecycleOwner) { lista -> todosLosPerfiles = lista }

        // Al tocar el personaje: panel para editar el perfil, cambiar de usuario o crear otro
        binding.avatarContenedor.setOnClickListener { abrirPanelPerfil() }

        // Tarjeta de señas aprendidas: cuánto lleva, la meta que sigue y un botón directo a los juegos
        val totalSenas = VideosSenas.ARCHIVOS.size
        sesionViewModel.palabrasAprendidas.observe(viewLifecycleOwner) { cantidad ->
            binding.textoEstadistica.text = if (cantidad == 1) "1 seña aprendida" else "$cantidad señas aprendidas"
            binding.textoEstadisticaDetalle.text = MotivacionSenas.detalle(cantidad, totalSenas)
            binding.textoPorcentaje.text = "${MotivacionSenas.porcentaje(cantidad, totalSenas)}%"
            binding.barraSenas.progress = MotivacionSenas.porcentaje(cantidad, totalSenas)
            binding.textoMeta.text = MotivacionSenas.meta(cantidad, totalSenas)
        }

        // El botón lleva directo al próximo reto de los juegos
        var proximoReto: Etapa? = null
        sesionViewModel.progresoJuegos.observe(viewLifecycleOwner) { lista ->
            val porEtapa = HashMap<Etapa, Int>()
            for (fila in lista) {
                val etapa = runCatching { Etapa.de(fila.juegoId, fila.dificultad) }.getOrNull() ?: continue
                porEtapa[etapa] = fila.estrellas
            }
            proximoReto = Desbloqueo.siguienteReto { porEtapa[it] ?: 0 }
            val reto = proximoReto
            binding.btnSeguirJugando.text = if (reto == null) {
                "🏆 ¡Lo tienes todo! Juega otra vez"
            } else if (porEtapa.isEmpty()) {
                "🎮 ¡A jugar y aprender más!"
            } else {
                "▶ Seguir jugando: ${reto.juego.titulo} · ${reto.dificultad.etiqueta}"
            }
        }
        binding.btnSeguirJugando.setOnClickListener {
            val reto = proximoReto
            if (reto == null) {
                findNavController().navigate(R.id.practicaFragment)
            } else {
                findNavController().navigate(
                    R.id.juegoFragment,
                    bundleOf("juegoId" to reto.juego.id, "dificultad" to reto.dificultad.nivel)
                )
            }
        }

        binding.cardDiccionario.setOnClickListener {
            findNavController().navigate(R.id.diccionarioSubcatsFragment)
        }
        binding.cardPractica.setOnClickListener {
            findNavController().navigate(R.id.practicaFragment)
        }
        binding.cardVoz.setOnClickListener {
            findNavController().navigate(R.id.vozFragment)
        }
        binding.cardGesto.setOnClickListener {
            findNavController().navigate(R.id.gestoFragment)
        }
    }

    private fun abrirPanelPerfil() {
        val activo = perfilActual ?: return
        PanelPerfiles.mostrar(
            requireContext(), activo, todosLosPerfiles,
            alEditar = {
                registroViewModel.prepararEdicion(activo)
                findNavController().navigate(R.id.registroNombreFragment)
            },
            alCambiar = { otro -> sesionViewModel.cambiarPerfil(otro.id) },
            alCrear = {
                registroViewModel.reiniciar()
                findNavController().navigate(R.id.registroWhoFragment)
            },
            alEliminar = { perfil -> confirmarEliminar(perfil) }
        )
    }

    /** Pide confirmación antes de eliminar un perfil (se borra con todo su avance). */
    private fun confirmarEliminar(perfil: PerfilEntity) {
        val nombre = perfil.nombreCompleto()
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.perfil_eliminar_titulo)
            .setMessage(getString(R.string.perfil_eliminar_mensaje, nombre))
            .setNegativeButton(R.string.perfil_eliminar_no, null)
            .setPositiveButton(R.string.perfil_eliminar_si) { _, _ ->
                val contexto = requireContext().applicationContext
                sesionViewModel.eliminarPerfil(perfil) { quedan ->
                    Toast.makeText(contexto, contexto.getString(R.string.perfil_eliminado, nombre), Toast.LENGTH_SHORT).show()
                    // Si ya no queda nadie, se vuelve a la bienvenida para registrar a un niño
                    if (quedan == 0 && _binding != null) {
                        findNavController().navigate(R.id.action_inicio_to_bienvenida)
                    }
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
