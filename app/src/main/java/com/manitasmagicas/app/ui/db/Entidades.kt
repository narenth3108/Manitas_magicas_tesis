package com.manitasmagicas.app.ui.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Un niño o niña que usa la app. En un mismo celular puede haber varios perfiles (por ejemplo,
 * hermanos): cada uno guarda su nombre, apellido, personaje y su propio avance.
 *
 * El perfil ACTIVO es el que tiene el [ultimoUso] más reciente: al crear un perfil o al
 * "cambiar de usuario" se actualiza ese campo, y toda la app pasa a mostrar a ese niño.
 *
 * apellido y ultimoUso llegaron en la versión 5 de la base de datos (ver MIGRACION_4_5): por eso
 * tienen defaultValue, que debe coincidir con el DEFAULT del SQL de la migración.
 */
@Entity(tableName = "perfil")
data class PerfilEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    @ColumnInfo(defaultValue = "") val apellido: String = "",
    val avatar: String,
    val fechaCreacion: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val ultimoUso: Long = System.currentTimeMillis()
)

/** "Sofía Pérez" (o solo "Sofía" si no tiene apellido). */
fun PerfilEntity.nombreCompleto(): String =
    listOf(nombre, apellido).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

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
