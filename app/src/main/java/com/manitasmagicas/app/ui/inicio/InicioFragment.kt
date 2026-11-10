package com.manitasmagicas.app.ui.inicio

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentInicioBinding
import com.manitasmagicas.app.ui.diccionario.VideosSenas
import com.manitasmagicas.app.ui.practica.Desbloqueo
import com.manitasmagicas.app.ui.practica.Etapa
import com.manitasmagicas.app.ui.registro.FotoPerfil
import com.manitasmagicas.app.ui.sesion.SesionViewModel

class InicioFragment : Fragment() {

    private var _binding: FragmentInicioBinding? = null
    private val binding get() = _binding!!
    private val sesionViewModel: SesionViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInicioBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        sesionViewModel.perfilActivo.observe(viewLifecycleOwner) { perfil ->
            if (perfil != null) {
                binding.saludo.text = "¡Hola, ${perfil.nombre}! 👋"
                val foto = FotoPerfil.cargar(requireContext(), perfil.avatar)
                if (foto != null) {
                    binding.avatarFoto.setImageDrawable(foto)
                    binding.avatarFoto.visibility = View.VISIBLE
                    binding.avatarBadge.visibility = View.GONE
                } else {
                    binding.avatarBadge.text = if (FotoPerfil.esFoto(perfil.avatar)) "🙂" else perfil.avatar
                    binding.avatarBadge.visibility = View.VISIBLE
                    binding.avatarFoto.visibility = View.GONE
                }
                binding.avatarContenedor.visibility = View.VISIBLE
            } else {
                binding.saludo.text = "¡Hola! 👋"
                binding.avatarContenedor.visibility = View.GONE
            }
        }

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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
