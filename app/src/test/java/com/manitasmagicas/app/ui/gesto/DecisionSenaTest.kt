package com.manitasmagicas.app.ui.gesto

import org.junit.Assert.assertEquals
import org.junit.Test

class DecisionSenaTest {

    private fun prob(vararg v: Float) = floatArrayOf(*v)

    @Test
    fun escribeLaSenaSiLosCincoRecortesCoincidenYHayConfianza() {
        val r = DecisionSena.decidir(List(5) { prob(0.9f, 0.05f, 0.05f) }, indiceSinSena = 2)
        assertEquals(DecisionSena.Tipo.SENA, r.tipo)
        assertEquals(0, r.clase)
        assertEquals(5, r.votos)
    }

    @Test
    fun dudaSiUnRecorteDiceOtraSena() {
        val respuestas = List(4) { prob(0.95f, 0.03f, 0.02f) } + listOf(prob(0.2f, 0.7f, 0.1f))
        val r = DecisionSena.decidir(respuestas, indiceSinSena = 2)
        assertEquals(DecisionSena.Tipo.DUDA, r.tipo)
        assertEquals(0, r.clase)
        assertEquals(4, r.votos)
    }

    @Test
    fun dudaSiLaConfianzaNoLlegaAlUmbral() {
        val r = DecisionSena.decidir(List(5) { prob(0.6f, 0.3f, 0.1f) }, indiceSinSena = 2)
        assertEquals(DecisionSena.Tipo.DUDA, r.tipo)
    }

    @Test
    fun noEscribeNadaSiElModeloDiceSinSena() {
        val r = DecisionSena.decidir(List(5) { prob(0.1f, 0.1f, 0.8f) }, indiceSinSena = 2)
        assertEquals(DecisionSena.Tipo.SIN_SENA, r.tipo)
    }

    @Test
    fun lasOpcionesNoIncluyenSinSena() {
        val opciones = DecisionSena.mejoresSenas(prob(0.2f, 0.1f, 0.6f, 0.1f), indiceSinSena = 2)
        assertEquals(listOf(0, 1, 3), opciones)
    }

    @Test
    fun cincoRecortesDe32CuadrosYSenaCortaCompleta() {
        val tam = CaracteristicasSecuencia.TAMANO_CUADRO
        val larga = List(40) { i -> FloatArray(tam) { i.toFloat() } }
        val vistas = DecisionSena.recortes(larga)
        assertEquals(5, vistas.size)
        vistas.forEach { assertEquals(CaracteristicasSecuencia.TAMANO_ENTRADA, it.size) }
        assertEquals(0f, vistas[0][0])            // completa: empieza en el cuadro 0
        assertEquals(4f, vistas[1][0])            // sin el 10 % del comienzo: empieza en el cuadro 4
        // Una seña de 6 cuadros es muy corta para recortarla: todas las vistas son la seña completa
        val corta = List(6) { i -> FloatArray(tam) { i.toFloat() } }
        DecisionSena.recortes(corta).forEach { assertEquals(0f, it[0]) }
    }
}
