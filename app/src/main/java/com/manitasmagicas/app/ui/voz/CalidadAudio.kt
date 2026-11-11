package com.manitasmagicas.app.ui.voz

/**
 * Decide si "no se escuchó muy bien" en Voz a seña: hay mucho ruido alrededor o el reconocedor
 * quedó poco seguro de lo que oyó. Con ruido, el reconocedor de Android suele confundir palabras,
 * así que la pantalla le pide al niño que repita.
 *
 * Usa dos pistas que entrega Android:
 *  - El volumen del micrófono (onRmsChanged, en dB; en silencio ronda -2 y la voz cerca del celular
 *    llega a 7-10). Lo que se oye ANTES de que el niño empiece a hablar es el ruido de fondo.
 *    Hay ruido si el fondo es alto o si la voz casi no se distingue del fondo.
 *  - La confianza del reconocedor (CONFIDENCE_SCORES, de 0 a 1), cuando el celular la entrega.
 *
 * Kotlin puro (sin Android) para poder probarlo en el computador (CalidadAudioTest).
 * Si en algún celular avisa de más o de menos, se ajustan los tres umbrales de aquí.
 */
class CalidadAudio(
    private val fondoAlto: Float = 5.5f,
    private val margenMinimo: Float = 2.5f,
    private val confianzaMinima: Float = 0.5f
) {

    private val antesDeHablar = ArrayList<Float>()
    private val todo = ArrayList<Float>()
    private var hablando = false

    fun reiniciar() {
        antesDeHablar.clear()
        todo.clear()
        hablando = false
    }

    /** onBeginningOfSpeech: desde aquí ya no es ruido de fondo sino la voz. */
    fun empezoAHablar() {
        hablando = true
    }

    /** onRmsChanged: el volumen del micrófono en este momento. */
    fun nivel(rmsDb: Float) {
        if (rmsDb.isNaN()) return
        todo.add(rmsDb)
        if (!hablando) antesDeHablar.add(rmsDb)
    }

    /** Ruido de fondo: la mediana de lo que se oyó antes de hablar (o lo más bajo de todo, si no hubo "antes"). */
    fun ruidoDeFondo(): Float? = when {
        antesDeHablar.size >= MUESTRAS_MINIMAS -> percentil(antesDeHablar, 0.5f)
        todo.size >= MUESTRAS_MINIMAS -> percentil(todo, 0.2f)
        else -> null
    }

    /** Qué tan fuerte sonó la voz (casi lo más alto que se oyó). */
    fun voz(): Float? = if (todo.size >= MUESTRAS_MINIMAS) percentil(todo, 0.9f) else null

    /** ¿Había mucho ruido o la voz casi no se distinguía del ruido? */
    fun hayRuido(): Boolean {
        val fondo = ruidoDeFondo() ?: return false
        val voz = voz() ?: return false
        return fondo >= fondoAlto || voz - fondo < margenMinimo
    }

    /**
     * ¿El reconocedor quedó poco seguro? [confianzas] es CONFIDENCE_SCORES (la primera es la de la
     * frase más probable). Muchos celulares no la entregan (null, -1 o 0): entonces no se usa.
     */
    fun confianzaBaja(confianzas: FloatArray?): Boolean {
        val c = confianzas?.firstOrNull() ?: return false
        return c > 0f && c < confianzaMinima
    }

    /** Con cualquiera de las dos pistas, la pantalla pide repetir. */
    fun dudoso(confianzas: FloatArray?): Boolean = hayRuido() || confianzaBaja(confianzas)

    private fun percentil(valores: List<Float>, p: Float): Float {
        val orden = valores.sorted()
        val i = ((orden.size - 1) * p).toInt().coerceIn(0, orden.size - 1)
        return orden[i]
    }

    companion object {
        private const val MUESTRAS_MINIMAS = 3
    }
}
