package com.manitasmagicas.app.ui.registro

import androidx.lifecycle.ViewModel
import com.manitasmagicas.app.ui.db.PerfilEntity

/**
 * Guarda temporalmente lo que el niño va escribiendo/eligiendo mientras pasa por las pantallas
 * de registro (nombre y apellido -> personaje). Se comparte entre esos Fragments con `by activityViewModels()`.
 *
 * Las mismas pantallas sirven para crear un usuario nuevo y para EDITAR un perfil (desde el panel que se
 * abre al tocar el personaje en Inicio): en ese caso [editandoId] tiene el id del perfil.
 */
class RegistroViewModel : ViewModel() {
    var nombre: String = ""
    var apellido: String = ""

    /** El personaje elegido: un emoji ("🐴") o una foto ("foto:avatar_123.jpg"). */
    var avatarSeleccionado: String? = null

    /** La foto que el niño ya subió en esta pantalla (para no perderla si prueba con otro personaje). */
    var fotoPendiente: String? = null

    /** Si se está editando un perfil: su id (null = se está creando un usuario nuevo). */
    var editandoId: Long? = null

    /** Al editar: la foto que ya tenía el perfil (solo se borra si al guardar elige otro personaje). */
    var fotoOriginal: String? = null

    val editando: Boolean get() = editandoId != null

    /** Empieza un registro nuevo desde cero ("Crear otro usuario"). */
    fun reiniciar() {
        nombre = ""
        apellido = ""
        avatarSeleccionado = null
        fotoPendiente = null
        editandoId = null
        fotoOriginal = null
    }

    /** Llena las pantallas con los datos del perfil que se va a editar. */
    fun prepararEdicion(perfil: PerfilEntity) {
        reiniciar()
        editandoId = perfil.id
        nombre = perfil.nombre
        apellido = perfil.apellido
        avatarSeleccionado = perfil.avatar
        if (FotoPerfil.esFoto(perfil.avatar)) {
            fotoOriginal = perfil.avatar
            fotoPendiente = perfil.avatar
        }
    }
}
