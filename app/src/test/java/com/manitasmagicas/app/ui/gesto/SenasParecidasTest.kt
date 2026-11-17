package com.manitasmagicas.app.ui.gesto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de SenasParecidas (el «¿o era …?» de las señas con la misma forma de mano). */
class SenasParecidasTest {

    private val claves = listOf("Mamá", "2", "V", "7", "Z", "3", "W", "8", "N", "Ñ", "A")

    @Test
    fun losGruposSonSimetricos() {
        for (clave in listOf("2", "V", "7", "Z", "3", "W", "8", "4", "9", "1", "6", "N", "Ñ", "5", "Amarillo")) {
            for (otra in SenasParecidas.de(clave)) {
                assertTrue("$otra debería parecerse a $clave", clave in SenasParecidas.de(otra))
            }
        }
    }

    @Test
    fun unaSenaNoSeIncluyeASiMisma() {
        assertTrue("2" !in SenasParecidas.de("2"))
        assertEquals(setOf("V", "7", "Z"), SenasParecidas.de("2"))
    }

    @Test
    fun lasPalabrasYLasLetrasSinParecidaNoTienenAlternativa() {
        val p = FloatArray(claves.size) { 0.01f }
        p[0] = 0.9f
        assertNull(SenasParecidas.alternativa(0, claves, p))          // Mamá
        assertNull(SenasParecidas.alternativa(10, claves, p))         // A
    }

    @Test
    fun eligeLaParecidaMasProbable() {
        val p = FloatArray(claves.size) { 0.001f }
        p[1] = 0.80f      // 2
        p[3] = 0.05f      // 7
        p[2] = 0.10f      // V
        assertEquals(2, SenasParecidas.alternativa(1, claves, p))     // ¿o era V?
        val q = FloatArray(claves.size) { 0.001f }
        q[8] = 0.95f      // N
        assertEquals(9, SenasParecidas.alternativa(8, claves, q))     // ¿o era Ñ?
    }

    @Test
    fun siLaParecidaNoEstaEnElModeloNoHayAlternativa() {
        val pocas = listOf("Hola", "4")
        assertNull(SenasParecidas.alternativa(1, pocas, floatArrayOf(0.1f, 0.9f)))
    }
}
