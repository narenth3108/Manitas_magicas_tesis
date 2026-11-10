package com.manitasmagicas.app.ui.registro

import androidx.lifecycle.ViewModel

/**
 * Guarda temporalmente lo que el niño va escribiendo/eligiendo mientras
 * pasa por las 3 pantallas de registro (nombre -> avatar).
 * Se comparte entre esos Fragments con `by activityViewModels()`.
 */
class RegistroViewModel : ViewModel() {
    var nombre: String = ""

    /** El personaje elegido: un emoji ("🐴") o una foto ("foto:avatar_123.jpg"). */
    var avatarSeleccionado: String? = null

    /** La foto que el niño ya subió en esta pantalla (para no perderla si prueba con otro personaje). */
    var fotoPendiente: String? = null
}
