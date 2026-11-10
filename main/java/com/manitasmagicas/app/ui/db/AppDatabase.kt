package com.manitasmagicas.app.ui.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.manitasmagicas.app.ui.diccionario.VideosSenas

@Database(
    entities = [
        PerfilEntity::class,
        ProgresoJuegoEntity::class,
        PalabraAprendidaEntity::class,
        SenaVideoEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun perfilDao(): PerfilDao
    abstract fun progresoJuegoDao(): ProgresoJuegoDao
    abstract fun palabraAprendidaDao(): PalabraAprendidaDao
    abstract fun senaVideoDao(): SenaVideoDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun obtener(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instancia = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "manitas_magicas.db"
                )
                    // IMPORTANTE: desde la versión 4 el avance del niño (perfil, señas aprendidas, estrellas)
                    // NO se borra al actualizar la app. Cada vez que cambies las tablas hay que:
                    //   1) subir "version" arriba, y 2) escribir una Migration y agregarla aquí.
                    // Solo las versiones 1 y 2 (anteriores a los juegos) se reinician por completo.
                    .addMigrations(MIGRACION_3_4)
                    .fallbackToDestructiveMigrationFrom(1, 2)
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            registrarVideos(db)
                        }
                    })
                    .build()
                INSTANCE = instancia
                instancia
            }
        }

        /**
         * 3 -> 4: nace la tabla del avance de los juegos (progreso_juego).
         * No toca nada de lo que ya había (perfil, palabras aprendidas, videos).
         * La tabla vieja progreso_nivel (de la primera versión de Práctica) queda sin usar.
         * OJO: el SQL debe coincidir con ProgresoJuegoEntity (sin DEFAULT), si no Room lo rechaza.
         */
        private val MIGRACION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `progreso_juego` (" +
                        "`perfilId` INTEGER NOT NULL, " +
                        "`juegoId` INTEGER NOT NULL, " +
                        "`dificultad` INTEGER NOT NULL, " +
                        "`estrellas` INTEGER NOT NULL, " +
                        "`mejorPuntaje` INTEGER NOT NULL, " +
                        "`partidas` INTEGER NOT NULL, " +
                        "`ultimaVez` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`perfilId`, `juegoId`, `dificultad`))"
                )
            }
        }

        private const val NOTA_VIDEO =
            "Video grabado por el equipo. Pendiente de revisión de la experta en LSC: " +
                "cuando ella lo apruebe, cambiar estadoValidacion a 'validado'."

        /**
         * Registra en la tabla sena_video los videos de VideosSenas (palabra -> archivo en res/raw).
         *
         *  - INSERT OR IGNORE: si la palabra ya tiene fila, no se duplica.
         *  - UPDATE: si la fila ya existía y NO está validada, se actualiza al archivo vigente
         *    (así se corrige el video de relleno que traía "Hola" en versiones anteriores).
         *  - Una fila "validado" nunca se toca: la experta ya la aprobó.
         */
        private fun registrarVideos(db: SupportSQLiteDatabase) {
            db.beginTransaction()
            try {
                for ((palabra, archivo) in VideosSenas.ARCHIVOS) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO sena_video (palabra, archivoVideo, estadoValidacion, notas) VALUES (?, ?, 'pendiente', ?)",
                        arrayOf<Any>(palabra, archivo, NOTA_VIDEO)
                    )
                    db.execSQL(
                        "UPDATE sena_video SET archivoVideo = ?, " +
                            "estadoValidacion = CASE WHEN estadoValidacion = 'prueba_tecnica' THEN 'pendiente' ELSE estadoValidacion END " +
                            "WHERE palabra = ? AND estadoValidacion != 'validado'",
                        arrayOf<Any>(archivo, palabra)
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
