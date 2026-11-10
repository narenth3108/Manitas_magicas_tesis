package com.manitasmagicas.app.ui.practica

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo

/**
 * JUEGO 1 · ENCUENTRA LA PAREJA
 * El niño ve una imagen (por ejemplo un caballo) y elige, entre varios videos, el de su seña.
 */
class PartidaPareja(
    ctx: Context,
    zona: FrameLayout,
    host: Anfitrion,
    preguntas: List<Pregunta>
) : PartidaPreguntas(ctx, zona, host, preguntas) {

    override fun construir(pregunta: Pregunta) {
        val columna = crearPantalla()

        // La imagen que hay que "emparejar"
        val heroe = LinearLayout(ctx)
        heroe.orientation = LinearLayout.VERTICAL
        heroe.gravity = Gravity.CENTER_HORIZONTAL
        heroe.background = fondo3d(ctx, Estilo.BLANCO, Estilo.SOMBRA_BLANCA, 26, GROSOR_3D_DP)
        heroe.setPadding(ctx.dp(30), ctx.dp(12), ctx.dp(30), ctx.dp(14) + ctx.dp(GROSOR_3D_DP))
        val dibujo = TextView(ctx)
        dibujo.text = DiccionarioRepo.icono(pregunta.objetivo, false)
        dibujo.textSize = 72f
        dibujo.gravity = Gravity.CENTER
        dibujo.includeFontPadding = false
        heroe.addView(dibujo)
        val nombre = TextView(ctx)
        nombre.text = pregunta.objetivo
        nombre.textSize = 20f
        nombre.typeface = Typeface.DEFAULT_BOLD
        nombre.setTextColor(Estilo.TINTA)
        nombre.gravity = Gravity.CENTER
        heroe.addView(nombre)
        val paramsHeroe = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        paramsHeroe.bottomMargin = ctx.dp(8)
        columna.addView(heroe, paramsHeroe)

        // Los videos entre los que hay que elegir
        val etiqueta = etiquetaRespuesta()
        val tarjetas = LinkedHashMap<String, View>()
        val columnas = 2
        val ancho = minOf(ctx.dp(172), (anchoPantalla - ctx.dp(28) - columnas * ctx.dp(10)) / columnas)
        for (palabra in pregunta.opciones) {
            val tarjeta = tileVideo(palabra)
            tarjeta.setOnClickListener {
                elegir(pregunta, palabra, tarjetas) {
                    etiqueta.text = "¡Sí! Es «${pregunta.objetivo}» 🎉"
                }
            }
            tarjetas[palabra] = tarjeta
        }
        columna.addView(
            cuadricula(ctx, tarjetas.values.toList(), columnas, ancho, TileVideo.altoPara(ctx, ancho)),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        columna.addView(etiqueta, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}
