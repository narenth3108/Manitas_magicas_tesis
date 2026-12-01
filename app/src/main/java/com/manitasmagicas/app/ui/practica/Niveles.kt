package com.manitasmagicas.app.ui.practica

import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo
import com.manitasmagicas.app.ui.diccionario.VideosSenas
import kotlin.random.Random

/*
 * PRÁCTICA Y MEMORIA — la lógica de los juegos (sin nada de Android, por eso se puede probar
 * en el computador: app/src/test/.../JuegosTest.kt).
 *
 * Cómo está armado:
 *   - Hay 5 JUEGOS (Juego) y cada uno tiene 3 DIFICULTADES (Dificultad): en total 15 "etapas".
 *   - Cada etapa da de 0 a 3 estrellas. Eso es lo que se guarda en la base de datos
 *     (tabla progreso_juego) para que el niño no pierda lo que ha avanzado.
 *   - Las etapas se van abriendo en orden (ver Desbloqueo). Las reglas están todas en este archivo:
 *     si quieres cambiarlas (más o menos preguntas, otra dificultad), este es el único lugar.
 *   - Todas las señas que se usan salen del diccionario y tienen video grabado (VideosSenas).
 */

/** Las 3 dificultades de cada juego. [nivel] es el número que se guarda en la base de datos. */
enum class Dificultad(val nivel: Int, val etiqueta: String, val emoji: String) {
    FACIL(1, "Fácil", "🌱"),
    MEDIO(2, "Medio", "🔥"),
    DIFICIL(3, "Difícil", "🚀");

    companion object {
        fun deNivel(nivel: Int): Dificultad = values().first { it.nivel == nivel }
    }
}

/** Los 5 juegos de Práctica y memoria. [id] es el número que se guarda en la base de datos. */
enum class Juego(
    val id: Int,
    val titulo: String,
    val resumen: String,
    val emoji: String,
    val instruccion: String
) {
    PAREJA(1, "Encuentra la pareja", "Mira la imagen y busca su seña", "🖼️", "¿Cuál es la seña de esta imagen?"),
    QUE_SENA(2, "¿Qué seña es?", "Mira la seña y elige su imagen", "🎬", "Mira la seña y toca su imagen"),
    TREN(3, "El tren de las palabras", "Pon cada palabra en su vagón", "🚂", "Mira la seña y pon su palabra en el vagón"),
    EMOCIONES(4, "El mundo de las emociones", "Descubre cómo se siente", "😄", "¿Cómo se siente? Mira la seña"),
    CARRERA(5, "La carrera de las señas", "Acierta y llega primero", "🏁", "Elige la palabra de la seña y ¡corre!");

    companion object {
        fun deId(id: Int): Juego = values().first { it.id == id }
    }
}

/** Un juego en una dificultad concreta: la unidad que tiene estrellas. */
data class Etapa(val juego: Juego, val dificultad: Dificultad) {

    /** La que sigue en el mapa: la siguiente dificultad o, al terminar la tercera, el próximo juego. */
    fun siguiente(): Etapa? = TODAS.getOrNull(TODAS.indexOf(this) + 1)

    val nombre: String get() = "Nivel ${juego.id} · ${juego.titulo} (${dificultad.etiqueta})"

    companion object {
        val TODAS: List<Etapa> = Juego.values().flatMap { j -> Dificultad.values().map { d -> Etapa(j, d) } }

        fun de(juegoId: Int, dificultadNivel: Int): Etapa =
            Etapa(Juego.deId(juegoId), Dificultad.deNivel(dificultadNivel))
    }
}

/**
 * Cuánto dura y qué tan difícil es cada etapa.
 *  - rondas:   preguntas (o vagones del tren, o pasos de la carrera).
 *  - opciones: cuántas respuestas aparecen por pregunta.
 *  - extras:   palabras de más en el banco del tren (para que no sobre ninguna justa).
 *  - msRivales: cada cuántos milisegundos da un paso cada rival de la carrera.
 */
data class ConfigEtapa(
    val rondas: Int,
    val opciones: Int,
    val extras: Int = 0,
    val msRivales: List<Long> = emptyList()
)

object Configuracion {
    fun de(etapa: Etapa): ConfigEtapa = when (etapa.juego) {
        Juego.PAREJA, Juego.QUE_SENA -> when (etapa.dificultad) {
            Dificultad.FACIL -> ConfigEtapa(rondas = 5, opciones = 2)
            Dificultad.MEDIO -> ConfigEtapa(rondas = 6, opciones = 3)
            Dificultad.DIFICIL -> ConfigEtapa(rondas = 8, opciones = 4)
        }
        Juego.TREN -> when (etapa.dificultad) {
            Dificultad.FACIL -> ConfigEtapa(rondas = 3, opciones = 0, extras = 1)
            Dificultad.MEDIO -> ConfigEtapa(rondas = 4, opciones = 0, extras = 2)
            Dificultad.DIFICIL -> ConfigEtapa(rondas = 6, opciones = 0, extras = 2)
        }
        Juego.EMOCIONES -> when (etapa.dificultad) {
            Dificultad.FACIL -> ConfigEtapa(rondas = 4, opciones = 2)
            Dificultad.MEDIO -> ConfigEtapa(rondas = 6, opciones = 3)
            Dificultad.DIFICIL -> ConfigEtapa(rondas = 8, opciones = 5)
        }
        Juego.CARRERA -> when (etapa.dificultad) {
            Dificultad.FACIL -> ConfigEtapa(rondas = 5, opciones = 2, msRivales = listOf(11000L, 14000L))
            Dificultad.MEDIO -> ConfigEtapa(rondas = 7, opciones = 3, msRivales = listOf(8500L, 10500L))
            Dificultad.DIFICIL -> ConfigEtapa(rondas = 9, opciones = 4, msRivales = listOf(6500L, 8000L))
        }
    }
}

/** De qué palabras salen las preguntas. Todas tienen video grabado (lo vigila JuegosTest). */
object BancoPalabras {

    /** Las únicas emociones con video grabado (no hay video de "sorprendido"). */
    val EMOCIONES = listOf("Feliz", "Triste", "Enojado", "Asustado", "Cansado")

    private val ANIMALES = listOf("Perro", "Gato", "Mico", "Caballo", "Pez", "Vaca")
    private val COLORES = listOf("Rojo", "Azul", "Verde", "Amarillo", "Naranja", "Negro", "Blanco")
    private val FAMILIA_Y_CUERPO = listOf(
        "Mamá", "Papá", "Abuela", "Abuelo", "Ojos", "Oreja", "Nariz", "Boca", "Diente", "Pierna"
    )
    private val CASA = listOf("Casa", "Televisor", "Puerta", "Ventana", "Vaso", "Cuchara")
    private val MAS_COSAS = listOf(
        "Lápiz", "Regla", "Tijeras", "Biblioteca", "Maleta", "Cuaderno", "Hospital", "Nevera",
        "Estufa", "Jabón", "Médico", "Enfermera", "Cocina", "Sala", "Cepillar los dientes"
    )

    /** Emojis que usa más de una palabra (ej. 🛏️ es Cama y Habitación): no sirven para "adivinar por la imagen". */
    private val EMOJI_REPETIDOS: Set<String> by lazy {
        DiccionarioRepo.EMOJI.values.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
    }

    /** Una palabra sirve para los juegos con imagen si tiene video y un dibujo que no se confunde con otro. */
    fun esDibujable(palabra: String): Boolean {
        val emoji = DiccionarioRepo.EMOJI[palabra] ?: return false
        return palabra in VideosSenas.ARCHIVOS && emoji !in EMOJI_REPETIDOS
    }

    /** Palabras con dibujo, para "Encuentra la pareja", "¿Qué seña es?" y "El tren". */
    fun conImagen(dificultad: Dificultad): List<String> {
        val todas = when (dificultad) {
            Dificultad.FACIL -> ANIMALES + COLORES
            Dificultad.MEDIO -> ANIMALES + COLORES + FAMILIA_Y_CUERPO + CASA
            Dificultad.DIFICIL -> ANIMALES + COLORES + FAMILIA_Y_CUERPO + CASA + MAS_COSAS
        }
        return todas.filter { esDibujable(it) }.distinct()
    }

    /** Palabras para la carrera (se muestran como texto, así que no necesitan dibujo). */
    fun paraCarrera(dificultad: Dificultad): List<String> {
        val base = ANIMALES + COLORES + listOf("Hola", "Adiós", "Gracias", "Sí", "No")
        val medio = base + listOf(
            "Mamá", "Papá", "Abuela", "Abuelo", "Hermano", "Hermana", "Feliz", "Triste",
            "Ojos", "Nariz", "Boca", "Casa", "Comer", "Dormir", "Jugar"
        )
        val todas = when (dificultad) {
            Dificultad.FACIL -> base
            Dificultad.MEDIO -> medio
            Dificultad.DIFICIL -> DiccionarioRepo.TODAS.filter { !it.esLetras }.flatMap { it.palabras }
        }
        return todas.filter { it in VideosSenas.ARCHIVOS }.distinct()
    }

    /** "Llamar" y "Llamar a mamá" se parecen demasiado para ponerlas como opciones una junto a la otra. */
    fun parecidas(a: String, b: String): Boolean = a.startsWith(b) || b.startsWith(a)
}

/** Una pregunta: la palabra correcta ([objetivo]) y las [opciones] (incluye la correcta, ya barajadas). */
data class Pregunta(val objetivo: String, val opciones: List<String>)

/** El tren: la palabra de cada vagón (en orden) y el banco de palabras para elegir. */
data class PlanTren(val vagones: List<String>, val banco: List<String>)

object GeneradorPreguntas {

    /**
     * Elige [cantidad] palabras para preguntar. La mitad (si las hay) son señas que el niño YA aprendió
     * en el Diccionario —para repasar— y el resto son nuevas —para descubrir—. Así los juegos
     * están conectados con lo que lleva aprendido.
     * Si el banco tiene menos palabras que [cantidad], se repiten pero nunca dos veces seguidas.
     */
    fun elegirObjetivos(banco: List<String>, cantidad: Int, aprendidas: Set<String>, azar: Random = Random.Default): List<String> {
        if (banco.isEmpty() || cantidad <= 0) return emptyList()
        val conocidas = banco.filter { it in aprendidas }.shuffled(azar)
        val nuevas = banco.filter { it !in aprendidas }.shuffled(azar)
        val mitad = (cantidad + 1) / 2

        val primeras = ArrayList<String>()
        primeras.addAll(conocidas.take(mitad))
        primeras.addAll(nuevas.take(cantidad - primeras.size))
        primeras.addAll(conocidas.drop(mitad).take(cantidad - primeras.size))

        val elegidas = ArrayList<String>(primeras.shuffled(azar))
        while (elegidas.size < cantidad) {
            val vuelta = banco.shuffled(azar)
            val ordenada = if (vuelta.size > 1 && vuelta.first() == elegidas.last()) vuelta.drop(1) + vuelta.first() else vuelta
            elegidas.addAll(ordenada.take(cantidad - elegidas.size))
        }
        return elegidas
    }

    /**
     * Preguntas de "elige entre [opciones] palabras".
     *
     * En una misma partida NO se repite ninguna seña: cada pregunta trae opciones que no han salido
     * antes (ni como respuesta de otra pregunta ni como opción de una anterior). Así, por ejemplo, en
     * «Encuentra la pareja» el niño nunca ve dos veces el mismo video en una partida.
     * Solo si el banco no tiene palabras suficientes (como en las emociones, que son 5) se vuelven a
     * usar: primero las que ya salieron como opción y, por último, las respuestas de otras preguntas.
     */
    fun preguntas(
        banco: List<String>,
        rondas: Int,
        opciones: Int,
        aprendidas: Set<String>,
        azar: Random = Random.Default
    ): List<Pregunta> {
        val objetivos = elegirObjetivos(banco, rondas, aprendidas, azar)
        val respuestas = objetivos.toSet()
        val yaSalieron = HashSet<String>()          // opciones (no respuestas) que ya se mostraron
        return objetivos.map { objetivo ->
            val validas = banco.filter { it != objetivo && !BancoPalabras.parecidas(it, objetivo) }
            val nuevas = validas.filter { it !in respuestas && it !in yaSalieron }.shuffled(azar)
            val repetidas = validas.filter { it !in respuestas && it in yaSalieron }.shuffled(azar)
            val deOtrasPreguntas = validas.filter { it in respuestas }.shuffled(azar)
            val distractores = (nuevas + repetidas + deOtrasPreguntas).take(opciones - 1)
            yaSalieron.addAll(distractores)
            Pregunta(objetivo, (distractores + objetivo).shuffled(azar))
        }
    }

    fun planTren(
        banco: List<String>,
        vagones: Int,
        extras: Int,
        aprendidas: Set<String>,
        azar: Random = Random.Default
    ): PlanTren {
        val enElTren = elegirObjetivos(banco, vagones, aprendidas, azar).distinct()
        val sobrantes = banco
            .filter { p -> p !in enElTren && enElTren.none { BancoPalabras.parecidas(it, p) } }
            .shuffled(azar)
            .take(extras)
        return PlanTren(enElTren, (enElTren + sobrantes).shuffled(azar))
    }

    /** Todas las preguntas de una etapa de los juegos de "una pregunta tras otra". */
    fun paraEtapa(etapa: Etapa, aprendidas: Set<String>, azar: Random = Random.Default): List<Pregunta> {
        val config = Configuracion.de(etapa)
        val banco = when (etapa.juego) {
            Juego.EMOCIONES -> BancoPalabras.EMOCIONES
            Juego.CARRERA -> BancoPalabras.paraCarrera(etapa.dificultad)
            else -> BancoPalabras.conImagen(etapa.dificultad)
        }
        return preguntas(banco, config.rondas, config.opciones, aprendidas, azar)
    }
}

/** Cómo salió una partida. */
data class Resultado(
    val total: Int,
    val preguntasConFallo: Int,
    val fallos: Int,
    val gano: Boolean = true
)

object Puntuacion {

    /**
     * Estrellas (0 a 3). Terminar una etapa da mínimo 1. Las demás dependen de cuántas preguntas
     * acertó a la primera. En la carrera, 0 estrellas significa que perdió y puede reintentar.
     */
    fun estrellas(juego: Juego, r: Resultado): Int {
        if (!r.gano) return 0
        if (juego == Juego.CARRERA) {
            return when {
                r.fallos <= 1 -> 3
                r.fallos <= 3 -> 2
                else -> 1
            }
        }
        val aciertos = r.total - r.preguntasConFallo
        val proporcion = if (r.total == 0) 0.0 else aciertos.toDouble() / r.total
        return when {
            proporcion >= 0.85 -> 3
            proporcion >= 0.55 -> 2
            else -> 1
        }
    }

    /** Preguntas acertadas a la primera. */
    fun puntaje(r: Resultado): Int = maxOf(0, r.total - r.preguntasConFallo)
}

/**
 * Qué etapas están abiertas:
 *  - El juego 1 (Fácil) siempre.
 *  - Medio y Difícil de un juego se abren al sacar mínimo 1 estrella en la dificultad anterior.
 *  - El Fácil de un juego se abre al sacar mínimo 1 estrella en el Fácil del juego anterior.
 */
object Desbloqueo {

    const val ESTRELLAS_PARA_ABRIR = 1
    const val ESTRELLAS_MAXIMAS = 3

    fun estaAbierta(etapa: Etapa, estrellas: (Etapa) -> Int): Boolean {
        if (etapa.dificultad != Dificultad.FACIL) {
            val anterior = Etapa(etapa.juego, Dificultad.deNivel(etapa.dificultad.nivel - 1))
            return estrellas(anterior) >= ESTRELLAS_PARA_ABRIR
        }
        if (etapa.juego.id == 1) return true
        val juegoAnterior = Juego.deId(etapa.juego.id - 1)
        return estrellas(Etapa(juegoAnterior, Dificultad.FACIL)) >= ESTRELLAS_PARA_ABRIR
    }

    /** Qué mensaje mostrar cuando el niño toca una etapa cerrada. */
    fun pista(etapa: Etapa): String =
        if (etapa.dificultad != Dificultad.FACIL) {
            val anterior = Dificultad.deNivel(etapa.dificultad.nivel - 1)
            "🔒 Pasa «${anterior.etiqueta}» para abrir «${etapa.dificultad.etiqueta}»"
        } else {
            val juegoAnterior = Juego.deId(etapa.juego.id - 1)
            "🔒 Pasa «${juegoAnterior.titulo}» (Fácil) para abrir este juego"
        }

    /**
     * El próximo reto sugerido: la primera etapa sin estrellas (siempre está abierta porque las
     * anteriores ya tienen). Si ya pasó todas, la primera que no tenga las 3 estrellas. Si lo tiene
     * todo perfecto, devuelve null.
     */
    fun siguienteReto(estrellas: (Etapa) -> Int): Etapa? =
        Etapa.TODAS.firstOrNull { estrellas(it) < ESTRELLAS_PARA_ABRIR }
            ?: Etapa.TODAS.firstOrNull { estrellas(it) < ESTRELLAS_MAXIMAS }

    fun totalEstrellas(estrellas: (Etapa) -> Int): Int = Etapa.TODAS.sumOf { estrellas(it) }

    val ESTRELLAS_POSIBLES: Int = Etapa.TODAS.size * ESTRELLAS_MAXIMAS
}
