package com.manitasmagicas.app.ui.gesto

/**
 * Señas que se hacen con (casi) la misma forma de mano. Ahora que letras, números y palabras están en
 * un solo modelo, son las que más se pueden confundir: 2 y V, 3 y W, 4 y 9, N y Ñ, 5 y Amarillo...
 * Cuando la app reconoce una de ellas, muestra también la parecida como «¿o era …?».
 *
 * Los grupos salen de comparar la forma de la mano en los videos de la app y de las confusiones de
 * la prueba de estrés del modelo (entrenamiento_gesto/informe_senas.txt).
 *
 * Kotlin puro (sin Android) para poder probarlo en el computador (SenasParecidasTest).
 */
object SenasParecidas {

    private val GRUPOS: List<Set<String>> = listOf(
        setOf("2", "V", "7", "Z"),
        setOf("3", "W", "8"),
        setOf("4", "9"),
        setOf("1", "6"),
        setOf("N", "Ñ"),
        setOf("5", "Amarillo")          // la palabra Amarillo se hace con la mano abierta, como el 5
    )

    /** Las señas que se parecen a [clave] (sin incluirla). Vacío si no tiene parecidas. */
    fun de(clave: String): Set<String> =
        GRUPOS.filter { clave in it }.flatten().filter { it != clave }.toSet()

    /**
     * Qué seña mostrar como «¿o era …?» cuando el modelo eligió [primera]: de sus parecidas, la que
     * tenga más probabilidad.
     *
     * @param claves las claves de las etiquetas, en el mismo orden que las salidas del modelo
     * @param probabilidades la salida del modelo
     * @return el índice de esa seña, o null si [primera] no tiene parecidas en el modelo
     */
    fun alternativa(primera: Int, claves: List<String>, probabilidades: FloatArray): Int? {
        val parecidas = de(claves[primera])
        if (parecidas.isEmpty()) return null
        return claves.indices.filter { claves[it] in parecidas }.maxByOrNull { probabilidades[it] }
    }
}
