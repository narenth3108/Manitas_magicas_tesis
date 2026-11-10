package com.manitasmagicas.app.ui.inicio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vigilan los mensajes de la tarjeta "señas aprendidas" de Inicio. */
class MotivacionSenasTest {

    private val total = 171

    @Test
    fun la_primera_meta_es_5_y_luego_van_subiendo() {
        assertEquals(5, MotivacionSenas.siguienteMeta(0, total))
        assertEquals(10, MotivacionSenas.siguienteMeta(5, total))
        assertEquals(25, MotivacionSenas.siguienteMeta(10, total))
        assertEquals(130, MotivacionSenas.siguienteMeta(100, total))
        assertEquals(total, MotivacionSenas.siguienteMeta(130, total))
    }

    @Test
    fun la_meta_siempre_es_mayor_que_lo_aprendido_y_nunca_pasa_del_total() {
        for (n in 0 until total) {
            val meta = MotivacionSenas.siguienteMeta(n, total)!!
            assertTrue("n=$n meta=$meta", meta > n && meta <= total)
        }
    }

    @Test
    fun al_aprenderlas_todas_ya_no_hay_meta() {
        assertNull(MotivacionSenas.siguienteMeta(total, total))
        assertNull(MotivacionSenas.siguienteMeta(total + 5, total))
    }

    @Test
    fun porcentaje_va_de_0_a_100() {
        assertEquals(0, MotivacionSenas.porcentaje(0, total))
        assertEquals(100, MotivacionSenas.porcentaje(total, total))
        assertEquals(100, MotivacionSenas.porcentaje(500, total))
        assertEquals(0, MotivacionSenas.porcentaje(-3, total))
        assertEquals(0, MotivacionSenas.porcentaje(10, 0))
        assertEquals(24, MotivacionSenas.porcentaje(42, total))
    }

    @Test
    fun el_mensaje_dice_cuantas_faltan_para_la_meta() {
        assertEquals("🎯 Meta: 50 señas · ¡te faltan 8 señas!", MotivacionSenas.meta(42, total))
        assertEquals("🎯 Meta: 5 señas · ¡te faltan 5 señas!", MotivacionSenas.meta(0, total))
        assertEquals("🎯 Meta: 50 señas · ¡te falta 1 seña!", MotivacionSenas.meta(49, total))
    }

    @Test
    fun la_meta_final_es_aprenderlas_todas() {
        assertEquals("🎯 Meta final: aprenderlas todas · ¡te faltan 41 señas!", MotivacionSenas.meta(130, total))
    }

    @Test
    fun al_terminar_felicita_y_pide_repasar() {
        assertTrue(MotivacionSenas.meta(total, total).contains("estrella"))
        assertEquals("de 171 · ¡Las aprendiste todas!", MotivacionSenas.detalle(total, total))
    }

    @Test
    fun la_frase_cambia_segun_el_avance() {
        assertEquals("de 171 · ¡Empieza hoy!", MotivacionSenas.detalle(0, total))
        assertEquals("de 171 · ¡Buen comienzo!", MotivacionSenas.detalle(5, total))
        assertEquals("de 171 · ¡Vas muy bien!", MotivacionSenas.detalle(42, total))
        assertEquals("de 171 · ¡Ya casi las tienes todas!", MotivacionSenas.detalle(120, total))
    }
}
