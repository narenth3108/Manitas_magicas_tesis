package com.manitasmagicas.app.ui.voz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de BuscadorPalabras con la lista final del diccionario. */
class BuscadorPalabrasTest {

    private fun palabras(frase: String): List<String> =
        BuscadorPalabras.buscar(listOf(frase)).map { it.palabra }

    @Test
    fun encuentra_varias_palabras_en_orden() {
        assertEquals(listOf("Hola", "Mamá"), palabras("hola mamá"))
        assertEquals(listOf("Perro", "Gato"), palabras("un perro y un gato"))
    }

    @Test
    fun no_importan_mayusculas_ni_tildes() {
        assertEquals(listOf("Mamá"), palabras("MAMA"))
        assertEquals(listOf("Adiós"), palabras("adios"))
    }

    @Test
    fun prefiere_la_frase_completa_sobre_las_palabras_sueltas() {
        assertEquals(listOf("No entender"), palabras("no entiendo"))
        assertEquals(listOf("Buenos días"), palabras("buenos días"))
        assertEquals(listOf("Salón de clase"), palabras("salón de clase"))
        assertEquals(listOf("Beber agua"), palabras("quiero beber agua"))
    }

    @Test
    fun una_palabra_sola_sigue_funcionando() {
        assertEquals(listOf("No"), palabras("no"))
        assertEquals(listOf("Clase"), palabras("clase"))
    }

    @Test
    fun encuentra_las_palabras_nuevas_de_la_lista() {
        assertEquals(listOf("Mico"), palabras("mico"))
        assertEquals(listOf("Negro", "Blanco"), palabras("negro y blanco"))
    }

    @Test
    fun los_numeros_dichos_con_letras_encuentran_el_digito() {
        assertEquals(listOf("3"), palabras("tres"))
        assertEquals(listOf("0"), palabras("cero"))
        assertEquals(listOf("1"), palabras("uno"))
        // Dentro de una frase, "una" es un artículo y no el número 1
        assertEquals(listOf("Amarillo"), palabras("hay una palabra amarillo"))
    }

    @Test
    fun se_muestra_la_frase_de_la_que_salio_la_palabra_y_no_otra() {
        // El niño dice «uno»: si la primera opción del reconocedor es «21» (que no está en el diccionario)
        // y la segunda es «1», la pantalla debe decir «1», no «21»
        val b = BuscadorPalabras.buscarConFrase(listOf("21", "1", "uno"))
        assertEquals("1", b.frase)
        assertEquals(listOf("1"), b.resultados.map { it.palabra })
    }

    @Test
    fun si_lo_escuchado_es_la_misma_palabra_no_se_repite_en_pantalla() {
        val uno = BuscadorPalabras.buscar(listOf("uno"))
        assertTrue(BuscadorPalabras.esLaMismaPalabra("uno", uno))
        assertTrue(BuscadorPalabras.esLaMismaPalabra("1", uno))
        val perro = BuscadorPalabras.buscar(listOf("un perro"))
        assertTrue(!BuscadorPalabras.esLaMismaPalabra("un perro", perro))
    }

    @Test
    fun las_letras_sueltas_no_se_buscan_por_voz() {
        assertTrue(palabras("a").isEmpty())
        assertTrue(palabras("be").isEmpty())
    }

    @Test
    fun entiende_como_lo_dice_un_nino_aunque_el_diccionario_use_otro_nombre() {
        assertEquals(listOf("Médico"), palabras("el doctor"))
        assertEquals(listOf("Llamar al médico"), palabras("llamar al doctor"))
        assertEquals(listOf("Manos"), palabras("mano"))
        assertEquals(listOf("Oreja"), palabras("orejas"))
        assertEquals(listOf("Maleta"), palabras("mi mochila"))
        assertEquals(listOf("Repetir"), palabras("repita"))
        assertEquals(listOf("10"), palabras("diez"))
        assertEquals(listOf("Asustado"), palabras("tengo miedo"))
        assertEquals(listOf("Hambre"), palabras("tengo hambre"))
    }

    @Test
    fun palabras_que_ya_no_estan_no_aparecen() {
        assertTrue(palabras("tarea").isEmpty())
        assertTrue(palabras("mono").isEmpty())
        assertTrue(palabras("león").isEmpty())
    }
}
