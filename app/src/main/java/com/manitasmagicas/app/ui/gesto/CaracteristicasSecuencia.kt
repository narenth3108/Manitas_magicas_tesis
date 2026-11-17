package com.manitasmagicas.app.ui.gesto

import kotlin.math.sqrt

/**
 * Lo que "come" el modelo de Seña a texto (letras, números y palabras en un solo modelo).
 *
 * Las palabras de la LSC casi siempre llevan movimiento, muchas usan las dos manos y se hacen en un
 * lugar del cuerpo (la boca, la frente, el pecho...), y algunas letras también se mueven (J, Ñ, S,
 * X y Z). Por eso el modelo no mira un cuadro suelto sino la SEÑA COMPLETA:
 *
 *  1. [cuadro]: cada cuadro de la cámara se vuelve 138 números. Para cada mano (posición 0 = la que
 *     MediaPipe llama izquierda, 1 = derecha) van 69 números:
 *       - 1 si la mano está (si no, los 69 van en 0)
 *       - dónde está la muñeca respecto a la cara (x, y), medido en "anchos de cara"
 *       - dónde está la punta del dedo índice respecto a la cara (x, y)
 *       - qué tan grande se ve la mano respecto a la cara
 *       - la forma de la mano: los 63 números de [CaracteristicasMano]
 *     Como todo se mide respecto a la cara, no importa en qué parte de la imagen esté el niño
 *     ni qué tan cerca esté del celular.
 *  2. [remuestrear]: la seña (desde que aparecen las manos hasta que se van) se lleva a exactamente
 *     [PASOS] cuadros repartidos de manera pareja: así no importa si se hizo rápido o despacio.
 *
 * Kotlin puro (sin Android). Tiene un gemelo en Python (entrenamiento_gesto/caracteristicas_secuencia.py):
 * los dos DEBEN hacer exactamente lo mismo; si uno cambia, el otro también, y hay que volver a entrenar.
 * La prueba CaracteristicasSecuenciaTest lo vigila.
 */
object CaracteristicasSecuencia {

    const val MANOS = 2
    const val POR_MANO = 1 + 2 + 2 + 1 + CaracteristicasMano.TAMANO     // 69
    const val TAMANO_CUADRO = MANOS * POR_MANO                            // 138
    const val PASOS = 32
    const val TAMANO_ENTRADA = PASOS * TAMANO_CUADRO                      // 4416

    private const val MUNECA = 0
    private const val BASE_DEDO_MEDIO = 9
    private const val PUNTA_INDICE = 8

    /** Los 21 puntos de una mano tal como los entrega MediaPipe (x, y en 0..1; z con la escala de x). */
    class Mano(val x: FloatArray, val y: FloatArray, val z: FloatArray)

    /**
     * @param manos  [izquierda, derecha] (cualquiera puede ser null)
     * @param caraX,caraY  centro de la cara en 0..1 (proporción de la imagen)
     * @param caraAncho  ancho de la cara en 0..1 (proporción del ancho de la imagen)
     * @param ancho,alto  tamaño en píxeles de la imagen que se le dio a MediaPipe
     * @return 138 números, o null si la cara no sirve de referencia
     */
    fun cuadro(manos: List<Mano?>, caraX: Float, caraY: Float, caraAncho: Float, ancho: Int, alto: Int): FloatArray? {
        if (ancho <= 0 || alto <= 0) return null
        val fx = caraX * ancho
        val fy = caraY * alto
        val fw = caraAncho * ancho
        if (!(fw > 1f)) return null

        val salida = FloatArray(TAMANO_CUADRO)
        for (k in 0 until MANOS) {
            val mano = manos.getOrNull(k) ?: continue
            val forma = CaracteristicasMano.extraer(mano.x, mano.y, mano.z, ancho, alto) ?: continue
            val mx = mano.x[MUNECA] * ancho
            val my = mano.y[MUNECA] * alto
            val mz = mano.z[MUNECA] * ancho
            val dx = mano.x[BASE_DEDO_MEDIO] * ancho - mx
            val dy = mano.y[BASE_DEDO_MEDIO] * alto - my
            val dz = mano.z[BASE_DEDO_MEDIO] * ancho - mz
            val escala = sqrt(dx * dx + dy * dy + dz * dz)
            val o = k * POR_MANO
            salida[o] = 1f
            salida[o + 1] = (mx - fx) / fw
            salida[o + 2] = (my - fy) / fw
            salida[o + 3] = (mano.x[PUNTA_INDICE] * ancho - fx) / fw
            salida[o + 4] = (mano.y[PUNTA_INDICE] * alto - fy) / fw
            salida[o + 5] = escala / fw
            System.arraycopy(forma, 0, salida, o + 6, CaracteristicasMano.TAMANO)
        }
        return salida
    }

    /** ¿Hay al menos una mano en este cuadro? */
    fun hayMano(cuadro: FloatArray): Boolean = cuadro[0] == 1f || cuadro[POR_MANO] == 1f

    /** Qué cuadros tomar de una seña de [n] cuadros. Se cuenta con enteros para que Python dé lo mismo. */
    fun indicesRemuestreo(n: Int, pasos: Int = PASOS): IntArray {
        if (n <= 0) return IntArray(0)
        if (pasos == 1) return IntArray(1)
        return IntArray(pasos) { i -> (2 * i * (n - 1) + (pasos - 1)) / (2 * (pasos - 1)) }
    }

    /** Lleva la seña a [PASOS] cuadros y la aplana: lo que entra al modelo ([TAMANO_ENTRADA] números). */
    fun remuestrear(cuadros: List<FloatArray>, pasos: Int = PASOS): FloatArray {
        require(cuadros.isNotEmpty()) { "la seña no tiene cuadros" }
        val salida = FloatArray(pasos * TAMANO_CUADRO)
        for ((i, indice) in indicesRemuestreo(cuadros.size, pasos).withIndex()) {
            System.arraycopy(cuadros[indice], 0, salida, i * TAMANO_CUADRO, TAMANO_CUADRO)
        }
        return salida
    }
}
