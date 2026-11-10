package com.manitasmagicas.app.ui.gesto

import java.io.File
import java.io.FileWriter
import java.util.Locale

/**
 * Modo de recolección (solo para el equipo): guarda en un archivo CSV los 63 números de la mano
 * junto con el nombre de la seña que se estaba haciendo. Es el material con el que se entrena
 * el clasificador con señas REALES de la LSC, hechas por la persona experta.
 *
 * Solo se guardan números de los puntos de la mano; nunca fotos ni video.
 *
 * Formato:  etiqueta,f0,f1,...,f62   (una fila por muestra; ver entrenamiento_gesto/README.md)
 */
class RecolectorMuestras(private val archivo: File) {

    val ruta: File get() = archivo

    @Synchronized
    fun agregar(etiqueta: String, caracteristicas: FloatArray) {
        archivo.parentFile?.mkdirs()
        val esNuevo = !archivo.exists() || archivo.length() == 0L
        FileWriter(archivo, true).use { escritor ->
            if (esNuevo) {
                escritor.append("etiqueta")
                for (i in 0 until CaracteristicasMano.TAMANO) escritor.append(",f").append(i.toString())
                escritor.append('\n')
            }
            escritor.append(limpiar(etiqueta))
            for (v in caracteristicas) escritor.append(',').append(String.format(Locale.US, "%.6f", v))
            escritor.append('\n')
        }
    }

    /** Cuántas muestras hay de cada seña. */
    @Synchronized
    fun contar(): Map<String, Int> {
        if (!archivo.exists()) return emptyMap()
        val cuenta = LinkedHashMap<String, Int>()
        archivo.useLines { lineas ->
            lineas.drop(1).forEach { linea ->
                val etiqueta = linea.substringBefore(',')
                if (etiqueta.isNotEmpty()) cuenta[etiqueta] = (cuenta[etiqueta] ?: 0) + 1
            }
        }
        return cuenta
    }

    @Synchronized
    fun hayMuestras(): Boolean = archivo.exists() && archivo.length() > 0L

    @Synchronized
    fun borrarTodo() {
        if (archivo.exists()) archivo.delete()
    }

    /** La etiqueta va en una columna del CSV: sin comas ni saltos de línea. */
    private fun limpiar(etiqueta: String): String =
        etiqueta.replace(',', ' ').replace('\n', ' ').replace('\r', ' ').trim()
}
