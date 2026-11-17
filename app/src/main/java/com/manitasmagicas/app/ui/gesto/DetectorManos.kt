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
 * los 21 puntos de cada mano (muñeca, nudillos, puntas de los dedos...). Busca hasta DOS manos:
 * las letras y los números usan una; muchas palabras usan las dos. [ResultadoManos.principal] es la
 * mano más grande (la usa el modo recolección).
 *
 * Funciona en modo LIVE_STREAM: se le entrega el cuadro con [detectar] y el resultado llega
 * después, en OTRO hilo, a [alResultado] (con la lista vacía si en ese cuadro no hay manos).
 * El modelo (hand_landmarker.task) está en assets/gesto/ y lo descarga Gradle al compilar.
 *
 * Si falta el archivo del modelo o la librería nativa no carga, el constructor lanza una excepción.
 */
class DetectorManos(
    context: Context,
    private val alResultado: (ResultadoManos) -> Unit,
    private val alError: (String) -> Unit
) {

    /**
     * Los 21 puntos de UNA mano. x, y en 0..1 (proporción de la imagen); z con la misma escala que x.
     * esDerecha: lo que dice MediaPipe sobre si es la mano derecha o la izquierda.
     */
    class ResultadoMano(
        val x: FloatArray,
        val y: FloatArray,
        val z: FloatArray,
        val ancho: Int,
        val alto: Int,
        val esDerecha: Boolean
    ) {
        /** Qué tan grande se ve la mano (muñeca → base del dedo medio, en píxeles). */
        val tamano: Float
            get() {
                val dx = (x[9] - x[0]) * ancho
                val dy = (y[9] - y[0]) * alto
                return kotlin.math.sqrt(dx * dx + dy * dy)
            }
    }

    /** Todas las manos de un cuadro (0, 1 o 2). */
    class ResultadoManos(val manos: List<ResultadoMano>, val ancho: Int, val alto: Int) {
        /** La mano que se ve más grande (la más cerca de la cámara): la que hace la letra o el número. */
        val principal: ResultadoMano? get() = manos.maxByOrNull { it.tamano }

        /** [izquierda, derecha], como las espera [CaracteristicasSecuencia]. */
        fun porLado(): List<CaracteristicasSecuencia.Mano?> {
            val izquierda = manos.firstOrNull { !it.esDerecha }
            val derecha = manos.firstOrNull { it.esDerecha }
            return listOf(izquierda, derecha).map { m -> m?.let { CaracteristicasSecuencia.Mano(it.x, it.y, it.z) } }
        }
    }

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
            .setNumHands(2)                       // dos manos: varias palabras se hacen con ambas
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

    private fun convertir(resultado: HandLandmarkerResult, ancho: Int, alto: Int): ResultadoManos {
        val manos = ArrayList<ResultadoMano>(2)
        val lados = resultado.handedness()
        for ((i, mano) in resultado.landmarks().withIndex()) {
            if (mano.size < CaracteristicasMano.PUNTOS) continue
            val esDerecha = lados.getOrNull(i)?.firstOrNull()?.categoryName() == "Right"
            val x = FloatArray(CaracteristicasMano.PUNTOS) { mano[it].x() }
            val y = FloatArray(CaracteristicasMano.PUNTOS) { mano[it].y() }
            val z = FloatArray(CaracteristicasMano.PUNTOS) { mano[it].z() }
            manos.add(ResultadoMano(x, y, z, ancho, alto, esDerecha))
        }
        return ResultadoManos(manos, ancho, alto)
    }

    companion object {
        const val RUTA_MODELO = "gesto/hand_landmarker.task"
    }
}
