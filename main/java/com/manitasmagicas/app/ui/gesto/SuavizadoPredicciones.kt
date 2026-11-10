package com.manitasmagicas.app.ui.gesto

/**
 * Estabiliza lo que dice el clasificador. Sin esto, el texto parpadearía en cada cuadro
 * (la cámara entrega ~30 cuadros por segundo y cada uno puede dar un resultado un poco distinto).
 *
 *  - Mezcla las probabilidades de los últimos cuadros (promedio exponencial).
 *  - Solo acepta una seña si la confianza supera el umbral.
 *  - "Confirma" la seña (para escribirla en la frase) cuando el niño la mantiene quieta
 *    durante [tiempoMantenerMs]. Para volver a escribir la misma seña hay que quitarla y ponerla otra vez.
 *
 * Kotlin puro (sin Android) para poder probarlo en el computador.
 */
class SuavizadoPredicciones(
    private val alfa: Float = 0.45f,
    private val umbral: Float = 0.75f,
    private val tiempoMantenerMs: Long = 1000L
) {

    /**
     * @property indice  seña vista ahora (índice en la lista de etiquetas), o -1 si no hay una segura
     * @property confianza  confianza suavizada de [indice] (0..1)
     * @property manoVisible  hay una mano en la cámara
     * @property progreso  cuánto falta para confirmar (0..1); vale 1 cuando ya se confirmó
     * @property confirmada  índice recién confirmado en ESTE cuadro, o -1
     */
    data class Estado(
        val indice: Int,
        val confianza: Float,
        val manoVisible: Boolean,
        val progreso: Float,
        val confirmada: Int
    )

    private var suavizado: FloatArray? = null
    private var indiceEnEspera = -1
    private var inicioEspera = 0L
    private var yaConfirmada = false

    /** @param probabilidades salida del clasificador, o null si en este cuadro no hay mano */
    @Synchronized
    fun actualizar(probabilidades: FloatArray?, ahoraMs: Long): Estado {
        if (probabilidades == null) {
            reiniciar()
            return Estado(-1, 0f, false, 0f, -1)
        }

        val previo = suavizado
        val actual = if (previo == null || previo.size != probabilidades.size) {
            probabilidades.copyOf()
        } else {
            FloatArray(probabilidades.size) { alfa * probabilidades[it] + (1f - alfa) * previo[it] }
        }
        suavizado = actual

        var mejor = 0
        for (i in 1 until actual.size) if (actual[i] > actual[mejor]) mejor = i
        val confianza = actual[mejor]
        val candidato = if (confianza >= umbral) mejor else -1

        if (candidato != indiceEnEspera) {
            indiceEnEspera = candidato
            inicioEspera = ahoraMs
            yaConfirmada = false
        }
        if (candidato < 0) return Estado(-1, confianza, true, 0f, -1)

        if (yaConfirmada) return Estado(candidato, confianza, true, 1f, -1)

        val transcurrido = ahoraMs - inicioEspera
        if (transcurrido >= tiempoMantenerMs) {
            yaConfirmada = true
            return Estado(candidato, confianza, true, 1f, candidato)
        }
        val progreso = (transcurrido.toFloat() / tiempoMantenerMs.toFloat()).coerceIn(0f, 1f)
        return Estado(candidato, confianza, true, progreso, -1)
    }

    @Synchronized
    fun reiniciar() {
        suavizado = null
        indiceEnEspera = -1
        inicioEspera = 0L
        yaConfirmada = false
    }
}
