package com.manitasmagicas.app.ui.gesto

import kotlin.math.sqrt

/**
 * Convierte los 21 puntos que entrega MediaPipe en los 63 números que come el clasificador.
 *
 * Es Kotlin puro (sin Android) y tiene un gemelo en Python (entrenamiento_gesto/caracteristicas.py).
 * Los dos DEBEN hacer exactamente lo mismo: si uno cambia, el otro también, y hay que volver a
 * entrenar el modelo. Por eso este archivo es corto y está comentado paso a paso.
 *
 * Pasos:
 *  1. MediaPipe entrega x, y entre 0 y 1 (proporción de la imagen) y z con la misma escala que x.
 *     Los pasamos a "píxeles" (x*ancho, y*alto, z*ancho) para que la mano no se deforme
 *     cuando la imagen no es cuadrada.
 *  2. Restamos la muñeca (punto 0): así no importa en qué parte de la pantalla esté la mano.
 *  3. Dividimos entre la distancia muñeca → base del dedo medio (punto 9): así no importa
 *     qué tan cerca esté la mano ni si es una mano de niño o de adulto.
 *  4. Resultado: 21 puntos × (x, y, z) = 63 números, muñeca = (0, 0, 0).
 *
 * No se normaliza la rotación a propósito: hacia dónde apunta la mano sí cambia el significado
 * de algunas señas.
 */
object CaracteristicasMano {

    const val PUNTOS = 21
    const val TAMANO = PUNTOS * 3

    private const val MUNECA = 0
    private const val BASE_DEDO_MEDIO = 9

    /** Si la mano mide menos de esto (en píxeles) es demasiado pequeña para medirla bien. */
    private const val ESCALA_MINIMA_PX = 4f

    /**
     * @param x,y,z  coordenadas de MediaPipe para los 21 puntos (x, y en 0..1)
     * @param ancho,alto  tamaño en píxeles de la imagen que se le dio a MediaPipe
     * @return 63 números, o null si la mano no se puede medir
     */
    fun extraer(x: FloatArray, y: FloatArray, z: FloatArray, ancho: Int, alto: Int): FloatArray? {
        if (x.size < PUNTOS || y.size < PUNTOS || z.size < PUNTOS) return null
        if (ancho <= 0 || alto <= 0) return null

        val px = FloatArray(PUNTOS) { x[it] * ancho }
        val py = FloatArray(PUNTOS) { y[it] * alto }
        val pz = FloatArray(PUNTOS) { z[it] * ancho }

        val dx = px[BASE_DEDO_MEDIO] - px[MUNECA]
        val dy = py[BASE_DEDO_MEDIO] - py[MUNECA]
        val dz = pz[BASE_DEDO_MEDIO] - pz[MUNECA]
        val escala = sqrt(dx * dx + dy * dy + dz * dz)
        if (escala < ESCALA_MINIMA_PX) return null

        val salida = FloatArray(TAMANO)
        for (i in 0 until PUNTOS) {
            salida[3 * i] = (px[i] - px[MUNECA]) / escala
            salida[3 * i + 1] = (py[i] - py[MUNECA]) / escala
            salida[3 * i + 2] = (pz[i] - pz[MUNECA]) / escala
        }
        return salida
    }
}
