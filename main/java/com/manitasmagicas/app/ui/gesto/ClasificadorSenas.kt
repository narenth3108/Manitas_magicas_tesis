package com.manitasmagicas.app.ui.gesto

import android.content.Context
import org.json.JSONObject
import org.tensorflow.lite.Interpreter
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * El "cerebro" de Seña a texto: un modelo de TensorFlow Lite pequeño.
 * Recibe los 63 números de la mano (ver [CaracteristicasMano]) y devuelve una probabilidad
 * por cada seña que conoce.
 *
 * Los tres archivos viven en app/src/main/assets/gesto/ y se generan con el script de
 * entrenamiento (carpeta entrenamiento_gesto/):
 *  - sena_clasificador.tflite : el modelo
 *  - etiquetas.txt            : una seña por línea, en el MISMO orden que las salidas del modelo.
 *                               Formato:  clave|texto que se ve en pantalla|texto que entra a la frase
 *  - modelo_info.json         : estado del modelo (prueba_tecnica / sin_validar / validado)
 *
 * Para cambiar de modelo basta reemplazar esos tres archivos: no hay que tocar el código.
 */
class ClasificadorSenas private constructor(
    private val interprete: Interpreter,
    val etiquetas: List<Etiqueta>,
    val info: InfoModelo
) {

    data class Etiqueta(val clave: String, val textoPantalla: String, val textoFrase: String)

    /** estado: "prueba_tecnica" | "sin_validar" | "validado" */
    data class InfoModelo(val estado: String, val descripcion: String)

    class ErrorModelo(mensaje: String) : Exception(mensaje)

    private val entrada = Array(1) { FloatArray(CaracteristicasMano.TAMANO) }
    private val salida = Array(1) { FloatArray(etiquetas.size) }
    private var cerrado = false

    val esModeloValidado: Boolean get() = info.estado == "validado"

    /** @return una probabilidad por etiqueta, o null si el clasificador ya fue cerrado */
    @Synchronized
    fun clasificar(caracteristicas: FloatArray): FloatArray? {
        if (cerrado) return null
        System.arraycopy(caracteristicas, 0, entrada[0], 0, CaracteristicasMano.TAMANO)
        interprete.run(entrada, salida)
        return salida[0].copyOf()
    }

    @Synchronized
    fun cerrar() {
        if (cerrado) return
        cerrado = true
        interprete.close()
    }

    companion object {
        private const val CARPETA = "gesto"
        private const val ARCHIVO_MODELO = "sena_clasificador.tflite"
        private const val ARCHIVO_ETIQUETAS = "etiquetas.txt"
        private const val ARCHIVO_INFO = "modelo_info.json"

        /** @throws ErrorModelo con un mensaje claro si falta algún archivo o no encajan entre sí */
        fun cargar(context: Context): ClasificadorSenas {
            val assets = context.applicationContext.assets

            val bytesModelo = try {
                assets.open("$CARPETA/$ARCHIVO_MODELO").use { it.readBytes() }
            } catch (e: IOException) {
                throw ErrorModelo("Falta $CARPETA/$ARCHIVO_MODELO en assets")
            }

            val etiquetas = try {
                assets.open("$CARPETA/$ARCHIVO_ETIQUETAS").bufferedReader().use { it.readLines() }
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
                throw ErrorModelo("Falta $CARPETA/$ARCHIVO_ETIQUETAS en assets")
            }
            if (etiquetas.isEmpty()) throw ErrorModelo("$ARCHIVO_ETIQUETAS está vacío")

            val info = try {
                val json = JSONObject(assets.open("$CARPETA/$ARCHIVO_INFO").bufferedReader().use { it.readText() })
                InfoModelo(
                    estado = json.optString("estado", "sin_validar"),
                    descripcion = json.optString("descripcion", "")
                )
            } catch (e: Exception) {
                // Sin modelo_info.json se asume lo más prudente: no está validado
                InfoModelo("sin_validar", "")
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
            if (formaEntrada.last() != CaracteristicasMano.TAMANO || formaSalida.last() != etiquetas.size) {
                interprete.close()
                throw ErrorModelo(
                    "El modelo no encaja con las etiquetas: entrada ${formaEntrada.toList()} " +
                        "(se esperaba ${CaracteristicasMano.TAMANO}), salida ${formaSalida.toList()} " +
                        "(hay ${etiquetas.size} etiquetas)"
                )
            }
            return ClasificadorSenas(interprete, etiquetas, info)
        }
    }
}
