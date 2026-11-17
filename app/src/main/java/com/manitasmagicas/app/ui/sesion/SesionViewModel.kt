package com.manitasmagicas.app.ui.sesion

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.switchMap
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.manitasmagicas.app.ui.db.AppDatabase
import com.manitasmagicas.app.ui.db.PerfilEntity
import com.manitasmagicas.app.ui.db.ProgresoJuegoEntity
import com.manitasmagicas.app.ui.registro.FotoPerfil
import kotlinx.coroutines.launch

/**
 * ViewModel compartido entre todos los Fragments (se obtiene con `by activityViewModels()`).
 * Es el punto único de contacto con la base de datos para todo lo relacionado
 * con el perfil del niño o niña que está usando la app en este momento.
 */
class SesionViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.obtener(application)

    val perfilActivo: LiveData<PerfilEntity?> = db.perfilDao().obtenerPerfilActivo()

    /** Todos los perfiles guardados en el celular (el activo primero). */
    val perfiles: LiveData<List<PerfilEntity>> = db.perfilDao().listarPerfiles()

    val palabrasAprendidas: LiveData<Int> = perfilActivo.switchMap { perfil ->
        if (perfil != null) db.palabraAprendidaDao().contarPalabrasAprendidas(perfil.id)
        else androidx.lifecycle.MutableLiveData(0)
    }

    /** Lo que lleva el perfil activo en cada etapa de los juegos — Práctica e Inicio observan esto. */
    val progresoJuegos: LiveData<List<ProgresoJuegoEntity>> = perfilActivo.switchMap { perfil ->
        if (perfil != null) db.progresoJuegoDao().obtenerProgreso(perfil.id)
        else androidx.lifecycle.MutableLiveData(emptyList())
    }

    /** Crea un perfil nuevo con lo elegido en el registro; queda como el perfil activo. */
    fun crearPerfil(nombre: String, apellido: String, avatar: String) {
        viewModelScope.launch {
            db.perfilDao().guardar(PerfilEntity(nombre = nombre, apellido = apellido, avatar = avatar))
        }
    }

    /** Cambia el nombre, el apellido o el personaje de un perfil, sin tocar su avance. */
    fun editarPerfil(id: Long, nombre: String, apellido: String, avatar: String) {
        viewModelScope.launch {
            val perfil = db.perfilDao().obtener(id) ?: return@launch
            db.perfilDao().actualizar(
                perfil.copy(nombre = nombre, apellido = apellido, avatar = avatar, ultimoUso = System.currentTimeMillis())
            )
        }
    }

    /** "Cambiar de usuario": desde ahora la app muestra el nombre, el personaje y el avance de ese perfil. */
    fun cambiarPerfil(id: Long) {
        viewModelScope.launch { db.perfilDao().marcarActivo(id) }
    }

    /**
     * Elimina un perfil con todo su avance (señas aprendidas y estrellas) y su foto, si tenía.
     * Si era el activo, la app pasa sola al usado más recientemente. [alTerminar] recibe cuántos
     * perfiles quedan (0 = hay que volver a la bienvenida para registrar a alguien).
     */
    fun eliminarPerfil(perfil: PerfilEntity, alTerminar: (quedan: Int) -> Unit) {
        viewModelScope.launch {
            db.withTransaction {
                db.palabraAprendidaDao().borrarDePerfil(perfil.id)
                db.progresoJuegoDao().borrarDePerfil(perfil.id)
                db.perfilDao().eliminar(perfil.id)
            }
            FotoPerfil.borrar(getApplication<Application>(), perfil.avatar)
            alTerminar(db.perfilDao().contar())
        }
    }

    /** Se llama cada vez que el niño abre el detalle de una palabra en el Diccionario. */
    fun marcarPalabraVista(palabra: String) {
        viewModelScope.launch {
            val perfil = perfilActivo.value ?: db.perfilDao().obtenerPerfilActivoSync()
            perfil?.let { db.palabraAprendidaDao().marcarVista(it.id, palabra) }
        }
    }

    /**
     * Guarda cómo le fue al niño en una etapa de los juegos. Las estrellas y el puntaje solo suben
     * (jugar peor no le quita lo que ya ganó) y se cuenta la partida.
     */
    fun guardarResultado(juegoId: Int, dificultad: Int, estrellas: Int, puntaje: Int) {
        viewModelScope.launch {
            val perfil = perfilActivo.value ?: db.perfilDao().obtenerPerfilActivoSync() ?: return@launch
            db.progresoJuegoDao().registrarPartida(perfil.id, juegoId, dificultad, estrellas, puntaje)
        }
    }

    /** Lo que lleva el perfil activo en los juegos, leído una sola vez (para empezar una partida). */
    suspend fun progresoJuegosAhora(): List<ProgresoJuegoEntity> {
        val perfil = perfilActivo.value ?: db.perfilDao().obtenerPerfilActivoSync() ?: return emptyList()
        return db.progresoJuegoDao().obtenerProgresoAhora(perfil.id)
    }

    /** Las señas que el niño ya aprendió (las que vio en el Diccionario o acertó en un juego). */
    suspend fun palabrasAprendidasAhora(): Set<String> {
        val perfil = perfilActivo.value ?: db.perfilDao().obtenerPerfilActivoSync() ?: return emptySet()
        return db.palabraAprendidaDao().listarPalabras(perfil.id).toSet()
    }

    /**
     * Busca si una palabra ya tiene un video de seña registrado.
     * Devuelve null si esa palabra todavía no tiene video (la mayoría, por ahora).
     */
    suspend fun buscarSenaVideo(palabra: String): com.manitasmagicas.app.ui.db.SenaVideoEntity? {
        return db.senaVideoDao().buscarPorPalabra(palabra)
    }
}
