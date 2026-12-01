package com.manitasmagicas.app.ui.gesto

/**
 * Decide qué hacer con una seña que acaba de terminar (cuando la persona baja las manos).
 *
 * En vez de preguntarle UNA vez al modelo, se le pregunta 5 veces con recortes un poco distintos de la
 * misma seña ([VISTAS]: completa, sin el comienzo, sin el final…). La seña solo se escribe si:
 *   - las 5 respuestas coinciden (estabilidad: no cambia por unos cuadros de más o de menos), y
 *   - la confianza promedio llega al [UMBRAL_CONFIANZA] (85 %).
 * Si el modelo dice «Sin seña» (un movimiento que no es ninguna seña), no se escribe nada.
 * En otro caso, la app muestra las opciones más probables («No estoy seguro: ¿era…?»).
 *
 * El niño siempre elige un grupo arriba de la cámara ([Grupo]: Palabras, Números o Letras) y antes de decidir
 * se dejan solo las señas de ese grupo y «Sin seña» ([filtrar]). Así cada grupo sirve solo para lo suyo:
 * con Palabras no puede salir un número ni una letra (el Cabello no sale como 0), con Números un 2 no puede
 * salir como V y con Letras una O no puede salir como 0. (Antes había una opción «Todo» con todas las señas
 * juntas; se quitó en diciembre de 2026 porque ahí se confundían más.)
 *
 * Es el mismo cálculo que `vistas()` y `decidir()` de entrenamiento_gesto/entrenar_senas.py.
 * No depende de Android, así se prueba con pruebas unitarias (DecisionSenaTest).
 */
object DecisionSena {

    /** Recortes de la seña: porcentaje que se quita al comienzo y al final. El primero es la seña completa. */
    val VISTAS: List<Pair<Int, Int>> = listOf(0 to 0, 10 to 0, 0 to 10, 5 to 5, 10 to 10)

    /** Confianza promedio mínima para escribir la seña. */
    const val UMBRAL_CONFIANZA = 0.85f

    /** Cuántas de las 5 respuestas deben coincidir (todas). */
    val ACUERDO_MINIMO = VISTAS.size

    /** Clave de la última salida del modelo: "no es ninguna seña" (ver etiquetas.txt). */
    const val CLAVE_SIN_SENA = "_sin_sena"

    enum class Tipo { SENA, SIN_SENA, DUDA }

    /** Qué señas puede escribir la app: las de un grupo (lo elige el niño arriba de la cámara). */
    enum class Grupo { PALABRAS, NUMEROS, LETRAS }

    /** El grupo de una seña por su clave: "0"…"10" números, "A"…"Z" y "Ñ" letras, lo demás palabras. */
    fun grupoDe(clave: String): Grupo? = when {
        clave == CLAVE_SIN_SENA -> null
        clave.isNotEmpty() && clave.all { it.isDigit() } -> Grupo.NUMEROS
        clave.length == 1 -> Grupo.LETRAS
        else -> Grupo.PALABRAS
    }

    /** Si la seña con esta clave se puede escribir con el grupo elegido («Sin seña» siempre se permite). */
    fun permitida(clave: String, grupo: Grupo): Boolean =
        clave == CLAVE_SIN_SENA || grupoDe(clave) == grupo

    /**
     * Deja solo las señas del [grupo] (y «Sin seña») en cada respuesta del modelo y reparte de nuevo la
     * probabilidad entre ellas para que sume 1.
     *
     * @param claves las claves de las etiquetas, en el mismo orden que las salidas del modelo
     */
    fun filtrar(probabilidades: List<FloatArray>, claves: List<String>, grupo: Grupo): List<FloatArray> {
        val deja = BooleanArray(claves.size) { permitida(claves[it], grupo) }
        return probabilidades.map { p ->
            val q = FloatArray(p.size) { if (deja[it]) p[it] else 0f }
            val suma = q.sum()
            if (suma > 0f) for (i in q.indices) q[i] /= suma
            q
        }
    }

    class Resultado(
        val tipo: Tipo,
        /** La clase más probable (en promedio). */
        val clase: Int,
        val confianza: Float,
        /** Probabilidad promedio de cada clase en los 5 recortes. */
        val promedio: FloatArray,
        /** Cuántos recortes eligieron [clase]. */
        val votos: Int
    )

    /** Los recortes de la seña, cada uno llevado a 32 cuadros y aplanado (lo que entra al modelo). */
    fun recortes(cuadros: List<FloatArray>): List<FloatArray> {
        require(cuadros.isNotEmpty()) { "la seña no tiene cuadros" }
        val n = cuadros.size
        return VISTAS.map { (inicio, fin) ->
            var a = n * inicio / 100
            var b = n - n * fin / 100
            if (b - a < minOf(8, n)) {          // seña muy corta: se usa completa
                a = 0
                b = n
            }
            CaracteristicasSecuencia.remuestrear(cuadros.subList(a, b))
        }
    }

    /**
     * @param probabilidades una respuesta del modelo por recorte
     * @param indiceSinSena posición de «Sin seña» en las etiquetas (-1 si el modelo no la tiene)
     */
    fun decidir(
        probabilidades: List<FloatArray>,
        indiceSinSena: Int,
        umbral: Float = UMBRAL_CONFIANZA,
        acuerdo: Int = ACUERDO_MINIMO
    ): Resultado {
        require(probabilidades.isNotEmpty()) { "no hay respuestas del modelo" }
        val clases = probabilidades[0].size
        val promedio = FloatArray(clases)
        for (p in probabilidades) {
            for (i in 0 until clases) promedio[i] += p[i] / probabilidades.size
        }
        val mejor = indiceMayor(promedio)
        val votos = probabilidades.count { indiceMayor(it) == mejor }
        val tipo = when {
            mejor == indiceSinSena -> Tipo.SIN_SENA
            votos >= acuerdo && promedio[mejor] >= umbral -> Tipo.SENA
            else -> Tipo.DUDA
        }
        return Resultado(tipo, mejor, promedio[mejor], promedio, votos)
    }

    /** Las [cuantas] señas más probables, sin contar «Sin seña» (para mostrar opciones). */
    fun mejoresSenas(promedio: FloatArray, indiceSinSena: Int, cuantas: Int = 3): List<Int> =
        promedio.indices.filter { it != indiceSinSena }.sortedByDescending { promedio[it] }.take(cuantas)

    private fun indiceMayor(p: FloatArray): Int {
        var mejor = 0
        for (i in 1 until p.size) if (p[i] > p[mejor]) mejor = i
        return mejor
    }
}
