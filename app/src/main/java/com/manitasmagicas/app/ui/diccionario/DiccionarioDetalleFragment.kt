package com.manitasmagicas.app.ui.diccionario

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentDiccionarioDetalleBinding
import com.manitasmagicas.app.ui.db.SenaVideoEntity
import com.manitasmagicas.app.ui.sesion.SesionViewModel
import kotlinx.coroutines.launch

/**
 * Detalle de una palabra: muestra el dibujo y, si la palabra ya tiene su video de seña
 * registrado en la base de datos, lo reproduce DENTRO de la misma tarjeta.
 *  - El video se ve UNA vez al abrir la palabra y se queda quieto al terminar (con el ▶ encima):
 *    no se repite solo. Para verlo otra vez: botón "Repetir seña" (o tocar el video).
 *  - Tocar el video mientras se reproduce: pausa / reanuda.
 *  - Si la palabra todavía no tiene video, se ve el dibujo y "próximamente".
 */
class DiccionarioDetalleFragment : Fragment() {

    private var _binding: FragmentDiccionarioDetalleBinding? = null
    private val binding get() = _binding!!
    private val sesionViewModel: SesionViewModel by activityViewModels()

    // true cuando esta palabra tiene un video cargado en la tarjeta
    private var videoActivo = false

    // true cuando el video llegó al final (se queda quieto esperando que el niño pulse "Repetir")
    private var terminado = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDiccionarioDetalleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val subcatId = requireArguments().getString("subcatId")!!
        val palabra = requireArguments().getString("palabra")!!
        val subcat = DiccionarioRepo.subcategoria(subcatId)!!

        binding.cajaSena.setBackgroundResource(
            if (subcat.colorClave == "coral") R.drawable.bg_card_coral else R.drawable.bg_card_sky
        )
        binding.iconoGrande.text = DiccionarioRepo.icono(palabra, subcat.esLetras)
        binding.textoPalabra.text = palabra
        binding.btnAtras.setOnClickListener { findNavController().popBackStack() }

        binding.btnRepetir.setOnClickListener { repetirSena() }
        binding.videoSena.setOnClickListener { alternarPausa() }

        // Consulta en la base de datos si ya existe el video de esta seña
        viewLifecycleOwner.lifecycleScope.launch {
            val sena = sesionViewModel.buscarSenaVideo(palabra)
            if (sena != null) mostrarVideo(sena)
        }

        // Se registra como "aprendida" apenas el niño ve el detalle de la seña
        sesionViewModel.marcarPalabraVista(palabra)
    }

    private fun mostrarVideo(sena: SenaVideoEntity) {
        val ctx = requireContext()
        // El video vive en res/raw; archivoVideo es su nombre sin extensión
        val resId = resources.getIdentifier(sena.archivoVideo, "raw", ctx.packageName)
        if (resId == 0) {
            Toast.makeText(ctx, "No se encontró el video \"${sena.archivoVideo}\" en res/raw", Toast.LENGTH_LONG).show()
            return
        }

        // Agranda la caja para que el video se vea bien. Los videos son 10:9 (un poco más anchos
        // que altos, para que no se corten los brazos al hacer la seña). La caja tiene 8 dp de
        // relleno por lado: el alto se calcula sobre el área interior para que el video
        // llene la caja sin franjas. En pantallas angostas se reduce para no salirse de la tarjeta.
        val d = resources.displayMetrics.density
        val relleno = 16 * d                                   // 8 dp a cada lado
        val disponible = resources.displayMetrics.widthPixels - (2 * (18 + 24) * d)   // margen + relleno de la tarjeta
        val ancho = minOf(300 * d, disponible)
        binding.cajaSena.layoutParams = binding.cajaSena.layoutParams.apply {
            width = ancho.toInt()
            height = ((ancho - relleno) * 0.9f + relleno).toInt()
        }
        binding.iconoGrande.visibility = View.GONE
        binding.videoSena.visibility = View.VISIBLE

        binding.videoSena.setVideoURI(Uri.parse("android.resource://${ctx.packageName}/$resId"))
        binding.videoSena.setOnPreparedListener { reproductor ->
            reproductor.isLooping = false   // NO se repite sola: se repite con el botón "Repetir seña"
            terminado = false
            _binding?.videoSena?.start()
            _binding?.indicadorPausa?.visibility = View.GONE
        }
        binding.videoSena.setOnCompletionListener {
            // Termina y se queda en el último cuadro; el ▶ le avisa al niño que puede repetirla
            terminado = true
            _binding?.indicadorPausa?.visibility = View.VISIBLE
        }
        videoActivo = true

        binding.textoVideoEstado.text = getString(R.string.diccionario_toca_pausar)
        binding.avisoPrueba.visibility =
            if (sena.estadoValidacion == "prueba_tecnica") View.VISIBLE else View.GONE
    }

    private fun repetirSena() {
        if (!videoActivo) {
            Toast.makeText(requireContext(), "🔜 El video de esta seña todavía no está grabado", Toast.LENGTH_SHORT).show()
            return
        }
        terminado = false
        binding.videoSena.seekTo(0)
        binding.videoSena.start()
        binding.indicadorPausa.visibility = View.GONE
    }

    private fun alternarPausa() {
        if (!videoActivo) return
        if (terminado) {          // ya terminó: tocarlo la vuelve a mostrar desde el principio
            repetirSena()
            return
        }
        if (binding.videoSena.isPlaying) {
            binding.videoSena.pause()
            binding.indicadorPausa.visibility = View.VISIBLE
        } else {
            binding.videoSena.start()
            binding.indicadorPausa.visibility = View.GONE
        }
    }

    override fun onPause() {
        super.onPause()
        if (videoActivo) {
            _binding?.videoSena?.pause()
            _binding?.indicadorPausa?.visibility = View.VISIBLE
        }
    }

    override fun onDestroyView() {
        if (videoActivo) _binding?.videoSena?.stopPlayback()
        videoActivo = false
        super.onDestroyView()
        _binding = null
    }
}
