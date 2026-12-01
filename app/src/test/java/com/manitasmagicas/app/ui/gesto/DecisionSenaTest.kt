package com.manitasmagicas.app.ui.gesto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    // ───────────── Grupos (Palabras · Números · Letras) ─────────────

    private val claves = listOf("2", "V", "Amarillo", "5", "A", DecisionSena.CLAVE_SIN_SENA)

    @Test
    fun cadaClaveTieneSuGrupo() {
        assertEquals(DecisionSena.Grupo.NUMEROS, DecisionSena.grupoDe("0"))
        assertEquals(DecisionSena.Grupo.NUMEROS, DecisionSena.grupoDe("10"))
        assertEquals(DecisionSena.Grupo.LETRAS, DecisionSena.grupoDe("Ñ"))
        assertEquals(DecisionSena.Grupo.PALABRAS, DecisionSena.grupoDe("Amarillo"))
        assertNull(DecisionSena.grupoDe(DecisionSena.CLAVE_SIN_SENA))
    }

    @Test
    fun conNumerosUnDosNoPuedeSalirComoV() {
        // El modelo cree que es V, pero el niño eligió Números: se escribe el 2
        val respuestas = List(5) { prob(0.30f, 0.65f, 0.02f, 0.01f, 0.01f, 0.01f) }
        val filtradas = DecisionSena.filtrar(respuestas, claves, DecisionSena.Grupo.NUMEROS)
        filtradas.forEach {
            assertEquals(1f, it.sum(), 1e-5f)
            assertEquals(0f, it[1])               // V
            assertEquals(0f, it[2])               // Amarillo
            assertEquals(0f, it[4])               // A
        }
        val r = DecisionSena.decidir(filtradas, indiceSinSena = 5)
        assertEquals(0, r.clase)
        assertEquals(DecisionSena.Tipo.SENA, r.tipo)
    }

    @Test
    fun conPalabrasNoSalenNumerosNiLetras() {
        // El modelo cree que es el 2 (o la V), pero el niño está en Palabras: solo puede salir Amarillo
        val respuestas = List(5) { prob(0.45f, 0.40f, 0.12f, 0.01f, 0.01f, 0.01f) }
        val filtradas = DecisionSena.filtrar(respuestas, claves, DecisionSena.Grupo.PALABRAS)
        filtradas.forEach {
            assertEquals(1f, it.sum(), 1e-5f)
            assertEquals(0f, it[0])               // 2
            assertEquals(0f, it[1])               // V
            assertEquals(0f, it[3])               // 5
            assertEquals(0f, it[4])               // A
        }
        val r = DecisionSena.decidir(filtradas, indiceSinSena = 5)
        assertEquals(2, r.clase)
        assertEquals(DecisionSena.Tipo.SENA, r.tipo)
    }

    @Test
    fun yaNoHayOpcionTodo() {
        assertEquals(
            listOf(DecisionSena.Grupo.PALABRAS, DecisionSena.Grupo.NUMEROS, DecisionSena.Grupo.LETRAS),
            DecisionSena.Grupo.values().toList()
        )
    }

    @Test
    fun sinSenaSiemprePuedeGanar() {
        val respuestas = List(5) { prob(0.1f, 0.1f, 0.1f, 0.1f, 0.1f, 0.5f) }
        val r = DecisionSena.decidir(DecisionSena.filtrar(respuestas, claves, DecisionSena.Grupo.LETRAS), indiceSinSena = 5)
        assertEquals(DecisionSena.Tipo.SIN_SENA, r.tipo)
        assertTrue(DecisionSena.permitida(DecisionSena.CLAVE_SIN_SENA, DecisionSena.Grupo.PALABRAS))
        assertFalse(DecisionSena.permitida("V", DecisionSena.Grupo.NUMEROS))
    }
}
