package com.manitasmagicas.app.ui.gesto

/**
 * Decide cuándo EMPIEZA y cuándo TERMINA una seña (letra, número o palabra) en Seña a texto.
 *
 * Igual que en los videos con los que se entrenó el modelo, una seña va desde que aparecen las manos
 * hasta que se van:
 *  - Empieza a "grabar" (solo números, nunca imagen) cuando aparece una mano.
 *  - Termina cuando las manos se bajan y no se ven durante [finMs]. Se quitan los cuadros sin manos
 *    del final y, si la seña tuvo al menos [minCuadrosConMano] cuadros con mano, se entrega para
 *    que el modelo diga qué seña es.
 *  - Si alguien deja las manos arriba mucho tiempo, se corta a los [maxMs].
 *
 * Kotlin puro (sin Android) para poder probarlo en el computador (SegmentadorSenasTest).
 */
class SegmentadorSenas(
    private val finMs: Long = 500L,
    private val minCuadrosConMano: Int = 8,
    private val maxMs: Long = 6000L
) {

    /**
     * @property grabando  hay una seña en curso
     * @property duracionMs  cuánto lleva la seña en curso
     * @property sena  la seña que acaba de terminar (sus cuadros), o null
     */
    class Resultado(val grabando: Boolean, val duracionMs: Long, val sena: List<FloatArray>?)

    private val cuadros = ArrayList<FloatArray>()
    private var grabando = false
    private var inicioMs = 0L
    private var ultimaManoMs = 0L
    private var ultimoConMano = -1          // índice del último cuadro con mano
    private var conMano = 0

    /**
     * @param cuadro los 138 números del cuadro ([CaracteristicasSecuencia.cuadro]),
     *               o null si en este cuadro no se pudo medir (no hay mano o no se ve la cara)
     */
    @Synchronized
    fun agregar(cuadro: FloatArray?, ahoraMs: Long): Resultado {
        val hayMano = cuadro != null && CaracteristicasSecuencia.hayMano(cuadro)

        if (!grabando) {
            if (!hayMano) return Resultado(false, 0L, null)
            grabando = true
            inicioMs = ahoraMs
            cuadros.clear()
            conMano = 0
        }

        cuadros.add(cuadro ?: FloatArray(CaracteristicasSecuencia.TAMANO_CUADRO))
        if (hayMano) {
            ultimaManoMs = ahoraMs
            ultimoConMano = cuadros.size - 1
            conMano++
        }

        val duracion = ahoraMs - inicioMs
        val termino = (!hayMano && ahoraMs - ultimaManoMs >= finMs) || duracion >= maxMs
        if (!termino) return Resultado(true, duracion, null)

        val sena = if (conMano >= minCuadrosConMano) ArrayList(cuadros.subList(0, ultimoConMano + 1)) else null
        reiniciar()
        return Resultado(false, duracion, sena)
    }

    @Synchronized
    fun reiniciar() {
        grabando = false
        cuadros.clear()
        ultimoConMano = -1
        conMano = 0
    }
}
