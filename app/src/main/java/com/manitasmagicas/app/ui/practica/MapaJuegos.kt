package com.manitasmagicas.app.ui.practica

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * El "mapa de niveles" de Práctica y memoria: una tarjeta de color por juego, con sus 3 dificultades
 * y las estrellas que lleva el niño en cada una. Se dibuja desde el código (ver PracticaFragment).
 */
object MapaJuegos {

    /** Texto de estrellas: ⭐⭐☆ */
    fun estrellasTexto(cantidad: Int): String =
        "⭐".repeat(cantidad.coerceIn(0, 3)) + "☆".repeat(3 - cantidad.coerceIn(0, 3))

    /**
     * Agrega al [contenedor] una tarjeta por juego.
     * [estrellas] dice cuántas estrellas tiene cada etapa; [alPulsar] avisa qué etapa tocó el niño y si está abierta.
     */
    fun dibujar(
        contenedor: LinearLayout,
        estrellas: (Etapa) -> Int,
        alPulsar: (Etapa, Boolean) -> Unit
    ) {
        contenedor.removeAllViews()
        val ctx = contenedor.context
        for (juego in Juego.values()) {
            val tarjeta = tarjetaDeJuego(ctx, juego, estrellas, alPulsar)
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            params.bottomMargin = ctx.dp(14)
            contenedor.addView(tarjeta, params)
        }
    }

    private fun tarjetaDeJuego(
        ctx: Context,
        juego: Juego,
        estrellas: (Etapa) -> Int,
        alPulsar: (Etapa, Boolean) -> Unit
    ): View {
        val paleta = Estilo.paleta(juego)
        val abierto = Desbloqueo.estaAbierta(Etapa(juego, Dificultad.FACIL), estrellas)

        val tarjeta = LinearLayout(ctx)
        tarjeta.orientation = LinearLayout.VERTICAL
        tarjeta.setPadding(ctx.dp(16), ctx.dp(14), ctx.dp(16), ctx.dp(14) + ctx.dp(5))
        tarjeta.background = fondoTarjeta(ctx, paleta)
        tarjeta.alpha = if (abierto) 1f else 0.6f

        // Arriba: insignia, título y estrellas del juego
        val arriba = LinearLayout(ctx)
        arriba.orientation = LinearLayout.HORIZONTAL
        arriba.gravity = Gravity.CENTER_VERTICAL

        val insignia = TextView(ctx)
        insignia.text = if (abierto) juego.emoji else "🔒"
        insignia.textSize = 28f
        insignia.gravity = Gravity.CENTER
        insignia.includeFontPadding = false
        insignia.background = fondoRedondo(ctx, Color.argb(70, 255, 255, 255), 30)
        arriba.addView(insignia, LinearLayout.LayoutParams(ctx.dp(58), ctx.dp(58)))

        val textos = LinearLayout(ctx)
        textos.orientation = LinearLayout.VERTICAL
        val paramsTextos = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        paramsTextos.leftMargin = ctx.dp(12)
        val titulo = TextView(ctx)
        titulo.text = "Nivel ${juego.id} · ${juego.titulo}"
        titulo.textSize = 16.5f
        titulo.typeface = Typeface.DEFAULT_BOLD
        titulo.setTextColor(Color.WHITE)
        titulo.setShadowLayer(3f, 0f, 1.5f, Color.argb(70, 0, 0, 0))
        textos.addView(titulo)
        val resumen = TextView(ctx)
        resumen.text = juego.resumen
        resumen.textSize = 12.5f
        resumen.typeface = Typeface.DEFAULT_BOLD
        resumen.setTextColor(Color.argb(235, 255, 255, 255))
        textos.addView(resumen)
        arriba.addView(textos, paramsTextos)

        val total = Dificultad.values().sumOf { estrellas(Etapa(juego, it)).coerceIn(0, 3) }
        val chip = TextView(ctx)
        chip.text = "⭐ $total/9"
        chip.textSize = 12.5f
        chip.typeface = Typeface.DEFAULT_BOLD
        chip.setTextColor(paleta.oscuro)
        chip.background = fondoRedondo(ctx, Color.WHITE, 14)
        chip.setPadding(ctx.dp(9), ctx.dp(4), ctx.dp(9), ctx.dp(4))
        arriba.addView(chip)
        tarjeta.addView(arriba, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Abajo: las 3 dificultades
        val fila = LinearLayout(ctx)
        fila.orientation = LinearLayout.HORIZONTAL
        val paramsFila = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        paramsFila.topMargin = ctx.dp(12)
        for (dificultad in Dificultad.values()) {
            val etapa = Etapa(juego, dificultad)
            val etapaAbierta = Desbloqueo.estaAbierta(etapa, estrellas)
            val ganadas = estrellas(etapa)
            val pastilla = pastillaDeEtapa(ctx, paleta, dificultad, etapaAbierta, ganadas)
            pastilla.setOnClickListener { alPulsar(etapa, etapaAbierta) }
            val params = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            params.setMargins(ctx.dp(3), 0, ctx.dp(3), 0)
            fila.addView(pastilla, params)
        }
        tarjeta.addView(fila, paramsFila)
        return tarjeta
    }

    private fun pastillaDeEtapa(ctx: Context, paleta: Paleta, dificultad: Dificultad, abierta: Boolean, ganadas: Int): TextView {
        val pastilla = TextView(ctx)
        pastilla.gravity = Gravity.CENTER
        pastilla.textSize = 12.5f
        pastilla.typeface = Typeface.DEFAULT_BOLD
        pastilla.setPadding(ctx.dp(4), ctx.dp(8), ctx.dp(4), ctx.dp(8))
        pastilla.isClickable = true
        pastilla.isFocusable = true
        if (abierta) {
            pastilla.text = "${dificultad.emoji} ${dificultad.etiqueta}\n${estrellasTexto(ganadas)}"
            pastilla.setTextColor(paleta.oscuro)
            pastilla.background = fondoRedondo(ctx, Color.WHITE, 16)
        } else {
            pastilla.text = "🔒 ${dificultad.etiqueta}\n· · ·"
            pastilla.setTextColor(Color.argb(220, 255, 255, 255))
            pastilla.background = fondoRedondo(ctx, Color.argb(70, 0, 0, 0), 16)
        }
        return pastilla
    }

    /** Degradado del color del juego sobre una sombra más oscura (efecto "botón" con grosor). */
    private fun fondoTarjeta(ctx: Context, paleta: Paleta): LayerDrawable {
        val radio = ctx.dp(26).toFloat()
        val sombra = GradientDrawable()
        sombra.shape = GradientDrawable.RECTANGLE
        sombra.cornerRadius = radio
        sombra.setColor(paleta.oscuro)
        val cara = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(paleta.claro, paleta.base))
        cara.shape = GradientDrawable.RECTANGLE
        cara.cornerRadius = radio
        val capas = LayerDrawable(arrayOf(sombra, cara))
        capas.setLayerInset(1, 0, 0, 0, ctx.dp(5))
        return capas
    }
}
