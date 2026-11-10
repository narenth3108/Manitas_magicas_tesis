package com.manitasmagicas.app.ui.practica

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.VideoView
import com.manitasmagicas.app.ui.diccionario.VideosSenas
import kotlin.random.Random

/*
 * Piezas de diseño compartidas por los 5 juegos: colores, tarjetas "3D", animaciones, el reproductor
 * de video de las señas y la clase base de cada partida. Solo usa clases de Android (nada de androidx),
 * y todo se dibuja desde el código para que los juegos se vean igual en cualquier celular.
 */

fun Context.dp(valor: Int): Int = (valor * resources.displayMetrics.density + 0.5f).toInt()

/** Colores de un juego: cada uno tiene su propio color para que se reconozca de un vistazo. */
class Paleta(val claro: Int, val base: Int, val oscuro: Int, val suave: Int)

object Estilo {
    val TINTA: Int = Color.parseColor("#202542")
    val TINTA_SUAVE: Int = Color.parseColor("#6B7094")
    val BLANCO: Int = Color.WHITE
    val SOMBRA_BLANCA: Int = Color.parseColor("#CFC9EA")
    val VERDE: Int = Color.parseColor("#35C77E")
    val VERDE_OSCURO: Int = Color.parseColor("#1F9D5C")
    val ROJO: Int = Color.parseColor("#FF6B57")
    val ROJO_OSCURO: Int = Color.parseColor("#E5503D")
    val ORO: Int = Color.parseColor("#FFC23C")
    val ORO_OSCURO: Int = Color.parseColor("#E8A80F")
    val VELO: Int = Color.argb(51, 255, 255, 255)

    fun paleta(juego: Juego): Paleta = when (juego) {
        Juego.PAREJA -> Paleta(Color.parseColor("#FF8F7D"), Color.parseColor("#FF6B57"), Color.parseColor("#E5503D"), Color.parseColor("#FFE9E5"))
        Juego.QUE_SENA -> Paleta(Color.parseColor("#5BBCF6"), Color.parseColor("#33A6F0"), Color.parseColor("#1C86D1"), Color.parseColor("#E4F4FF"))
        Juego.TREN -> Paleta(Color.parseColor("#FFB938"), Color.parseColor("#F59E0B"), Color.parseColor("#D97706"), Color.parseColor("#FFF6DF"))
        Juego.EMOCIONES -> Paleta(Color.parseColor("#A98BFA"), Color.parseColor("#8B5CF6"), Color.parseColor("#7038E0"), Color.parseColor("#EFE8FF"))
        Juego.CARRERA -> Paleta(Color.parseColor("#5ED79B"), Color.parseColor("#35C77E"), Color.parseColor("#1F9D5C"), Color.parseColor("#E3FBEE"))
    }
}

// ── Fondos ──────────────────────────────────────────────────────────────────

fun fondoRedondo(ctx: Context, color: Int, radioDp: Int): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = ctx.dp(radioDp).toFloat()
        setColor(color)
    }

/** Tarjeta con "grosor" abajo, como un botón de juego: una cara de color sobre una sombra más oscura. */
fun fondo3d(ctx: Context, color: Int, colorSombra: Int, radioDp: Int, grosorDp: Int = 4): LayerDrawable {
    val capas = LayerDrawable(arrayOf(fondoRedondo(ctx, colorSombra, radioDp), fondoRedondo(ctx, color, radioDp)))
    capas.setLayerInset(1, 0, 0, 0, ctx.dp(grosorDp))
    return capas
}

const val GROSOR_3D_DP = 4

enum class EstadoOpcion { NORMAL, CORRECTA, ERROR }

/** Pinta una opción según su estado: blanca, verde (acertó) o roja (se equivocó). */
fun aplicarEstado(vista: View, estado: EstadoOpcion) {
    val ctx = vista.context
    when (estado) {
        EstadoOpcion.NORMAL -> {
            vista.background = fondo3d(ctx, Estilo.BLANCO, Estilo.SOMBRA_BLANCA, 22, GROSOR_3D_DP)
            vista.alpha = 1f
        }
        EstadoOpcion.CORRECTA -> {
            vista.background = fondo3d(ctx, Estilo.VERDE, Estilo.VERDE_OSCURO, 22, GROSOR_3D_DP)
            vista.alpha = 1f
        }
        EstadoOpcion.ERROR -> {
            vista.background = fondo3d(ctx, Estilo.ROJO, Estilo.ROJO_OSCURO, 22, GROSOR_3D_DP)
            vista.alpha = 0.6f
        }
    }
}

// ── Animaciones ─────────────────────────────────────────────────────────────

fun sacudir(vista: View) {
    val d = vista.context.dp(8).toFloat()
    ObjectAnimator.ofFloat(vista, "translationX", 0f, -d, d, -d * 0.7f, d * 0.7f, -d * 0.3f, d * 0.3f, 0f)
        .setDuration(380)
        .start()
}

fun rebotar(vista: View) {
    vista.scaleX = 0.75f
    vista.scaleY = 0.75f
    vista.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(3f)).start()
}

/** Lluvia de estrellitas y confeti para celebrar. El contenedor debe tener su tamaño ya medido. */
fun lluviaDeConfeti(contenedor: FrameLayout, cantidad: Int = 22) {
    val ancho = contenedor.width
    val alto = contenedor.height
    if (ancho == 0 || alto == 0) return
    val ctx = contenedor.context
    val simbolos = listOf("🎉", "⭐", "✨", "🎊", "💛", "🌟")
    for (i in 0 until cantidad) {
        val pieza = TextView(ctx)
        pieza.text = simbolos[i % simbolos.size]
        pieza.textSize = (18 + (i % 4) * 6).toFloat()
        pieza.translationX = Random.nextInt(0, maxOf(1, ancho - ctx.dp(40))).toFloat()
        pieza.translationY = -ctx.dp(60).toFloat()
        contenedor.addView(pieza, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        pieza.animate()
            .translationY(alto.toFloat())
            .rotation(Random.nextInt(-200, 200).toFloat())
            .setStartDelay(i * 70L)
            .setDuration(1700L + Random.nextInt(0, 900))
            .withEndAction { contenedor.removeView(pieza) }
            .start()
    }
}

// ── El video de una seña ────────────────────────────────────────────────────

/**
 * Reproduce en bucle y sin sonido el video de la seña de una palabra (res/raw, ver VideosSenas).
 * Los videos son 10:9 (un poco más anchos que altos). Si el video no se encuentra, se queda vacío.
 */
class VideoSena(contexto: Context) : FrameLayout(contexto) {

    private val video = VideoView(contexto)

    init {
        addView(video, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
    }

    /**
     * Carga y empieza a reproducir la seña de [palabra]. Devuelve false si no hay video para esa palabra.
     * Con [enBucle] = false el video se ve una sola vez y al terminar (o si falla) se llama a [alTerminar];
     * así Voz a seña puede encadenar varias señas una detrás de otra.
     */
    fun cargar(palabra: String, enBucle: Boolean = true, alTerminar: (() -> Unit)? = null): Boolean {
        val nombre = VideosSenas.ARCHIVOS[palabra] ?: return false
        val id = resources.getIdentifier(nombre, "raw", context.packageName)
        if (id == 0) return false
        video.setOnPreparedListener { reproductor ->
            reproductor.isLooping = enBucle
            reproductor.setVolume(0f, 0f)
            video.start()
        }
        video.setOnCompletionListener { if (!enBucle) alTerminar?.invoke() }
        video.setOnErrorListener { _, _, _ ->
            if (!enBucle) alTerminar?.invoke()
            true
        }
        video.setVideoURI(Uri.parse("android.resource://" + context.packageName + "/" + id))
        return true
    }

    /** Pausa si está reproduciendo y reanuda si estaba en pausa. Devuelve true si quedó reproduciendo. */
    fun alternar(): Boolean {
        return if (video.isPlaying) {
            video.pause()
            false
        } else {
            video.start()
            true
        }
    }

    fun pausar() {
        if (video.isPlaying) video.pause()
    }

    fun reanudar() {
        video.start()
    }

    fun liberar() {
        video.stopPlayback()
    }
}

const val RELLENO_VIDEO_DP = 6

/** Tarjeta con el video de una seña adentro. Tocarla = elegirla (si se le pone un click listener). */
class TileVideo(contexto: Context, palabra: String) : FrameLayout(contexto) {

    val video = VideoSena(contexto)

    init {
        val relleno = contexto.dp(RELLENO_VIDEO_DP)
        setPadding(relleno, relleno, relleno, relleno + contexto.dp(GROSOR_3D_DP))
        addView(video, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        video.cargar(palabra)
        isClickable = true
        isFocusable = true
        aplicarEstado(this, EstadoOpcion.NORMAL)
    }

    companion object {
        /** Alto de la tarjeta para un [ancho] dado, respetando la proporción 10:9 del video. */
        fun altoPara(contexto: Context, ancho: Int): Int {
            val relleno = contexto.dp(RELLENO_VIDEO_DP)
            return ((ancho - 2 * relleno) * 0.9f).toInt() + 2 * relleno + contexto.dp(GROSOR_3D_DP)
        }
    }
}

/** Tarjeta con un dibujo (emoji) grande. */
fun tileEmoji(ctx: Context, emoji: String, tamanoSp: Int): FrameLayout {
    val tile = FrameLayout(ctx)
    tile.setPadding(0, 0, 0, ctx.dp(GROSOR_3D_DP))
    val texto = TextView(ctx)
    texto.text = emoji
    texto.textSize = tamanoSp.toFloat()
    texto.gravity = Gravity.CENTER
    texto.includeFontPadding = false
    tile.addView(texto, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    tile.isClickable = true
    tile.isFocusable = true
    aplicarEstado(tile, EstadoOpcion.NORMAL)
    return tile
}

/** Botón con una palabra. */
fun fichaPalabra(ctx: Context, palabra: String, tamanoSp: Int = 17): TextView {
    val ficha = TextView(ctx)
    ficha.text = palabra
    ficha.textSize = tamanoSp.toFloat()
    ficha.setTextColor(Estilo.TINTA)
    ficha.typeface = android.graphics.Typeface.DEFAULT_BOLD
    ficha.gravity = Gravity.CENTER
    ficha.setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(4) + ctx.dp(GROSOR_3D_DP))
    ficha.isClickable = true
    ficha.isFocusable = true
    aplicarEstado(ficha, EstadoOpcion.NORMAL)
    return ficha
}

/** Pone las [vistas] en filas de [columnas], todas del mismo tamaño, centradas. */
fun cuadricula(ctx: Context, vistas: List<View>, columnas: Int, ancho: Int, alto: Int, margenDp: Int = 5): LinearLayout {
    val margen = ctx.dp(margenDp)
    val columna = LinearLayout(ctx)
    columna.orientation = LinearLayout.VERTICAL
    columna.gravity = Gravity.CENTER_HORIZONTAL
    for (fila in vistas.chunked(columnas)) {
        val linea = LinearLayout(ctx)
        linea.orientation = LinearLayout.HORIZONTAL
        linea.gravity = Gravity.CENTER
        for (vista in fila) {
            val params = LinearLayout.LayoutParams(ancho, alto)
            params.setMargins(margen, margen, margen, margen)
            linea.addView(vista, params)
        }
        columna.addView(linea, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    return columna
}

// ── Base de cada partida ────────────────────────────────────────────────────

/** Lo que una partida le pide a la pantalla del juego (JuegoFragment). */
interface Anfitrion {
    fun progreso(hechas: Int, total: Int)
    fun palabraAprendida(palabra: String)
    fun terminar(resultado: Resultado)
}

abstract class Partida(
    protected val ctx: Context,
    protected val zona: FrameLayout,
    protected val host: Anfitrion
) {
    private val manejador = Handler(Looper.getMainLooper())
    private val videos = ArrayList<VideoSena>()
    protected var liberada = false
    protected var terminada = false

    abstract fun iniciar()

    protected val anchoPantalla: Int get() = ctx.resources.displayMetrics.widthPixels

    /** Ejecuta [accion] dentro de [ms] milisegundos, salvo que la partida ya se haya cerrado. */
    protected fun luego(ms: Long, accion: () -> Unit) {
        manejador.postDelayed({ if (!liberada) accion() }, ms)
    }

    protected fun registrar(video: VideoSena) {
        videos.add(video)
    }

    protected fun tileVideo(palabra: String): TileVideo {
        val tile = TileVideo(ctx, palabra)
        registrar(tile.video)
        return tile
    }

    protected fun liberarVideos() {
        for (video in videos) video.liberar()
        videos.clear()
    }

    /** Una pantalla en blanco con scroll (por si el celular es pequeño) donde ir poniendo las piezas del juego. */
    protected fun crearPantalla(): LinearLayout {
        zona.removeAllViews()
        val scroll = ScrollView(ctx)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        val columna = LinearLayout(ctx)
        columna.orientation = LinearLayout.VERTICAL
        columna.gravity = Gravity.CENTER_HORIZONTAL
        columna.setPadding(ctx.dp(14), ctx.dp(2), ctx.dp(14), ctx.dp(20))
        scroll.addView(columna, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        zona.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return columna
    }

    /** El mensajito que aparece al acertar (reserva su espacio para que nada salte). */
    protected fun etiquetaRespuesta(): TextView {
        val etiqueta = TextView(ctx)
        etiqueta.textSize = 19f
        etiqueta.setTextColor(Estilo.BLANCO)
        etiqueta.typeface = android.graphics.Typeface.DEFAULT_BOLD
        etiqueta.gravity = Gravity.CENTER
        etiqueta.minHeight = ctx.dp(34)
        etiqueta.setShadowLayer(4f, 0f, 2f, Color.argb(90, 0, 0, 0))
        return etiqueta
    }

    open fun pausar() {
        for (video in videos) video.pausar()
    }

    open fun reanudar() {
        if (!terminada) for (video in videos) video.reanudar()
    }

    open fun liberar() {
        liberada = true
        manejador.removeCallbacksAndMessages(null)
        liberarVideos()
        zona.removeAllViews()
    }
}

const val PAUSA_AL_ACERTAR_MS = 1300L

/**
 * Base de los juegos de "una pregunta tras otra" (Encuentra la pareja, ¿Qué seña es?,
 * El mundo de las emociones y La carrera). Cuenta aciertos y errores y avisa cuando se acaba.
 * Si el niño se equivoca, esa opción se apaga y puede intentar con otra.
 */
abstract class PartidaPreguntas(
    ctx: Context,
    zona: FrameLayout,
    host: Anfitrion,
    protected val preguntas: List<Pregunta>
) : Partida(ctx, zona, host) {

    private var indice = 0
    private var preguntasConFallo = 0
    protected var fallos = 0
        private set
    private var falloEnEsta = false
    protected var bloqueado = false

    protected open val pausaAlAcertarMs: Long get() = PAUSA_AL_ACERTAR_MS

    override fun iniciar() {
        mostrar()
    }

    private fun mostrar() {
        falloEnEsta = false
        bloqueado = false
        host.progreso(indice, preguntas.size)
        limpiarContenido()
        construir(preguntas[indice])
    }

    /** Qué borrar antes de cada pregunta (La carrera conserva la pista). */
    protected open fun limpiarContenido() {
        liberarVideos()
        zona.removeAllViews()
    }

    /** Arma la pantalla de una pregunta. */
    protected abstract fun construir(pregunta: Pregunta)

    /** Al terminar todas las preguntas. */
    protected open fun alTerminarPreguntas() {
        terminar(true)
    }

    /**
     * Lo llama cada juego cuando el niño toca una opción. [opciones] une cada palabra con su tarjeta.
     * [alAcertar] es lo que se revela al acertar (la palabra, la cara, el paso de la carrera…).
     */
    protected fun elegir(pregunta: Pregunta, elegida: String, opciones: Map<String, View>, alAcertar: () -> Unit) {
        if (bloqueado || liberada || terminada) return
        val tarjeta = opciones[elegida] ?: return
        if (elegida == pregunta.objetivo) {
            bloqueado = true
            host.palabraAprendida(pregunta.objetivo)
            aplicarEstado(tarjeta, EstadoOpcion.CORRECTA)
            rebotar(tarjeta)
            for ((palabra, vista) in opciones) {
                if (palabra != elegida) {
                    vista.isClickable = false
                    vista.alpha = 0.35f
                }
            }
            alAcertar()
            luego(pausaAlAcertarMs) { pasar() }
        } else {
            fallos++
            falloEnEsta = true
            aplicarEstado(tarjeta, EstadoOpcion.ERROR)
            sacudir(tarjeta)
            tarjeta.isClickable = false
        }
    }

    private fun pasar() {
        if (terminada) return
        if (falloEnEsta) preguntasConFallo++
        indice++
        if (indice >= preguntas.size) {
            host.progreso(preguntas.size, preguntas.size)
            alTerminarPreguntas()
        } else {
            mostrar()
        }
    }

    protected fun terminar(gano: Boolean) {
        if (terminada) return
        terminada = true
        bloqueado = true
        host.terminar(Resultado(preguntas.size, preguntasConFallo, fallos, gano))
    }
}
