package com.manitasmagicas.app.ui.gesto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de SuavizadoPredicciones (que el texto no parpadee y que "escribir" una seña tome ~1 s). */
class SuavizadoPrediccionesTest {

    private val seguraDeUno = floatArrayOf(0.02f, 0.96f, 0.02f)
    private val seguraDeDos = floatArrayOf(0.02f, 0.02f, 0.96f)
    private val dudosa = floatArrayOf(0.40f, 0.35f, 0.25f)

    @Test
    fun sin_mano_no_hay_nada_que_mostrar() {
        val s = SuavizadoPredicciones()
        val e = s.actualizar(null, 0L)
        assertFalse(e.manoVisible)
        assertEquals(-1, e.indice)
        assertEquals(-1, e.confirmada)
    }

    @Test
    fun una_prediccion_segura_se_muestra_pero_aun_no_se_confirma() {
        val s = SuavizadoPredicciones(tiempoMantenerMs = 1000L)
        val e = s.actualizar(seguraDeUno, 0L)
        assertTrue(e.manoVisible)
        assertEquals(1, e.indice)
        assertEquals(-1, e.confirmada)
    }

    @Test
    fun se_confirma_al_mantener_la_sena_un_segundo() {
        val s = SuavizadoPredicciones(tiempoMantenerMs = 1000L)
        var confirmada = -1
        var t = 0L
        while (t <= 1100L) {
            val e = s.actualizar(seguraDeUno, t)
            if (e.confirmada >= 0) confirmada = e.confirmada
            t += 33L
        }
        assertEquals(1, confirmada)
    }

    @Test
    fun no_se_confirma_dos_veces_la_misma_sena_seguida() {
        val s = SuavizadoPredicciones(tiempoMantenerMs = 1000L)
        var veces = 0
        var t = 0L
        while (t <= 5000L) {
            if (s.actualizar(seguraDeUno, t).confirmada >= 0) veces++
            t += 33L
        }
        assertEquals(1, veces)
    }

    @Test
    fun si_quita_la_mano_puede_volver_a_confirmar() {
        val s = SuavizadoPredicciones(tiempoMantenerMs = 1000L)
        var veces = 0
        var t = 0L
        for (ronda in 1..2) {
            val fin = t + 1500L
            while (t <= fin) {
                if (s.actualizar(seguraDeUno, t).confirmada >= 0) veces++
                t += 33L
            }
            s.actualizar(null, t)       // quita la mano
            t += 100L
        }
        assertEquals(2, veces)
    }

    @Test
    fun con_confianza_baja_no_dice_nada() {
        val s = SuavizadoPredicciones(umbral = 0.75f)
        var e = s.actualizar(dudosa, 0L)
        for (i in 1..10) e = s.actualizar(dudosa, i * 33L)
        assertTrue(e.manoVisible)
        assertEquals(-1, e.indice)
        assertEquals(0f, e.progreso, 1e-6f)
    }

    @Test
    fun cambiar_de_sena_reinicia_la_cuenta() {
        val s = SuavizadoPredicciones(alfa = 1f, tiempoMantenerMs = 1000L)   // alfa 1 = sin mezcla, para ver el efecto limpio
        s.actualizar(seguraDeUno, 0L)
        s.actualizar(seguraDeUno, 800L)
        val e = s.actualizar(seguraDeDos, 900L)      // cambia justo antes de cumplir el segundo
        assertEquals(2, e.indice)
        assertEquals(-1, e.confirmada)
        assertEquals(0f, e.progreso, 1e-6f)
    }
}
