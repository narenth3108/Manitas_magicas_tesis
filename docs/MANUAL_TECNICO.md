<div align="center">
<img src="img/logo.png" width="90" alt="Logo"/>

# Manual técnico — Manitas Mágicas

*Guía para compilar, entender y ampliar el proyecto*

</div>

---

## Contenido

1. [Requisitos](#1-requisitos)
2. [Abrir y ejecutar el proyecto](#2-abrir-y-ejecutar-el-proyecto)
3. [Generar el instalador (APK)](#3-generar-el-instalador-apk)
4. [Arquitectura](#4-arquitectura)
5. [Organización del código](#5-organización-del-código)
6. [Base de datos](#6-base-de-datos)
7. [Agregar o cambiar una seña](#7-agregar-o-cambiar-una-seña)
8. [Módulo voz → seña](#8-módulo-voz--seña)
9. [Módulo seña → texto](#9-módulo-seña--texto)
10. [Pruebas unitarias](#10-pruebas-unitarias)
11. [Problemas conocidos](#11-problemas-conocidos)

---

## 1. Requisitos

| Herramienta | Versión |
|---|---|
| Android Studio | Reciente, compatible con Android Gradle Plugin 8.13 |
| JDK | 17 (el que trae Android Studio) |
| Gradle | 8.13 (definido en `gradle/wrapper/gradle-wrapper.properties`) |
| Android SDK | compileSdk 34 · targetSdk 34 · minSdk 24 (Android 7.0) |
| Kotlin | 1.9.24 (JVM 1.8) |
| Python (solo para entrenar el modelo) | 3.10 o superior, con `tensorflow>=2.16` y `numpy>=1.26` |

**Dependencias principales** (`app/build.gradle.kts`): AndroidX Navigation 2.7.7, Room 2.6.1, Lifecycle 2.8.4, Material Components 1.12.0, CameraX 1.3.4, MediaPipe Tasks Vision 0.10.29, TensorFlow Lite 2.16.1 y JUnit 4.13.2.

---

## 2. Abrir y ejecutar el proyecto

1. Clona el repositorio:
   ```bash
   git clone https://github.com/narenth3108/Manitas_magicas_tesis.git
   ```
2. Abre **Android Studio → File → Open** y elige la carpeta del repositorio (la que contiene `settings.gradle.kts`).
3. El proyecto no incluye los scripts `gradlew` / `gradlew.bat`. Si Android Studio lo menciona:
   - acepta la opción de crear el *Gradle wrapper*, o
   - ve a **Settings → Build, Execution, Deployment → Build Tools → Gradle** y elige usar el Gradle de Android Studio.
4. Toca **Sync Now**. La primera sincronización descarga las librerías y puede tardar varios minutos.
5. En la primera compilación, la tarea `descargarModeloManos` descarga el modelo de MediaPipe (`hand_landmarker.task`, ~8 MB) en `app/src/main/assets/gesto/`. Si no hay internet, la compilación no falla, pero la pantalla de la cámara avisará que falta el modelo. En ese caso, descárgalo a mano de
   `https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task`
   y guárdalo en esa carpeta.
6. Conecta un celular con la **depuración USB** activada (o abre un emulador) y toca **▶ Run**.

> Para probar la **voz** y la **cámara** usa un celular real: en el emulador el micrófono y la cámara no sirven para estas pruebas. La aplicación se probó en un **Motorola moto g84 5G con Android 15**.

---

## 3. Generar el instalador (APK)

1. En Android Studio: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
2. Al terminar, toca **locate**. El archivo queda en `app/build/outputs/apk/debug/app-debug.apk`.
3. Para compartirlo, cámbiale el nombre a `ManitasMagicas.apk`. En GitHub puedes publicarlo en **Releases → Draft a new release**, adjuntando el APK.

---

## 4. Arquitectura

<p align="center"><img src="img/diagramas/arquitectura.png" width="700" alt="Arquitectura"/></p>

- **Presentación:** una sola actividad (`MainActivity`) con 12 pantallas (fragmentos) manejadas por el *Navigation Component* y *ViewBinding*. La barra inferior es una vista propia; al cambiar de pestaña siempre se vuelve a Inicio antes de navegar, para no acumular historial.
- **Lógica:** clases que no dependen de la pantalla y por eso se prueban sin celular (`SesionViewModel`, `DiccionarioData`, `VideosSenas`, `Niveles`, `BuscadorPalabras`, `CaracteristicasMano`, `SuavizadoPredicciones`).
- **Datos:** Room/SQLite, los 171 videos en `res/raw` y los modelos de IA en `assets/gesto`. Todo está en el celular; la app no pide permiso de internet.

**Mapa de navegación**

<p align="center"><img src="img/diagramas/navegacion.png" width="700" alt="Navegación"/></p>

**Flujos de traducción**

<p align="center"><img src="img/diagramas/flujos.png" width="700" alt="Flujos de traducción"/></p>

---

## 5. Organización del código

Paquete base: `app/src/main/java/com/manitasmagicas/app/`

| Paquete | Archivos principales | Responsabilidad |
|---|---|---|
| `MainActivity.kt` | — | Actividad única y barra inferior. |
| `ui/bienvenida` | `BienvenidaFragment` | Bienvenida con botón de información. |
| `ui/registro` | `RegistroWhoFragment`, `RegistroNombreFragment`, `RegistroAvatarFragment`, `FotoPerfil`, `RegistroViewModel` | Registro en tres pasos; la foto se reduce a 320 × 320 y se guarda en la carpeta privada de la app. |
| `ui/inicio` | `InicioFragment`, `MotivacionSenas` | Saludo, avatar, tarjeta de señas aprendidas y metas. |
| `ui/diccionario` | `DiccionarioData`, `VideosSenas`, fragmentos de temas, palabras y detalle | 20 temas, 133 palabras más números, vocales y abecedario; relación palabra → video. |
| `ui/practica` | `PracticaFragment`, `MapaJuegos`, `JuegoFragment`, `JuegoUi`, `Niveles`, `Partida*` | Mapa y cinco juegos; `Niveles.kt` contiene las reglas. |
| `ui/voz` | `VozFragment`, `BuscadorPalabras`, `ResultadoVozAdapter` | Reconocimiento de voz y búsqueda de palabras. |
| `ui/gesto` | `GestoFragment`, `DetectorManos`, `CaracteristicasMano`, `ClasificadorSenas`, `SuavizadoPredicciones`, `SkeletonOverlayView`, `RecolectorMuestras` | Cámara, MediaPipe, clasificador, estabilización y modo de recolección. |
| `ui/sesion` | `SesionViewModel` | Acceso único a la base de datos desde las pantallas. |
| `ui/db` | `AppDatabase`, `Entidades`, `Daos` | Base de datos Room. |

---

## 6. Base de datos

<p align="center"><img src="img/diagramas/modelo_datos.png" width="620" alt="Modelo de datos"/></p>

| Tabla | Para qué sirve |
|---|---|
| `perfil` | Nombre del niño, avatar (personaje o ruta de la foto) y fecha de creación. |
| `palabra_aprendida` | Cada palabra abierta en el diccionario: veces vista y última vez. Alimenta el contador de Inicio. |
| `progreso_juego` | Por juego (1–5) y dificultad (1–3): mejores estrellas, mejor puntaje, partidas y última vez. Siempre se guarda el mejor resultado. |
| `sena_video` | Archivo de cada video y su validación: estado (`prueba_tecnica`, `pendiente`, `validado`), quién validó, fecha y notas. Los 171 videos están como `validado`. |

La base de datos está en la **versión 4**. La migración `MIGRACION_3_4` (en `AppDatabase.kt`) agregó `progreso_juego` sin borrar los datos.

> ⚠️ **Regla:** si cambias una tabla, sube la `version` y escribe su `Migration`. No uses `fallbackToDestructiveMigration()`, porque borra el perfil y el avance del niño.

---

## 7. Agregar o cambiar una seña

1. **Graba** la seña con la cámara fija, de frente y de la cintura hacia arriba, con buena luz, fondo liso y el señante centrado.
2. **Convierte el video a MP4** cuadrado de 480 × 480, 30 cuadros por segundo, H.264 y sin audio:
   ```bash
   ffmpeg -i original.MOV -vf "crop=1080:1080:420:0,fps=30,scale=480:480:in_range=full:in_color_matrix=bt601:out_range=tv:out_color_matrix=bt709,format=yuv420p" -c:v libx264 -profile:v baseline -level 3.1 -preset slow -crf 26 -an -movflags +faststart sena_hola.mp4
   ```
3. **Nómbralo en minúsculas, sin tildes ni espacios** (Android lo exige), por ejemplo `sena_buenos_dias.mp4`, y cópialo en `app/src/main/res/raw/`.
4. **Agrega la palabra a un tema** en `ui/diccionario/DiccionarioData.kt` (y su ícono, si es nueva).
5. **Relaciona la palabra con el video** en `ui/diccionario/VideosSenas.kt`:
   ```kotlin
   "Buenos días" to "sena_buenos_dias",
   ```
6. Al abrirse, la app registra cada video de `VideosSenas.kt` en la tabla `sena_video` como `validado`, con el nombre de la experta (Ixchel Natali Ulcue Cardona) y la fecha de validación (22 de julio de 2026), constantes `EXPERTA` y `FECHA_VALIDACION` de `AppDatabase.kt`. Si agregas una seña nueva que la experta todavía no ha revisado, ajusta esas constantes o el estado en `registrarVideos`. Una fila `validado` nunca se sobrescribe.
7. Ejecuta las pruebas: `DiccionarioTest` avisa si alguna palabra quedó sin video o si sobra un video.
8. Si la palabra se dice distinto en voz alta, agrégala a la tabla `COMO_SE_DICE` de `BuscadorPalabras.kt` (por ejemplo, `"doctor" to "Médico"`).

---

## 8. Módulo voz → seña

- Usa `SpeechRecognizer` de Android en **español de Colombia** (`es-CO`) y pide hasta 5 transcripciones.
- `BuscadorPalabras` normaliza el texto (minúsculas, sin tildes ni signos), convierte los números dichos en cifras (pero «uno» y «una» solo cuentan como el número 1 si se dicen solas, porque dentro de una frase son artículos), aplica las equivalencias infantiles (`COMO_SE_DICE`) y busca primero las expresiones más largas, por ejemplo «no entiendo» antes que «no».
- Si hay una sola palabra, su video se repite. Si hay varias, se reproducen en secuencia y cada una tiene su ficha.
- El reconocedor de Android normalmente necesita internet, salvo que el celular tenga descargado el paquete de voz en español.

---

## 9. Módulo seña → texto

**Cadena de procesamiento:** CameraX → MediaPipe Hand Landmarker (21 puntos, una mano, confianza 0,5, modo de transmisión en vivo) → `CaracteristicasMano` (63 números: se resta la muñeca y se divide por la distancia muñeca–base del dedo medio) → `ClasificadorSenas` (perceptrón multicapa 63 → 128 → 64 → N en TensorFlow Lite) → `SuavizadoPredicciones` (suavizado exponencial α = 0,45, umbral 0,75 y 1 s de espera) → texto.

**Modelo incluido:** es una **prueba técnica** que cuenta los dedos levantados (0 a 5). Se entrenó con 36 000 manos sintéticas y obtuvo 99,7 % de precisión en 6 000 de validación. Ese número solo confirma que la cadena funciona; no mide el desempeño con señas reales.

**Modo de recolección de muestras (para entrenar con señas reales):**
1. En la pantalla de la cámara, **mantén presionado el título «Seña a texto 📷»** hasta que aparezca el panel 🔬.
2. Escribe el nombre de la seña (por ejemplo `hola`, `A` o `5`), toca **Grabar** y haz la seña moviendo un poco la mano y el ángulo. Se guardan 100 muestras, una cada 100 ms.
3. Graba al menos 3 tomas por seña, idealmente con varias personas.
4. **Enviar CSV** comparte el archivo. Solo contiene números de los puntos de la mano, nunca fotos ni video.

**Entrenamiento:** sigue las instrucciones de [`entrenamiento_gesto/README.md`](../entrenamiento_gesto/README.md):

```bash
cd entrenamiento_gesto
pip install -r requirements.txt
python entrenar_clasificador.py --muestras muestras/                      # entrenar con señas reales
python entrenar_clasificador.py --muestras muestras/ --validado-por "Nombre de la experta"
```

El script deja `sena_clasificador.tflite`, `etiquetas.txt` y `modelo_info.json` en `app/src/main/assets/gesto/`. Solo hay que volver a compilar la app; no se toca código.

> El clasificador mira **una sola imagen**: sirve para letras, números y señas sin movimiento. Las señas con movimiento necesitan un modelo de secuencias (por ejemplo, LSTM), que se plantea como trabajo futuro.

---

## 10. Pruebas unitarias

En Android Studio: clic derecho en `app/src/test` → **Run Tests**. No necesitan celular.

| Clase | N.º | Qué verifica |
|---|:-:|---|
| `CaracteristicasManoTest` | 7 | Que las 63 características sean iguales en Kotlin y en Python. |
| `SuavizadoPrediccionesTest` | 7 | Que una seña solo se escriba cuando está estable y que no se repita. |
| `DiccionarioTest` | 9 | 20 temas y 133 palabras sin repetir, con ícono y video, y nombres de archivo válidos. |
| `BuscadorPalabrasTest` | 9 | Que frases de ejemplo encuentren las palabras correctas. |
| `JuegosTest` | 26 | Preguntas, estrellas y desbloqueos de los cinco juegos. |
| `MotivacionSenasTest` | 8 | Mensajes y metas de la tarjeta de Inicio. |
| **Total** | **66** | |

---

## 11. Problemas conocidos

| Problema | Detalle |
|---|---|
| Aviso de páginas de 16 KB | Android Studio puede avisar *«APK is not compatible with 16 KB devices»* por las librerías nativas. No afecta a celulares actuales de 4 KB; para publicar en Google Play habrá que migrar TensorFlow Lite a LiteRT. |
| `libmediapipe_tasks_vision_jni.so not found` | Ocurría con MediaPipe 0.10.14 en emuladores x86; se resolvió con la versión 0.10.29. |

---

<div align="center"><sub>Manitas Mágicas · Trabajo de grado · Universidad Santo Tomás · 2026</sub></div>
