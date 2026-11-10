package com.manitasmagicas.app.ui.gesto

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentGestoBinding
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Seña a texto.
 *
 *   cámara (CameraX)  →  MediaPipe Hand Landmarker (21 puntos de la mano)
 *                     →  CaracteristicasMano (63 números)  →  TensorFlow Lite (¿qué seña es?)
 *                     →  SuavizadoPredicciones (estabiliza)  →  texto en pantalla
 *
 * Cuando el niño mantiene una seña quieta ~1 segundo, se "escribe" en la frase de abajo.
 *
 * Dos modos, cada uno con su propio modelo (assets/gesto/letras y assets/gesto/numeros):
 *  - 🔤 Letras: 22 letras del alfabeto manual que se hacen con la mano quieta.
 *  - 🔢 Números: del 0 al 10.
 * Separarlos evita confundir señas que tienen casi la misma forma de mano (por ejemplo 2 y V, 0 y O).
 *
 * Mantener presionado el título abre el modo de recolección (para grabar ejemplos con la experta).
 *
 * Los modelos se entrenaron con los videos de las señas de la app (ver entrenamiento_gesto/README.md);
 * mientras no estén validados con otras personas, la pantalla muestra la etiqueta «🧪 Sin validar».
 */
class GestoFragment : Fragment() {

    private var _binding: FragmentGestoBinding? = null
    private val binding get() = _binding!!

    private val manejador = Handler(Looper.getMainLooper())

    // Piezas del pipeline
    private var detector: DetectorManos? = null
    @Volatile private var clasificador: ClasificadorSenas? = null
    private val suavizado = SuavizadoPredicciones()
    private var ejecutor: ExecutorService? = null
    private var proveedorCamara: ProcessCameraProvider? = null

    @Volatile private var usarFrontal = true
    @Volatile private var vistaEsqueleto: SkeletonOverlayView? = null
    private var iniciando = false
    private var camaraActiva = false
    private var yaPidioPermiso = false

    // Frase que va armando el niño
    private val tokens = mutableListOf<String>()

    /** Qué reconoce la cámara. Cada modo tiene su propio modelo en assets. */
    private enum class Modo(val carpeta: String) {
        LETRAS(ClasificadorSenas.CARPETA_LETRAS),
        NUMEROS(ClasificadorSenas.CARPETA_NUMEROS)
    }
    private var modo = Modo.LETRAS

    // Modo recolección
    private lateinit var recolector: RecolectorMuestras
    @Volatile private var grabando = false
    @Volatile private var etiquetaGrabando = ""
    @Volatile private var pendientes = 0
    @Volatile private var grabadasAhora = 0
    private var ultimaMuestraMs = 0L

    private val pedirPermiso =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
            yaPidioPermiso = true
            if (concedido) arrancar() else mostrarSinPermiso()
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGestoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        vistaEsqueleto = binding.overlayMano
        ejecutor = Executors.newSingleThreadExecutor()
        recolector = RecolectorMuestras(File(requireContext().filesDir, "muestras/muestras_lsc.csv"))

        binding.btnVoltear.setOnClickListener { voltearCamara() }
        binding.btnModoLetras.setOnClickListener { cambiarModo(Modo.LETRAS) }
        binding.btnModoNumeros.setOnClickListener { cambiarModo(Modo.NUMEROS) }
        pintarModo()
        binding.btnBorrar.setOnClickListener {
            if (tokens.isNotEmpty()) tokens.removeAt(tokens.size - 1)
            mostrarFrase()
        }
        binding.btnLimpiar.setOnClickListener {
            tokens.clear()
            mostrarFrase()
        }
        binding.tituloGesto.setOnLongClickListener {
            abrirRecolector(true)
            true
        }
        configurarRecolector()
        mostrarFrase()
        cargarClasificador()
        mostrarCargando()
    }

    override fun onResume() {
        super.onResume()
        if (_binding == null || camaraActiva || iniciando) return
        if (tienePermiso()) arrancar() else mostrarSinPermiso()
    }

    override fun onPause() {
        super.onPause()
        detenerGrabacion()
        suavizado.reiniciar()
    }

    // ───────────────────────── Permiso y arranque ─────────────────────────

    private fun tienePermiso() = ContextCompat.checkSelfPermission(
        requireContext(), Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    private fun mostrarSinPermiso() {
        val b = _binding ?: return
        val bloqueadoParaSiempre = yaPidioPermiso &&
            !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        b.panelEstado.visibility = View.VISIBLE
        b.btnPermiso.visibility = View.VISIBLE
        if (bloqueadoParaSiempre) {
            b.textoProblema.setText(R.string.gesto_permiso_ajustes_texto)
            b.btnPermiso.setText(R.string.gesto_permiso_ajustes_boton)
            b.btnPermiso.setOnClickListener {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", requireContext().packageName, null)
                    }
                )
            }
        } else {
            b.textoProblema.setText(R.string.gesto_permiso_texto)
            b.btnPermiso.setText(R.string.gesto_permiso_boton)
            b.btnPermiso.setOnClickListener { pedirPermiso.launch(Manifest.permission.CAMERA) }
        }
    }

    private fun mostrarCargando() {
        val b = _binding ?: return
        b.panelEstado.visibility = View.VISIBLE
        b.btnPermiso.visibility = View.GONE
        b.textoProblema.setText(R.string.gesto_cargando)
    }

    private fun mostrarProblema(mensaje: String) {
        val b = _binding ?: return
        b.panelEstado.visibility = View.VISIBLE
        b.btnPermiso.visibility = View.GONE
        b.textoProblema.text = mensaje
        iniciando = false
    }

    /** Ya hay permiso: se crea el detector de manos (en otro hilo, tarda un poquito) y luego se abre la cámara. */
    private fun arrancar() {
        if (iniciando || camaraActiva) return
        val exec = ejecutor ?: return
        iniciando = true
        mostrarCargando()
        if (detector != null) {          // ya existe de un intento anterior: solo falta abrir la cámara
            abrirCamara()
            return
        }
        val contexto = requireContext().applicationContext
        exec.execute {
            try {
                val nuevo = DetectorManos(contexto, ::alRecibirMano, ::alErrorDetector)
                manejador.post {
                    if (_binding == null) {
                        nuevo.cerrar()
                    } else {
                        detector = nuevo
                        abrirCamara()
                    }
                }
            } catch (t: Throwable) {
                // Throwable (no solo Exception): si la librería nativa no carga, Java lanza un Error
                manejador.post { mostrarProblema(textoDelError(t)) }
            }
        }
    }

    /** Dice la causa REAL del fallo (antes todo se mostraba como "falta el modelo"). */
    private fun textoDelError(t: Throwable): String {
        val detalle = t.message ?: t.javaClass.simpleName
        val titulo = when {
            t is UnsatisfiedLinkError || detalle.contains("dlopen", ignoreCase = true) ->
                getString(R.string.gesto_error_libreria, Build.SUPPORTED_ABIS.joinToString(", "))
            detalle.contains("hand_landmarker", ignoreCase = true) || detalle.contains("asset", ignoreCase = true) ->
                getString(R.string.gesto_falta_modelo_manos)
            else -> getString(R.string.gesto_error_detector)
        }
        return "$titulo\n\n($detalle)"
    }

    private fun cargarClasificador() {
        val b = _binding ?: return
        b.chipPrueba.visibility = View.GONE
        b.textoAyuda.visibility = View.GONE
        try {
            val c = ClasificadorSenas.cargar(requireContext(), modo.carpeta)
            clasificador = c
            b.textoReconocido.setText(R.string.gesto_muestra_mano)
            b.textoReconocido.textSize = 26f
            b.textoConfianza.text = ""
            if (!c.esModeloValidado) {
                b.chipPrueba.setText(
                    if (c.info.estado == "prueba_tecnica") R.string.gesto_chip_prueba else R.string.gesto_chip_sin_validar
                )
                b.chipPrueba.visibility = View.VISIBLE
                if (c.info.descripcion.isNotEmpty()) {
                    b.textoAyuda.text = c.info.descripcion
                    b.textoAyuda.visibility = View.VISIBLE
                }
            }
        } catch (e: Exception) {
            clasificador = null
            b.textoReconocido.text = getString(R.string.gesto_sin_clasificador, modo.carpeta)
            b.textoReconocido.textSize = 14f
            b.textoConfianza.text = e.message ?: ""
        }
    }

    /** Cambia entre Letras y Números: se cierra el modelo anterior y se abre el del nuevo modo. */
    private fun cambiarModo(nuevo: Modo) {
        if (nuevo == modo) return
        modo = nuevo
        pintarModo()
        val anterior = clasificador
        clasificador = null              // el hilo de MediaPipe deja de usarlo desde ya
        anterior?.cerrar()               // si justo lo estaba usando, cerrar() espera a que termine
        suavizado.reiniciar()
        _binding?.barraMantener?.progress = 0
        cargarClasificador()
    }

    private fun pintarModo() {
        val b = _binding ?: return
        val blanco = ContextCompat.getColor(requireContext(), android.R.color.white)
        val violeta = ContextCompat.getColor(requireContext(), R.color.violet_dark)
        for ((vista, m) in listOf(b.btnModoLetras to Modo.LETRAS, b.btnModoNumeros to Modo.NUMEROS)) {
            val activo = m == modo
            vista.setBackgroundResource(if (activo) R.drawable.bg_button_pill else R.drawable.bg_pill_suave)
            vista.setTextColor(if (activo) blanco else violeta)
            vista.isSelected = activo
        }
    }

    // ───────────────────────── Cámara ─────────────────────────

    private fun abrirCamara() {
        val futuro = ProcessCameraProvider.getInstance(requireContext())
        futuro.addListener({
            if (_binding == null) return@addListener
            try {
                proveedorCamara = futuro.get()
                vincularCamara()
            } catch (e: Exception) {
                mostrarProblema(getString(R.string.gesto_error_camara) + "\n\n(${e.message})")
            }
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    private fun vincularCamara() {
        val proveedor = proveedorCamara ?: return
        val b = _binding ?: return
        val exec = ejecutor ?: return

        // Vista previa y análisis con la misma proporción (4:3) para que el esqueleto coincida
        val resolucion = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()

        val vista = Preview.Builder()
            .setResolutionSelector(resolucion)
            .build()
            .also { it.setSurfaceProvider(b.vistaCamara.surfaceProvider) }

        val analisis = ImageAnalysis.Builder()
            .setResolutionSelector(resolucion)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
            .also { it.setAnalyzer(exec, ::analizarCuadro) }

        var selector = if (usarFrontal) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        // Si el celular no tiene la cámara pedida, se usa la otra
        val hayCamara = try { proveedor.hasCamera(selector) } catch (e: Exception) { false }
        if (!hayCamara) {
            usarFrontal = !usarFrontal
            selector = if (usarFrontal) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        }

        try {
            proveedor.unbindAll()
            proveedor.bindToLifecycle(viewLifecycleOwner, selector, vista, analisis)
            camaraActiva = true
            iniciando = false
            b.panelEstado.visibility = View.GONE
        } catch (e: Exception) {
            camaraActiva = false
            mostrarProblema(getString(R.string.gesto_error_camara) + "\n\n(${e.message})")
        }
    }

    private fun voltearCamara() {
        if (!camaraActiva) return
        usarFrontal = !usarFrontal
        suavizado.reiniciar()
        vistaEsqueleto?.mostrar(null)
        vincularCamara()
    }

    /** Se ejecuta en el hilo de la cámara, un cuadro a la vez. */
    private fun analizarCuadro(imagen: ImageProxy) {
        val det = detector
        if (det == null) {
            imagen.close()
            return
        }
        try {
            val bitmap = Bitmap.createBitmap(imagen.width, imagen.height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(imagen.planes[0].buffer)

            // Se endereza la imagen (el sensor suele estar girado) y, con la cámara frontal,
            // se pone en espejo para que coincida con lo que se ve en la vista previa.
            val matriz = Matrix().apply {
                postRotate(imagen.imageInfo.rotationDegrees.toFloat())
                if (usarFrontal) postScale(-1f, 1f, imagen.width / 2f, imagen.height / 2f)
            }
            val enderezado = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matriz, true)
            det.detectar(enderezado, SystemClock.uptimeMillis())
        } catch (e: Exception) {
            // un cuadro malo no debe tumbar la app: se ignora y sigue con el siguiente
        } finally {
            imagen.close()
        }
    }

    // ───────────────────────── Resultado de MediaPipe ─────────────────────────

    /** Llega en un hilo de MediaPipe (no en el principal). mano == null: no hay mano en el cuadro. */
    private fun alRecibirMano(mano: DetectorManos.ResultadoMano?) {
        val ahora = SystemClock.uptimeMillis()
        vistaEsqueleto?.mostrar(mano)

        val caracteristicas = mano?.let { CaracteristicasMano.extraer(it.x, it.y, it.z, it.ancho, it.alto) }

        if (grabando && caracteristicas != null) registrarMuestra(caracteristicas, ahora)

        val c = clasificador ?: return
        val probabilidades = caracteristicas?.let { c.clasificar(it) }
        val estado = suavizado.actualizar(probabilidades, ahora)
        val hayMano = mano != null
        val medible = caracteristicas != null
        manejador.post { mostrarEstado(c, hayMano, medible, estado) }
    }

    private fun alErrorDetector(mensaje: String) {
        manejador.post {
            if (_binding != null) Toast.makeText(requireContext(), "MediaPipe: $mensaje", Toast.LENGTH_SHORT).show()
        }
    }

    private fun mostrarEstado(
        c: ClasificadorSenas, hayMano: Boolean, medible: Boolean, e: SuavizadoPredicciones.Estado
    ) {
        val b = _binding ?: return
        val activo = ContextCompat.getColor(requireContext(), R.color.ink)
        val suave = ContextCompat.getColor(requireContext(), R.color.ink_soft)
        when {
            !hayMano -> {
                b.textoReconocido.setText(R.string.gesto_muestra_mano)
                b.textoReconocido.setTextColor(suave)
                b.textoConfianza.text = ""
                b.barraMantener.progress = 0
            }
            !medible -> {
                b.textoReconocido.setText(R.string.gesto_acerca_mano)
                b.textoReconocido.setTextColor(suave)
                b.textoConfianza.text = ""
                b.barraMantener.progress = 0
            }
            e.indice < 0 || e.indice >= c.etiquetas.size -> {
                b.textoReconocido.setText(R.string.gesto_no_seguro)
                b.textoReconocido.setTextColor(suave)
                b.textoConfianza.text = ""
                b.barraMantener.progress = 0
            }
            else -> {
                b.textoReconocido.text = c.etiquetas[e.indice].textoPantalla
                b.textoReconocido.setTextColor(activo)
                b.textoConfianza.text = getString(R.string.gesto_confianza, (e.confianza * 100).toInt())
                b.barraMantener.progress = (e.progreso * 100).toInt()
            }
        }
        if (e.confirmada in c.etiquetas.indices) {
            tokens.add(c.etiquetas[e.confirmada].textoFrase)
            mostrarFrase()
        }
    }

    /** Letras y números sueltos se pegan (H-O-L-A → "HOLA"); las palabras se separan con espacio. */
    private fun mostrarFrase() {
        val b = _binding ?: return
        if (tokens.isEmpty()) {
            b.textoFrase.setText(R.string.gesto_frase_vacia)
            b.textoFrase.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_soft))
            b.textoFrase.textSize = 14f
            return
        }
        val sb = StringBuilder()
        for ((i, t) in tokens.withIndex()) {
            if (i > 0 && !(t.length == 1 && tokens[i - 1].length == 1)) sb.append(' ')
            sb.append(t)
        }
        b.textoFrase.text = sb.toString()
        b.textoFrase.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink))
        b.textoFrase.textSize = 20f
    }

    // ───────────────────────── Modo recolección ─────────────────────────

    private fun configurarRecolector() {
        binding.btnGrabar.setOnClickListener {
            if (grabando) {
                detenerGrabacion()
                actualizarConteo()
                return@setOnClickListener
            }
            val etiqueta = binding.etEtiqueta.text.toString().trim()
            if (etiqueta.isEmpty()) {
                Toast.makeText(requireContext(), "Escribe primero de qué seña es", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            etiquetaGrabando = etiqueta
            pendientes = MUESTRAS_POR_TOMA
            grabadasAhora = 0
            ultimaMuestraMs = 0L
            grabando = true
            binding.btnGrabar.text = "⏹ Detener ($MUESTRAS_POR_TOMA)"
            binding.textoConteo.text = "Haz la seña de “$etiqueta” frente a la cámara…"
        }
        binding.btnCompartir.setOnClickListener { compartirMuestras() }
        binding.btnBorrarMuestras.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("¿Borrar todas las muestras?")
                .setMessage("Se borra el archivo de muestras de este celular. No se puede deshacer.")
                .setPositiveButton("Borrar") { _, _ ->
                    recolector.borrarTodo()
                    actualizarConteo()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
        binding.btnCerrarRecolector.setOnClickListener { abrirRecolector(false) }
    }

    private fun abrirRecolector(abrir: Boolean) {
        val b = _binding ?: return
        b.panelRecolector.visibility = if (abrir) View.VISIBLE else View.GONE
        b.bloqueTraduccion.visibility = if (abrir) View.GONE else View.VISIBLE
        if (abrir) actualizarConteo() else detenerGrabacion()
    }

    /** Hilo de MediaPipe: guarda ~10 muestras por segundo mientras se graba. */
    private fun registrarMuestra(caracteristicas: FloatArray, ahora: Long) {
        if (ahora - ultimaMuestraMs < INTERVALO_MUESTRAS_MS) return
        ultimaMuestraMs = ahora
        try {
            recolector.agregar(etiquetaGrabando, caracteristicas)
        } catch (e: Exception) {
            grabando = false
            manejador.post {
                if (_binding != null) {
                    Toast.makeText(requireContext(), "No se pudo guardar la muestra: ${e.message}", Toast.LENGTH_LONG).show()
                    binding.btnGrabar.text = "⏺ Grabar"
                }
            }
            return
        }
        grabadasAhora++
        pendientes--
        val quedan = pendientes
        if (quedan <= 0) {
            grabando = false
            manejador.post { terminoLaToma() }
        } else {
            manejador.post {
                _binding?.btnGrabar?.text = "⏹ Detener ($quedan)"
                _binding?.textoConteo?.text = "Grabando “$etiquetaGrabando”… $grabadasAhora de $MUESTRAS_POR_TOMA"
            }
        }
    }

    private fun terminoLaToma() {
        val b = _binding ?: return
        b.btnGrabar.text = "⏺ Grabar"
        actualizarConteo()
        Toast.makeText(requireContext(), "✅ Listo: $grabadasAhora muestras de “$etiquetaGrabando”", Toast.LENGTH_SHORT).show()
    }

    private fun detenerGrabacion() {
        grabando = false
        _binding?.btnGrabar?.text = "⏺ Grabar"
    }

    private fun actualizarConteo() {
        val b = _binding ?: return
        val cuenta = recolector.contar()
        b.textoConteo.text = if (cuenta.isEmpty()) {
            "Todavía no hay muestras guardadas."
        } else {
            "Muestras guardadas: " + cuenta.entries.joinToString(" · ") { "${it.key} (${it.value})" }
        }
    }

    private fun compartirMuestras() {
        if (!recolector.hayMuestras()) {
            Toast.makeText(requireContext(), "Todavía no hay muestras para enviar", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(
                requireContext(), "${requireContext().packageName}.fileprovider", recolector.ruta
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Enviar muestras"))
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "No se pudo compartir: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ───────────────────────── Limpieza ─────────────────────────

    override fun onDestroyView() {
        grabando = false
        vistaEsqueleto = null
        manejador.removeCallbacksAndMessages(null)
        proveedorCamara?.unbindAll()      // 1) deja de llegar video
        proveedorCamara = null
        ejecutor?.shutdown()              // 2) se apaga el hilo de la cámara
        ejecutor = null
        detector?.cerrar()                // 3) se liberan MediaPipe y TensorFlow Lite
        detector = null
        clasificador?.cerrar()
        clasificador = null
        camaraActiva = false
        iniciando = false
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val MUESTRAS_POR_TOMA = 100
        private const val INTERVALO_MUESTRAS_MS = 100L
    }
}
