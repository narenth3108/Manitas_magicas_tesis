package com.manitasmagicas.app.ui.practica

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentPracticaBinding
import com.manitasmagicas.app.ui.diccionario.VideosSenas
import com.manitasmagicas.app.ui.sesion.SesionViewModel

/**
 * Práctica y memoria: el mapa de niveles. Muestra los 5 juegos con sus 3 dificultades y las estrellas
 * que lleva el niño (guardadas en la base de datos). Al tocar una dificultad abierta se entra al juego.
 */
class PracticaFragment : Fragment() {

    private var _binding: FragmentPracticaBinding? = null
    private val binding get() = _binding!!
    private val sesionViewModel: SesionViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPracticaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        sesionViewModel.progresoJuegos.observe(viewLifecycleOwner) { lista ->
            val porEtapa = HashMap<Etapa, Int>()
            for (fila in lista) {
                val etapa = runCatching { Etapa.de(fila.juegoId, fila.dificultad) }.getOrNull() ?: continue
                porEtapa[etapa] = fila.estrellas
            }
            val estrellasDe: (Etapa) -> Int = { porEtapa[it] ?: 0 }

            val total = Desbloqueo.totalEstrellas(estrellasDe)
            binding.barraEstrellas.max = Desbloqueo.ESTRELLAS_POSIBLES
            binding.barraEstrellas.progress = total
            binding.textoEstrellasTotal.text = "⭐ $total de ${Desbloqueo.ESTRELLAS_POSIBLES}"

            MapaJuegos.dibujar(binding.listaJuegos, estrellasDe) { etapa, abierta ->
                if (abierta) {
                    findNavController().navigate(
                        R.id.action_practica_to_juego,
                        bundleOf("juegoId" to etapa.juego.id, "dificultad" to etapa.dificultad.nivel)
                    )
                } else {
                    Toast.makeText(requireContext(), Desbloqueo.pista(etapa), Toast.LENGTH_SHORT).show()
                }
            }
        }

        sesionViewModel.palabrasAprendidas.observe(viewLifecycleOwner) { cantidad ->
            binding.textoSenas.text = "✋ $cantidad de ${VideosSenas.ARCHIVOS.size} señas aprendidas · ¡cada juego te enseña más!"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
