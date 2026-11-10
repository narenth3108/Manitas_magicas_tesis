package com.manitasmagicas.app.ui.practica

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * JUEGO 5 · LA CARRERA DE LAS SEÑAS
 * Una carrera contra dos rivales (🐴 y 🐵 u otros): se reproduce una seña y el niño elige la palabra.
 * Cada acierto hace avanzar a su corredor un paso; los rivales avanzan solos, cada cierto tiempo
 * (más rápido en "Difícil"). Gana quien llegue primero a la meta 🏁. Si pierde, puede reintentar.
 */
class PartidaCarrera(
    ctx: Context,
    zona: FrameLayout,
    host: Anfitrion,
    preguntas: List<Pregunta>,
    private val msRivales: List<Long>,
    private val corredorNino: String,
    private val corredoresRivales: List<String>
) : PartidaPreguntas(ctx, zona, host, preguntas) {

    private val relojRivales = Handler(Looper.getMainLooper())
    private val pasosRival = IntArray(msRivales.size)
    private val vistasRival = ArrayList<TextView>()
    private lateinit var vistaNino: TextView
    private lateinit var zonaPregunta: LinearLayout
    private var pasosNino = 0
    private var recorrido = 0
    private var yaGano = false

    override val pausaAlAcertarMs: Long get() = 800L

    override fun iniciar() {
        val columna = crearPantalla()
        columna.addView(crearPista(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        zonaPregunta = LinearLayout(ctx)
        zonaPregunta.orientation = LinearLayout.VERTICAL
        zonaPregunta.gravity = Gravity.CENTER_HORIZONTAL
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.topMargin = ctx.dp(8)
        columna.addView(zonaPregunta, params)

        super.iniciar()
        for (i in msRivales.indices) programarRival(i)
    }

    // ── La pista ────────────────────────────────────────────────────────────

    private fun crearPista(): LinearLayout {
        val pista = LinearLayout(ctx)
        pista.orientation = LinearLayout.VERTICAL
        pista.background = fondoRedondo(ctx, Estilo.VELO, 24)
        pista.setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(6))

        // ancho de la pista (pantalla - margen de la columna - relleno de la pista) y espacio de la meta
        recorrido = anchoPantalla - ctx.dp(28) - ctx.dp(16) - ctx.dp(CORREDOR_DP) - ctx.dp(META_DP)

        for (rival in corredoresRivales.take(msRivales.size)) {
            vistasRival.add(agregarCarril(pista, rival))
        }
        vistaNino = agregarCarril(pista, corredorNino)
        return pista
    }

    /** Un carril: la línea de la pista, el corredor al principio y la bandera al final. */
    private fun agregarCarril(pista: LinearLayout, corredor: String): TextView {
        val carril = FrameLayout(ctx)
        val linea = View(ctx)
        linea.background = fondoRedondo(ctx, Color.argb(110, 255, 255, 255), 4)
        val paramsLinea = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(5), Gravity.CENTER_VERTICAL)
        paramsLinea.rightMargin = ctx.dp(META_DP) / 2
        carril.addView(linea, paramsLinea)

        val meta = TextView(ctx)
        meta.text = "🏁"
        meta.textSize = 22f
        meta.gravity = Gravity.CENTER
        carril.addView(meta, FrameLayout.LayoutParams(ctx.dp(META_DP), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END))

        val vista = TextView(ctx)
        vista.text = corredor
        vista.textSize = 28f
        vista.gravity = Gravity.CENTER
        vista.includeFontPadding = false
        carril.addView(vista, FrameLayout.LayoutParams(ctx.dp(CORREDOR_DP), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START))

        pista.addView(carril, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(CARRIL_DP)))
        return vista
    }

    private fun mover(vista: TextView, pasos: Int) {
        val fraccion = pasos.toFloat() / preguntas.size
        vista.animate().translationX(fraccion * recorrido).setDuration(450).start()
    }

    // ── Los rivales ─────────────────────────────────────────────────────────

    private fun programarRival(indice: Int) {
        relojRivales.postDelayed(object : Runnable {
            override fun run() {
                if (liberada || terminada || yaGano) return
                pasosRival[indice]++
                mover(vistasRival[indice], pasosRival[indice])
                if (pasosRival[indice] >= preguntas.size) {
                    alPerder()
                } else {
                    relojRivales.postDelayed(this, msRivales[indice])
                }
            }
        }, msRivales[indice])
    }

    private fun detenerRivales() {
        relojRivales.removeCallbacksAndMessages(null)
    }

    private fun alPerder() {
        detenerRivales()
        terminar(false)
    }

    // ── Las preguntas ───────────────────────────────────────────────────────

    override fun limpiarContenido() {
        liberarVideos()
        zonaPregunta.removeAllViews()
    }

    override fun construir(pregunta: Pregunta) {
        val anchoVideo = minOf(ctx.dp(190), anchoPantalla - ctx.dp(120))
        val video = tileVideo(pregunta.objetivo)
        val paramsVideo = LinearLayout.LayoutParams(anchoVideo, TileVideo.altoPara(ctx, anchoVideo))
        paramsVideo.bottomMargin = ctx.dp(6)
        zonaPregunta.addView(video, paramsVideo)

        val botones = LinkedHashMap<String, View>()
        for (palabra in pregunta.opciones) {
            val boton = fichaPalabra(ctx, palabra, 18)
            boton.setOnClickListener {
                elegir(pregunta, palabra, botones) { alAcertarPaso() }
            }
            botones[palabra] = boton
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(54))
            params.setMargins(ctx.dp(20), ctx.dp(4), ctx.dp(20), ctx.dp(4))
            zonaPregunta.addView(boton, params)
        }
    }

    private fun alAcertarPaso() {
        pasosNino++
        mover(vistaNino, pasosNino)
        if (pasosNino >= preguntas.size) {
            yaGano = true
            detenerRivales()
        }
    }

    override fun alTerminarPreguntas() {
        terminar(true)
    }

    override fun pausar() {
        super.pausar()
        detenerRivales()
    }

    override fun reanudar() {
        super.reanudar()
        if (!terminada && !yaGano && !liberada) {
            detenerRivales()
            for (i in msRivales.indices) {
                if (pasosRival[i] < preguntas.size) programarRival(i)
            }
        }
    }

    override fun liberar() {
        detenerRivales()
        super.liberar()
    }

    private companion object {
        const val CORREDOR_DP = 40
        const val META_DP = 36
        const val CARRIL_DP = 44
    }
}
