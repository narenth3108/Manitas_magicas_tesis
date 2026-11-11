package com.manitasmagicas.app.ui.voz

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de CalidadAudio: cuándo Voz a seña pide «Repite, no se escuchó muy bien». */
class CalidadAudioTest {

    private fun escuchar(fondo: List<Float>, voz: List<Float>): CalidadAudio {
        val c = CalidadAudio()
        fondo.forEach { c.nivel(it) }
        c.empezoAHablar()
        voz.forEach { c.nivel(it) }
        return c
    }

    @Test
    fun en_silencio_y_con_voz_clara_no_avisa() {
        val c = escuchar(listOf(-2f, -1.5f, -2f, -1f, -2f), listOf(6f, 8f, 9f, 8.5f, 7f, 2f))
        assertFalse(c.hayRuido())
        assertFalse(c.dudoso(floatArrayOf(0.92f)))
    }

    @Test
    fun con_mucho_ruido_de_fondo_avisa() {
        val c = escuchar(listOf(6f, 6.5f, 7f, 6f, 6.8f), listOf(9f, 10f, 9.5f, 8f))
        assertTrue(c.hayRuido())
    }

    @Test
    fun si_la_voz_casi_no_se_distingue_del_ruido_avisa() {
        val c = escuchar(listOf(3f, 3.5f, 4f, 3.2f, 3.8f), listOf(4.5f, 5f, 4.8f, 4.2f))
        assertTrue(c.hayRuido())
    }

    @Test
    fun una_confianza_baja_del_reconocedor_avisa() {
        val c = escuchar(listOf(-2f, -2f, -2f), listOf(8f, 9f, 8f))
        assertTrue(c.dudoso(floatArrayOf(0.31f, 0.2f)))
    }

    @Test
    fun si_el_celular_no_entrega_confianza_no_se_usa() {
        val c = escuchar(listOf(-2f, -2f, -2f), listOf(8f, 9f, 8f))
        assertFalse(c.dudoso(null))
        assertFalse(c.dudoso(floatArrayOf(-1f)))
        assertFalse(c.dudoso(floatArrayOf(0f, 0f)))
    }

    @Test
    fun sin_datos_suficientes_no_avisa() {
        val c = CalidadAudio()
        c.nivel(8f)
        assertFalse(c.hayRuido())
    }
}
