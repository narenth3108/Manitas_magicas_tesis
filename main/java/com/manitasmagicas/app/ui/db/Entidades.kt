package com.manitasmagicas.app.ui.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * El perfil del niño o niña que está usando la app.
 * Por ahora manejamos un solo perfil activo (id fijo = 1),
 * pero la tabla ya queda lista para soportar varios perfiles a futuro
 * (por ejemplo, hermanos compartiendo el mismo celular).
 */
@Entity(tableName = "perfil")
data class PerfilEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val avatar: String,
    val fechaCreacion: Long = System.currentTimeMillis()
)

/**
 * Lo que lleva un perfil en cada etapa de Práctica y memoria (un juego en una dificultad).
 * Esto es lo que NO se debe perder: por eso la base de datos se actualiza con migraciones.
 *
 * juegoId y dificultad son los números de Juego.id y Dificultad.nivel (ver Niveles.kt):
 *   juegoId:    1 = Encuentra la pareja, 2 = ¿Qué seña es?, 3 = El tren, 4 = Emociones, 5 = La carrera
 *   dificultad: 1 = Fácil, 2 = Medio, 3 = Difícil
 *
 * estrellas y mejorPuntaje guardan siempre lo MEJOR que ha logrado (jugar peor no los baja).
 */
@Entity(tableName = "progreso_juego", primaryKeys = ["perfilId", "juegoId", "dificultad"])
data class ProgresoJuegoEntity(
    val perfilId: Long,
    val juegoId: Int,
    val dificultad: Int,
    val estrellas: Int = 0,
    val mejorPuntaje: Int = 0,
    val partidas: Int = 0,
    val ultimaVez: Long = System.currentTimeMillis()
)

/**
 * Registro de qué palabras del diccionario ya ha visto/aprendido un perfil.
 * palabra guarda el texto exacto tal como aparece en el diccionario (ej. "Perro").
 */
@Entity(tableName = "palabra_aprendida", primaryKeys = ["perfilId", "palabra"])
data class PalabraAprendidaEntity(
    val perfilId: Long,
    val palabra: String,
    val vecesVista: Int = 1,
    val ultimaVez: Long = System.currentTimeMillis()
)

/**
 * Conecta cada palabra del diccionario con el VIDEO de su seña en LSC, y guarda la
 * trazabilidad de validación que exige el proyecto (señas revisadas por una experta).
 *
 * archivoVideo = nombre del archivo dentro de res/raw, SIN extensión.
 *   Ej.: el archivo res/raw/sena_hola.mp4 se registra como "sena_hola".
 *   (Android solo permite minúsculas, números y guion bajo en res/raw)
 *
 * estadoValidacion usa 3 valores:
 *   "prueba_tecnica" -> video de relleno, NO es una seña real todavía
 *   "pendiente"      -> ya se grabó, está esperando revisión de la experta
 *   "validado"       -> la experta lo revisó y aprobó
 */
@Entity(tableName = "sena_video")
data class SenaVideoEntity(
    @PrimaryKey val palabra: String,
    val archivoVideo: String,
    val estadoValidacion: String = "pendiente",
    val expertoValidador: String? = null,
    val fechaValidacion: Long? = null,
    val notas: String? = null
)
