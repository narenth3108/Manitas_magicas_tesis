package com.manitasmagicas.app.ui.gesto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.sqrt

/**
 * Pruebas de CaracteristicasMano (la conversión de los 21 puntos de MediaPipe a 63 números).
 * Se corren sin celular: clic derecho en el archivo → Run, o ./gradlew test
 */
class CaracteristicasManoTest {

    /** Una mano inventada pero razonable: palma hacia arriba, dedos abiertos, en el centro de la imagen. */
    private fun manoDePrueba(): Triple<FloatArray, FloatArray, FloatArray> {
        val x = FloatArray(21)
        val y = FloatArray(21)
        val z = FloatArray(21)
        x[0] = 0.50f; y[0] = 0.80f                     // muñeca
        for (i in 1 until 21) {                        // el resto, repartido hacia arriba
            x[i] = 0.50f + ((i % 5) - 2) * 0.04f
            y[i] = 0.80f - (i / 5 + 1) * 0.08f
            z[i] = -0.01f * i
        }
        return Triple(x, y, z)
    }

    @Test
    fun la_muneca_queda_en_el_origen() {
        val (x, y, z) = manoDePrueba()
        val f = CaracteristicasMano.extraer(x, y, z, 480, 640)!!
        assertEquals(63, f.size)
        assertEquals(0f, f[0], 1e-6f)
        assertEquals(0f, f[1], 1e-6f)
        assertEquals(0f, f[2], 1e-6f)
    }

    @Test
    fun la_base_del_dedo_medio_queda_a_distancia_uno() {
        val (x, y, z) = manoDePrueba()
        val f = CaracteristicasMano.extraer(x, y, z, 480, 640)!!
        val d = sqrt(f[27] * f[27] + f[28] * f[28] + f[29] * f[29])   // punto 9 → posiciones 27, 28, 29
        assertEquals(1f, d, 1e-5f)
    }

    @Test
    fun no_cambia_si_la_mano_se_mueve_en_la_pantalla() {
        val (x, y, z) = manoDePrueba()
        val a = CaracteristicasMano.extraer(x, y, z, 480, 640)!!
        val xMovida = FloatArray(21) { x[it] - 0.10f }
        val yMovida = FloatArray(21) { y[it] - 0.05f }
        val b = CaracteristicasMano.extraer(xMovida, yMovida, z, 480, 640)!!
        assertArrayEquals(a, b, 1e-4f)
    }

    @Test
    fun no_cambia_si_la_mano_se_acerca_a_la_camara() {
        val (x, y, z) = manoDePrueba()
        val a = CaracteristicasMano.extraer(x, y, z, 480, 640)!!
        // la misma mano al 70 % de tamaño (más lejos), medida desde la muñeca
        val x2 = FloatArray(21) { x[0] + (x[it] - x[0]) * 0.7f }
        val y2 = FloatArray(21) { y[0] + (y[it] - y[0]) * 0.7f }
        val z2 = FloatArray(21) { z[0] + (z[it] - z[0]) * 0.7f }
        val b = CaracteristicasMano.extraer(x2, y2, z2, 480, 640)!!
        assertArrayEquals(a, b, 1e-4f)
    }

    @Test
    fun una_mano_demasiado_pequena_no_se_mide() {
        val x = FloatArray(21) { 0.5f }
        val y = FloatArray(21) { 0.5f }
        val z = FloatArray(21)
        assertNull(CaracteristicasMano.extraer(x, y, z, 480, 640))
    }

    @Test
    fun datos_incompletos_o_imagen_invalida_devuelven_null() {
        val (x, y, z) = manoDePrueba()
        assertNull(CaracteristicasMano.extraer(x.copyOf(20), y, z, 480, 640))
        assertNull(CaracteristicasMano.extraer(x, y, z, 0, 640))
        assertNotNull(CaracteristicasMano.extraer(x, y, z, 480, 640))
    }

    /**
     * Mismo cálculo que entrenamiento_gesto/caracteristicas.py (Python) con los mismos números.
     * Si esta prueba falla, la app y el entrenamiento ya no "hablan el mismo idioma":
     * el modelo entrenado dejaría de funcionar bien.
     */
    @Test
    fun coincide_con_la_version_de_python() {
        val x = floatArrayOf(
            0.308162f, 0.211685f, 0.477931f, 0.634960f, 0.452122f, 0.491256f, 0.207668f,
            0.492423f, 0.765084f, 0.710477f, 0.637979f, 0.265242f, 0.736343f, 0.714293f,
            0.299052f, 0.579400f, 0.212290f, 0.270042f, 0.389820f, 0.294747f, 0.655388f
        )
        val y = floatArrayOf(
            0.690965f, 0.406775f, 0.391279f, 0.266997f, 0.250372f, 0.627636f, 0.559726f,
            0.233404f, 0.487878f, 0.441006f, 0.708787f, 0.630710f, 0.561238f, 0.531430f,
            0.769461f, 0.792004f, 0.402832f, 0.343925f, 0.677861f, 0.238212f, 0.418769f
        )
        val z = floatArrayOf(
            -0.085995f, -0.036126f, -0.085923f, -0.041947f, 0.058020f, 0.081080f, 0.058524f,
            0.012364f, 0.023204f, -0.027703f, -0.066237f, -0.012752f, 0.046565f, -0.087422f,
            -0.095853f, 0.054110f, -0.040010f, 0.040233f, 0.046934f, 0.086581f, -0.019934f
        )
        val esperado = floatArrayOf(
            0.000000f, 0.000000f, 0.000000f, -0.183531f, -0.720831f, 0.094867f, 0.322957f,
            -0.760136f, 0.000137f, 0.621678f, -1.075370f, 0.083794f, 0.273860f, -1.117538f,
            0.273964f, 0.348305f, -0.160630f, 0.317832f, -0.191173f, -0.332880f, 0.274923f,
            0.350525f, -1.160576f, 0.187111f, 0.869217f, -0.515118f, 0.207733f, 0.765336f,
            -0.634006f, 0.110891f, 0.627421f, 0.045205f, 0.037586f, -0.081648f, -0.152833f,
            0.139332f, 0.814542f, -0.329045f, 0.252173f, 0.772595f, -0.404651f, -0.002715f,
            -0.017330f, 0.199100f, -0.018753f, 0.515984f, 0.256279f, 0.266526f, -0.182380f,
            -0.730832f, 0.087479f, -0.072517f, -0.880246f, 0.240127f, 0.155341f, -0.033238f,
            0.252875f, -0.025520f, -1.148381f, 0.328297f, 0.660539f, -0.690409f, 0.125670f
        )
        val f = CaracteristicasMano.extraer(x, y, z, 480, 640)!!
        assertArrayEquals(esperado, f, 1e-4f)
    }
}
