package com.manitasmagicas.app.ui.gesto

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

/**
 * Envuelve a MediaPipe Hand Landmarker: recibe cuadros de la cámara y avisa dónde están
 * los 21 puntos de la mano (muñeca, nudillos, puntas de los dedos...).
 *
 * Funciona en modo LIVE_STREAM: se le entrega el cuadro con [detectar] y el resultado llega
 * después, en OTRO hilo, a [alResultado] (con null si en ese cuadro no hay mano).
 * El modelo (hand_landmarker.task) está en assets/gesto/ y lo descarga Gradle al compilar.
 *
 * Si falta el archivo del modelo o la librería nativa no carga, el constructor lanza una excepción.
 */
class DetectorManos(
    context: Context,
    private val alResultado: (ResultadoMano?) -> Unit,
    private val alError: (String) -> Unit
) {

    /** Los 21 puntos de UNA mano. x, y en 0..1 (proporción de la imagen); z con la misma escala que x. */
    class ResultadoMano(
        val x: FloatArray,
        val y: FloatArray,
        val z: FloatArray,
        val ancho: Int,
        val alto: Int
    )

    @Volatile private var cerrado = false
    private var ultimoTiempoMs = -1L
    private val detector: HandLandmarker

    init {
        val base = BaseOptions.builder()
            .setModelAssetPath(RUTA_MODELO)
            .setDelegate(Delegate.CPU)
            .build()

        val opciones = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(1)                       // una sola mano: una seña a la vez
            .setMinHandDetectionConfidence(0.5f)
            .setMinHandPresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setResultListener { resultado, imagen ->
                if (!cerrado) alResultado(convertir(resultado, imagen.width, imagen.height))
            }
            .setErrorListener { error ->
                if (!cerrado) alError(error.message ?: "error desconocido")
            }
            .build()

        detector = HandLandmarker.createFromOptions(context.applicationContext, opciones)
    }

    /** Entrega un cuadro. Las marcas de tiempo deben ir siempre en aumento (MediaPipe lo exige). */
    fun detectar(bitmap: Bitmap, tiempoMs: Long) {
        if (cerrado) return
        if (tiempoMs <= ultimoTiempoMs) return
        ultimoTiempoMs = tiempoMs
        try {
            detector.detectAsync(BitmapImageBuilder(bitmap).build(), tiempoMs)
        } catch (e: Exception) {
            if (!cerrado) alError(e.message ?: "error al analizar el cuadro")
        }
    }

    fun cerrar() {
        if (cerrado) return
        cerrado = true
        try {
            detector.close()
        } catch (e: Exception) {
            // ya estaba cerrado; no pasa nada
        }
    }

    private fun convertir(resultado: HandLandmarkerResult, ancho: Int, alto: Int): ResultadoMano? {
        val mano = resultado.landmarks().firstOrNull() ?: return null
        if (mano.size < CaracteristicasMano.PUNTOS) return null
        val x = FloatArray(CaracteristicasMano.PUNTOS) { mano[it].x() }
        val y = FloatArray(CaracteristicasMano.PUNTOS) { mano[it].y() }
        val z = FloatArray(CaracteristicasMano.PUNTOS) { mano[it].z() }
        return ResultadoMano(x, y, z, ancho, alto)
    }

    companion object {
        const val RUTA_MODELO = "gesto/hand_landmarker.task"
    }
}
