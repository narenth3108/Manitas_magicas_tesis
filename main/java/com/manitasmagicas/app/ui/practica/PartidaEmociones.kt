package com.manitasmagicas.app.ui.practica

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo

/**
 * JUEGO 4 · EL MUNDO DE LAS EMOCIONES
 * Un personaje espera, pensativo 🤔, mientras se reproduce la seña de una emoción. El niño elige la cara
 * que expresa esa emoción y el personaje la imita. Solo se usan las emociones que tienen video grabado.
 */
class PartidaEmociones(
    ctx: Context,
    zona: FrameLayout,
    host: Anfitrion,
    preguntas: List<Pregunta>
) : PartidaPreguntas(ctx, zona, host, preguntas) {

    override fun construir(pregunta: Pregunta) {
        val columna = crearPantalla()

        // Escenario: el personaje (a la izquierda) y el video de la seña (a la derecha)
        val escenario = LinearLayout(ctx)
        escenario.orientation = LinearLayout.HORIZONTAL
        escenario.gravity = Gravity.CENTER_VERTICAL

        val anchoVideo = minOf(ctx.dp(190), (anchoPantalla - ctx.dp(28)) * 55 / 100)
        val ladoPersonaje = minOf(ctx.dp(120), anchoPantalla - ctx.dp(28) - anchoVideo - ctx.dp(16))

        val personaje = LinearLayout(ctx)
        personaje.orientation = LinearLayout.VERTICAL
        personaje.gravity = Gravity.CENTER
        personaje.background = fondo3d(ctx, Estilo.BLANCO, Estilo.SOMBRA_BLANCA, 60, GROSOR_3D_DP)
        personaje.setPadding(0, 0, 0, ctx.dp(GROSOR_3D_DP))
        val cara = TextView(ctx)
        cara.text = "🤔"
        cara.textSize = 52f
        cara.gravity = Gravity.CENTER
        cara.includeFontPadding = false
        personaje.addView(cara)
        val paramsPersonaje = LinearLayout.LayoutParams(ladoPersonaje, ladoPersonaje)
        paramsPersonaje.rightMargin = ctx.dp(12)
        escenario.addView(personaje, paramsPersonaje)

        val video = tileVideo(pregunta.objetivo)
        escenario.addView(video, LinearLayout.LayoutParams(anchoVideo, TileVideo.altoPara(ctx, anchoVideo)))
        columna.addView(escenario, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val etiqueta = etiquetaRespuesta()
        val paramsEtiqueta = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        paramsEtiqueta.topMargin = ctx.dp(6)
        columna.addView(etiqueta, paramsEtiqueta)

        // Las caras entre las que hay que elegir
        val tarjetas = LinkedHashMap<String, View>()
        val columnas = if (pregunta.opciones.size == 2) 2 else 3
        val lado = minOf(ctx.dp(104), (anchoPantalla - ctx.dp(28) - columnas * ctx.dp(10)) / columnas)
        for (emocion in pregunta.opciones) {
            val tarjeta = tileEmoji(ctx, DiccionarioRepo.icono(emocion, false), 46)
            tarjeta.setOnClickListener {
                elegir(pregunta, emocion, tarjetas) {
                    cara.text = DiccionarioRepo.icono(pregunta.objetivo, false)
                    rebotar(personaje)
                    etiqueta.text = "¡${pregunta.objetivo}! 🎉"
                }
            }
            tarjetas[emocion] = tarjeta
        }
        columna.addView(
            cuadricula(ctx, tarjetas.values.toList(), columnas, lado, lado),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
    }
}
