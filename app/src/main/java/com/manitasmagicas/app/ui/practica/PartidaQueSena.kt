package com.manitasmagicas.app.ui.practica

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo

/**
 * JUEGO 2 · ¿QUÉ SEÑA ES?
 * Se reproduce el video de una seña y aparecen varias imágenes: el niño toca la que corresponde.
 */
class PartidaQueSena(
    ctx: Context,
    zona: FrameLayout,
    host: Anfitrion,
    preguntas: List<Pregunta>
) : PartidaPreguntas(ctx, zona, host, preguntas) {

    override fun construir(pregunta: Pregunta) {
        val columna = crearPantalla()

        // El video de la seña
        val anchoVideo = minOf(ctx.dp(250), anchoPantalla - ctx.dp(80))
        val video = tileVideo(pregunta.objetivo)
        val paramsVideo = LinearLayout.LayoutParams(anchoVideo, TileVideo.altoPara(ctx, anchoVideo))
        paramsVideo.bottomMargin = ctx.dp(8)
        columna.addView(video, paramsVideo)

        val etiqueta = etiquetaRespuesta()
        columna.addView(etiqueta, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Las imágenes entre las que hay que elegir
        val tarjetas = LinkedHashMap<String, View>()
        val cantidad = pregunta.opciones.size
        val columnas = if (cantidad == 3) 3 else 2
        val lado = minOf(ctx.dp(112), (anchoPantalla - ctx.dp(28) - columnas * ctx.dp(10)) / columnas)
        for (palabra in pregunta.opciones) {
            val tarjeta = tileEmoji(ctx, DiccionarioRepo.icono(palabra, false), if (columnas == 3) 42 else 52)
            tarjeta.setOnClickListener {
                elegir(pregunta, palabra, tarjetas) {
                    etiqueta.text = "¡Es «${pregunta.objetivo}»! 🎉"
                }
            }
            tarjetas[palabra] = tarjeta
        }
        columna.addView(
            cuadricula(ctx, tarjetas.values.toList(), columnas, lado, lado),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
    }
}
