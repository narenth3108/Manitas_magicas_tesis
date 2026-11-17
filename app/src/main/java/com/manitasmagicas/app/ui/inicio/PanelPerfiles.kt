package com.manitasmagicas.app.ui.inicio

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.PanelPerfilesBinding
import com.manitasmagicas.app.ui.db.PerfilEntity
import com.manitasmagicas.app.ui.db.nombreCompleto
import com.manitasmagicas.app.ui.registro.FotoPerfil

/**
 * El panel pequeño que se abre al tocar el personaje en Inicio. Muestra quién está usando la app y permite:
 *  - Editar mi perfil (nombre, apellido y personaje),
 *  - Cambiar de usuario (los demás perfiles guardados en el celular, cada uno con su avance),
 *  - Crear otro usuario,
 *  - Eliminar un perfil (el activo, con «Eliminar mi perfil», o cualquiera de los demás con su 🗑️).
 * Lo que pasa al tocar cada opción lo decide InicioFragment (recibe las acciones como funciones).
 */
object PanelPerfiles {

    fun mostrar(
        contexto: Context,
        activo: PerfilEntity,
        perfiles: List<PerfilEntity>,
        alEditar: () -> Unit,
        alCambiar: (PerfilEntity) -> Unit,
        alCrear: () -> Unit,
        alEliminar: (PerfilEntity) -> Unit
    ) {
        val dialogo = BottomSheetDialog(contexto)
        val b = PanelPerfilesBinding.inflate(LayoutInflater.from(contexto))

        // Quién está usando la app
        b.panelNombre.text = activo.nombreCompleto()
        ponerAvatar(contexto, activo.avatar, b.panelAvatar, b.panelAvatarFoto)

        b.btnEditarPerfil.setOnClickListener {
            dialogo.dismiss()
            alEditar()
        }
        b.btnCrearUsuario.setOnClickListener {
            dialogo.dismiss()
            alCrear()
        }
        b.btnEliminarPerfil.setOnClickListener {
            dialogo.dismiss()
            alEliminar(activo)
        }

        // Los demás usuarios
        val otros = perfiles.filter { it.id != activo.id }
        b.tituloCambiar.visibility = if (otros.isEmpty()) View.GONE else View.VISIBLE
        for (perfil in otros) {
            val fila = filaPerfil(contexto, perfil) {
                dialogo.dismiss()
                alEliminar(perfil)
            }
            fila.setOnClickListener {
                dialogo.dismiss()
                alCambiar(perfil)
            }
            b.listaPerfiles.addView(fila)
        }

        dialogo.setContentView(b.root)
        // El fondo redondeado lo pone el propio panel (bg_panel_perfiles): el contenedor queda transparente
        dialogo.setOnShowListener {
            dialogo.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialogo.show()
    }

    /** Una fila con el personaje y el nombre completo de un usuario, y un 🗑️ para eliminarlo. */
    private fun filaPerfil(contexto: Context, perfil: PerfilEntity, alEliminar: () -> Unit): View {
        val fila = LinearLayout(contexto)
        fila.orientation = LinearLayout.HORIZONTAL
        fila.gravity = Gravity.CENTER_VERTICAL
        fila.setBackgroundResource(R.drawable.bg_fila_perfil)
        fila.isClickable = true
        fila.isFocusable = true
        val relleno = dp(contexto, 12)
        fila.setPadding(relleno, relleno, relleno, relleno)
        fila.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(contexto, 8) }

        val marco = FrameLayout(contexto)
        marco.layoutParams = LinearLayout.LayoutParams(dp(contexto, 52), dp(contexto, 52))
        val emoji = TextView(contexto)
        emoji.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        emoji.setBackgroundResource(R.drawable.bg_avatar_badge)
        emoji.gravity = Gravity.CENTER
        emoji.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        val foto = ImageView(contexto)
        foto.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        foto.scaleType = ImageView.ScaleType.CENTER_CROP
        marco.addView(emoji)
        marco.addView(foto)
        ponerAvatar(contexto, perfil.avatar, emoji, foto)

        val nombre = TextView(contexto)
        nombre.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            .apply { marginStart = dp(contexto, 14) }
        nombre.text = perfil.nombreCompleto()
        nombre.setTextColor(ContextCompat.getColor(contexto, R.color.ink))
        nombre.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        nombre.setTypeface(nombre.typeface, android.graphics.Typeface.BOLD)

        // Botón 🗑️ (redondo, a la derecha) para eliminar a este usuario
        val eliminar = TextView(contexto)
        eliminar.layoutParams = LinearLayout.LayoutParams(dp(contexto, 44), dp(contexto, 44))
        eliminar.setBackgroundResource(R.drawable.bg_circulo_blanco)
        eliminar.gravity = Gravity.CENTER
        eliminar.text = "🗑️"
        eliminar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        eliminar.contentDescription = contexto.getString(R.string.perfil_eliminar_de, perfil.nombreCompleto())
        eliminar.isClickable = true
        eliminar.isFocusable = true
        eliminar.setOnClickListener { alEliminar() }

        fila.addView(marco)
        fila.addView(nombre)
        fila.addView(eliminar)
        return fila
    }

    /** Muestra el personaje: la foto (si es una foto y todavía existe) o el emoji. */
    fun ponerAvatar(contexto: Context, avatar: String, emoji: TextView, foto: ImageView) {
        val imagen = FotoPerfil.cargar(contexto, avatar)
        if (imagen != null) {
            foto.setImageDrawable(imagen)
            foto.visibility = View.VISIBLE
            emoji.visibility = View.GONE
        } else {
            emoji.text = if (FotoPerfil.esFoto(avatar)) "🙂" else avatar
            emoji.visibility = View.VISIBLE
            foto.visibility = View.GONE
        }
    }

    private fun dp(contexto: Context, valor: Int): Int =
        (valor * contexto.resources.displayMetrics.density).toInt()
}
