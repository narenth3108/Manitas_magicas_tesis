package com.manitasmagicas.app.ui.gesto

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector

/**
 * Busca la cara en el cuadro (MediaPipe Face Detector). Solo lo usa el modo Palabras: la cara es la
 * referencia para saber DÓNDE se hace la seña (en la boca, en la frente, en el pecho...).
 *
 * Es el mismo modelo con el que se sacaron los datos de entrenamiento de los videos
 * (assets/gesto/face_detection_short_range.tflite, unos 230 kB, viene con la app).
 * Funciona en modo IMAGE: [detectar] responde enseguida, en el mismo hilo (el de la cámara).
 *
 * También suaviza la posición (para que no "salte" de un cuadro a otro) y recuerda la última cara
 * vista durante [recuerdoMs]: cuando una mano tapa la cara, el detector a veces la pierde.
 */
class DetectorCara(context: Context, private val recuerdoMs: Long = 1500L) {

    /** Centro (x, y) y ancho de la cara, en proporción de la imagen (0..1). */
    data class Cara(val x: Float, val y: Float, val ancho: Float)

    private val detector: FaceDetector
    @Volatile private var cerrado = false
    @Volatile private var ultima: Cara? = null
    @Volatile private var ultimaMs = 0L

    init {
        val base = BaseOptions.builder()
            .setModelAssetPath(RUTA_MODELO)
            .setDelegate(Delegate.CPU)
            .build()
        val opciones = FaceDetector.FaceDetectorOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setMinDetectionConfidence(0.5f)
            .build()
        detector = FaceDetector.createFromOptions(context.applicationContext, opciones)
    }

    /** Analiza un cuadro (hilo de la cámara). Si no encuentra cara, se queda con la anterior. */
    @Synchronized
    fun detectar(bitmap: Bitmap, ahoraMs: Long) {
        if (cerrado || bitmap.width <= 0 || bitmap.height <= 0) return
        val resultado = try {
            detector.detect(BitmapImageBuilder(bitmap).build())
        } catch (e: Exception) {
            return
        }
        val caja = resultado.detections().maxByOrNull { it.boundingBox().width() }?.boundingBox() ?: return
        val nueva = Cara(
            x = caja.centerX() / bitmap.width,
            y = caja.centerY() / bitmap.height,
            ancho = caja.width() / bitmap.width
        )
        val previa = ultima
        ultima = if (previa == null || ahoraMs - ultimaMs > recuerdoMs) {
            nueva
        } else {
            Cara(
                previa.x + SUAVIZADO * (nueva.x - previa.x),
                previa.y + SUAVIZADO * (nueva.y - previa.y),
                previa.ancho + SUAVIZADO * (nueva.ancho - previa.ancho)
            )
        }
        ultimaMs = ahoraMs
    }

    /** La cara vigente, o null si no se ha visto una en los últimos [recuerdoMs]. */
    fun cara(ahoraMs: Long): Cara? {
        val c = ultima ?: return null
        return if (ahoraMs - ultimaMs <= recuerdoMs) c else null
    }

    /** Olvida la cara (por ejemplo, al voltear la cámara). */
    fun olvidar() {
        ultima = null
    }

    @Synchronized
    fun cerrar() {
        if (cerrado) return
        cerrado = true
        try {
            detector.close()
        } catch (e: Exception) {
            // ya estaba cerrado
        }
    }

    companion object {
        const val RUTA_MODELO = "gesto/face_detection_short_range.tflite"
        private const val SUAVIZADO = 0.4f
    }
}
