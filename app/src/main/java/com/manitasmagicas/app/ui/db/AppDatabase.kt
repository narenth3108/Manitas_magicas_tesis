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
    version = 5,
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
                    .addMigrations(MIGRACION_3_4, MIGRACION_4_5)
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

        /**
         * 4 -> 5: el perfil gana el apellido y la fecha de último uso (para tener varios usuarios y
         * saber cuál está activo). No se pierde nada: el perfil que estaba activo (el más reciente)
         * sigue siéndolo, porque su ultimoUso queda igual a su fecha de creación.
         * OJO: los DEFAULT deben coincidir con los defaultValue de PerfilEntity.
         */
        private val MIGRACION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `perfil` ADD COLUMN `apellido` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `perfil` ADD COLUMN `ultimoUso` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `perfil` SET `ultimoUso` = `fechaCreacion`")
            }
        }

        private const val NOTA_VIDEO =
            "Video de autoría propia, señas realizadas por Alejandro Orjuela Zamudio. " +
                "Validado por la experta el 22 de julio de 2026."

        /** Experta que revisó y aprobó los 171 videos de las señas. */
        private const val EXPERTA = "Ixchel Natali Ulcue Cardona"

        /** 22 de julio de 2026, 00:00 hora de Colombia (UTC-5), en milisegundos. */
        private const val FECHA_VALIDACION = 1_784_696_400_000L

        /**
         * Registra en la tabla sena_video los videos de VideosSenas (palabra -> archivo en res/raw).
         *
         *  - Los 171 videos ya fueron validados por la experta (22 de julio de 2026), así que se
         *    registran como "validado", con su nombre y la fecha.
         *  - INSERT OR IGNORE: si la palabra ya tiene fila, no se duplica.
         *  - UPDATE: si la fila ya existía y NO estaba validada (instalaciones anteriores, donde
         *    quedó "pendiente"), se actualiza al archivo vigente y se marca como validada.
         *  - Una fila "validado" nunca se toca.
         */
        private fun registrarVideos(db: SupportSQLiteDatabase) {
            db.beginTransaction()
            try {
                for ((palabra, archivo) in VideosSenas.ARCHIVOS) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO sena_video " +
                            "(palabra, archivoVideo, estadoValidacion, expertoValidador, fechaValidacion, notas) " +
                            "VALUES (?, ?, 'validado', ?, ?, ?)",
                        arrayOf<Any>(palabra, archivo, EXPERTA, FECHA_VALIDACION, NOTA_VIDEO)
                    )
                    db.execSQL(
                        "UPDATE sena_video SET archivoVideo = ?, estadoValidacion = 'validado', " +
                            "expertoValidador = ?, fechaValidacion = ?, notas = ? " +
                            "WHERE palabra = ? AND estadoValidacion != 'validado'",
                        arrayOf<Any>(archivo, EXPERTA, FECHA_VALIDACION, NOTA_VIDEO, palabra)
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
