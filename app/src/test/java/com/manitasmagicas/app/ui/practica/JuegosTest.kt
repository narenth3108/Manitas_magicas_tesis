package com.manitasmagicas.app.ui.practica

import com.manitasmagicas.app.ui.diccionario.DiccionarioRepo
import com.manitasmagicas.app.ui.diccionario.VideosSenas
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vigilan las reglas de Práctica y memoria: que los juegos solo usen señas con video y dibujo claro,
 * que las preguntas estén bien armadas, las estrellas y qué niveles se abren.
 */
class JuegosTest {

    private fun azar(semilla: Int = 7) = Random(semilla)

    // ── Palabras de los juegos ──────────────────────────────────────────────

    @Test
    fun hay_5_juegos_con_3_dificultades_cada_uno() {
        assertEquals(5, Juego.values().size)
        assertEquals(3, Dificultad.values().size)
        assertEquals(15, Etapa.TODAS.size)
        assertEquals(45, Desbloqueo.ESTRELLAS_POSIBLES)
        assertEquals(Juego.values().map { it.id }.toSet().size, Juego.values().size)
    }

    @Test
    fun los_bancos_de_palabras_tienen_con_que_jugar() {
        for (d in Dificultad.values()) {
            val conImagen = BancoPalabras.conImagen(d)
            assertTrue("Pocas palabras con imagen en $d: ${conImagen.size}", conImagen.size >= 12)
            assertTrue(BancoPalabras.paraCarrera(d).size >= 12)
        }
        // cada dificultad incluye a la anterior
        assertTrue(BancoPalabras.conImagen(Dificultad.MEDIO).containsAll(BancoPalabras.conImagen(Dificultad.FACIL)))
        assertTrue(BancoPalabras.conImagen(Dificultad.DIFICIL).containsAll(BancoPalabras.conImagen(Dificultad.MEDIO)))
    }

    @Test
    fun toda_palabra_de_los_juegos_tiene_video_grabado() {
        val todas = Dificultad.values().flatMap { BancoPalabras.conImagen(it) + BancoPalabras.paraCarrera(it) } + BancoPalabras.EMOCIONES
        val sinVideo = todas.filter { it !in VideosSenas.ARCHIVOS }
        assertTrue("Palabras sin video: $sinVideo", sinVideo.isEmpty())
    }

    @Test
    fun los_dibujos_de_los_juegos_no_se_repiten_entre_palabras() {
        for (d in Dificultad.values()) {
            val emojis = BancoPalabras.conImagen(d).map { DiccionarioRepo.EMOJI.getValue(it) }
            assertEquals("Dibujos repetidos en $d", emojis.size, emojis.toSet().size)
        }
        val caras = BancoPalabras.EMOCIONES.map { DiccionarioRepo.EMOJI.getValue(it) }
        assertEquals(caras.size, caras.toSet().size)
    }

    @Test
    fun las_palabras_que_comparten_dibujo_no_se_usan() {
        assertFalse(BancoPalabras.esDibujable("Cama"))          // 🛏️ también es Habitación
        assertFalse(BancoPalabras.esDibujable("Habitación"))
        assertFalse(BancoPalabras.esDibujable("Silla"))         // ya no está en el diccionario
        assertTrue(BancoPalabras.esDibujable("Caballo"))
    }

    @Test
    fun las_5_emociones_tienen_video_y_dibujo() {
        assertEquals(5, BancoPalabras.EMOCIONES.size)
        assertTrue(BancoPalabras.EMOCIONES.all { it in DiccionarioRepo.EMOJI && it in VideosSenas.ARCHIVOS })
    }

    // ── Preguntas ───────────────────────────────────────────────────────────

    @Test
    fun cada_pregunta_trae_la_correcta_y_las_opciones_pedidas_sin_repetir() {
        for (etapa in Etapa.TODAS) {
            val config = Configuracion.de(etapa)
            if (etapa.juego == Juego.TREN) continue
            val preguntas = GeneradorPreguntas.paraEtapa(etapa, emptySet(), azar())
            assertEquals("Rondas de $etapa", config.rondas, preguntas.size)
            for (p in preguntas) {
                assertEquals("Opciones de $etapa", config.opciones, p.opciones.size)
                assertEquals(p.opciones.size, p.opciones.toSet().size)
                assertTrue(p.objetivo in p.opciones)
            }
        }
    }

    @Test
    fun las_opciones_con_imagen_nunca_comparten_dibujo() {
        for (etapa in Etapa.TODAS.filter { it.juego == Juego.PAREJA || it.juego == Juego.QUE_SENA }) {
            for (semilla in 1..20) {
                for (p in GeneradorPreguntas.paraEtapa(etapa, emptySet(), azar(semilla))) {
                    val dibujos = p.opciones.map { DiccionarioRepo.EMOJI.getValue(it) }
                    assertEquals(dibujos.size, dibujos.toSet().size)
                }
            }
        }
    }

    @Test
    fun una_etapa_con_palabras_distintas_no_repite_pregunta() {
        for (etapa in Etapa.TODAS.filter { it.juego != Juego.EMOCIONES && it.juego != Juego.TREN }) {
            val objetivos = GeneradorPreguntas.paraEtapa(etapa, emptySet(), azar()).map { it.objetivo }
            assertEquals("Se repite una pregunta en $etapa", objetivos.size, objetivos.toSet().size)
        }
    }

    @Test
    fun en_una_partida_no_se_repite_ninguna_sena() {
        // Pareja (videos como opciones), ¿Qué seña es? y la carrera: si el banco alcanza, todas las señas
        // que se ven en la partida (respuestas y opciones) son distintas
        for (etapa in Etapa.TODAS.filter { it.juego == Juego.PAREJA || it.juego == Juego.QUE_SENA || it.juego == Juego.CARRERA }) {
            val config = Configuracion.de(etapa)
            for (semilla in 1..30) {
                val preguntas = GeneradorPreguntas.paraEtapa(etapa, emptySet(), azar(semilla))
                val vistas = preguntas.flatMap { it.opciones }
                assertEquals("Se repite una seña en $etapa: $vistas", config.rondas * config.opciones, vistas.toSet().size)
            }
        }
    }

    @Test
    fun el_primer_nivel_nunca_repite_video_aunque_el_nino_ya_sepa_algunas_senas() {
        val etapa = Etapa(Juego.PAREJA, Dificultad.FACIL)
        val aprendidas = BancoPalabras.conImagen(Dificultad.FACIL).take(4).toSet()
        for (semilla in 1..50) {
            val vistas = GeneradorPreguntas.paraEtapa(etapa, aprendidas, azar(semilla)).flatMap { it.opciones }
            assertEquals(vistas.size, vistas.toSet().size)
        }
    }

    @Test
    fun las_emociones_pueden_repetirse_pero_nunca_dos_veces_seguidas() {
        for (semilla in 1..50) {
            val objetivos = GeneradorPreguntas.paraEtapa(Etapa(Juego.EMOCIONES, Dificultad.DIFICIL), emptySet(), azar(semilla)).map { it.objetivo }
            assertEquals(8, objetivos.size)
            assertTrue(objetivos.all { it in BancoPalabras.EMOCIONES })
            assertEquals(5, objetivos.toSet().size)
            for (i in 1 until objetivos.size) {
                assertTrue("Dos iguales seguidas: $objetivos", objetivos[i] != objetivos[i - 1])
            }
        }
    }

    @Test
    fun la_mitad_de_las_preguntas_son_de_senas_ya_aprendidas() {
        val banco = BancoPalabras.conImagen(Dificultad.FACIL)
        val aprendidas = banco.take(6).toSet()
        for (semilla in 1..20) {
            val objetivos = GeneradorPreguntas.elegirObjetivos(banco, 6, aprendidas, azar(semilla))
            assertEquals(6, objetivos.size)
            assertEquals(3, objetivos.count { it in aprendidas })
        }
    }

    @Test
    fun sin_senas_aprendidas_igual_se_puede_jugar() {
        val objetivos = GeneradorPreguntas.elegirObjetivos(BancoPalabras.conImagen(Dificultad.FACIL), 5, emptySet(), azar())
        assertEquals(5, objetivos.size)
        assertEquals(5, objetivos.toSet().size)
    }

    @Test
    fun con_pocas_aprendidas_se_completa_con_las_nuevas() {
        val banco = BancoPalabras.conImagen(Dificultad.FACIL)
        val objetivos = GeneradorPreguntas.elegirObjetivos(banco, 6, setOf(banco.first()), azar())
        assertEquals(6, objetivos.size)
        assertTrue(banco.first() in objetivos)
        assertEquals(6, objetivos.toSet().size)
    }

    @Test
    fun el_tren_trae_los_vagones_pedidos_y_un_banco_que_los_incluye() {
        for (etapa in Etapa.TODAS.filter { it.juego == Juego.TREN }) {
            val config = Configuracion.de(etapa)
            for (semilla in 1..20) {
                val plan = GeneradorPreguntas.planTren(BancoPalabras.conImagen(etapa.dificultad), config.rondas, config.extras, emptySet(), azar(semilla))
                assertEquals(config.rondas, plan.vagones.size)
                assertEquals(plan.vagones.size, plan.vagones.toSet().size)
                assertTrue(plan.banco.containsAll(plan.vagones))
                assertEquals(config.rondas + config.extras, plan.banco.size)
                assertEquals(plan.banco.size, plan.banco.toSet().size)
            }
        }
    }

    @Test
    fun las_opciones_de_la_carrera_no_se_parecen_entre_si() {
        val preguntas = (1..30).flatMap { GeneradorPreguntas.paraEtapa(Etapa(Juego.CARRERA, Dificultad.DIFICIL), emptySet(), azar(it)) }
        for (p in preguntas) {
            val otras = p.opciones.filter { it != p.objetivo }
            assertTrue(otras.none { BancoPalabras.parecidas(it, p.objetivo) })
        }
    }

    // ── Estrellas ───────────────────────────────────────────────────────────

    @Test
    fun terminar_da_minimo_una_estrella_y_acertar_todo_da_tres() {
        assertEquals(3, Puntuacion.estrellas(Juego.PAREJA, Resultado(total = 5, preguntasConFallo = 0, fallos = 0)))
        assertEquals(2, Puntuacion.estrellas(Juego.PAREJA, Resultado(total = 5, preguntasConFallo = 1, fallos = 1)))
        assertEquals(2, Puntuacion.estrellas(Juego.PAREJA, Resultado(total = 5, preguntasConFallo = 2, fallos = 4)))
        assertEquals(1, Puntuacion.estrellas(Juego.PAREJA, Resultado(total = 5, preguntasConFallo = 3, fallos = 6)))
        assertEquals(1, Puntuacion.estrellas(Juego.QUE_SENA, Resultado(total = 8, preguntasConFallo = 8, fallos = 20)))
        assertEquals(3, Puntuacion.estrellas(Juego.TREN, Resultado(total = 8, preguntasConFallo = 1, fallos = 1)))
    }

    @Test
    fun en_la_carrera_perder_da_cero_y_ganar_con_pocos_errores_da_tres() {
        assertEquals(0, Puntuacion.estrellas(Juego.CARRERA, Resultado(5, 0, 0, gano = false)))
        assertEquals(3, Puntuacion.estrellas(Juego.CARRERA, Resultado(5, 1, 1)))
        assertEquals(2, Puntuacion.estrellas(Juego.CARRERA, Resultado(5, 2, 3)))
        assertEquals(1, Puntuacion.estrellas(Juego.CARRERA, Resultado(5, 4, 7)))
    }

    @Test
    fun el_puntaje_cuenta_las_acertadas_a_la_primera() {
        assertEquals(4, Puntuacion.puntaje(Resultado(total = 5, preguntasConFallo = 1, fallos = 3)))
        assertEquals(0, Puntuacion.puntaje(Resultado(total = 5, preguntasConFallo = 9, fallos = 9)))
    }

    // ── Niveles que se abren ────────────────────────────────────────────────

    private fun estrellasDe(vararg datos: Pair<Etapa, Int>): (Etapa) -> Int {
        val mapa = datos.toMap()
        return { mapa[it] ?: 0 }
    }

    @Test
    fun al_empezar_solo_esta_abierto_el_primer_juego_facil() {
        val nada = estrellasDe()
        val abiertas = Etapa.TODAS.filter { Desbloqueo.estaAbierta(it, nada) }
        assertEquals(listOf(Etapa(Juego.PAREJA, Dificultad.FACIL)), abiertas)
    }

    @Test
    fun pasar_una_dificultad_abre_la_siguiente_del_mismo_juego() {
        val e = estrellasDe(Etapa(Juego.PAREJA, Dificultad.FACIL) to 1)
        assertTrue(Desbloqueo.estaAbierta(Etapa(Juego.PAREJA, Dificultad.MEDIO), e))
        assertFalse(Desbloqueo.estaAbierta(Etapa(Juego.PAREJA, Dificultad.DIFICIL), e))
    }

    @Test
    fun pasar_el_facil_de_un_juego_abre_el_facil_del_siguiente_juego() {
        val e = estrellasDe(Etapa(Juego.PAREJA, Dificultad.FACIL) to 2)
        assertTrue(Desbloqueo.estaAbierta(Etapa(Juego.QUE_SENA, Dificultad.FACIL), e))
        assertFalse(Desbloqueo.estaAbierta(Etapa(Juego.TREN, Dificultad.FACIL), e))
        assertFalse(Desbloqueo.estaAbierta(Etapa(Juego.QUE_SENA, Dificultad.MEDIO), e))
    }

    @Test
    fun la_carrera_perdida_no_abre_nada() {
        val e = estrellasDe(Etapa(Juego.CARRERA, Dificultad.FACIL) to 0)
        assertFalse(Desbloqueo.estaAbierta(Etapa(Juego.CARRERA, Dificultad.MEDIO), e))
    }

    @Test
    fun el_siguiente_reto_es_la_primera_etapa_sin_estrellas() {
        assertEquals(Etapa(Juego.PAREJA, Dificultad.FACIL), Desbloqueo.siguienteReto(estrellasDe()))
        val e = estrellasDe(
            Etapa(Juego.PAREJA, Dificultad.FACIL) to 3,
            Etapa(Juego.PAREJA, Dificultad.MEDIO) to 1
        )
        assertEquals(Etapa(Juego.PAREJA, Dificultad.DIFICIL), Desbloqueo.siguienteReto(e))
    }

    @Test
    fun el_siguiente_reto_siempre_esta_abierto() {
        // Se simula a un niño que va sacando 1 estrella en cada reto sugerido: nunca se le sugiere uno cerrado.
        val datos = HashMap<Etapa, Int>()
        val estrellas: (Etapa) -> Int = { datos[it] ?: 0 }
        var vueltas = 0
        while (true) {
            val reto = Desbloqueo.siguienteReto(estrellas) ?: break
            assertTrue("Reto cerrado: $reto", Desbloqueo.estaAbierta(reto, estrellas))
            datos[reto] = (datos[reto] ?: 0) + 1
            assertTrue(++vueltas < 200)
        }
        assertEquals(Desbloqueo.ESTRELLAS_POSIBLES, Desbloqueo.totalEstrellas(estrellas))
    }

    @Test
    fun la_etapa_siguiente_sigue_el_orden_del_mapa() {
        assertEquals(Etapa(Juego.PAREJA, Dificultad.MEDIO), Etapa(Juego.PAREJA, Dificultad.FACIL).siguiente())
        assertEquals(Etapa(Juego.QUE_SENA, Dificultad.FACIL), Etapa(Juego.PAREJA, Dificultad.DIFICIL).siguiente())
        assertNull(Etapa(Juego.CARRERA, Dificultad.DIFICIL).siguiente())
        assertNotNull(Etapa.de(3, 2))
        assertEquals(Etapa(Juego.TREN, Dificultad.MEDIO), Etapa.de(3, 2))
    }

    @Test
    fun la_carrera_tiene_dos_rivales_mas_lentos_en_lo_facil() {
        for (d in Dificultad.values()) {
            val c = Configuracion.de(Etapa(Juego.CARRERA, d))
            assertEquals(2, c.msRivales.size)
        }
        val facil = Configuracion.de(Etapa(Juego.CARRERA, Dificultad.FACIL)).msRivales.first()
        val dificil = Configuracion.de(Etapa(Juego.CARRERA, Dificultad.DIFICIL)).msRivales.first()
        assertTrue(facil > dificil)
    }
}
