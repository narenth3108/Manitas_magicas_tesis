import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
}

android {
    namespace = "com.manitasmagicas.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.manitasmagicas.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        viewBinding = true
    }

}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.fragment:fragment-ktx:1.8.1")
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.7")
    implementation("androidx.navigation:navigation-ui-ktx:2.7.7")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")

    // Room (base de datos local)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")

    // Seña a texto: cámara (CameraX) + detección de la mano (MediaPipe) + clasificador (TensorFlow Lite)
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mediapipe:tasks-vision:0.10.29")
    implementation("org.tensorflow:tensorflow-lite:2.16.1")

    // Pruebas que corren en el computador (sin celular)
    testImplementation("junit:junit:4.13.2")
}

// ─────────────────────────────────────────────────────────────────────────────
// Modelo de MediaPipe para detectar la mano (hand_landmarker.task, ~8 MB).
// Lo descarga Gradle solo, una vez, y lo deja en app/src/main/assets/gesto/.
// Si no hay internet al compilar, NO falla la compilación: la app avisará que falta
// el archivo (ver README, sección "Seña a texto").
// ─────────────────────────────────────────────────────────────────────────────
val urlModeloManos =
    "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task"
val archivoModeloManos = layout.projectDirectory.file("src/main/assets/gesto/hand_landmarker.task").asFile

val descargarModeloManos by tasks.registering {
    group = "manitas"
    description = "Descarga hand_landmarker.task (MediaPipe) si todavía no está en assets/gesto"
    doLast {
        if (archivoModeloManos.exists() && archivoModeloManos.length() > 1_000_000L) {
            return@doLast
        }
        val temporal = File(archivoModeloManos.parentFile, "hand_landmarker.task.part")
        try {
            archivoModeloManos.parentFile.mkdirs()
            val conexion = URL(urlModeloManos).openConnection()
            conexion.connectTimeout = 20_000
            conexion.readTimeout = 60_000
            conexion.getInputStream().use { entrada ->
                temporal.outputStream().use { salida -> entrada.copyTo(salida) }
            }
            if (temporal.length() < 1_000_000L) error("el archivo descargado es demasiado pequeño")
            if (archivoModeloManos.exists()) archivoModeloManos.delete()
            temporal.renameTo(archivoModeloManos)
            logger.lifecycle("hand_landmarker.task descargado (${archivoModeloManos.length() / 1024} KB)")
        } catch (e: Exception) {
            temporal.delete()
            logger.warn(
                "⚠ No se pudo descargar hand_landmarker.task (${e.message}). " +
                    "Descárgalo a mano de $urlModeloManos y guárdalo en " +
                    "app/src/main/assets/gesto/hand_landmarker.task"
            )
        }
    }
}

tasks.named("preBuild") { dependsOn(descargarModeloManos) }
