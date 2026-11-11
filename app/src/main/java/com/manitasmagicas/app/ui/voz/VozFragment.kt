package com.manitasmagicas.app.ui.voz

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentVozBinding
import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo
import com.manitasmagicas.app.ui.practica.VideoSena

/**
 * Voz a seña: el niño habla, el reconocedor de voz de Android convierte el sonido en texto,
 * BuscadorPalabras busca esas palabras en el diccionario y **el video de la seña se reproduce
 * aquí mismo**, en la tarjeta de arriba.
 *  - Una palabra: su video se repite en bucle.
 *  - Varias palabras ("un perro y un gato"): los videos van uno detrás de otro, en el orden en que se
 *    dijeron, y la secuencia se repite. Cada palabra tiene su ficha; tocarla reproduce esa seña.
 *  - Tocar el video lo pausa / reanuda. "Ver más de esta seña" abre el detalle del Diccionario.
 *
 * Si hay ruido o el reconocedor queda poco seguro ([CalidadAudio]), se le pide al niño que repita:
 * «Repite, no se escuchó muy bien».
 *
 * Nota: el reconocedor de voz de Android normalmente necesita internet
 * (sin internet solo funciona si el celular tiene descargado el paquete de voz en español).
 */
class VozFragment : Fragment() {

    private var _binding: FragmentVozBinding? = null
    private val binding get() = _binding!!

    private var reconocedor: SpeechRecognizer? = null
    private var escuchando = false

    private lateinit var videoSena: VideoSena
    private var resultados: List<ResultadoVoz> = emptyList()
    private var indice = 0
    private var ficha = 0          // sube cada vez que cambia lo que se reproduce: así los avisos viejos se ignoran
    private var enPausa = false    // el niño pausó el video tocándolo
    private val calidad = CalidadAudio()

    private val pedirPermiso =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
            if (concedido) empezarAEscuchar()
            else mostrarEstado("Necesito el permiso del micrófono para poder escucharte 🎤")
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVozBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        videoSena = VideoSena(requireContext())
        binding.tarjetaVideo.addView(
            videoSena, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        videoSena.visibility = View.INVISIBLE
        ajustarTamanoTarjeta()
        videoSena.setOnClickListener { alternarPausa() }
        binding.btnVerDetalle.setOnClickListener {
            resultados.getOrNull(indice)?.let { abrirDetalle(it) }
        }
        binding.btnMicro.setOnClickListener { alPresionarMicro() }
        mostrarAyuda("🎤", "Di una palabra y aquí aparece su seña")
    }

    /** La tarjeta del video respeta la proporción 10:9 de los videos y no se pone enorme en pantallas grandes. */
    private fun ajustarTamanoTarjeta() {
        val relleno = dp(8)
        val ancho = minOf(resources.displayMetrics.widthPixels - dp(36), dp(330))
        val lp = LinearLayout.LayoutParams(ancho, ((ancho - 2 * relleno) * 0.9f).toInt() + 2 * relleno)
        lp.gravity = android.view.Gravity.CENTER_HORIZONTAL
        binding.tarjetaVideo.layoutParams = lp
    }

    private fun dp(valor: Int): Int = (valor * resources.displayMetrics.density + 0.5f).toInt()

    private fun alPresionarMicro() {
        if (escuchando) {
            reconocedor?.stopListening()   // termina de escuchar y entrega lo que alcanzó a oír
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(requireContext())) {
            mostrarEstado("Este celular no tiene reconocimiento de voz disponible 😕")
            return
        }
        val permiso = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
        if (permiso == PackageManager.PERMISSION_GRANTED) empezarAEscuchar()
        else pedirPermiso.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun empezarAEscuchar() {
        if (reconocedor == null) {
            reconocedor = SpeechRecognizer.createSpeechRecognizer(requireContext()).apply {
                setRecognitionListener(escucha)
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        limpiarResultados()
        calidad.reiniciar()
        mostrarAyuda("👂", "Escuchando…")
        ponerModoEscuchando(true)
        reconocedor?.startListening(intent)
    }

    private val escucha = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            if (_binding == null) return
            ponerModoEscuchando(false)
            val candidatos = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
            val confianzas = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
            mostrarResultados(candidatos, calidad.dudoso(confianzas))
        }

        override fun onError(error: Int) {
            if (_binding == null) return
            ponerModoEscuchando(false)
            val conRuido = calidad.hayRuido() &&
                (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
            if (conRuido) {
                avisarRuido()
                return
            }
            mostrarAyuda("🤔", "Intenta otra vez")
            mostrarEstado(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "No te entendí. ¡Intenta otra vez! 😊"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No escuché nada. Toca el micrófono y habla."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    SpeechRecognizer.ERROR_SERVER -> "Sin internet: el reconocimiento de voz de este celular lo necesita 📶"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Falta el permiso del micrófono."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Estoy ocupado, intenta en un momento."
                    else -> "Algo salió mal (código $error). Intenta otra vez."
                }
            )
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() { calidad.empezoAHablar() }
        override fun onRmsChanged(rmsdB: Float) { calidad.nivel(rmsdB) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    /** @param dudoso hubo ruido o el reconocedor quedó poco seguro ([CalidadAudio]) */
    private fun mostrarResultados(candidatos: List<String>, dudoso: Boolean) {
        val busqueda = BuscadorPalabras.buscarConFrase(candidatos)
        val encontrados = busqueda.resultados
        val escuchado = busqueda.frase

        // «Escuché: …» muestra la frase de la que salieron las palabras (no otra opción del reconocedor)
        // y no se muestra si dice lo mismo que la palabra («uno» → 1), para que no se vea repetido.
        if (escuchado != null && !BuscadorPalabras.esLaMismaPalabra(escuchado, encontrados)) {
            binding.textoEscuchado.text = "Escuché: “$escuchado”"
            binding.textoEscuchado.visibility = View.VISIBLE
        }

        if (encontrados.isEmpty()) {
            if (dudoso) {
                avisarRuido()
            } else {
                mostrarAyuda("🤔", "No encontré esa palabra")
                mostrarEstado("No encontré esa palabra en el diccionario. ¡Prueba con otra! 😊")
            }
            return
        }

        resultados = encontrados
        if (dudoso) {
            mostrarEstado("🔊 No se escuchó muy bien. Si no es la seña que querías, repite más cerca del celular", aviso = true)
        } else {
            mostrarEstado(
                if (encontrados.size == 1) "¡Esta es la seña! 👏 Toca el video para pausarlo"
                else "¡Mira las ${encontrados.size} señas, una tras otra! 👏"
            )
        }
        armarFichas()
        reproducir(0)
    }

    /** Hubo ruido y no se entendió: se pide repetir. */
    private fun avisarRuido() {
        mostrarAyuda("🔊", "Repite, no se escuchó muy bien")
        mostrarEstado("Repite, no se escuchó muy bien 🔊 Habla más cerca del celular o busca un lugar con menos ruido", aviso = true)
    }

    /** Una ficha por palabra encontrada (solo si fueron varias). */
    private fun armarFichas() {
        binding.filaPalabras.removeAllViews()
        resultados.forEachIndexed { i, resultado ->
            val ficha = TextView(requireContext()).apply {
                text = etiqueta(resultado)
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                isClickable = true
                isFocusable = true
                setOnClickListener { reproducir(i) }
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = dp(8)
            binding.filaPalabras.addView(ficha, lp)
        }
        binding.scrollPalabras.visibility = if (resultados.size > 1) View.VISIBLE else View.GONE
    }

    private fun marcarFicha() {
        for (i in 0 until binding.filaPalabras.childCount) {
            val ficha = binding.filaPalabras.getChildAt(i) as TextView
            val activa = i == indice
            ficha.setBackgroundResource(if (activa) R.drawable.bg_button_pill else R.drawable.bg_card_white)
            ficha.setTextColor(
                ContextCompat.getColor(requireContext(), if (activa) android.R.color.white else R.color.ink)
            )
        }
    }

    private fun icono(resultado: ResultadoVoz): String = DiccionarioRepo.icono(resultado.palabra, resultado.subcat.esLetras)

    /**
     * Texto de la ficha y del título: ícono + palabra ("🐶 Perro"). En números y letras el ícono
     * es el mismo texto, así que se muestra una sola vez ("1" y no "1 1", que se leía como "11").
     */
    private fun etiqueta(resultado: ResultadoVoz): String {
        val ic = icono(resultado)
        return if (ic == resultado.palabra) resultado.palabra else "$ic ${resultado.palabra}"
    }

    /** Reproduce la seña número [i] de lo que se dijo, aquí mismo en la tarjeta. */
    private fun reproducir(i: Int) {
        if (_binding == null || resultados.isEmpty()) return
        indice = i.coerceIn(0, resultados.size - 1)
        val actual = resultados[indice]
        val miFicha = ++ficha
        val varias = resultados.size > 1
        enPausa = false

        binding.textoPalabra.text = etiqueta(actual)
        binding.textoPalabra.visibility = View.VISIBLE
        binding.btnVerDetalle.visibility = View.VISIBLE
        marcarFicha()

        videoSena.visibility = View.VISIBLE
        val hayVideo = videoSena.cargar(actual.palabra, enBucle = !varias) {
            if (miFicha == ficha) pasarALaSiguiente()
        }
        if (hayVideo) {
            binding.ayuda.visibility = View.GONE
        } else {
            // Una palabra sin video: se ve su dibujo y, si hay más, se sigue con la que viene
            videoSena.visibility = View.INVISIBLE
            mostrarAyuda(icono(actual), "Esta seña todavía no tiene video")
            if (varias) pasarALaSiguiente()
        }
    }

    /** Pasa a la siguiente seña; después de la última espera un momento y vuelve a empezar. */
    private fun pasarALaSiguiente() {
        val miFicha = ficha
        val ultima = indice >= resultados.size - 1
        val siguiente = if (ultima) 0 else indice + 1
        binding.root.postDelayed({
            if (_binding != null && miFicha == ficha) reproducir(siguiente)
        }, if (ultima) 1400L else 250L)
    }

    private fun alternarPausa() {
        if (resultados.isEmpty() || videoSena.visibility != View.VISIBLE) return
        enPausa = !videoSena.alternar()
    }

    private fun abrirDetalle(resultado: ResultadoVoz) {
        findNavController().navigate(
            R.id.diccionarioDetalleFragment,
            bundleOf("subcatId" to resultado.subcat.id, "palabra" to resultado.palabra)
        )
    }

    /** El mensaje grande de la tarjeta cuando no hay video que mostrar (esperando, escuchando, sin resultado…). */
    private fun mostrarAyuda(emoji: String, texto: String) {
        binding.ayudaEmoji.text = emoji
        binding.ayudaTexto.text = texto
        binding.ayuda.visibility = View.VISIBLE
    }

    private fun ponerModoEscuchando(activo: Boolean) {
        escuchando = activo
        binding.btnMicro.setBackgroundResource(if (activo) R.drawable.bg_mic_activo else R.drawable.bg_mic_button)
        if (activo) mostrarEstado("Escuchando… ¡habla ahora! 👂")
    }

    /** @param aviso se pinta en coral para que se note (ruido, no se escuchó bien) */
    private fun mostrarEstado(texto: String, aviso: Boolean = false) {
        binding.textoEstado.text = texto
        binding.textoEstado.setTextColor(
            ContextCompat.getColor(requireContext(), if (aviso) R.color.coral_dark else R.color.ink)
        )
    }

    /** Antes de escuchar de nuevo: se detiene el video anterior y se borra lo que se mostraba. */
    private fun limpiarResultados() {
        ficha++                      // cancela cualquier "siguiente seña" que estuviera programada
        resultados = emptyList()
        videoSena.liberar()
        videoSena.visibility = View.INVISIBLE
        binding.textoPalabra.visibility = View.GONE
        binding.scrollPalabras.visibility = View.GONE
        binding.btnVerDetalle.visibility = View.GONE
        binding.filaPalabras.removeAllViews()
        binding.textoEscuchado.visibility = View.GONE
    }

    override fun onPause() {
        super.onPause()
        if (_binding != null) videoSena.pausar()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null && resultados.isNotEmpty() && !enPausa) videoSena.reanudar()
    }

    override fun onStop() {
        super.onStop()
        reconocedor?.cancel()
        if (_binding != null) ponerModoEscuchando(false)
    }

    override fun onDestroyView() {
        reconocedor?.destroy()
        reconocedor = null
        ficha++
        videoSena.liberar()
        super.onDestroyView()
        _binding = null
    }
}
