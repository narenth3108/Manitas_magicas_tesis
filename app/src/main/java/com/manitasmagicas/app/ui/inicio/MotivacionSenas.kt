package com.manitasmagicas.app.ui.inicio

/**
 * Los mensajes de la tarjeta "señas aprendidas" de Inicio: cuánto lleva el niño, cuál es su próxima
 * meta y una frase que lo anime a seguir aprendiendo y jugando. Sin nada de Android (se prueba en
 * app/src/test/.../MotivacionSenasTest.kt).
 */
object MotivacionSenas {

    /** Metas intermedias: cada una se celebra al llegar y la siguiente se muestra como reto. */
    val METAS = listOf(5, 10, 25, 50, 75, 100, 130)

    /** La próxima meta que el niño todavía no alcanza (la última es aprenderlas todas). */
    fun siguienteMeta(aprendidas: Int, total: Int): Int? {
        if (aprendidas >= total) return null
        return METAS.firstOrNull { it > aprendidas && it < total } ?: total
    }

    fun porcentaje(aprendidas: Int, total: Int): Int {
        if (total <= 0) return 0
        return (aprendidas.coerceIn(0, total) * 100) / total
    }

    /** La línea de arriba: "de 171 · ¡Vas muy bien!" */
    fun detalle(aprendidas: Int, total: Int): String {
        val frase = when {
            aprendidas >= total -> "¡Las aprendiste todas!"
            aprendidas == 0 -> "¡Empieza hoy!"
            porcentaje(aprendidas, total) < 10 -> "¡Buen comienzo!"
            porcentaje(aprendidas, total) < 50 -> "¡Vas muy bien!"
            else -> "¡Ya casi las tienes todas!"
        }
        return "de $total · $frase"
    }

    /** La meta que se muestra debajo de la barra. */
    fun meta(aprendidas: Int, total: Int): String {
        val meta = siguienteMeta(aprendidas, total)
            ?: return "🌟 ¡Eres una estrella de las señas! Repasa jugando para no olvidar ninguna"
        val faltan = meta - aprendidas
        val cuantas = if (faltan == 1) "¡te falta 1 seña!" else "¡te faltan $faltan señas!"
        return if (meta >= total) {
            "🎯 Meta final: aprenderlas todas · $cuantas"
        } else {
            "🎯 Meta: $meta señas · $cuantas"
        }
    }
}
