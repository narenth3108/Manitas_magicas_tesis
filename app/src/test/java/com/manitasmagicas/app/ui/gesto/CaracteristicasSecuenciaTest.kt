package com.manitasmagicas.app.ui.gesto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de CaracteristicasSecuencia (lo que entra al modelo de PALABRAS).
 * Se corren sin celular: clic derecho en el archivo → Run, o ./gradlew test
 */
class CaracteristicasSecuenciaTest {

    private fun mano(x: FloatArray, y: FloatArray, z: FloatArray) = CaracteristicasSecuencia.Mano(x, y, z)

    @Test
    fun cada_cuadro_tiene_138_numeros_y_la_entrada_4416() {
        assertEquals(69, CaracteristicasSecuencia.POR_MANO)
        assertEquals(138, CaracteristicasSecuencia.TAMANO_CUADRO)
        assertEquals(32 * 138, CaracteristicasSecuencia.TAMANO_ENTRADA)
    }

    /**
     * Mismo cálculo que entrenamiento_gesto/caracteristicas_secuencia.py (Python) con los mismos números
     * (un cuadro real del video de «Trabajar en grupo», con las dos manos). Si esta prueba falla, la app y
     * el entrenamiento ya no "hablan el mismo idioma" y el modelo de palabras dejaría de funcionar bien.
     */
    @Test
    fun coincide_con_la_version_de_python() {
        val f = CaracteristicasSecuencia.cuadro(
            listOf(mano(IZQ_X, IZQ_Y, IZQ_Z), mano(DER_X, DER_Y, DER_Z)),
            0.492593f, 0.312757f, 0.164815f, 540, 486
        )!!
        assertArrayEquals(ESPERADO, f, 1e-4f)
    }

    @Test
    fun la_mano_que_no_esta_queda_en_ceros() {
        val f = CaracteristicasSecuencia.cuadro(
            listOf(null, mano(DER_X, DER_Y, DER_Z)), 0.492593f, 0.312757f, 0.164815f, 540, 486
        )!!
        for (i in 0 until 69) assertEquals(0f, f[i], 0f)
        assertEquals(1f, f[69], 0f)
        assertArrayEquals(ESPERADO.copyOfRange(69, 138), f.copyOfRange(69, 138), 1e-4f)
        assertTrue(CaracteristicasSecuencia.hayMano(f))
        assertFalse(CaracteristicasSecuencia.hayMano(FloatArray(138)))
    }

    @Test
    fun no_cambia_si_el_nino_se_mueve_en_la_imagen() {
        // Todo (manos y cara) corrido un poco: lo medido respecto a la cara queda igual
        val dx = -0.08f
        val dy = 0.05f
        fun mover(a: FloatArray, d: Float) = FloatArray(a.size) { a[it] + d }
        val a = CaracteristicasSecuencia.cuadro(
            listOf(mano(IZQ_X, IZQ_Y, IZQ_Z), mano(DER_X, DER_Y, DER_Z)), 0.492593f, 0.312757f, 0.164815f, 540, 486
        )!!
        val b = CaracteristicasSecuencia.cuadro(
            listOf(mano(mover(IZQ_X, dx), mover(IZQ_Y, dy), IZQ_Z), mano(mover(DER_X, dx), mover(DER_Y, dy), DER_Z)),
            0.492593f + dx, 0.312757f + dy, 0.164815f, 540, 486
        )!!
        assertArrayEquals(a, b, 1e-3f)
    }

    @Test
    fun sin_cara_valida_no_se_mide() {
        assertNull(CaracteristicasSecuencia.cuadro(listOf(null, null), 0.5f, 0.5f, 0f, 540, 486))
        assertNull(CaracteristicasSecuencia.cuadro(listOf(null, null), 0.5f, 0.5f, 0.2f, 0, 486))
    }

    @Test
    fun el_remuestreo_reparte_los_cuadros_igual_que_python() {
        assertArrayEquals(
            intArrayOf(0, 2, 3, 5, 6, 8, 9, 11, 13, 14, 16, 17, 19, 21, 22, 24, 25, 27, 28, 30, 32, 33, 35, 36, 38, 40, 41, 43, 44, 46, 47, 49),
            CaracteristicasSecuencia.indicesRemuestreo(50)
        )
        assertArrayEquals(
            intArrayOf(0, 0, 1, 1, 1, 1, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 5, 5, 5, 6, 6, 6, 6, 7, 7, 7, 8, 8, 8, 8, 9, 9),
            CaracteristicasSecuencia.indicesRemuestreo(10)
        )
        assertArrayEquals(IntArray(32) { it }, CaracteristicasSecuencia.indicesRemuestreo(32))
    }

    @Test
    fun remuestrear_entrega_32_cuadros_seguidos() {
        val cuadros = List(10) { i -> FloatArray(138) { i.toFloat() } }
        val entrada = CaracteristicasSecuencia.remuestrear(cuadros)
        assertEquals(CaracteristicasSecuencia.TAMANO_ENTRADA, entrada.size)
        assertEquals(0f, entrada[0], 0f)                 // primer cuadro
        assertEquals(9f, entrada[31 * 138], 0f)          // el último es el último de la seña
    }

    companion object {
        private val IZQ_X = floatArrayOf(
            0.600992f, 0.563980f, 0.516829f, 0.485289f, 0.479922f, 0.546186f, 0.485651f,
            0.494981f, 0.513480f, 0.556713f, 0.490985f, 0.499335f, 0.519611f, 0.562795f,
            0.503708f, 0.511442f, 0.529340f, 0.564469f, 0.518086f, 0.524467f, 0.540785f
        )
        private val IZQ_Y = floatArrayOf(
            0.783632f, 0.755469f, 0.756317f, 0.783546f, 0.814887f, 0.743004f, 0.766781f,
            0.770719f, 0.767273f, 0.771290f, 0.795991f, 0.797163f, 0.793399f, 0.800945f,
            0.823489f, 0.821171f, 0.815506f, 0.829638f, 0.842461f, 0.838524f, 0.835732f
        )
        private val IZQ_Z = floatArrayOf(
            0.000000f, -0.001994f, -0.010762f, -0.019057f, -0.026863f, -0.027813f, -0.043093f,
            -0.048952f, -0.050084f, -0.033059f, -0.045187f, -0.045671f, -0.045191f, -0.037300f,
            -0.044349f, -0.036839f, -0.031089f, -0.041325f, -0.042952f, -0.034813f, -0.029346f
        )
        private val DER_X = floatArrayOf(
            0.384125f, 0.382208f, 0.396853f, 0.420302f, 0.440122f, 0.389125f, 0.438448f,
            0.438036f, 0.422470f, 0.399622f, 0.451370f, 0.447674f, 0.429751f, 0.413719f,
            0.460008f, 0.454958f, 0.439067f, 0.429536f, 0.465502f, 0.459098f, 0.444552f
        )
        private val DER_Y = floatArrayOf(
            0.614804f, 0.579566f, 0.545995f, 0.533600f, 0.536691f, 0.542862f, 0.517993f,
            0.530873f, 0.541556f, 0.565017f, 0.542182f, 0.553772f, 0.563731f, 0.588120f,
            0.564202f, 0.574790f, 0.583509f, 0.610069f, 0.588434f, 0.596599f, 0.605282f
        )
        private val DER_Z = floatArrayOf(
            0.000000f, -0.003686f, -0.014235f, -0.025231f, -0.034498f, -0.027826f, -0.044092f,
            -0.050722f, -0.052778f, -0.034481f, -0.045906f, -0.043745f, -0.042229f, -0.041025f,
            -0.046191f, -0.035987f, -0.030020f, -0.048357f, -0.047611f, -0.037678f, -0.031858f
        )
        private val ESPERADO = floatArrayOf(
            1.000000f, 0.657701f, 2.571292f, 0.126730f, 2.481961f, 0.341984f, 0.000000f,
            0.000000f, 0.000000f, -0.656660f, -0.449695f, -0.035377f, -1.493201f, -0.436155f,
            -0.190937f, -2.052777f, -0.001374f, -0.338105f, -2.147998f, 0.499067f, -0.476597f,
            -0.972357f, -0.648732f, -0.493452f, -2.046355f, -0.269071f, -0.764546f, -1.880824f,
            -0.206190f, -0.868495f, -1.552619f, -0.261214f, -0.888579f, -0.785589f, -0.197072f,
            -0.586525f, -1.951720f, 0.197343f, -0.801697f, -1.803576f, 0.216058f, -0.810285f,
            -1.443844f, 0.155955f, -0.801769f, -0.677683f, 0.276447f, -0.661768f, -1.725991f,
            0.636421f, -0.786830f, -1.588777f, 0.599408f, -0.653589f, -1.271233f, 0.508951f,
            -0.551574f, -0.647984f, 0.734605f, -0.733179f, -1.470900f, 0.939357f, -0.762045f,
            -1.357690f, 0.876493f, -0.617644f, -1.068180f, 0.831911f, -0.520650f, 1.000000f,
            -0.658120f, 1.649379f, -0.425465f, 1.249396f, 0.355702f, 0.000000f, 0.000000f,
            0.000000f, -0.032699f, -0.540969f, -0.062874f, 0.217109f, -1.056344f, -0.242815f,
            0.617093f, -1.246631f, -0.430380f, 0.955174f, -1.199178f, -0.588453f, 0.085288f,
            -1.104442f, -0.474644f, 0.926620f, -1.486227f, -0.752103f, 0.919592f, -1.288495f,
            -0.865195f, 0.654074f, -1.124491f, -0.900265f, 0.264342f, -0.764322f, -0.588163f,
            1.147038f, -1.114881f, -0.783045f, 1.083993f, -0.936954f, -0.746184f, 0.778270f,
            -0.784065f, -0.720325f, 0.504803f, -0.409649f, -0.699787f, 1.294381f, -0.776834f,
            -0.787907f, 1.208240f, -0.614289f, -0.613851f, 0.937178f, -0.480436f, -0.512069f,
            0.774603f, -0.072692f, -0.824854f, 1.388095f, -0.404829f, -0.812129f, 1.278859f,
            -0.279481f, -0.642696f, 1.030739f, -0.146181f, -0.543421f
        )
    }
}
