package com.manitasmagicas.app.ui.registro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import java.io.File
import java.io.FileOutputStream

/**
 * La foto del niño como personaje. Se guarda REDUCIDA (320 x 320, recortada al centro) en la memoria
 * privada de la app: no sale del celular ni se comparte con nadie.
 *
 * En la base de datos, el "avatar" del perfil es un emoji ("🐴") o, si eligió foto, el texto
 * "foto:nombre_del_archivo.jpg".
 */
object FotoPerfil {

    private const val PREFIJO = "foto:"
    private const val LADO = 320

    fun esFoto(avatar: String): Boolean = avatar.startsWith(PREFIJO)

    private fun archivoDe(contexto: Context, avatar: String): File =
        File(contexto.filesDir, avatar.removePrefix(PREFIJO))

    /**
     * Toma la foto que eligió el niño en la galería ([uri]), la recorta cuadrada, la reduce y la guarda.
     * Devuelve el texto para guardar en el perfil ("foto:...") o null si no se pudo leer la imagen.
     * Se debe llamar fuera del hilo principal.
     */
    fun guardar(contexto: Context, uri: Uri): String? {
        return try {
            val resolver = contexto.contentResolver

            // 1) Medir la imagen para no cargarla enorme en memoria
            val medidas = BitmapFactory.Options()
            medidas.inJustDecodeBounds = true
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, medidas) }
            if (medidas.outWidth <= 0 || medidas.outHeight <= 0) return null
            var reduccion = 1
            while (minOf(medidas.outWidth, medidas.outHeight) / (reduccion * 2) >= LADO) reduccion *= 2

            // 2) Cargarla ya reducida
            val opciones = BitmapFactory.Options()
            opciones.inSampleSize = reduccion
            val original = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opciones) } ?: return null

            // 3) Girarla si la cámara la guardó de lado
            val giro = resolver.openInputStream(uri)?.use { gradosDeGiro(it) } ?: 0

            // 4) Recortar un cuadrado del centro y llevarlo a 320 x 320
            val lado = minOf(original.width, original.height)
            val matriz = Matrix()
            matriz.postScale(LADO.toFloat() / lado, LADO.toFloat() / lado)
            if (giro != 0) matriz.postRotate(giro.toFloat())
            val recortada = Bitmap.createBitmap(
                original,
                (original.width - lado) / 2,
                (original.height - lado) / 2,
                lado,
                lado,
                matriz,
                true
            )

            val archivo = File(contexto.filesDir, "avatar_" + System.currentTimeMillis() + ".jpg")
            FileOutputStream(archivo).use { recortada.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            PREFIJO + archivo.name
        } catch (e: Exception) {
            null
        }
    }

    private fun gradosDeGiro(entrada: java.io.InputStream): Int {
        val exif = ExifInterface(entrada)
        return when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }

    /** La foto lista para mostrar en un círculo, o null si [avatar] no es una foto (o el archivo ya no existe). */
    fun cargar(contexto: Context, avatar: String): Drawable? {
        if (!esFoto(avatar)) return null
        val archivo = archivoDe(contexto, avatar)
        if (!archivo.exists()) return null
        val imagen = BitmapFactory.decodeFile(archivo.path) ?: return null
        val redonda = RoundedBitmapDrawableFactory.create(contexto.resources, imagen)
        redonda.isCircular = true
        return redonda
    }

    /** Borra el archivo de una foto que ya no se va a usar. */
    fun borrar(contexto: Context, avatar: String) {
        if (esFoto(avatar)) archivoDe(contexto, avatar).delete()
    }
}
