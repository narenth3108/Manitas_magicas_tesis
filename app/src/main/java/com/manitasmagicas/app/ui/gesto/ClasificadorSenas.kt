package com.manitasmagicas.app.ui.gesto

import android.content.Context
import org.json.JSONObject
import org.tensorflow.lite.Interpreter
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * El "cerebro" de Seña a texto: un modelo de TensorFlow Lite pequeño, que se ejecuta con el
 * intérprete de TensorFlow Lite para Java (org.tensorflow.lite.Interpreter) desde Kotlin.
 * Recibe números que describen la seña y devuelve una probabilidad por cada seña que conoce.
 *
 * La app usa UN modelo para las 171 señas del diccionario (27 letras, los números del 0 al 10 y
 * 133 palabras), en la carpeta de assets gesto/senas/. Su entrada es la seña completa: 32 cuadros
 * × 138 números ([CaracteristicasSecuencia]). La clase también acepta modelos de un solo cuadro
 * (entrada [1, n]).
 *
 * En la carpeta van tres archivos, que se generan con el script de entrenamiento
 * (entrenamiento_gesto/entrenar_senas.py del repositorio):
 *  - sena_clasificador.tflite : el modelo
 *  - etiquetas.txt            : una seña por línea, en el MISMO orden que las salidas del modelo.
 *                               Formato:  clave|texto que se ve en pantalla|texto que entra a la frase
 *  - modelo_info.json         : datos del modelo (tipo, tamaño de la entrada, precisión, fecha)
 *
 * Para cambiar el modelo basta reemplazar esos tres archivos: no hay que tocar el código.
 */
class ClasificadorSenas private constructor(
    private val interprete: Interpreter,
    val etiquetas: List<Etiqueta>,
    val info: InfoModelo,
    formaEntrada: IntArray
) {

    data class Etiqueta(val clave: String, val textoPantalla: String, val textoFrase: String)

    /** Lo que dice modelo_info.json (solo informativo). */
    data class InfoModelo(val estado: String, val descripcion: String)

    class ErrorModelo(mensaje: String) : Exception(mensaje)

    // Entrada [1, n] (un cuadro) o [1, pasos, n] (una secuencia de cuadros)
    private val pasos = if (formaEntrada.size == 3) formaEntrada[1] else 1
    private val porPaso = formaEntrada.last()
    private val entradaCuadro = if (formaEntrada.size == 2) Array(1) { FloatArray(porPaso) } else null
    private val entradaSecuencia = if (formaEntrada.size == 3) Array(1) { Array(pasos) { FloatArray(porPaso) } } else null
    private val salida = Array(1) { FloatArray(etiquetas.size) }
    private var cerrado = false

    /** Cuántos números recibe [clasificar]. */
    val tamanoEntrada: Int = pasos * porPaso

    /**
     * @param caracteristicas [tamanoEntrada] números (si el modelo es de secuencias, los cuadros van uno tras otro)
     * @return una probabilidad por etiqueta, o null si el clasificador ya fue cerrado
     */
    @Synchronized
    fun clasificar(caracteristicas: FloatArray): FloatArray? {
        if (cerrado) return null
        require(caracteristicas.size == tamanoEntrada) {
            "el modelo espera $tamanoEntrada números y llegaron ${caracteristicas.size}"
        }
        if (entradaSecuencia != null) {
            val e = entradaSecuencia[0]
            for (t in 0 until pasos) System.arraycopy(caracteristicas, t * porPaso, e[t], 0, porPaso)
            interprete.run(entradaSecuencia, salida)
        } else {
            System.arraycopy(caracteristicas, 0, entradaCuadro!![0], 0, porPaso)
            interprete.run(entradaCuadro, salida)
        }
        return salida[0].copyOf()
    }

    @Synchronized
    fun cerrar() {
        if (cerrado) return
        cerrado = true
        interprete.close()
    }

    companion object {
        /** El modelo de Seña a texto: letras, números y palabras. */
        const val CARPETA_SENAS = "gesto/senas"
        private const val ARCHIVO_MODELO = "sena_clasificador.tflite"
        private const val ARCHIVO_ETIQUETAS = "etiquetas.txt"
        private const val ARCHIVO_INFO = "modelo_info.json"

        /**
         * @param carpeta carpeta de assets con los tres archivos del modelo ([CARPETA_SENAS])
         * @param tamanoEsperado cuántos números debe recibir el modelo
         *                ([CaracteristicasSecuencia.TAMANO_ENTRADA] para el modelo de la app)
         * @throws ErrorModelo con un mensaje claro si falta algún archivo o no encajan entre sí
         */
        fun cargar(
            context: Context,
            carpeta: String,
            tamanoEsperado: Int = CaracteristicasSecuencia.TAMANO_ENTRADA
        ): ClasificadorSenas {
            val assets = context.applicationContext.assets

            val bytesModelo = try {
                assets.open("$carpeta/$ARCHIVO_MODELO").use { it.readBytes() }
            } catch (e: IOException) {
                throw ErrorModelo("Falta $carpeta/$ARCHIVO_MODELO en assets")
            }

            val etiquetas = try {
                assets.open("$carpeta/$ARCHIVO_ETIQUETAS").bufferedReader().use { it.readLines() }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { linea ->
                        val partes = linea.split("|")
                        val clave = partes[0].trim()
                        val pantalla = partes.getOrNull(1)?.trim()?.ifEmpty { clave } ?: clave
                        val frase = partes.getOrNull(2)?.trim()?.ifEmpty { pantalla } ?: pantalla
                        Etiqueta(clave, pantalla, frase)
                    }
            } catch (e: IOException) {
                throw ErrorModelo("Falta $carpeta/$ARCHIVO_ETIQUETAS en assets")
            }
            if (etiquetas.isEmpty()) throw ErrorModelo("$ARCHIVO_ETIQUETAS está vacío")

            val info = try {
                val json = JSONObject(assets.open("$carpeta/$ARCHIVO_INFO").bufferedReader().use { it.readText() })
                InfoModelo(
                    estado = json.optString("estado", ""),
                    descripcion = json.optString("descripcion", "")
                )
            } catch (e: Exception) {
                InfoModelo("", "")            // modelo_info.json es opcional
            }

            // TensorFlow Lite necesita el modelo en un buffer "directo"
            val buffer = ByteBuffer.allocateDirect(bytesModelo.size).order(ByteOrder.nativeOrder())
            buffer.put(bytesModelo)
            buffer.rewind()

            val interprete = try {
                Interpreter(buffer, Interpreter.Options().setNumThreads(2))
            } catch (e: Exception) {
                throw ErrorModelo("No se pudo abrir el modelo: ${e.message}")
            }

            val formaEntrada = interprete.getInputTensor(0).shape()
            val formaSalida = interprete.getOutputTensor(0).shape()
            val tamano = formaEntrada.drop(1).fold(1) { a, b -> a * b }
            if (formaEntrada.size !in 2..3 || tamano != tamanoEsperado || formaSalida.last() != etiquetas.size) {
                interprete.close()
                throw ErrorModelo(
                    "El modelo no encaja con las etiquetas: entrada ${formaEntrada.toList()} " +
                        "(se esperaban $tamanoEsperado números), salida ${formaSalida.toList()} " +
                        "(hay ${etiquetas.size} etiquetas)"
                )
            }
            return ClasificadorSenas(interprete, etiquetas, info, formaEntrada)
        }
    }
}
