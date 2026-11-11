package com.manitasmagicas.app.ui.voz

import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo
import com.manitasmagicas.app.ui.diccionario.SubCategoria
import java.text.Normalizer
import java.util.Locale

/** Una palabra del diccionario que el reconocedor de voz creyó escuchar. */
data class ResultadoVoz(val palabra: String, val subcat: SubCategoria)

/** Lo que se encontró y la frase del reconocedor de la que salió (la que se muestra en «Escuché»). */
data class Busqueda(val frase: String?, val resultados: List<ResultadoVoz>)

/**
 * Convierte el texto que devuelve el reconocedor de voz ("hola mamá") en palabras del
 * diccionario. Es Kotlin puro (sin Android) para poder probarlo fácilmente.
 *
 * Reglas:
 *  - No importan mayúsculas, tildes ni signos ("MAMA" encuentra "Mamá").
 *  - Si se dice una frase del diccionario ("no entiendo", "buenos días") se prefiere la frase
 *    completa sobre sus palabras sueltas.
 *  - Se devuelven en el orden en que se dijeron, sin repetir.
 *  - Los números dichos con letras ("tres") encuentran el dígito ("3").
 *  - "uno" / "una" solo cuentan como el número 1 si se dicen solas: dentro de una frase
 *    ("hay una palabra amarillo") son artículos y no se traducen.
 *  - Las letras sueltas del abecedario NO se buscan por voz: el reconocedor las confunde
 *    con casi cualquier sonido.
 */
object BuscadorPalabras {

    private class Entrada(val palabra: String, val tokens: List<String>, val subcat: SubCategoria)

    private val NUMEROS = mapOf(
        "cero" to "0", "uno" to "1", "una" to "1", "dos" to "2", "tres" to "3",
        "cuatro" to "4", "cinco" to "5", "seis" to "6", "siete" to "7", "ocho" to "8", "nueve" to "9",
        "diez" to "10"
    )

    /** Palabras que también son artículos: solo se toman como el número 1 si se dicen solas. */
    private val UNO_O_ARTICULO = setOf("uno", "una")

    /**
     * Cómo lo dice un niño -> cómo se llama en el diccionario (el nombre del diccionario es el
     * del video de la seña, y a veces no es la forma que se dice en voz alta).
     */
    private val COMO_SE_DICE = mapOf(
        "no entiendo" to "No entender",
        "repita" to "Repetir",
        "mas despacio" to "Despacio",
        "explicame" to "Explicar",
        "doctor" to "Médico",
        "doctora" to "Médico",
        "mochila" to "Maleta",
        "cepillo de dientes" to "Cepillar los dientes",
        "quitarse la ropa" to "Desvestirse",
        "orejas" to "Oreja",
        "dientes" to "Diente",
        "hombro" to "Hombros",
        "mano" to "Manos",
        "dedos" to "Dedo",
        "llamar al doctor" to "Llamar al médico",
        "cuidado" to "Cuidar",
        "miedo" to "Asustado",
        "susto" to "Asustado"
    )

    // Frases largas primero, para que "no entiendo" gane sobre "no"
    private val entradas: List<Entrada> by lazy {
        val vistas = HashSet<String>()
        val lista = ArrayList<Entrada>()
        for (subcat in DiccionarioRepo.TODAS) {
            for (palabra in subcat.palabras) {
                val tokens = tokenizar(palabra)
                if (tokens.isEmpty()) continue
                if (tokens.size == 1 && tokens[0].length == 1 && tokens[0][0].isLetter()) continue
                // Una palabra repetida en varias categorías se queda con la primera
                if (vistas.add(tokens.joinToString(" "))) lista.add(Entrada(palabra, tokens, subcat))
            }
        }
        // Formas habladas que no coinciden con el nombre del diccionario
        for ((dicho, nombre) in COMO_SE_DICE) {
            val destino = lista.firstOrNull { it.palabra == nombre } ?: continue
            val tokens = tokenizar(dicho)
            if (vistas.add(tokens.joinToString(" "))) lista.add(Entrada(destino.palabra, tokens, destino.subcat))
        }
        lista.sortedByDescending { it.tokens.size }
    }

    fun tokenizar(texto: String): List<String> {
        val sinTildes = Normalizer.normalize(texto.lowercase(Locale.forLanguageTag("es")), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return sinTildes
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .split(" ")
            .filter { it.isNotEmpty() }
    }

    /**
     * candidatos = las posibles frases que devolvió el reconocedor, de la más a la menos probable.
     * Se usa la primera que contenga alguna palabra del diccionario.
     */
    fun buscar(candidatos: List<String>): List<ResultadoVoz> = buscarConFrase(candidatos).resultados

    /**
     * Igual que [buscar], pero dice también DE CUÁL frase salieron las palabras. Así la pantalla muestra
     * esa frase y no la primera del reconocedor, que a veces es otra (por ejemplo, el niño dice «uno»,
     * la primera opción del reconocedor es «21» y la segunda es «1»: se muestra «1», no «21»).
     */
    fun buscarConFrase(candidatos: List<String>): Busqueda {
        for (candidato in candidatos) {
            val encontrados = buscarEnTexto(candidato)
            if (encontrados.isNotEmpty()) return Busqueda(candidato, encontrados)
        }
        return Busqueda(candidatos.firstOrNull(), emptyList())
    }

    /**
     * ¿La frase escuchada dice lo mismo que la palabra encontrada? (por ejemplo «uno» o «1» y la seña «1»).
     * Entonces no hace falta mostrar «Escuché: …» encima de la palabra: se vería repetido.
     */
    fun esLaMismaPalabra(frase: String, resultados: List<ResultadoVoz>): Boolean {
        if (resultados.size != 1) return false
        val dicho = tokenizar(frase).map { NUMEROS[it] ?: it }
        return dicho == tokenizar(resultados[0].palabra)
    }

    private fun buscarEnTexto(texto: String): List<ResultadoVoz> {
        val crudos = tokenizar(texto)
        val tokens = crudos.map { t ->
            if (t in UNO_O_ARTICULO && crudos.size > 1) t else (NUMEROS[t] ?: t)
        }
        if (tokens.isEmpty()) return emptyList()

        val usado = BooleanArray(tokens.size)
        val hallados = ArrayList<Pair<Int, Entrada>>()

        for (entrada in entradas) {
            val n = entrada.tokens.size
            var i = 0
            while (i + n <= tokens.size) {
                var coincide = true
                for (k in 0 until n) {
                    if (usado[i + k] || tokens[i + k] != entrada.tokens[k]) { coincide = false; break }
                }
                if (coincide) {
                    for (k in 0 until n) usado[i + k] = true
                    hallados.add(Pair(i, entrada))
                    i += n
                } else {
                    i++
                }
            }
        }

        return hallados
            .sortedBy { it.first }
            .map { it.second }
            .distinctBy { it.palabra }
            .map { ResultadoVoz(it.palabra, it.subcat) }
    }
}
