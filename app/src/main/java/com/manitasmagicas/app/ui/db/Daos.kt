package com.manitasmagicas.app.ui.db

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface PerfilDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(perfil: PerfilEntity): Long

    @Update
    suspend fun actualizar(perfil: PerfilEntity)

    // El perfil activo es el que se usó (o se creó) más recientemente
    @Query("SELECT * FROM perfil ORDER BY ultimoUso DESC, id DESC LIMIT 1")
    fun obtenerPerfilActivo(): LiveData<PerfilEntity?>

    @Query("SELECT * FROM perfil ORDER BY ultimoUso DESC, id DESC LIMIT 1")
    suspend fun obtenerPerfilActivoSync(): PerfilEntity?

    /** Todos los perfiles del celular, empezando por el activo (para "Cambiar de usuario"). */
    @Query("SELECT * FROM perfil ORDER BY ultimoUso DESC, id DESC")
    fun listarPerfiles(): LiveData<List<PerfilEntity>>

    @Query("SELECT * FROM perfil WHERE id = :id")
    suspend fun obtener(id: Long): PerfilEntity?

    /** Vuelve activo a un perfil: desde ese momento la app muestra su nombre, personaje y avance. */
    @Query("UPDATE perfil SET ultimoUso = :ahora WHERE id = :id")
    suspend fun marcarActivo(id: Long, ahora: Long = System.currentTimeMillis())

    @Query("DELETE FROM perfil WHERE id = :id")
    suspend fun eliminar(id: Long)

    @Query("SELECT COUNT(*) FROM perfil")
    suspend fun contar(): Int
}

@Dao
interface ProgresoJuegoDao {
    @Query("SELECT * FROM progreso_juego WHERE perfilId = :perfilId")
    fun obtenerProgreso(perfilId: Long): LiveData<List<ProgresoJuegoEntity>>

    @Query("SELECT * FROM progreso_juego WHERE perfilId = :perfilId")
    suspend fun obtenerProgresoAhora(perfilId: Long): List<ProgresoJuegoEntity>

    @Query("SELECT * FROM progreso_juego WHERE perfilId = :perfilId AND juegoId = :juegoId AND dificultad = :dificultad")
    suspend fun obtener(perfilId: Long, juegoId: Int, dificultad: Int): ProgresoJuegoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(progreso: ProgresoJuegoEntity)

    /** Borra el avance de los juegos de un perfil (al eliminar ese perfil). */
    @Query("DELETE FROM progreso_juego WHERE perfilId = :perfilId")
    suspend fun borrarDePerfil(perfilId: Long)

    /** Guarda el resultado de una partida sin bajar nunca lo que ya había logrado, y cuenta la partida. */
    suspend fun registrarPartida(perfilId: Long, juegoId: Int, dificultad: Int, estrellas: Int, puntaje: Int) {
        val anterior = obtener(perfilId, juegoId, dificultad)
        guardar(
            ProgresoJuegoEntity(
                perfilId = perfilId,
                juegoId = juegoId,
                dificultad = dificultad,
                estrellas = maxOf(anterior?.estrellas ?: 0, estrellas),
                mejorPuntaje = maxOf(anterior?.mejorPuntaje ?: 0, puntaje),
                partidas = (anterior?.partidas ?: 0) + 1,
                ultimaVez = System.currentTimeMillis()
            )
        )
    }
}

@Dao
interface PalabraAprendidaDao {
    @Query("SELECT COUNT(*) FROM palabra_aprendida WHERE perfilId = :perfilId")
    fun contarPalabrasAprendidas(perfilId: Long): LiveData<Int>

    @Query("SELECT * FROM palabra_aprendida WHERE perfilId = :perfilId")
    fun obtenerTodas(perfilId: Long): LiveData<List<PalabraAprendidaEntity>>

    @Query("SELECT palabra FROM palabra_aprendida WHERE perfilId = :perfilId")
    suspend fun listarPalabras(perfilId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun registrarNueva(palabra: PalabraAprendidaEntity)

    /** Borra las señas aprendidas de un perfil (al eliminar ese perfil). */
    @Query("DELETE FROM palabra_aprendida WHERE perfilId = :perfilId")
    suspend fun borrarDePerfil(perfilId: Long)

    @Query("""
        UPDATE palabra_aprendida
        SET vecesVista = vecesVista + 1, ultimaVez = :ahora
        WHERE perfilId = :perfilId AND palabra = :palabra
    """)
    suspend fun incrementarVista(perfilId: Long, palabra: String, ahora: Long = System.currentTimeMillis())

    // Llamar a este método cada vez que el niño ve el detalle de una palabra en el Diccionario
    suspend fun marcarVista(perfilId: Long, palabra: String) {
        registrarNueva(PalabraAprendidaEntity(perfilId, palabra))
        incrementarVista(perfilId, palabra)
    }
}

@Dao
interface SenaVideoDao {

    @Query("SELECT * FROM sena_video WHERE palabra = :palabra LIMIT 1")
    suspend fun buscarPorPalabra(palabra: String): SenaVideoEntity?

    @Query("SELECT * FROM sena_video ORDER BY palabra ASC")
    fun obtenerTodas(): LiveData<List<SenaVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(sena: SenaVideoEntity)

    @Query("UPDATE sena_video SET estadoValidacion = :estado, expertoValidador = :experto, fechaValidacion = :fecha WHERE palabra = :palabra")
    suspend fun marcarValidada(palabra: String, experto: String, fecha: Long = System.currentTimeMillis(), estado: String = "validado")
}
