package com.manitasmagicas.app.ui.gesto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de SegmentadorSenas: cuándo empieza y cuándo termina una seña en el modo Palabras.
 * Se corren sin celular: clic derecho en el archivo → Run, o ./gradlew test
 */
class SegmentadorSenasTest {

    /** Un cuadro con la mano derecha (el número marca de qué cuadro se trata). */
    private fun conMano(marca: Float): FloatArray =
        FloatArray(CaracteristicasSecuencia.TAMANO_CUADRO).also {
            it[CaracteristicasSecuencia.POR_MANO] = 1f
            it[CaracteristicasSecuencia.POR_MANO + 1] = marca
        }

    private val sinMano = FloatArray(CaracteristicasSecuencia.TAMANO_CUADRO)

    @Test
    fun sin_manos_no_empieza_ninguna_sena() {
        val s = SegmentadorSenas()
        for (t in 0 until 30) {
            val r = s.agregar(if (t % 2 == 0) null else sinMano, t * 33L)
            assertFalse(r.grabando)
            assertNull(r.sena)
        }
    }

    @Test
    fun la_sena_termina_cuando_se_bajan_las_manos_y_no_incluye_los_cuadros_vacios_del_final() {
        val s = SegmentadorSenas(finMs = 500L, minCuadrosConMano = 8)
        var t = 0L
        for (i in 0 until 20) {                                  // 20 cuadros con mano (~0,66 s)
            val r = s.agregar(conMano(i.toFloat()), t)
            assertTrue(r.grabando)
            t += 33L
        }
        var sena: List<FloatArray>? = null
        for (i in 0 until 30) {                                  // se bajan las manos
            val r = s.agregar(null, t)
            t += 33L
            if (r.sena != null) {
                sena = r.sena
                break
            }
        }
        assertNotNull(sena)
        assertEquals(20, sena!!.size)
        assertEquals(0f, sena.first()[CaracteristicasSecuencia.POR_MANO + 1], 0f)
        assertEquals(19f, sena.last()[CaracteristicasSecuencia.POR_MANO + 1], 0f)
    }

    @Test
    fun un_cuadro_perdido_en_la_mitad_no_corta_la_sena() {
        val s = SegmentadorSenas(finMs = 500L, minCuadrosConMano = 8)
        var t = 0L
        repeat(10) { s.agregar(conMano(1f), t); t += 33L }
        repeat(3) { assertTrue(s.agregar(null, t).grabando); t += 33L }   // ~0,1 s sin mano
        repeat(10) { s.agregar(conMano(2f), t); t += 33L }
        var sena: List<FloatArray>? = null
        while (sena == null && t < 5000L) { sena = s.agregar(null, t).sena; t += 33L }
        assertEquals(23, sena!!.size)                                      // 10 + 3 vacíos + 10
        assertFalse(CaracteristicasSecuencia.hayMano(sena[11]))
    }

    @Test
    fun un_movimiento_muy_corto_no_cuenta_como_sena() {
        val s = SegmentadorSenas(finMs = 500L, minCuadrosConMano = 8)
        var t = 0L
        repeat(4) { s.agregar(conMano(1f), t); t += 33L }
        var termino = false
        while (t < 2000L) {
            val r = s.agregar(null, t)
            assertNull(r.sena)
            if (!r.grabando) termino = true
            t += 33L
        }
        assertTrue(termino)
    }

    @Test
    fun si_las_manos_se_quedan_arriba_se_corta_a_los_seis_segundos() {
        val s = SegmentadorSenas(finMs = 500L, minCuadrosConMano = 8, maxMs = 6000L)
        var t = 0L
        var sena: List<FloatArray>? = null
        while (sena == null && t <= 7000L) { sena = s.agregar(conMano(1f), t).sena; t += 50L }
        assertNotNull(sena)
        assertTrue(t in 6000L..6100L)
    }
}
