<div align="center">
<img src="img/logo.png" width="90" alt="Logo"/>

# Manual de instalación — Manitas Mágicas

*Cómo instalar la aplicación en un celular o tableta Android*

</div>

---

## Contenido

1. [Requisitos del celular](#1-requisitos-del-celular)
2. [Opción A: instalar el archivo APK](#2-opción-a-instalar-el-archivo-apk)
3. [Opción B: instalar desde el código con Android Studio](#3-opción-b-instalar-desde-el-código-con-android-studio)
4. [Primer arranque y permisos](#4-primer-arranque-y-permisos)
5. [Actualizar o desinstalar](#5-actualizar-o-desinstalar)
6. [Problemas al instalar](#6-problemas-al-instalar)

Para usar la aplicación una vez instalada, sigue el [manual de usuario](MANUAL_DE_USUARIO.md).

---

## 1. Requisitos del celular

| Necesitas | Detalle |
|---|---|
| Sistema | Android 7.0 o superior. La aplicación se probó en un Motorola moto g84 5G con Android 15. |
| Espacio libre | Unos 100 MB (la app trae los 171 videos de las señas y los modelos de inteligencia artificial). |
| Cámara frontal | Para **Seña a texto**. |
| Micrófono | Para **Voz a seña**. |
| Internet | No hace falta para instalarla ni para el diccionario, los juegos o la cámara. Solo **Voz a seña** usa el reconocedor de voz de Android, que necesita internet salvo que el celular tenga descargado el paquete de voz en español. |

---

## 2. Opción A: instalar el archivo APK

Es la forma más sencilla: no necesita computador.

1. En el celular, descarga el archivo **`ManitasMagicas.apk`** desde la sección **Releases** de este repositorio o desde el enlace que te compartan.
2. Abre el archivo (desde la notificación de descarga o desde la aplicación **Archivos**).
3. Si Android avisa que la instalación de *fuentes desconocidas* está bloqueada, toca **Configuración** y activa **Permitir de esta fuente** para la aplicación con la que abriste el archivo (Chrome, Archivos, Drive…). Luego vuelve atrás.
4. Toca **Instalar** y espera a que termine.
5. Toca **Abrir**. El ícono de **Manitas Mágicas** queda en la lista de aplicaciones.

> 💡 Si Google Play Protect muestra un aviso, es porque la app no viene de la Play Store. Toca **Más detalles → Instalar de todas formas**.

---

## 3. Opción B: instalar desde el código con Android Studio

Sirve para instalar la versión más reciente del código o para generar el archivo APK.

**Lo que necesitas en el computador:** Android Studio reciente (con el JDK 17 que trae incluido), conexión a internet la primera vez y un cable USB para el celular. Los detalles de versiones están en el [manual técnico](MANUAL_TECNICO.md#1-requisitos).

1. **Descarga el código:**
   ```bash
   git clone https://github.com/narenth3108/Manitas_magicas_tesis.git
   ```
   (o, en GitHub, **Code → Download ZIP** y descomprímelo).
2. **Ábrelo:** en Android Studio, **File → Open** y elige la carpeta del repositorio (la que contiene `settings.gradle.kts`).
3. **Sincroniza:** toca **Sync Now** y espera. La primera vez se descargan las librerías y el modelo de MediaPipe (`hand_landmarker.task`, unos 8 MB); puede tardar varios minutos. Si Android Studio pregunta por el *Gradle wrapper*, acepta crearlo.
4. **Prepara el celular:** en **Configuración → Acerca del teléfono**, toca **Número de compilación** siete veces para activar las *Opciones de desarrollador*. Luego, en **Configuración → Sistema → Opciones de desarrollador**, activa **Depuración por USB**.
5. **Conecta el celular** con el cable USB y acepta el mensaje **¿Permitir depuración por USB?**.
6. En Android Studio elige el celular en la lista de dispositivos y toca **▶ Run**. La app se instala y se abre sola.

**Para generar el archivo APK** (y compartirlo para la Opción A): **Build → Build App Bundle(s) / APK(s) → Build APK(s)**. Al terminar, toca **locate**: el archivo queda en `app/build/outputs/apk/debug/app-debug.apk`. Cámbiale el nombre a `ManitasMagicas.apk` y, si quieres, publícalo en GitHub en **Releases → Draft a new release**.

> Para probar la voz y la cámara usa un celular real: en el emulador del computador el micrófono y la cámara no sirven para estas pruebas.

---

## 4. Primer arranque y permisos

1. Al abrir la app por primera vez aparece la bienvenida. Crea el perfil del niño como explica el [manual de usuario](MANUAL_DE_USUARIO.md#3-primer-uso-crear-el-perfil).
2. La app pide los permisos solo cuando se necesitan:
   - **Micrófono**, la primera vez que se abre **Voz a seña**.
   - **Cámara**, la primera vez que se abre **Seña a texto**.
3. Si se negó un permiso por error: **Configuración → Aplicaciones → Manitas Mágicas → Permisos** y actívalo.

La app no pide crear cuentas ni iniciar sesión: todo se guarda en el celular.

---

## 5. Actualizar o desinstalar

- **Actualizar:** instala el nuevo `ManitasMagicas.apk` encima del anterior (Opción A) o vuelve a tocar **▶ Run** (Opción B). El perfil y el avance del niño se conservan.
- **Empezar de cero:** **Configuración → Aplicaciones → Manitas Mágicas → Almacenamiento → Borrar datos**. Se borran el perfil y el progreso.
- **Desinstalar:** mantén presionado el ícono de la app y toca **Desinstalar**, o hazlo desde **Configuración → Aplicaciones**.

> ⚠️ Si al actualizar Android dice que el paquete **entra en conflicto** con uno existente, es porque la app instalada se firmó en otro computador. Desinstala la anterior y vuelve a instalar (se pierde el avance guardado).

---

## 6. Problemas al instalar

| Problema | Qué hacer |
|---|---|
| **«Aplicación no instalada»** | Revisa que haya unos 100 MB libres y que el celular tenga Android 7.0 o superior. Si ya había una versión firmada en otro computador, desinstálala primero. |
| **No aparece la opción para permitir fuentes desconocidas** | Busca en **Configuración** «Instalar apps desconocidas» y actívalo para la aplicación con la que abres el APK. |
| **Android Studio no encuentra el celular** | Revisa que la **Depuración por USB** esté activa, cambia el cable o el puerto USB y acepta el mensaje de depuración en el celular. |
| **La compilación se queda en «Gradle Sync»** | Revisa la conexión a internet y espera: la primera vez descarga varias librerías. Luego **File → Sync Project with Gradle Files**. |
| **Seña a texto dice que falta el modelo de MediaPipe** | La primera compilación no tuvo internet. Conéctate y vuelve a compilar, o descarga `hand_landmarker.task` como indica el [manual técnico](MANUAL_TECNICO.md#2-abrir-y-ejecutar-el-proyecto). |

---

<div align="center"><sub>Manitas Mágicas · Trabajo de grado · Universidad Santo Tomás · 2026</sub></div>
