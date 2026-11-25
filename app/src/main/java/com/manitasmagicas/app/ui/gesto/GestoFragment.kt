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
 * Seña a texto: UN solo modelo de TensorFlow Lite (assets/gesto/senas) que reconoce las 171 señas del
 * diccionario (27 letras, los números del 0 al 10 y 133 palabras). La persona hace la seña y baja las manos.
 * Arriba hay un selector (Todo · Letras · Números · Palabras): con «Todo» se consideran todas las señas; con
 * un grupo, solo las de ese grupo (DecisionSena.filtrar), así las señas de otro grupo con la misma forma de
 * mano no compiten (2 y V, 3 y W, 5 y Amarillo).
 *
 *   cámara (CameraX) → MediaPipe Hand Landmarker (las dos manos) + MediaPipe Face Detector (la cara,
 *          como referencia de DÓNDE se hace la seña)
 *        → CaracteristicasSecuencia (138 números por cuadro)
 *        → SegmentadorSenas (desde que aparecen las manos hasta que se bajan)
 *        → DecisionSena: 5 recortes de 32 cuadros → TensorFlow Lite (Conv1D + GRU bidireccional)
 *        → solo si las 5 respuestas coinciden y la confianza es ≥ 85 %: letra, número o palabra
 *          → frase de abajo (si gana «Sin seña» no escribe nada; si duda, muestra 3 opciones)
 *
 * Como el modelo mira la seña COMPLETA (no un solo cuadro), también reconoce las letras que se hacen
 * con movimiento: J, Ñ, S, X y Z.
 *
 * Mantener presionado el título abre el modo de recolección (para grabar ejemplos con la experta).
 *
 * El modelo se entrena con los videos de las señas de la app (ver entrenamiento_gesto/README.md).
 */
class GestoFragment : Fragment() {

    private var _binding: FragmentGestoBinding? = null
    private val binding get() = _binding!!

    private val manejador = Handler(Looper.getMainLooper())

    // Piezas del pipeline
    private var detector: DetectorManos? = null
    @Volatile private var detectorCara: DetectorCara? = null
    private var creandoDetectorCara = false
    private var errorDetectorCara: String? = null
    @Volatile private var clasificador: ClasificadorSenas? = null
    private val segmentador = SegmentadorSenas()
    private var mostrandoSena = false
    /** El grupo elegido arriba (se lee en el hilo de MediaPipe). */
    @Volatile private var grupo = DecisionSena.Grupo.TODO
    private var ejecutor: ExecutorService? = null
    private var proveedorCamara: ProcessCameraProvider? = null

    @Volatile private var usarFrontal = true
    @Volatile private var vistaEsqueleto: SkeletonOverlayView? = null
    private var iniciando = false
    private var camaraActiva = false
    private var yaPidioPermiso = false

    // Frase que va armando el niño
    private val tokens = mutableListOf<String>()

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
        configurarGrupos()
        configurarRecolector()
        mostrarFrase()
        cargarClasificador()
        prepararDetectorCara()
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
        try {
            clasificador = ClasificadorSenas.cargar(
                requireContext(), ClasificadorSenas.CARPETA_SENAS, CaracteristicasSecuencia.TAMANO_ENTRADA
            )
            b.textoReconocido.setText(R.string.gesto_palabras_haz_sena)
            b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_soft))
            b.textoReconocido.textSize = 26f
            b.textoConfianza.text = ""
        } catch (e: Exception) {
            clasificador = null
            b.textoReconocido.text = getString(R.string.gesto_sin_clasificador, ClasificadorSenas.CARPETA_SENAS)
            b.textoReconocido.textSize = 14f
            b.textoConfianza.text = e.message ?: ""
        }
    }

    /** El detector de cara (la referencia de dónde se hace la seña) se crea al abrir la pantalla, en el hilo de la cámara. */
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
                    _binding?.textoReconocido?.textSize = 14f
                    _binding?.textoReconocido?.text = mensaje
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
            // También se busca la cara: es la referencia de DÓNDE se hace la seña
            detectorCara?.detectar(enderezado, ahora)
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

        // Modo recolección (solo para el equipo): guarda la forma de la mano principal
        if (grabando) {
            resultado.principal
                ?.let { CaracteristicasMano.extraer(it.x, it.y, it.z, it.ancho, it.alto) }
                ?.let { registrarMuestra(it, ahora) }
        }
        procesarSena(resultado, ahora)
    }

    private fun alErrorDetector(mensaje: String) {
        manejador.post {
            if (_binding != null) Toast.makeText(requireContext(), "MediaPipe: $mensaje", Toast.LENGTH_SHORT).show()
        }
    }

    // ───────────────────────── Reconocimiento de la seña ─────────────────────────

    /** Hilo de MediaPipe: arma la seña cuadro a cuadro y, cuando termina, pregunta al modelo qué seña es. */
    private fun procesarSena(resultado: DetectorManos.ResultadoManos, ahora: Long) {
        val c = clasificador ?: return
        val cara = detectorCara?.cara(ahora)
        val hayMano = resultado.manos.isNotEmpty()
        val cuadro = cara?.let {
            CaracteristicasSecuencia.cuadro(resultado.porLado(), it.x, it.y, it.ancho, resultado.ancho, resultado.alto)
        }
        val r = segmentador.agregar(cuadro, ahora)
        val sena = r.sena
        if (sena != null) {
            // 5 preguntas al modelo con recortes un poco distintos de la seña (ver DecisionSena):
            // solo se escribe si las 5 coinciden y la confianza promedio pasa el 85 %
            val respuestas = DecisionSena.recortes(sena).map { c.clasificar(it) ?: return }
            val indiceSinSena = c.etiquetas.indexOfFirst { it.clave == DecisionSena.CLAVE_SIN_SENA }
            // Si el niño eligió Letras, Números o Palabras, solo se consideran las señas de ese grupo
            val filtradas = DecisionSena.filtrar(respuestas, c.etiquetas.map { it.clave }, grupo)
            val decision = DecisionSena.decidir(filtradas, indiceSinSena)
            manejador.post { mostrarSena(c, decision, indiceSinSena) }
        } else {
            val hayCara = cara != null
            manejador.post { mostrarEspera(hayMano, hayCara, r) }
        }
    }

    private fun mostrarEspera(hayMano: Boolean, hayCara: Boolean, r: SegmentadorSenas.Resultado) {
        val b = _binding ?: return
        if (clasificador == null) return
        errorDetectorCara?.let {
            b.textoReconocido.textSize = 14f
            b.textoReconocido.text = it
            return
        }
        val suave = ContextCompat.getColor(requireContext(), R.color.ink_soft)
        when {
            r.grabando -> {
                mostrandoSena = false
                b.textoReconocido.setText(R.string.gesto_palabras_viendo)
                b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink))
                b.textoReconocido.textSize = 26f
                b.textoConfianza.setText(R.string.gesto_palabras_baja_manos)
                b.barraMantener.progress = (r.duracionMs * 100 / DURACION_TIPICA_SENA_MS).toInt().coerceIn(0, 95)
            }
            mostrandoSena -> Unit             // se deja la última seña hasta que empiece otra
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

    /**
     * La seña terminó: se escribe en la frase (si el modelo está seguro y estable), no se escribe nada (si
     * dice «Sin seña») o se muestran las opciones más probables (si duda).
     */
    private fun mostrarSena(c: ClasificadorSenas, d: DecisionSena.Resultado, indiceSinSena: Int) {
        val b = _binding ?: return
        mostrandoSena = true
        b.textoReconocido.textSize = 26f
        val p = d.promedio
        val mejores = DecisionSena.mejoresSenas(p, indiceSinSena)
        if (d.tipo == DecisionSena.Tipo.SIN_SENA) {
            b.textoReconocido.setText(R.string.gesto_sin_sena)
            b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_soft))
            b.textoConfianza.setText(R.string.gesto_sin_sena_ayuda)
            b.barraMantener.progress = 0
            return
        }
        val primera = d.clase
        if (d.tipo == DecisionSena.Tipo.SENA) {
            val e = c.etiquetas[primera]
            // Las letras y los números se muestran solos; las palabras, con su dibujo del diccionario
            b.textoReconocido.text =
                if (esLetraONumero(e.clave)) e.textoPantalla
                else DiccionarioRepo.icono(e.clave, false) + " " + e.textoPantalla
            b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink))
            // «¿o era …?»: la segunda opción del modelo si también es probable o, si no, la seña que se hace
            // con la misma forma de mano (2 y V, 3 y W, N y Ñ…: ver SenasParecidas)
            val segunda = mejores.firstOrNull { it != primera }
            val otra = (if (segunda != null && p[segunda] >= UMBRAL_OTRA_OPCION) segunda
                else SenasParecidas.alternativa(primera, c.etiquetas.map { it.clave }, p))
                ?.takeIf { DecisionSena.permitida(c.etiquetas[it].clave, grupo) }
            b.textoConfianza.text = if (otra != null) {
                getString(R.string.gesto_confianza, (p[primera] * 100).toInt()) + " · " +
                    getString(R.string.gesto_palabras_o_era, c.etiquetas[otra].textoPantalla)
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

    // ───────────────────────── Selector de grupo (Todo · Letras · Números · Palabras) ─────────────────────────

    private fun botonesGrupo() = listOf(
        binding.btnGrupoTodo to DecisionSena.Grupo.TODO,
        binding.btnGrupoLetras to DecisionSena.Grupo.LETRAS,
        binding.btnGrupoNumeros to DecisionSena.Grupo.NUMEROS,
        binding.btnGrupoPalabras to DecisionSena.Grupo.PALABRAS
    )

    private fun configurarGrupos() {
        // Se recuerda el último grupo elegido
        val guardado = requireContext().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .getString(PREF_GRUPO, null)
        grupo = DecisionSena.Grupo.values().firstOrNull { it.name == guardado } ?: DecisionSena.Grupo.TODO
        for ((vista, g) in botonesGrupo()) {
            vista.setOnClickListener { elegirGrupo(g) }
        }
        pintarGrupos()
    }

    private fun elegirGrupo(nuevo: DecisionSena.Grupo) {
        if (nuevo == grupo) return
        grupo = nuevo
        requireContext().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .edit().putString(PREF_GRUPO, nuevo.name).apply()
        pintarGrupos()
        // La última seña mostrada era con el otro grupo: se vuelve a esperar una seña
        mostrandoSena = false
        val b = _binding ?: return
        b.textoReconocido.setText(R.string.gesto_palabras_haz_sena)
        b.textoReconocido.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_soft))
        b.textoReconocido.textSize = 26f
        b.textoConfianza.text = ""
        b.barraMantener.progress = 0
    }

    private fun pintarGrupos() {
        val b = _binding ?: return
        val blanco = ContextCompat.getColor(requireContext(), android.R.color.white)
        val violeta = ContextCompat.getColor(requireContext(), R.color.violet_dark)
        // El grupo elegido es una píldora blanca sobre el encabezado
        for ((vista, g) in botonesGrupo()) {
            val activo = g == grupo
            vista.setBackgroundResource(if (activo) R.drawable.bg_segmento_activo else 0)
            vista.setTextColor(if (activo) violeta else blanco)
            vista.isSelected = activo
        }
        b.textoSubtitulo.setText(
            when (grupo) {
                DecisionSena.Grupo.TODO -> R.string.gesto_subtitulo
                DecisionSena.Grupo.LETRAS -> R.string.gesto_subtitulo_letras
                DecisionSena.Grupo.NUMEROS -> R.string.gesto_subtitulo_numeros
                DecisionSena.Grupo.PALABRAS -> R.string.gesto_subtitulo_palabras
            }
        )
    }

    /** Una letra (A, Ñ…) o un número (0…10): se muestran sin dibujo y en la frase se pegan entre sí. */
    private fun esLetraONumero(clave: String) = clave.length == 1 || clave.all { it.isDigit() }

    /** Letras y números de un solo carácter se pegan (H-O-L-A → "HOLA"); lo demás se separa con espacio. */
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
        private const val PREFS = "sena_a_texto"
        private const val PREF_GRUPO = "grupo"
        private const val MUESTRAS_POR_TOMA = 100
        private const val INTERVALO_MUESTRAS_MS = 100L

        /** La confianza mínima para escribir la seña está en DecisionSena.UMBRAL_CONFIANZA. */
        /** Si la segunda opción tiene al menos esta confianza, se muestra («¿o era…?»). */
        private const val UMBRAL_OTRA_OPCION = 0.15f
        /** Para la barra mientras se hace la seña (las señas de los videos duran unos 3 s). */
        private const val DURACION_TIPICA_SENA_MS = 3000L
    }
}
