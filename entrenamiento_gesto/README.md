# Entrenamiento del modelo de Seña a texto

Esta carpeta NO forma parte de la app: es el taller donde se entrena el "cerebro" (modelo de
TensorFlow Lite) que la app usa para reconocer señas. Se corre en el computador con Python 3.10+.

```
pip install -r requirements.txt
```

## El modelo de la app

La pantalla **Seña a texto** tiene **un solo modo y un solo modelo** para las **171 señas del
diccionario**: las 27 letras del alfabeto manual (A–Z y Ñ, también la J, la Ñ, la S, la X y la Z, que
llevan movimiento), los números del 0 al 10 y las 133 palabras. La app lo ejecuta con el intérprete de
TensorFlow Lite para Java (`org.tensorflow.lite.Interpreter`) desde Kotlin.

| Carpeta en la app | Señas | Qué mira el modelo |
|---|---|---|
| `app/src/main/assets/gesto/senas/` | 171: 27 letras, 11 números y 133 palabras | la seña completa: 32 cuadros × 138 números (las dos manos y dónde están respecto a la cara) |

La carpeta tiene tres archivos: `sena_clasificador.tflite` (el modelo), `etiquetas.txt` (una seña por
línea, en el mismo orden que las salidas del modelo) y `modelo_info.json` (tipo de modelo, tamaño de la
entrada, precisión y fecha).

La app usa además `app/src/main/assets/gesto/face_detection_short_range.tflite` (detector de cara de
MediaPipe, ~230 kB): la cara es la referencia para saber **dónde** se hace la seña.

## Entrenar el modelo desde los videos de la app

```
python extraer_senas.py
python entrenar_senas.py
```

Muchas señas llevan **movimiento** (casi todas las palabras y letras como la J o la Z), algunas usan **las
dos manos** y se hacen en un **lugar del cuerpo** (la boca, la frente, el pecho). Por eso el modelo no
mira un cuadro suelto sino la seña completa:

1. `extraer_senas.py` abre cada video de `app/src/main/res/raw/` (la lista sale de `VideosSenas.kt`: las
   171 señas) y, en cada cuadro, guarda las **dos manos** (MediaPipe Hand Landmarker, con cuál es la
   izquierda y cuál la derecha) y la **cara** (MediaPipe Face Detector). Resultado:
   `muestras/senas_crudo.npz`.
2. `caracteristicas_secuencia.py` (gemelo de `CaracteristicasSecuencia.kt`) convierte cada cuadro en
   138 números: por cada mano, si está, dónde está la muñeca y la punta del índice **respecto a la cara**
   (en anchos de cara), qué tan grande se ve y su forma (63 números: `caracteristicas.py`, gemelo de
   `CaracteristicasMano.kt`). La seña, desde que aparecen las manos hasta que se van, se lleva a
   **32 cuadros** repartidos de manera pareja (así no importa si se hizo rápido o despacio).
3. `entrenar_senas.py` multiplica cada seña 400 veces con variaciones realistas (la otra mano, el celular
   girado, brazos más cortos y manos más pequeñas como las de un niño, más rápido o más despacio, cuadros en
   que se pierde la mano, temblor de los puntos y las manos bajando al final), entrena una red
   **convolucional en el tiempo** (Conv1D) y la exporta a TensorFlow Lite en
   `app/src/main/assets/gesto/senas/`. Escribe `informe_senas.txt`.

Después, vuelve a compilar la app. **No hay que tocar código.**

**Si cambias `caracteristicas_secuencia.py` o `caracteristicas.py`, cambia también su gemelo en Kotlin y
vuelve a entrenar** (las pruebas `CaracteristicasSecuenciaTest` y `CaracteristicasManoTest` de la app lo
vigilan).

En la app, `SegmentadorSenas.kt` decide cuándo empieza y termina la seña: empieza cuando aparece una mano
y termina cuando las manos se bajan (medio segundo sin manos). Entonces el modelo dice qué seña es; si no
está seguro (menos de 50 %), muestra las tres opciones más probables en lugar de escribir una.

**Resultado del modelo que trae la app** (`informe_senas.txt`): 100 % con las señas originales y con la
validación, y 99,3 % en la prueba de estrés, con variaciones más fuertes que las del entrenamiento (top 3:
99,98 %). Por grupos, en la prueba de estrés: letras 98,4 %, números 96,4 % y palabras 99,7 %; la J, la Ñ,
la S, la X y la Z acertaron 30 de 30 cada una. Los errores más frecuentes son entre señas con la misma
forma de mano (N y Ñ, 5 y Amarillo, W y 8, 2 y V); por eso la app, cuando reconoce una de ellas, muestra
también la parecida («¿o era …?», ver `SenasParecidas.kt`).

> Se entrenó con Python 3.12, `tensorflow` 2.16.2 y `tf_keras` 2.16.0 (la app usa TensorFlow Lite 2.16.1).
> Con Keras 3 la conversión de las capas Conv1D a TensorFlow Lite puede fallar; por eso el script usa
> `tf_keras` si está instalado.

## Modo recolección de la app

En la app: **Seña a texto → mantener presionado el título → modo recolección.** Se escribe el nombre de
la seña, se toca **Grabar** y se hace la seña frente a la cámara (100 muestras por toma). Guarda la
**forma de la mano** (63 números, un cuadro a la vez), nunca fotos ni video, y **Enviar CSV** comparte el
archivo. Sirve para estudiar cómo hacen la seña otras personas; el modelo de la app se entrena con las
secuencias de los videos.

## Modelos anteriores (historia)

Antes del modelo único, la pantalla tuvo **tres modos con tres modelos**. Sus scripts siguen aquí como
referencia; lo que generan ya no lo usa la app.

- **Letras y números** (`python entrenar_desde_videos.py`, que usa `extraer_de_videos.py` y
  `entrenar_clasificador.py`): dos perceptrones multicapa que miraban UN cuadro (la forma de una mano,
  63 números), para 22 letras y para los números del 0 al 10. Las letras J, Ñ, S, X y Z no estaban porque
  se hacen con movimiento. Juntar letras y números en un solo modelo de una imagen confundía formas de mano
  casi iguales (2 y V, 0 y O, 3 y W). Informes: `informe_entrenamiento.txt`, `informe_letras.txt`,
  `informe_numeros.txt`.
- **Palabras** (`python extraer_palabras.py` y `python entrenar_palabras.py`): el mismo tipo de modelo de
  secuencias que usa hoy la app, pero solo con las 133 palabras. Informe: `informe_palabras.txt`.
- **Prueba técnica** (`python entrenar_clasificador.py --sintetico`): el primer paso, un modelo entrenado
  con manos **sintéticas** (puntos calculados con geometría, sin fotos ni personas) que contaba dedos
  levantados, de 0 a 5, para comprobar que la cadena completa funcionaba en el celular. No reconocía señas
  de la LSC.

El modelo único juntó todo en la red de secuencias: como ve el movimiento y dónde está la mano respecto a
la cara, distingue mejor las señas parecidas y reconoce también las letras con movimiento.

## Archivos

| Archivo | Para qué sirve |
|---|---|
| `extraer_senas.py` | Saca las dos manos y la cara, cuadro por cuadro, de los 171 videos de la app |
| `entrenar_senas.py` | Entrena y exporta el modelo de Seña a texto (`assets/gesto/senas/`) |
| `caracteristicas_secuencia.py` | Convierte cada cuadro en 138 números y la seña en 32 cuadros (gemelo de la app) |
| `caracteristicas.py` | Convierte los 21 puntos de una mano en 63 números (gemelo de la app) |
| `informe_senas.txt` | Precisión y señas que más se confunden en el modelo de la app |
| `muestras/` | `senas_crudo.npz` (manos y cara de los 171 videos) y los datos de los modelos anteriores |
| `extraer_de_videos.py`, `entrenar_desde_videos.py`, `entrenar_clasificador.py`, `mano_sintetica.py` | Modelos anteriores de letras, números y prueba técnica (historia) |
| `extraer_palabras.py`, `entrenar_palabras.py` | Modelo anterior de palabras (historia) |
| `informe_entrenamiento.txt`, `informe_letras.txt`, `informe_numeros.txt`, `informe_palabras.txt` | Informes de los modelos anteriores |
