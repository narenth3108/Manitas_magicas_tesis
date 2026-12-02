<div align="center">

<img src="docs/img/logo.png" alt="Logo de Manitas Mágicas" width="130"/>

# Manitas Mágicas

**Aplicación Android para aprender y traducir Lengua de Señas Colombiana (LSC), pensada para niñas y niños de 3 a 8 años**

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?logo=kotlin&logoColor=white)
![MediaPipe](https://img.shields.io/badge/MediaPipe-0.10.29-0097A7?logo=google&logoColor=white)
![TensorFlow Lite](https://img.shields.io/badge/TensorFlow%20Lite-2.16.1-FF6F00?logo=tensorflow&logoColor=white)
![Room](https://img.shields.io/badge/Room-2.6.1-4285F4)
![Señas](https://img.shields.io/badge/se%C3%B1as%20LSC-170-8B5CF6)
![Pruebas](https://img.shields.io/badge/pruebas%20unitarias-102-2EA44F)

[Manual de instalación](docs/MANUAL_DE_INSTALACION.md) · [Manual de usuario](docs/MANUAL_DE_USUARIO.md) · [Manual técnico](docs/MANUAL_TECNICO.md) · [Vocabulario](docs/VOCABULARIO.md) · [Entrenamiento del modelo](entrenamiento_gesto/README.md)

</div>

---

## 🎓 Trabajo de grado

> **Desarrollo de una aplicación didáctica para el entrenamiento y traducción bidireccional de la Lengua de Señas Colombiana (LSC), orientada a población infantil, basada en reconocimiento de gestos y voz, con validación mediante juicio de expertos**

| | |
|---|---|
| **Autores** | Alejandro Orjuela Zamudio · Narenth Camilo Hernández Quintero |
| **Director** | Ing. Jaime Vitola Oyaga, Ph.D. |
| **Codirector** | Ing. John Monzaide Álvarez Cely, M.Sc. |
| **Programa** | Ingeniería Electrónica — Facultad de Ingeniería Electrónica, División de Ingenierías |
| **Universidad** | Universidad Santo Tomás |
| **Grupo de investigación** | MEM (Modelado-Electrónica-Monitoreo) |
| **Año** | 2026 |

## 📱 ¿Qué es Manitas Mágicas?

Manitas Mágicas busca reducir las barreras de comunicación entre los niños con discapacidad auditiva y su entorno oyente (familia, compañeros y docentes) en la etapa en que se adquiere el lenguaje. La aplicación enseña la LSC con videos y juegos, y traduce en los dos sentidos: **de la voz a la seña** y **de la seña al texto**. Todo funciona dentro del celular, sin servidores externos.

| Módulo | Qué hace |
|---|---|
| 👤 **Registro** | Crea el perfil del niño con su nombre y un personaje (niña, niño, gato, perro, caballo o mico) o una foto propia que nunca sale del celular. |
| 🏠 **Inicio** | Saluda al niño por su nombre, muestra cuántas señas lleva aprendidas de 170 y su próxima meta. |
| 📖 **Diccionario** | 170 señas en video organizadas en 20 temas: temas → palabras → video de la seña (se ve una vez; el botón «Repetir seña» la muestra otra vez). Funciona sin internet. |
| 🧩 **Práctica y memoria** | 5 juegos con 3 niveles de dificultad cada uno (15 niveles), estrellas y desbloqueo progresivo. En una partida no se repiten las señas. |
| 🎤 **Voz → seña** | El adulto dice una palabra o una frase corta y la app muestra el video de cada seña, en el orden en que se dijeron. Si hay ruido, avisa «Repite, no se escuchó muy bien». |
| ✋ **Seña → texto** | La cámara detecta las manos (21 puntos por mano) y la cara con MediaPipe, y un solo modelo de TensorFlow Lite (Conv1D + GRU bidireccional) convierte la seña en texto; solo la escribe si está segura y no escribe nada si el movimiento no es una seña. Reconoce las **170 señas del diccionario**; arriba se elige qué se va a señar y la app solo busca en ese grupo: **Palabras** (las 132 palabras), **Números** (del 0 al 10) o **Letras** (las 27 del alfabeto manual, también J, Ñ, S, X y Z, que llevan movimiento). |

## 🖼️ Capturas

<p align="center">
  <img src="docs/img/capturas/01_bienvenida.png" width="150" alt="Bienvenida"/>
  <img src="docs/img/capturas/06_inicio.png" width="150" alt="Inicio"/>
  <img src="docs/img/capturas/07_temas.png" width="150" alt="Temas del diccionario"/>
  <img src="docs/img/capturas/09_video_de_la_sena.png" width="150" alt="Video de una seña"/>
</p>
<p align="center">
  <img src="docs/img/capturas/10_mapa_de_juegos.png" width="150" alt="Mapa de juegos"/>
  <img src="docs/img/capturas/11_encuentra_la_pareja.png" width="150" alt="Juego Encuentra la pareja"/>
  <img src="docs/img/capturas/13_voz_a_sena_resultado.png" width="150" alt="Voz a seña"/>
  <img src="docs/img/capturas/15_sena_a_texto_reconocida.png" width="150" alt="Seña a texto"/>
</p>
<p align="center"><sub>Capturas tomadas en un Motorola moto g84 5G con Android 15.</sub></p>

## 🧩 Los cinco juegos

| Nivel | Juego | Cómo se juega |
|:-:|---|---|
| 1 | **Encuentra la pareja** | Se muestra un dibujo y el niño elige, entre varios videos, el de su seña. |
| 2 | **¿Qué seña es?** | Se reproduce el video de una seña y el niño elige la imagen correcta. |
| 3 | **El tren de las palabras** | El niño mira la seña y pone la palabra correcta en cada vagón; al llenarse, el tren sale con confeti. |
| 4 | **El mundo de las emociones** | Se reproduce la seña de una emoción y el niño elige la cara que la expresa. |
| 5 | **La carrera de las señas** | Cada acierto hace avanzar al personaje del niño frente a dos rivales; gana quien llegue primero. |

Cada juego tiene los niveles **Fácil, Medio y Difícil**. Terminar un nivel da al menos una estrella (hasta 45 en total) y abre el siguiente.

## 🛠️ Tecnologías

| Herramienta | Versión | Uso |
|---|---|---|
| Kotlin · Android SDK | 1.9.24 · compileSdk 34, minSdk 24 | Lenguaje y plataforma (Android 7.0 o superior) |
| AndroidX Navigation | 2.7.7 | Una sola actividad con 12 pantallas (fragmentos) |
| Room (SQLite) | 2.6.1 | Perfil, palabras aprendidas, progreso en los juegos y estado de los videos |
| CameraX | 1.3.4 | Cámara del módulo seña → texto |
| MediaPipe Tasks Vision | 0.10.29 | Detección de los 21 puntos de cada mano y de la cara |
| TensorFlow Lite | 2.16.1 | Modelo de seña → texto (Conv1D + GRU bidireccional sobre la secuencia de cuadros, 170 señas + «Sin seña», solo operaciones estándar), ejecutado con el intérprete de TensorFlow Lite para Java desde Kotlin |
| SpeechRecognizer de Android | — | Reconocimiento de voz en español de Colombia |
| JUnit | 4.13.2 | 102 pruebas unitarias |
| Python + TensorFlow + MediaPipe | 3.10+ · ≥ 2.16 · ≥ 0.10.29 | Muestras desde los videos y entrenamiento ([`entrenamiento_gesto`](entrenamiento_gesto)) |

## 🏗️ Arquitectura

<p align="center"><img src="docs/img/diagramas/arquitectura.png" width="720" alt="Arquitectura por capas"/></p>

La aplicación sigue una arquitectura por capas: **presentación** (actividad única y fragmentos), **lógica** (sesión, vocabulario, reglas de los juegos, búsqueda por voz, detector y clasificador de manos) y **datos** (Room, los 170 videos y los modelos de IA). Más detalles, el mapa de navegación y el modelo de datos están en el [manual técnico](docs/MANUAL_TECNICO.md).

## 📂 Estructura del repositorio

```text
Manitas_magicas_tesis/
├── app/
│   ├── build.gradle.kts                 Configuración y dependencias de la app
│   └── src/
│       ├── main/
│       │   ├── java/com/manitasmagicas/app/
│       │   │   ├── MainActivity.kt      Actividad única y barra inferior
│       │   │   └── ui/
│       │   │       ├── bienvenida/      Pantalla de bienvenida
│       │   │       ├── registro/        Registro del perfil (nombre, personaje o foto)
│       │   │       ├── inicio/          Inicio y tarjeta de señas aprendidas
│       │   │       ├── diccionario/     Temas, palabras y videos (DiccionarioData, VideosSenas)
│       │   │       ├── practica/        Mapa y 5 juegos (Niveles.kt = reglas)
│       │   │       ├── voz/             Voz → seña (BuscadorPalabras)
│       │   │       ├── gesto/           Seña → texto (MediaPipe + TensorFlow Lite)
│       │   │       ├── sesion/          SesionViewModel
│       │   │       └── db/              Base de datos Room (versión 4)
│       │   ├── res/raw/                 170 videos de las señas (sena_*.mp4)
│       │   └── assets/gesto/            Modelos de MediaPipe (manos y cara) y el clasificador de señas (senas/)
│       └── test/                        102 pruebas unitarias (JUnit)
├── entrenamiento_gesto/                 Scripts de Python: muestras desde los videos y entrenamiento
├── docs/                                Manuales, vocabulario, capturas y diagramas
├── build.gradle.kts · settings.gradle.kts · gradle.properties
└── README.md
```

## 🚀 Cómo ejecutar el proyecto

1. Instala **Android Studio** (versión reciente, con JDK 17).
2. Clona el repositorio:
   ```bash
   git clone https://github.com/narenth3108/Manitas_magicas_tesis.git
   ```
3. En Android Studio: **File → Open** y elige la carpeta del repositorio (la que tiene `settings.gradle.kts`).
4. Espera a que termine **Gradle Sync**. La primera compilación descarga sola el modelo de MediaPipe (`hand_landmarker.task`, ~8 MB).
5. Conecta un celular Android con la depuración USB activada y dale **▶ Run**.

Para generar el instalador: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**. Cómo instalar la app en un celular (con el APK o desde el código) está en el [manual de instalación](docs/MANUAL_DE_INSTALACION.md); cómo usarla, en el [manual de usuario](docs/MANUAL_DE_USUARIO.md); y cómo agregar señas y entrenar el modelo, en el [manual técnico](docs/MANUAL_TECNICO.md).

## 📊 Estado del proyecto

- ✅ Registro, inicio, diccionario con 170 señas, 5 juegos con 3 niveles y voz → seña: implementados y probados en un celular real.
- ✅ Videos de las señas validados el 22 de julio de 2026 por la docente Ixchel Natali Ulcue Cardona, especialista en educación.
- ✅ Cadena completa de seña → texto (cámara, MediaPipe, clasificador y estabilización) probada en un celular real.
- ✅ Seña → texto reconoce las **170 señas del diccionario** con un solo modelo y un selector arriba de la cámara (**Palabras · Números · Letras**): las 132 palabras, los números del 0 al 10 y las 27 letras del alfabeto manual (con J, Ñ, S, X y Z). Cada grupo solo busca entre sus señas, así una palabra no sale como número o letra. El modelo mira la seña completa (las dos manos y dónde están respecto a la cara, desde que aparecen hasta que se bajan) y se entrenó con los videos de las señas de la app, multiplicados con un aumento cinemático sin grabar videos nuevos (ver [`entrenamiento_gesto`](entrenamiento_gesto/README.md)). Solo escribe la seña si cinco recortes de ella coinciden con al menos 85 % de confianza.
- ✅ El modelo de seña → texto pasó las pruebas con variaciones de los videos (99,6 % en la prueba de estrés; de 100 movimientos que no son seña, escribió dos). Desde el 25 de noviembre separa por el movimiento las señas con la misma forma de mano (1/6, 2/7, 3/8, 4/9, A/10, N/Ñ y 5/Amarillo); antes las separaba por detalles de cada grabación, y por eso confundía la A con el 10 o con la Y. Desde el 30 de noviembre también reconoce la seña aunque a la cámara se le pierda el comienzo (hasta un 25 %). Falta probar esta versión con otras personas frente a la cámara.
- 🔄 **1 de diciembre:** en la prueba en el celular, la mayoría de las señas funcionaron, pero 54 fallaban (47 palabras y las letras M, Ñ, T, R, P, X y Z). Se quitó «Silla» (se hace igual que «Sentarse»), el selector quedó en **Palabras · Números · Letras** (sin «Todo», para que cada grupo solo busque lo suyo) y se volvió a entrenar el modelo con más ejemplos de todas las señas (en especial de esas 54), con variaciones «como otra persona» (la seña más cerca de la cara y recortada por el marco del celular, otra amplitud y otra forma de la mano). En las pruebas con variaciones de los videos mejora o se mantiene en todo; falta comprobarlo en el celular (ver [`entrenamiento_gesto`](entrenamiento_gesto/README.md)).
- ✅ Aplicación terminada. Manuales de [instalación](docs/MANUAL_DE_INSTALACION.md), de [uso](docs/MANUAL_DE_USUARIO.md) y [técnico](docs/MANUAL_TECNICO.md) en la carpeta `docs/`.
- 📝 La aplicación se valida mediante juicio de expertos en LSC, educación inclusiva e ingeniería de software (23 ítems Likert en seis dimensiones).

## 🙌 Créditos

- **Señas en video:** realizadas por Alejandro Orjuela Zamudio (autoría propia).
- **Validación de los videos:** Ixchel Natali Ulcue Cardona.
- **Referencia lingüística:** *Diccionario básico de la Lengua de Señas Colombiana*, INSOR – Instituto Caro y Cuervo.
- **Detección de la mano:** modelo *Hand Landmarker* de Google MediaPipe.

## 📚 Cómo citar este trabajo

Orjuela Zamudio, A., & Hernández Quintero, N. C. (2026). *Desarrollo de una aplicación didáctica para el entrenamiento y traducción bidireccional de la Lengua de Señas Colombiana (LSC), orientada a población infantil, basada en reconocimiento de gestos y voz, con validación mediante juicio de expertos* [Trabajo de grado, Universidad Santo Tomás]. https://github.com/narenth3108/Manitas_magicas_tesis

---

<div align="center">
<sub>© 2026 Alejandro Orjuela Zamudio y Narenth Camilo Hernández Quintero · Universidad Santo Tomás · Facultad de Ingeniería Electrónica</sub>
</div>
