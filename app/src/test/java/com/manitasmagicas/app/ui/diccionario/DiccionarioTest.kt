package com.manitasmagicas.app.ui.diccionario

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vigilan que la lista final de palabras esté completa y coherente.
 * Si cambias palabras a propósito (agregar, quitar), actualiza los números de
 * la prueba "la_lista_final_tiene_20_temas_y_132_palabras" y las de VideosSenas.
 */
class DiccionarioTest {

    private val temas = DiccionarioRepo.TODAS
    private val palabras = temas.filter { !it.esLetras }.flatMap { it.palabras }

    @Test
    fun la_lista_final_tiene_20_temas_y_132_palabras() {
        assertEquals(20, temas.size)
        assertEquals(132, palabras.size)
        assertEquals(11, temas.first { it.id == "numeros" }.palabras.size)
        assertEquals(5, temas.first { it.id == "vocales" }.palabras.size)
        assertEquals(27, temas.first { it.id == "abecedario" }.palabras.size)
    }

    @Test
    fun ningun_tema_esta_vacio_y_los_ids_no_se_repiten() {
        assertTrue(temas.all { it.palabras.isNotEmpty() })
        assertEquals(temas.size, temas.map { it.id }.toSet().size)
    }

    @Test
    fun ninguna_palabra_esta_repetida() {
        val repetidas = palabras.groupBy { it }.filter { it.value.size > 1 }.keys
        assertTrue("Palabras repetidas: $repetidas", repetidas.isEmpty())
    }

    @Test
    fun toda_palabra_tiene_su_emoji_y_no_sobran_emojis() {
        val sinEmoji = palabras.filter { it !in DiccionarioRepo.EMOJI }
        assertTrue("Palabras sin emoji (se verían con 🖐️): $sinEmoji", sinEmoji.isEmpty())
        val sobran = DiccionarioRepo.EMOJI.keys.filter { it !in palabras }
        assertTrue("Emojis de palabras que ya no están: $sobran", sobran.isEmpty())
    }

    @Test
    fun cambios_pedidos_por_el_equipo() {
        assertTrue("Mico" in palabras)
        assertFalse("Mono" in palabras)
        assertTrue("Negro" in palabras && "Blanco" in palabras)
        assertTrue("Salón de clase" in palabras)
        assertFalse("León" in palabras)
    }

    @Test
    fun silla_se_quito_porque_se_hace_igual_que_sentarse() {
        assertFalse("Silla" in palabras)
        assertFalse("Silla" in VideosSenas.ARCHIVOS)
        assertTrue("Sentarse" in palabras && "Mesa" in palabras)
    }

    @Test
    fun cambios_segun_los_videos_grabados() {
        val letras = temas.first { it.id == "abecedario" }.palabras
        assertTrue("Ñ" in letras)
        assertTrue("10" in temas.first { it.id == "numeros" }.palabras)
        assertTrue("Médico" in palabras && "Doctor" !in palabras)
        assertTrue("Llamar" in palabras)
        assertFalse("Profesor" in palabras)
    }

    @Test
    fun agrupacion_pedida_companero_salud_y_estufa() {
        fun tema(id: String) = temas.firstOrNull { it.id == id }?.palabras.orEmpty()
        // Compañero va en "Más del colegio"; ya no existe un tema solo de personas del colegio.
        assertTrue("Compañero" in tema("colegio_otros"))
        assertTrue(temas.none { it.id == "colegio_personas" })
        // Médico y Enfermera van dentro de "Salud y seguridad".
        assertTrue("Médico" in tema("salud_ayuda") && "Enfermera" in tema("salud_ayuda"))
        assertTrue(temas.none { it.id == "salud_personas" })
        // La estufa está junto a Cocina y ya no en "Objetos de la casa".
        assertTrue("Estufa" in tema("casa_lugares") && "Cocina" in tema("casa_lugares"))
        assertFalse("Estufa" in tema("casa_objetos"))
    }

    @Test
    fun toda_palabra_tiene_su_video_registrado_y_no_sobra_ninguno() {
        val todas = temas.flatMap { it.palabras }.toSet()
        val sinVideo = todas.filter { it !in VideosSenas.ARCHIVOS }
        assertTrue("Palabras sin video: $sinVideo", sinVideo.isEmpty())
        val sobran = VideosSenas.ARCHIVOS.keys.filter { it !in todas }
        assertTrue("Videos de palabras que ya no están: $sobran", sobran.isEmpty())
    }

    @Test
    fun los_nombres_de_los_videos_son_validos_para_android_y_no_se_repiten() {
        val nombres = VideosSenas.ARCHIVOS.values
        val invalidos = nombres.filter { !Regex("sena_[a-z0-9_]+").matches(it) }
        assertTrue("Nombres no válidos para res/raw: $invalidos", invalidos.isEmpty())
        assertEquals(nombres.size, nombres.toSet().size)
    }
}
