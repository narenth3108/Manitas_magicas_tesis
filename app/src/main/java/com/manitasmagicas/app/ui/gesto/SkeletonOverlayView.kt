package com.manitasmagicas.app.ui.gesto

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

/**
 * Dibuja el "esqueleto" de las manos (huesitos y articulaciones) encima de la cámara,
 * para que el niño vea que la app sí lo está viendo. Puede dibujar una o dos manos.
 *
 * Los puntos llegan en coordenadas de la imagen analizada (ya girada y, en la cámara frontal,
 * en espejo, igual que lo que muestra la vista previa). La vista previa usa FILL_CENTER
 * (llena la caja y recorta lo que sobra), así que aquí se hace la misma cuenta.
 */
class SkeletonOverlayView @JvmOverloads constructor(
    context: Context,
    atributos: AttributeSet? = null
) : View(context, atributos) {

    private class Mano(val x: FloatArray, val y: FloatArray, val ancho: Int, val alto: Int)

    @Volatile private var manos: List<Mano> = emptyList()

    private val densidad = resources.displayMetrics.density

    private val pincelHueso = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 4f * densidad
        strokeCap = Paint.Cap.ROUND
    }
    private val pincelPunto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF6B57")   // coral de la app
        style = Paint.Style.FILL
    }
    private val pincelPuntaDedo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC23C")   // dorado de la app
        style = Paint.Style.FILL
    }

    /** Se puede llamar desde cualquier hilo. null o lista vacía = borrar el dibujo. */
    fun mostrar(resultado: List<DetectorManos.ResultadoMano>?) {
        manos = resultado.orEmpty().map { Mano(it.x, it.y, it.ancho, it.alto) }
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (m in manos) dibujar(canvas, m)
    }

    private fun dibujar(canvas: Canvas, m: Mano) {
        if (m.ancho <= 0 || m.alto <= 0 || width == 0 || height == 0) return

        // Misma cuenta que PreviewView.ScaleType.FILL_CENTER
        val escala = max(width.toFloat() / m.ancho, height.toFloat() / m.alto)
        val desvioX = (width - m.ancho * escala) / 2f
        val desvioY = (height - m.alto * escala) / 2f
        fun px(i: Int) = m.x[i] * m.ancho * escala + desvioX
        fun py(i: Int) = m.y[i] * m.alto * escala + desvioY

        for ((a, b) in CONEXIONES) {
            canvas.drawLine(px(a), py(a), px(b), py(b), pincelHueso)
        }
        for (i in 0 until CaracteristicasMano.PUNTOS) {
            val esPunta = i == 4 || i == 8 || i == 12 || i == 16 || i == 20
            canvas.drawCircle(
                px(i), py(i),
                (if (esPunta) 7f else 5f) * densidad,
                if (esPunta) pincelPuntaDedo else pincelPunto
            )
        }
    }

    companion object {
        /** Qué punto se une con cuál (la numeración es la de MediaPipe: 0 = muñeca, 4 = punta del pulgar...) */
        private val CONEXIONES = listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 4,            // pulgar
            0 to 5, 5 to 6, 6 to 7, 7 to 8,            // índice
            5 to 9, 9 to 10, 10 to 11, 11 to 12,       // medio
            9 to 13, 13 to 14, 14 to 15, 15 to 16,     // anular
            13 to 17, 17 to 18, 18 to 19, 19 to 20,    // meñique
            0 to 17                                    // borde de la palma
        )
    }
}
