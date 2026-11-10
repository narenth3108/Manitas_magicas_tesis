package com.manitasmagicas.app.ui.practica

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo

/**
 * JUEGO 3 · EL TREN DE LAS PALABRAS
 * Un tren con vagones vacíos: cada vagón muestra una imagen y necesita su palabra.
 * El niño mira el video de la seña del vagón marcado y toca la palabra que corresponde.
 * Al llenar todo el tren, el tren sale a toda velocidad y el niño gana su recompensa 🎁.
 */
class PartidaTren(
    ctx: Context,
    zona: FrameLayout,
    host: Anfitrion,
    private val plan: PlanTren
) : Partida(ctx, zona, host) {

    private class Vagon(val caja: LinearLayout, val palabra: TextView)

    private val vagones = ArrayList<Vagon>()
    private val fichas = LinkedHashMap<String, TextView>()
    private var actual = 0
    private var fallos = 0
    private var vagonesConFallo = 0
    private var falloEnEste = false
    private var bloqueado = false

    private lateinit var tren: LinearLayout
    private lateinit var carrilTren: HorizontalScrollView
    private lateinit var video: TileVideo
    private lateinit var etiqueta: TextView

    override fun iniciar() {
        val columna = crearPantalla()

        // El tren: locomotora + un vagón por palabra
        carrilTren = HorizontalScrollView(ctx)
        carrilTren.isHorizontalScrollBarEnabled = false
        tren = LinearLayout(ctx)
        tren.orientation = LinearLayout.HORIZONTAL
        tren.gravity = Gravity.BOTTOM
        tren.setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))

        val locomotora = TextView(ctx)
        locomotora.text = "🚂"
        locomotora.textSize = 46f
        locomotora.gravity = Gravity.CENTER
        locomotora.includeFontPadding = false
        tren.addView(locomotora, LinearLayout.LayoutParams(ctx.dp(70), ViewGroup.LayoutParams.WRAP_CONTENT))

        for (palabra in plan.vagones) {
            val vagon = crearVagon(palabra)
            vagones.add(vagon)
            val params = LinearLayout.LayoutParams(ctx.dp(82), ViewGroup.LayoutParams.WRAP_CONTENT)
            params.leftMargin = ctx.dp(6)
            tren.addView(vagon.caja, params)
        }
        carrilTren.addView(tren, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        columna.addView(carrilTren, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // El video de la seña del vagón marcado
        val anchoVideo = minOf(ctx.dp(210), anchoPantalla - ctx.dp(100))
        video = tileVideo(plan.vagones[0])
        val paramsVideo = LinearLayout.LayoutParams(anchoVideo, TileVideo.altoPara(ctx, anchoVideo))
        paramsVideo.topMargin = ctx.dp(6)
        columna.addView(video, paramsVideo)

        etiqueta = etiquetaRespuesta()
        columna.addView(etiqueta, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // El banco de palabras
        val columnas = 2
        val ancho = minOf(ctx.dp(160), (anchoPantalla - ctx.dp(28) - columnas * ctx.dp(10)) / columnas)
        for (palabra in plan.banco) {
            val ficha = fichaPalabra(ctx, palabra)
            ficha.setOnClickListener { alElegir(palabra) }
            fichas[palabra] = ficha
        }
        columna.addView(
            cuadricula(ctx, fichas.values.toList(), columnas, ancho, ctx.dp(54)),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        host.progreso(0, plan.vagones.size)
        resaltar(0)
    }

    private fun crearVagon(palabra: String): Vagon {
        val caja = LinearLayout(ctx)
        caja.orientation = LinearLayout.VERTICAL
        caja.gravity = Gravity.CENTER_HORIZONTAL
        caja.setPadding(ctx.dp(4), ctx.dp(8), ctx.dp(4), ctx.dp(8) + ctx.dp(GROSOR_3D_DP))

        val dibujo = TextView(ctx)
        dibujo.text = DiccionarioRepo.icono(palabra, false)
        dibujo.textSize = 34f
        dibujo.gravity = Gravity.CENTER
        dibujo.includeFontPadding = false
        caja.addView(dibujo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val hueco = TextView(ctx)
        hueco.text = "?"
        hueco.textSize = 13f
        hueco.typeface = Typeface.DEFAULT_BOLD
        hueco.setTextColor(Estilo.TINTA_SUAVE)
        hueco.gravity = Gravity.CENTER
        hueco.maxLines = 1
        hueco.background = fondoRedondo(ctx, Color.argb(255, 238, 235, 250), 10)
        hueco.setPadding(ctx.dp(4), ctx.dp(3), ctx.dp(4), ctx.dp(3))
        val paramsHueco = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        paramsHueco.topMargin = ctx.dp(4)
        caja.addView(hueco, paramsHueco)

        return Vagon(caja, hueco)
    }

    /** Marca el vagón que toca llenar: más grande y con borde dorado. */
    private fun resaltar(indice: Int) {
        for ((i, vagon) in vagones.withIndex()) {
            val llenado = i < indice
            when {
                llenado -> {
                    vagon.caja.background = fondo3d(ctx, Estilo.VERDE, Estilo.VERDE_OSCURO, 18, GROSOR_3D_DP)
                    vagon.caja.scaleX = 1f
                    vagon.caja.scaleY = 1f
                }
                i == indice -> {
                    vagon.caja.background = fondo3d(ctx, Color.parseColor("#FFF3C4"), Estilo.ORO, 18, GROSOR_3D_DP)
                    vagon.caja.scaleX = 1.08f
                    vagon.caja.scaleY = 1.08f
                }
                else -> {
                    vagon.caja.background = fondo3d(ctx, Estilo.BLANCO, Estilo.SOMBRA_BLANCA, 18, GROSOR_3D_DP)
                    vagon.caja.scaleX = 1f
                    vagon.caja.scaleY = 1f
                }
            }
        }
        carrilTren.post {
            if (indice < vagones.size) carrilTren.smoothScrollTo(maxOf(0, vagones[indice].caja.left - ctx.dp(80)), 0)
        }
    }

    private fun alElegir(palabra: String) {
        if (bloqueado || liberada || terminada) return
        val ficha = fichas[palabra] ?: return
        val objetivo = plan.vagones[actual]
        if (palabra == objetivo) {
            bloqueado = true
            host.palabraAprendida(objetivo)
            val vagon = vagones[actual]
            vagon.palabra.text = objetivo
            vagon.palabra.setTextColor(Estilo.BLANCO)
            vagon.palabra.background = fondoRedondo(ctx, Estilo.VERDE_OSCURO, 10)
            rebotar(vagon.caja)
            ficha.isClickable = false
            ficha.alpha = 0.25f
            etiqueta.text = "¡Muy bien! «$objetivo» 🎉"
            if (falloEnEste) vagonesConFallo++
            actual++
            host.progreso(actual, plan.vagones.size)
            if (actual >= plan.vagones.size) {
                resaltar(actual)
                luego(700) { salirElTren() }
            } else {
                luego(PAUSA_AL_ACERTAR_MS) { siguienteVagon() }
            }
        } else {
            fallos++
            falloEnEste = true
            aplicarEstado(ficha, EstadoOpcion.ERROR)
            sacudir(ficha)
            luego(700) { if (fichas[palabra]?.isClickable == true) aplicarEstado(ficha, EstadoOpcion.NORMAL) }
        }
    }

    private fun siguienteVagon() {
        bloqueado = false
        falloEnEste = false
        etiqueta.text = ""
        resaltar(actual)
        video.video.cargar(plan.vagones[actual])
    }

    /** El tren completo sale hacia la derecha: es la recompensa. */
    private fun salirElTren() {
        etiqueta.text = "🎁 ¡Completaste el tren!"
        tren.animate().translationX((anchoPantalla + ctx.dp(300)).toFloat()).setDuration(1400).start()
        luego(1500) {
            if (!terminada) {
                terminada = true
                host.terminar(Resultado(plan.vagones.size, vagonesConFallo, fallos, true))
            }
        }
    }
}
