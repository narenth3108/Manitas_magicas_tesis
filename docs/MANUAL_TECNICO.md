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
| Python (solo para entrenar los modelos) | 3.10 o superior, con `tensorflow>=2.16`, `tf_keras` (para exportar el modelo de señas), `mediapipe>=0.10.29`, `opencv-python` y `numpy>=1.26` |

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
- **Lógica:** clases que no dependen de la pantalla y por eso se prueban sin celular (`SesionViewModel`, `DiccionarioData`, `VideosSenas`, `Niveles`, `BuscadorPalabras`, `CaracteristicasMano`, `CaracteristicasSecuencia`, `SegmentadorSenas`, `DecisionSena`, `SenasParecidas`).
- **Datos:** Room/SQLite, los 170 videos en `res/raw` y los modelos de IA en `assets/gesto`. Todo está en el celular; la app no pide permiso de internet.
- **Tema claro y oscuro:** el tema `Theme.ManitasMagicas` hereda de `DayNight`, así que sigue el tema del celular. Los colores claros están en `res/values/colors.xml` y los oscuros en `res/values-night/colors.xml` (mismos nombres: `bg`, `card`, `ink`, `ink_soft`, los fondos `*_bg` y los tonos `*_dark`). Para que una pantalla nueva funcione en los dos temas, usa siempre `@color/...` y no colores escritos a mano.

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
| `ui/bienvenida` | `BienvenidaFragment` | Bienvenida con botón de información. Si ya hay un perfil guardado, salta directo a Inicio (acción `action_bienvenida_to_inicio`), así el registro solo se hace la primera vez. |
| `ui/registro` | `RegistroWhoFragment`, `RegistroNombreFragment`, `RegistroAvatarFragment`, `FotoPerfil`, `RegistroViewModel` | Registro en tres pasos (nombre y apellido, personaje o foto). Las mismas pantallas sirven para editar el perfil (`RegistroViewModel.editandoId`). La foto se reduce a 320 × 320 y se guarda en la carpeta privada de la app. |
| `ui/inicio` | `InicioFragment`, `MotivacionSenas`, `PanelPerfiles` | Saludo, avatar, tarjeta de señas aprendidas y metas. Al tocar el personaje, `PanelPerfiles` abre un panel inferior para editar el perfil, cambiar de usuario, crear otro o eliminar un perfil (con confirmación). |
| `ui/diccionario` | `DiccionarioData`, `VideosSenas`, fragmentos de temas, palabras y detalle | 20 temas, 132 palabras más números, vocales y abecedario; relación palabra → video. |
| `ui/practica` | `PracticaFragment`, `MapaJuegos`, `JuegoFragment`, `JuegoUi`, `Niveles`, `Partida*` | Mapa y cinco juegos; `Niveles.kt` contiene las reglas. En una partida no se repite ninguna seña (ni como respuesta ni como opción) mientras el banco de palabras alcance. |
| `ui/voz` | `VozFragment`, `BuscadorPalabras`, `CalidadAudio`, `ResultadoVozAdapter` | Reconocimiento de voz, búsqueda de palabras y aviso de ruido. |
| `ui/gesto` | `GestoFragment`, `DetectorManos`, `DetectorCara`, `CaracteristicasMano`, `CaracteristicasSecuencia`, `SegmentadorSenas`, `ClasificadorSenas`, `DecisionSena`, `SenasParecidas`, `SkeletonOverlayView`, `RecolectorMuestras` | Cámara, MediaPipe (manos y cara), modelo único de las 170 señas (más «Sin seña»), decisión con cinco recortes, selector de grupo (Palabras · Números · Letras), señas parecidas y modo de recolección. |
| `ui/sesion` | `SesionViewModel` | Acceso único a la base de datos desde las pantallas. |
| `ui/db` | `AppDatabase`, `Entidades`, `Daos` | Base de datos Room. |

---

## 6. Base de datos

<p align="center"><img src="img/diagramas/modelo_datos.png" width="620" alt="Modelo de datos"/></p>

| Tabla | Para qué sirve |
|---|---|
| `perfil` | Nombre y apellido del niño, avatar (personaje o ruta de la foto), fecha de creación y `ultimoUso`. Puede haber varios perfiles en el celular; cada uno tiene su propio avance. |
| `palabra_aprendida` | Cada palabra abierta en el diccionario: veces vista y última vez. Alimenta el contador de Inicio. |
| `progreso_juego` | Por juego (1–5) y dificultad (1–3): mejores estrellas, mejor puntaje, partidas y última vez. Siempre se guarda el mejor resultado. |
| `sena_video` | Archivo de cada video y su validación: estado (`prueba_tecnica`, `pendiente`, `validado`), quién validó, fecha y notas. Los 170 videos están como `validado`. |

Para **eliminar** un perfil, `SesionViewModel.eliminarPerfil` borra en una sola transacción sus filas de `palabra_aprendida` y `progreso_juego` y el perfil, y luego su foto; si era el activo, pasa a serlo el de `ultimoUso` más reciente, y si no queda ninguno, Inicio vuelve a la bienvenida (`action_inicio_to_bienvenida`).

El **perfil activo** es el de `ultimoUso` más reciente: al crear un perfil o al «cambiar de usuario» (`PerfilDao.marcarActivo`) se actualiza ese campo y toda la app pasa a mostrar a ese niño. Al abrir la app, `BienvenidaFragment` lo busca con `obtenerPerfilActivoSync()`: si existe, entra directo a Inicio con ese perfil y su avance; si no, muestra la bienvenida y el registro.

La base de datos está en la **versión 5**. Las migraciones están en `AppDatabase.kt`: `MIGRACION_3_4` agregó `progreso_juego` y `MIGRACION_4_5` agregó `apellido` y `ultimoUso` a `perfil` (el perfil que ya estaba activo sigue activo), sin borrar los datos. Los `DEFAULT` del SQL de una migración deben coincidir con los `defaultValue` de la entidad.

> ⚠️ **Regla:** si cambias una tabla, sube la `version` y escribe su `Migration`. No uses `fallbackToDestructiveMigration()`, porque borra el perfil y el avance del niño.

---

## 7. Agregar o cambiar una seña

1. **Graba** la seña con la cámara fija, de frente y de la cintura hacia arriba, con buena luz, fondo liso y el señante centrado.
2. **Convierte el video a MP4** del mismo tamaño que los demás (540 × 486), 30 cuadros por segundo, H.264 y sin audio. Si el original tiene otra proporción, recórtalo primero con `crop` para que el señante quede centrado:
   ```bash
   ffmpeg -i original.MOV -vf "scale=540:486,fps=30,format=yuv420p" -c:v libx264 -profile:v baseline -level 3.1 -preset slow -crf 26 -an -movflags +faststart sena_hola.mp4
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
9. Para que **Seña a texto** también la reconozca, vuelve a entrenar el modelo con `python extraer_senas.py` y `python entrenar_senas.py` (ver la [sección 9](#9-módulo-seña--texto)).

---

## 8. Módulo voz → seña

- Usa `SpeechRecognizer` de Android en **español de Colombia** (`es-CO`) y pide hasta 5 transcripciones.
- `BuscadorPalabras` normaliza el texto (minúsculas, sin tildes ni signos), convierte los números dichos en cifras (pero «uno» y «una» solo cuentan como el número 1 si se dicen solas, porque dentro de una frase son artículos), aplica las equivalencias infantiles (`COMO_SE_DICE`) y busca primero las expresiones más largas, por ejemplo «no entiendo» antes que «no».
- Si hay una sola palabra, su video se repite. Si hay varias, se reproducen en secuencia y cada una tiene su ficha.
- La línea «Escuché: …» muestra la transcripción de la que salieron las palabras (no siempre es la primera del reconocedor) y se oculta si dice lo mismo que la palabra (por ejemplo «uno» y la seña 1), para que no se vea repetida.
- **Aviso de ruido.** `CalidadAudio` usa el volumen del micrófono (`onRmsChanged`): lo que se oye antes de que el niño hable es el ruido de fondo. Si el fondo es alto (≥ 5,5 dB en la escala de Android) o la voz casi no se distingue de él (menos de 2,5 dB de diferencia), o si el reconocedor entrega una confianza menor que 0,5, la pantalla dice **«Repite, no se escuchó muy bien 🔊»**. Si encontró una palabra igual la muestra, pero con el aviso. Los umbrales están en un solo lugar (`CalidadAudio.kt`) por si hay que ajustarlos en otro celular.
- El reconocedor de Android normalmente necesita internet, salvo que el celular tenga descargado el paquete de voz en español.

---

## 9. Módulo seña → texto

Un solo modelo para las **170 señas del diccionario**: las 27 letras del alfabeto manual (A–Z y Ñ, incluidas la J, la Ñ, la S, la X y la Z, que llevan movimiento), los números del 0 al 10 y las 132 palabras, más una clase **«Sin seña»** para los movimientos que no son ninguna seña. Arriba de la cámara el niño elige si va a señar **Palabras, Números o Letras** (por defecto, Palabras), hace la seña y baja las manos.

**Cadena de procesamiento:** CameraX → MediaPipe Hand Landmarker (hasta dos manos, con su lado: izquierda o derecha; confianza 0,5; modo de transmisión en vivo) + MediaPipe Face Detector (`DetectorCara`, `assets/gesto/face_detection_short_range.tflite`, suavizado y con memoria de 1,5 s por si una mano tapa la cara) → `CaracteristicasSecuencia` (138 números por cuadro) → `SegmentadorSenas` (la seña empieza cuando aparece una mano y termina tras 0,5 s sin manos; máximo 6 s; mínimo 8 cuadros con mano) → `DecisionSena` (cinco recortes de la seña, cada uno repartido en 32 cuadros) → `ClasificadorSenas` (red Conv1D + GRU bidireccional en TensorFlow Lite, entrada [1, 32, 138], 171 salidas: las 170 señas y «Sin seña», ejecutada con el intérprete de TensorFlow Lite para Java, `org.tensorflow.lite.Interpreter`, desde Kotlin) → seña, «Sin seña» o «No estoy seguro».

- **Los 138 números de cada cuadro.** Para cada mano (69): si está (1/0); la posición de la muñeca y de la punta del índice respecto al centro de la cara, en anchos de cara; el tamaño de la mano respecto a la cara; y la forma de la mano (los 63 números de `CaracteristicasMano`: se resta la muñeca y se divide por la distancia muñeca–base del dedo medio). Medir respecto a la cara hace que no importe dónde esté el niño en la imagen ni qué tan cerca esté del celular. `CaracteristicasSecuencia.kt` tiene un gemelo en Python (`caracteristicas_secuencia.py`) y `CaracteristicasSecuenciaTest` comprueba que coincidan.
- **El modelo.** Conv1D 128 (5) → BatchNormalization → ReLU → SpatialDropout1D (0,2) → Conv1D 128 (3) → BatchNormalization → ReLU → MaxPool → SpatialDropout1D (0,2) → GRU bidireccional de 96 (`unroll=True`, `reset_after=True`) → Dropout (0,4) → Dense 128 → Dropout (0,3) → softmax con 171 salidas (1,3 MB, en `assets/gesto/senas/` con `etiquetas.txt` y `modelo_info.json`). Se exporta **solo con operaciones estándar de TensorFlow Lite** (`TFLITE_BUILTINS`, sin Flex): la GRU va «desenrollada», así que la app no necesita librerías extra y el `.tflite` da lo mismo que el modelo original (diferencia máxima 1,2 × 10⁻⁷).
- **Entrenamiento sin grabar videos nuevos.** Con los videos de la app (los de las 170 señas; «Silla» se quitó en diciembre porque se hace igual que «Sentarse»), cada seña se multiplicó 260 veces. Cada variación junta las variaciones de la escena (espejo, giro de ±12°, brazos más cortos y manos más pequeñas, otra velocidad y otro número de cuadros por segundo, cuadros sin mano, temblor y las manos bajando al final) con el **aumento cinemático** (`aumento_cinematico.py`), que trabaja sobre los 138 números ya normalizados: tiempo deformado (la seña dura entre 80 % y 120 % y cada tramo va a su propia velocidad), desplazamiento de ±0,15 anchos de cara en la ubicación de las manos, rotación 3D de ±10° de la forma de la mano alrededor de la muñeca y ruido de 0,004; las manos que no están quedan siempre en 0. Los 11 números y las señas que se hacen con su misma forma de mano (V, W, Z, O y Amarillo) recibieron 520 variaciones más, un poco más fuertes, porque eran las que más se confundían entre sí. El 6, el 7, el 8 y el 9 se hacen con la forma del 1, el 2, el 3 y el 4 doblando dos veces los dedos; como hay un solo video de cada uno, el modelo anterior los separaba por detalles de cada grabación y no por el movimiento. Por eso `pares_movimiento.py` arma, con los puntos de la mano, **videos contrafactuales**: el 6 con la mano quieta se entrena como 1 y el 1 con el movimiento del 6 (completo, más suave o con un solo doblez) como 6, y lo mismo con 2/7, 3/8 y 4/9; así lo único que los separa es el movimiento. Con las letras pasaba lo mismo: la mano en A es la del 10 (que se hace girándola) y la que queda quieta al final de Prima, Tía y Hermana; la Ñ es la N con movimiento y Amarillo es el 5 girando la mano. Para esas parejas los contrafactuales mueven también la muñeca (10, Ñ y Amarillo quietos → A, N y 5; A, N y 5 con el movimiento de su pareja → 10, Ñ y Amarillo), y los tramos quietos en A del final de Prima y Hermana se agregaron como ejemplos de A. Como en la app la seña empieza cuando la cámara ve la mano, a cada variación le puede faltar hasta el 25 % del comienzo y el 20 % del final (si la mano entra tarde al cuadro, falta el principio). Para «Sin seña» se armaron 1 040 ejemplos con trozos de tres señas distintas pegados y con cuadros sueltos revueltos (no se usan manos quietas, porque una mano quieta puede ser una letra). Desde el 1 de diciembre, además, las 54 señas que fallaron en la prueba en el celular y las 7 con que se confundían reciben 260 variaciones más, todas las señas reciben 260 variaciones más, y en buena parte de los ejemplos la seña se hace **«como otra persona»**: más cerca de la cara (en el celular caben unas 3,5 caras de ancho y en los videos 6,5), con lo que queda fuera de un marco como el de la cámara sin verse, con otra amplitud de movimiento y con la forma de la mano un poco distinta. En total, 115 960 secuencias (con 1 820 de «Sin seña»).
- **La decisión (`DecisionSena`).** Al bajar las manos, la seña se mira cinco veces: completa, sin el 10 % del comienzo, sin el 10 % del final, sin el 5 % de cada lado y sin el 10 % de cada lado. **Solo se escribe si las cinco respuestas son la misma seña y la confianza promedio es de al menos 85 %.** Si la respuesta es «Sin seña», no se escribe nada; en otro caso, «No estoy seguro» y las tres señas más probables. Los cinco recortes tardan unos 2,3 ms en el computador.
- **Selector de grupo.** Arriba de la cámara hay tres botones: Palabras · Números · Letras. `DecisionSena.filtrar` deja solo las señas del grupo elegido y «Sin seña» y reparte de nuevo la probabilidad entre ellas antes de decidir, así que cada grupo sirve solo para lo suyo: un 2 no puede salir como V, ni un 5 como Amarillo, ni Cabello como 0. Hasta el 30 de noviembre había también una opción «Todo» con las 171 señas juntas; se quitó porque en la prueba en el celular ahí se confundían más. La elección se guarda en las preferencias de la app (si estaba guardado «Todo», empieza en Palabras).
- **Resultado del modelo del 30 de noviembre.** Con las señas originales acierta el 100 % y con la validación (5 130 secuencias), el 99,98 % (un error). En la prueba de estrés, con variaciones más fuertes que las del entrenamiento, acierta el 99,8 % (8 errores en 5 130, todos entre señas con la misma forma de mano) y la seña correcta queda siempre entre las tres más probables; si a la prueba de estrés se le suma el aumento cinemático, también el 99,8 %. Con la decisión de la app, de 1 710 señas de estrés escribe el 99,0 % y acierta el 100 % de las que escribe (las demás quedan en «No estoy seguro»), y de 100 movimientos que no son seña escribe cuatro como seña. Con los números, eligiendo «Todo» escribe el 94,5 % de los 220 números de estrés (99,5 % bien) y eligiendo «Números», el 97,7 % (100 % bien). En la revisión seña por seña (otro lugar, mano más grande o más pequeña, brazos más cortos, otra velocidad, la mano girada, ruido en los dedos, todo junto, y la seña sin el 15–25 % del comienzo o del final) acierta entre 98,7 % y 100 % en cada tipo de variación y no escribe ninguna seña equivocada; el modelo anterior bajaba a 89,6 % cuando faltaba el comienzo de la seña y escribía 8 señas equivocadas. En la prueba de movimiento (`evaluar_movimiento.py`: para 1/6, 2/7, 3/8, 4/9, A/10, N/Ñ y 5/Amarillo, la seña con movimiento sin el movimiento debe salir como la quieta y la quieta con el movimiento de su pareja como la otra, más la A quieta del final de Tía) escribe bien el 96,6 % de 580 señas con «Todo» y el 97,6 % eligiendo su grupo, frente a 50,9 % del modelo del 24 de noviembre, 69,8 % del que solo corregía los números y 93,6 % del que corregía también las letras. La A de Tía, que no se usó para entrenar, sale como A en 20 de 20 (antes, 3 de 20). Simulando el celular (cara cuadro a cuadro, 30, 15 y 10 cuadros por segundo, imagen normal y en espejo) acierta las 171 con una predicción y la decisión las escribe todas correctamente, salvo una que a 10 cuadros por segundo y sin espejo queda en «No estoy seguro».

- **Modelo del 1 de diciembre (el de la app).** En la prueba en el celular, 54 de las 171 señas fallaban (47 palabras y M, Ñ, T, R, P, X y Z). Se volvió a entrenar con variaciones «como otra persona», 260 ejemplos más de cada una de las 170 señas (y otros 260 de las 54 que fallaron y de las 7 con que se confundían) y 1 820 ejemplos de «Sin seña». Con las mismas pruebas para los dos modelos (sin «Silla»): prueba de estrés 99,8 % → **99,9 %**; decisión de la app sin filtrar por grupo, 99,1 % → **99,4 %** escritas (100 % correctas); cada seña con su grupo y variaciones «como otra persona» más fuertes, palabras 96,4 % → **99,8 %**, números 93,6 % → **95,5 %**, letras 98,1 % → **100 %** y las 54 que fallaron, 95,9 % → **99,8 %**; separación por el movimiento con su grupo, 97,6 % → **99,3 %**; movimientos que no son seña escritos como seña, 5 → **2** de 100; celular simulado, 170 de 170 en los seis casos, con una predicción y con la regla de decisión. Estas pruebas usan las mismas variaciones con que ahora se entrena, así que muestran que el modelo anterior era débil con ellas, no cuántas de las 54 señas funcionan ya con una persona real: eso se comprueba en el celular. Detalle en `entrenamiento_gesto/README.md`.

Por grupos, modelo del 1 de diciembre:

| Señas | Originales | Validación | Prueba de estrés | Top 3 en estrés | Estrés + cinemático |
|---|:-:|:-:|:-:|:-:|:-:|
| Letras (27) | 100 % | 100 % | 99,8 % | 100 % | 99,8 % |
| Números (11) | 100 % | 100 % | 99,7 % | 100 % | 97,9 % |
| Palabras (132) | 100 % | 100 % | 100 % | 100 % | 100 % |
| **Todas (170)** | **100 %** | **100 %** | **99,9 %** | **100 %** | **99,8 %** |

**Comparación con el modelo convolucional anterior** (mismas pruebas, `evaluar_modelo.py`):

| Prueba | Conv1D anterior (171 clases) | Conv1D + Bi-GRU | + refuerzo de números | + contrafactuales de 1/6, 2/7, 3/8 y 4/9 | + contrafactuales de A/10, N/Ñ y 5/Amarillo | **+ señas cortadas y más «Sin seña» (30 nov.)** |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Estrés (una predicción) | 99,3 % | 99,2 % | 99,6 % | 99,6 % | 99,6 % | **99,8 %** |
| Estrés + aumento cinemático | 96,0 % | 99,1 % | 99,6 % | 99,6 % | 99,7 % | **99,8 %** |
| Decisión de la app: se escriben / correctas | 95,5 % / 99,4 % | 93,9 % / 99,7 % | 94,4 % / 99,9 % | 95,1 % / 99,8 % | 94,4 % / **100 %** | **99,0 % / 100 %** |
| Números con «Todo»: se escriben / correctas | — | 79,1 % / 97,1 % | 90,0 % / 99,0 % | 82,3 % / 98,9 % | 85,5 % / **100 %** | **94,5 %** / 99,5 % |
| Señas con la misma forma separadas por el movimiento (580, «Todo») | — | — | 50,9 % | 69,8 % | 93,6 % | **96,6 %** |
| Señas sin el 15–25 % del comienzo o del final (684) | — | — | — | — | 89,6 % | **98,7 %** |
| 100 movimientos que no son seña: escritos como seña | 25 | **1** | 2 | 2 | 4 | 4 |
| Tamaño | 2,0 MB | 1,3 MB | 1,3 MB | 1,3 MB | 1,3 MB | 1,3 MB |

La red anterior perdía precisión cuando la seña cambiaba de velocidad, de lugar o de ángulo, y escribía una seña en 25 de cada 100 movimientos que no lo eran; al probarla con una persona frente a la cámara confundía señas. El modelo con refuerzo de números acertaba más números en estas pruebas, pero en parte por detalles de cada grabación que con otra persona no sirven: no separaba el 1 del 6 por el movimiento, y la A solo la reconocía si se parecía a la del video de la A. El de la app separa por el movimiento todas esas parejas, y cuando el movimiento no se ve claro prefiere decir «No estoy seguro». Todas estas pruebas son variaciones de los videos de la app (una sola persona): cuánto mejora con otras personas se mide en el celular.

<p align="center"><img src="img/diagramas/matriz_confusion_modelo_unico.png" width="600" alt="Matriz de confusión del modelo de Seña a texto"/></p>
<p align="center"><sub>Matriz de confusión de la prueba de estrés del modelo de Seña a texto del 1 de diciembre (170 señas agrupadas por tema). Los 3 errores fueron entre señas con la misma forma de mano: la W con el 3 (2 de 30) y el 2 con la V; ninguna palabra se confundió.</sub></p>

- **Señas parecidas.** Algunas señas se hacen con la misma forma de mano: 2, V, 7 y Z; 3, W y 8; 4 y 9; 1 y 6; N y Ñ; 5 y Amarillo. La A y el 10 también, pero como son una letra y un número, el selector de grupo los separa. Están en `SenasParecidas.kt`. Cuando el modelo reconoce una de ellas, la pantalla muestra también la parecida más probable («¿o era V?»), para que el niño compruebe cuál quiso hacer.
- **En pantalla.** Arriba, el selector de grupo y un texto de ayuda que cambia según el grupo. Mientras se hace la seña: «👀 Te estoy viendo…». Al bajar las manos, si `DecisionSena` la acepta se muestra la seña (las palabras con su emoji) y se escribe en la frase; las letras y los números de un carácter se pegan (H-O-L-A → «HOLA») y las palabras se separan con espacio. Si la segunda opción pasa de 15 % o la seña tiene una parecida, se muestra «¿o era …?». Si gana «Sin seña», «No reconocí una seña 🤔 · Hazla otra vez, con la cara y las manos a la vista» y no se escribe nada; si los recortes no coinciden o la confianza no llega a 85 %, «🤔 No estoy seguro» y las tres señas más probables.
- **Entrenamiento:** `python extraer_senas.py` y `python entrenar_senas.py` (ver [`entrenamiento_gesto/README.md`](../entrenamiento_gesto/README.md)); `python evaluar_modelo.py` compara modelos con las mismas pruebas y `python evaluar_movimiento.py` comprueba que las señas con la misma forma de mano (1/6, 2/7, 3/8, 4/9, A/10, N/Ñ y 5/Amarillo) se separen por el movimiento. Solo hay que reemplazar los tres archivos de `assets/gesto/senas/` y volver a compilar; no se toca código. El umbral (0,85) y los recortes están en `DecisionSena.kt` y en `entrenar_senas.py`, que deben coincidir.

**Historia.** La cadena se comprobó primero con un **modelo de prueba técnica** entrenado con manos sintéticas que contaba dedos (0 a 5; 99,7 % con 6 000 manos sintéticas de validación). Después la pantalla tuvo tres modos con tres modelos: dos perceptrones multicapa que miraban una sola imagen, para 22 letras (99,8 % en la prueba de estrés) y para los números del 0 al 10 (98,9 %), y una red de secuencias para las 133 palabras (99,6 %). Juntar letras y números en un solo perceptrón de 33 clases había bajado la prueba de estrés a 95,2 %, porque con una sola imagen no se distinguen formas de mano casi iguales. Luego se unió todo en un modelo de secuencias convolucional, que además ve el movimiento y la posición respecto a la cara; así también reconoce la J, la Ñ, la S, la X y la Z. Al probarlo con una persona frente a la cámara confundía señas, y como no tenía la clase «Sin seña» cualquier movimiento terminaba en una seña o en tres opciones; por eso la versión final pasó a la red Conv1D + GRU bidireccional con el aumento cinemático, «Sin seña» y la decisión con cinco recortes. Después, como los números se seguían escribiendo como letras o palabras de la misma forma de mano, se reforzaron en el entrenamiento y se agregó el selector de grupo. Por último, como el 1 y el 6 se seguían confundiendo, se comprobó que el modelo no usaba el movimiento del dedo para separarlos y se volvió a entrenar con los videos contrafactuales de 1/6, 2/7, 3/8 y 4/9; lo mismo se hizo después con la A y el 10, la N y la Ñ y el 5 y Amarillo, porque la A se confundía con el 10 y con la Y. Y para que la app reconociera la seña aunque la cámara se perdiera el comienzo, se entrenó con señas a las que les falta hasta el 25 % del comienzo y con el doble de ejemplos de «Sin seña». El 1 de diciembre, después de probar la app en el celular, se quitó «Silla» (se hace igual que «Sentarse»), el selector quedó en Palabras · Números · Letras (sin «Todo») y se volvió a entrenar con variaciones «como otra persona», más ejemplos de todas las señas (en especial de las que fallaron) y más ejemplos de «Sin seña». Los scripts de esos modelos anteriores siguen en `entrenamiento_gesto/` como referencia (el del modelo convolucional, en `entrenar_senas_cnn_anterior.py`).

**Modo de recolección de muestras:**
1. En la pantalla de la cámara, **mantén presionado el título «Seña a texto 📷»** hasta que aparezca el panel 🔬.
2. Escribe el nombre de la seña (por ejemplo `A` o `5`), toca **Grabar** y haz la seña moviendo un poco la mano y el ángulo. Se guardan 100 muestras, una cada 100 ms.
3. **Enviar CSV** comparte el archivo. Solo contiene números de los puntos de la mano (la forma de la mano, un cuadro a la vez), nunca fotos ni video.

Estas muestras sirven para estudiar la forma de la mano de otras personas; el modelo de la app se entrena con las secuencias de los videos.

---

## 10. Pruebas unitarias

En Android Studio: clic derecho en `app/src/test` → **Run Tests**. No necesitan celular.

| Clase | N.º | Qué verifica |
|---|:-:|---|
| `CaracteristicasManoTest` | 7 | Que las 63 características sean iguales en Kotlin y en Python. |
| `CaracteristicasSecuenciaTest` | 7 | Que los 138 números por cuadro de Seña a texto sean iguales en Kotlin y en Python, y que el remuestreo a 32 cuadros coincida. |
| `SegmentadorSenasTest` | 5 | Que la seña empiece al aparecer las manos, termine al bajarlas, no se corte por un cuadro perdido e ignore movimientos muy cortos. |
| `SenasParecidasTest` | 5 | Que los grupos de señas parecidas sean simétricos y que el «¿o era …?» elija la parecida más probable. |
| `DecisionSenaTest` | 11 | Que la seña solo se escriba si los cinco recortes coinciden y la confianza llega a 85 %, que «Sin seña» no escriba nada, que las opciones no incluyan «Sin seña», que los cinco recortes tengan 32 cuadros y que solo cuenten las señas del grupo elegido (un 2 no sale como V; con Palabras no sale ningún número ni letra) y que ya no exista «Todo». |
| `SuavizadoPrediccionesTest` | 7 | Que una seña solo se escriba cuando está estable y que no se repita (clase de los modelos de una sola imagen, que se conserva). |
| `DiccionarioTest` | 10 | 20 temas y 132 palabras sin repetir (sin «Silla»), con ícono y video, y nombres de archivo válidos. |
| `BuscadorPalabrasTest` | 11 | Que frases de ejemplo encuentren las palabras correctas y que «Escuché» muestre la frase correcta. |
| `CalidadAudioTest` | 6 | Cuándo Voz a seña pide «Repite, no se escuchó muy bien» (ruido de fondo, voz débil, confianza baja). |
| `JuegosTest` | 28 | Preguntas, estrellas y desbloqueos de los cinco juegos, y que en una partida no se repitan señas. |
| `MotivacionSenasTest` | 8 | Mensajes y metas de la tarjeta de Inicio. |
| **Total** | **105** | |

---

## 11. Problemas conocidos

| Problema | Detalle |
|---|---|
| Aviso de páginas de 16 KB | Android Studio puede avisar *«APK is not compatible with 16 KB devices»* por las librerías nativas. No afecta a celulares actuales de 4 KB; para publicar en Google Play habrá que migrar TensorFlow Lite a LiteRT. |
| `libmediapipe_tasks_vision_jni.so not found` | Ocurría con MediaPipe 0.10.14 en emuladores x86; se resolvió con la versión 0.10.29. |

---

<div align="center"><sub>Manitas Mágicas · Trabajo de grado · Universidad Santo Tomás · 2026</sub></div>
