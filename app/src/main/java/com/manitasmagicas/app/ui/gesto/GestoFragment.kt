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
import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo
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
 * Tres modos, cada uno con su propio modelo de TensorFlow Lite (assets/gesto/letras, numeros y palabras):
 *  - 🔤 Letras: 22 letras del alfabeto manual que se hacen con la mano quieta.
 *  - 🔢 Números: del 0 al 10.
 *  - 🗣️ Palabras: las palabras del diccionario. Estas señas llevan movimiento, pueden usar las dos
 *    manos y se hacen en un lugar del cuerpo, así que el modelo mira la SEÑA COMPLETA:
 *
 *      cámara → MediaPipe (las dos manos) + MediaPipe Face Detector (la cara, como referencia)
 *             → CaracteristicasSecuencia (138 números por cuadro) → SegmentadorSenas (desde que
 *               aparecen las manos hasta que se bajan) → 32 cuadros → TensorFlow Lite → palabra
 *
 * Separar letras y números evita confundir señas que tienen casi la misma forma de mano (2 y V, 0 y O).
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
    @Volatile private var detectorCara: DetectorCara? = null     // solo para el modo Palabras
    private var creandoDetectorCara = false
    private var errorDetectorCara: String? = null
    @Volatile private var clasificador: ClasificadorSenas? = null
    private val suavizado = SuavizadoPredicciones()
    private val segmentador = SegmentadorSenas()
    private var mostrandoPalabra = false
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
    private enum class Modo(val carpeta: String, val tamanoEntrada: Int) {
        LETRAS(ClasificadorSenas.CARPETA_LETRAS, CaracteristicasMano.TAMANO),
        NUMEROS(ClasificadorSenas.CARPETA_NUMEROS, CaracteristicasMano.TAMANO),
        PALABRAS(ClasificadorSenas.CARPETA_PALABRAS, CaracteristicasSecuencia.TAMANO_ENTRADA)
    }
    @Volatile private var modo = Modo.LETRAS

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
        binding.btnModoPalabras.setOnClickListener { cambiarModo(Modo.PALABRAS) }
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
            if (modo == Modo.PALABRAS) {
                Toast.makeText(requireContext(), R.string.gesto_recolector_solo_estaticas, Toast.LENGTH_SHORT).show()
            } else {
                abrirRecolector(true)
            }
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
        segmentador.reiniciar()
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
            val c = ClasificadorSenas.cargar(requireContext(), modo.carpeta, modo.tamanoEntrada)
            clasificador = c
            b.textoReconocido.setText(
                if (modo == Modo.PALABRAS) R.string.gesto_palabras_haz_sena else R.string.gesto_muestra_mano
            )
            b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_soft))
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

    /** Cambia de modo: se cierra el modelo anterior y se abre el del nuevo modo. */
    private fun cambiarModo(nuevo: Modo) {
        if (nuevo == modo) return
        val clasificadorAnterior = clasificador
        clasificador = null              // el hilo de MediaPipe deja de usarlo desde ya
        modo = nuevo
        pintarModo()
        clasificadorAnterior?.cerrar()   // si justo lo estaba usando, cerrar() espera a que termine
        suavizado.reiniciar()
        segmentador.reiniciar()
        mostrandoPalabra = false
        if (nuevo == Modo.PALABRAS) abrirRecolector(false)
        _binding?.barraMantener?.progress = 0
        cargarClasificador()
        if (nuevo == Modo.PALABRAS) prepararDetectorCara()
    }

    private fun pintarModo() {
        val b = _binding ?: return
        val blanco = ContextCompat.getColor(requireContext(), android.R.color.white)
        val violeta = ContextCompat.getColor(requireContext(), R.color.violet_dark)
        val botones = listOf(
            b.btnModoLetras to Modo.LETRAS,
            b.btnModoNumeros to Modo.NUMEROS,
            b.btnModoPalabras to Modo.PALABRAS
        )
        // Selector tipo "pestañas" sobre el encabezado: el modo elegido es una píldora blanca
        for ((vista, m) in botones) {
            val activo = m == modo
            vista.setBackgroundResource(if (activo) R.drawable.bg_segmento_activo else 0)
            vista.setTextColor(if (activo) violeta else blanco)
            vista.isSelected = activo
        }
        b.textoSubtitulo.setText(
            if (modo == Modo.PALABRAS) R.string.gesto_subtitulo_palabras else R.string.gesto_subtitulo
        )
    }

    /** El detector de cara solo hace falta en el modo Palabras: se crea la primera vez (en el hilo de la cámara). */
    private fun prepararDetectorCara() {
        if (detectorCara != null || creandoDetectorCara) return
        val exec = ejecutor ?: return
        creandoDetectorCara = true
        errorDetectorCara = null
        val contexto = requireContext().applicationContext
        exec.execute {
            try {
                val nuevo = DetectorCara(contexto)
                manejador.post {
                    creandoDetectorCara = false
                    if (_binding == null) nuevo.cerrar() else detectorCara = nuevo
                }
            } catch (t: Throwable) {
                manejador.post {
                    creandoDetectorCara = false
                    if (_binding == null) return@post
                    val mensaje = getString(R.string.gesto_error_cara) + "\n\n(" + (t.message ?: t.javaClass.simpleName) + ")"
                    errorDetectorCara = mensaje
                    if (modo == Modo.PALABRAS) {
                        _binding?.textoReconocido?.textSize = 14f
                        _binding?.textoReconocido?.text = mensaje
                    }
                }
            }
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
        segmentador.reiniciar()
        detectorCara?.olvidar()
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
            val ahora = SystemClock.uptimeMillis()
            // En el modo Palabras también se busca la cara (la referencia de dónde se hace la seña)
            if (modo == Modo.PALABRAS) detectorCara?.detectar(enderezado, ahora)
            det.detectar(enderezado, ahora)
        } catch (e: Exception) {
            // un cuadro malo no debe tumbar la app: se ignora y sigue con el siguiente
        } finally {
            imagen.close()
        }
    }

    // ───────────────────────── Resultado de MediaPipe ─────────────────────────

    /** Llega en un hilo de MediaPipe (no en el principal), con 0, 1 o 2 manos. */
    private fun alRecibirMano(resultado: DetectorManos.ResultadoManos) {
        val ahora = SystemClock.uptimeMillis()
        vistaEsqueleto?.mostrar(resultado.manos)

        if (modo == Modo.PALABRAS) {
            procesarPalabras(resultado, ahora)
            return
        }

        val mano = resultado.principal
        val caracteristicas = mano?.let { CaracteristicasMano.extraer(it.x, it.y, it.z, it.ancho, it.alto) }

        if (grabando && caracteristicas != null) registrarMuestra(caracteristicas, ahora)

        val c = clasificador ?: return
        if (c.tamanoEntrada != CaracteristicasMano.TAMANO) return   // justo se está cambiando de modo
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

    // ───────────────────────── Modo Palabras ─────────────────────────

    /** Hilo de MediaPipe: arma la seña cuadro a cuadro y, cuando termina, pregunta al modelo qué palabra es. */
    private fun procesarPalabras(resultado: DetectorManos.ResultadoManos, ahora: Long) {
        val c = clasificador ?: return
        if (c.tamanoEntrada != CaracteristicasSecuencia.TAMANO_ENTRADA) return
        val cara = detectorCara?.cara(ahora)
        val hayMano = resultado.manos.isNotEmpty()
        val cuadro = cara?.let {
            CaracteristicasSecuencia.cuadro(resultado.porLado(), it.x, it.y, it.ancho, resultado.ancho, resultado.alto)
        }
        val r = segmentador.agregar(cuadro, ahora)
        val sena = r.sena
        if (sena != null) {
            val probabilidades = c.clasificar(CaracteristicasSecuencia.remuestrear(sena)) ?: return
            val mejores = probabilidades.indices.sortedByDescending { probabilidades[it] }.take(3)
            manejador.post { mostrarPalabra(c, mejores, probabilidades) }
        } else {
            val hayCara = cara != null
            manejador.post { mostrarEsperaPalabras(hayMano, hayCara, r) }
        }
    }

    private fun mostrarEsperaPalabras(hayMano: Boolean, hayCara: Boolean, r: SegmentadorSenas.Resultado) {
        val b = _binding ?: return
        if (modo != Modo.PALABRAS || clasificador == null) return
        errorDetectorCara?.let {
            b.textoReconocido.textSize = 14f
            b.textoReconocido.text = it
            return
        }
        val suave = ContextCompat.getColor(requireContext(), R.color.ink_soft)
        when {
            r.grabando -> {
                mostrandoPalabra = false
                b.textoReconocido.setText(R.string.gesto_palabras_viendo)
                b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink))
                b.textoReconocido.textSize = 26f
                b.textoConfianza.setText(R.string.gesto_palabras_baja_manos)
                b.barraMantener.progress = (r.duracionMs * 100 / DURACION_TIPICA_PALABRA_MS).toInt().coerceIn(0, 95)
            }
            mostrandoPalabra -> Unit          // se deja la última palabra hasta que empiece otra seña
            hayMano && !hayCara -> {
                b.textoReconocido.setText(R.string.gesto_palabras_muestra_cara)
                b.textoReconocido.setTextColor(suave)
                b.textoReconocido.textSize = 26f
                b.textoConfianza.text = ""
                b.barraMantener.progress = 0
            }
            else -> {
                b.textoReconocido.setText(R.string.gesto_palabras_haz_sena)
                b.textoReconocido.setTextColor(suave)
                b.textoReconocido.textSize = 26f
                b.textoConfianza.text = ""
                b.barraMantener.progress = 0
            }
        }
    }

    /** La seña terminó: se muestra la palabra (y se escribe en la frase) o, si el modelo duda, las opciones. */
    private fun mostrarPalabra(c: ClasificadorSenas, mejores: List<Int>, p: FloatArray) {
        val b = _binding ?: return
        if (modo != Modo.PALABRAS || mejores.isEmpty()) return
        mostrandoPalabra = true
        b.textoReconocido.textSize = 26f
        val primera = mejores[0]
        if (p[primera] >= UMBRAL_PALABRA) {
            val e = c.etiquetas[primera]
            b.textoReconocido.text = DiccionarioRepo.icono(e.clave, false) + " " + e.textoPantalla
            b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink))
            val segunda = mejores.getOrNull(1)
            b.textoConfianza.text = if (segunda != null && p[segunda] >= UMBRAL_OTRA_OPCION) {
                getString(R.string.gesto_confianza, (p[primera] * 100).toInt()) + " · " +
                    getString(R.string.gesto_palabras_o_era, c.etiquetas[segunda].textoPantalla)
            } else {
                getString(R.string.gesto_confianza, (p[primera] * 100).toInt())
            }
            b.barraMantener.progress = 100
            tokens.add(e.textoFrase)
            mostrarFrase()
        } else {
            b.textoReconocido.setText(R.string.gesto_no_seguro)
            b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_soft))
            b.textoConfianza.text = getString(
                R.string.gesto_palabras_era, mejores.joinToString(" · ") { c.etiquetas[it].textoPantalla }
            )
            b.barraMantener.progress = 0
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
        detectorCara?.cerrar()
        detectorCara = null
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

        /** Modo Palabras: confianza mínima para escribir la palabra en la frase. */
        private const val UMBRAL_PALABRA = 0.5f
        /** Si la segunda opción tiene al menos esta confianza, se muestra («¿o era…?»). */
        private const val UMBRAL_OTRA_OPCION = 0.15f
        /** Para la barra mientras se hace la seña (las señas de los videos duran unos 3 s). */
        private const val DURACION_TIPICA_PALABRA_MS = 3000L
    }
}
