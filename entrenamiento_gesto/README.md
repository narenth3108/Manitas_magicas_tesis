# Entrenamiento del modelo de Seña a texto

Esta carpeta NO forma parte de la app: es el taller donde se entrena el "cerebro" (modelo de
TensorFlow Lite) que la app usa para reconocer señas. Se corre en el computador con Python 3.10+.

```
pip install -r requirements.txt
```

## El modelo de la app

La pantalla **Seña a texto** tiene **un solo modo y un solo modelo** para las **171 señas del
diccionario**: las 27 letras del alfabeto manual (A–Z y Ñ, también la J, la Ñ, la S, la X y la Z, que
llevan movimiento), los números del 0 al 10 y las 133 palabras, **más una clase extra, «Sin seña»**, para
los movimientos que no son ninguna seña. Es una red **Conv1D + GRU bidireccional**. La app lo ejecuta con
el intérprete de TensorFlow Lite para Java (`org.tensorflow.lite.Interpreter`) desde Kotlin, solo con
operaciones estándar (sin Flex).

| Carpeta en la app | Señas | Qué mira el modelo |
|---|---|---|
| `app/src/main/assets/gesto/senas/` | 171: 27 letras, 11 números y 133 palabras, más «Sin seña» | la seña completa: 32 cuadros × 138 números (las dos manos y dónde están respecto a la cara) |

La carpeta tiene tres archivos: `sena_clasificador.tflite` (el modelo), `etiquetas.txt` (una seña por
línea, en el mismo orden que las salidas del modelo; la última es `_sin_sena`) y `modelo_info.json`
(arquitectura, tamaño de la entrada, umbral de confianza, precisión y fecha).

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
3. `entrenar_senas.py` multiplica cada seña **260 veces sin grabar videos nuevos**. Cada variación junta
   dos cosas:
   - variaciones de la escena: la otra mano (espejo), el celular girado, brazos más cortos y manos más
     pequeñas como las de un niño, cuadros en que se pierde la mano, temblor de los puntos y las manos
     bajando al final;
   - el **aumento cinemático** (`aumento_cinematico.py`), sobre los 138 números ya normalizados:
     a) **tiempo deformado**: la seña dura entre 80 % y 120 % y cada tramo va a su propia velocidad;
     b) **desplazamiento** de ± 0,15 anchos de cara, solo en la ubicación (muñeca e índice);
     c) **rotación 3D** de ± 10° de la forma de la mano alrededor de la muñeca y **ruido** de 0,004.
     Las manos que no están quedan siempre en 0,0.

   A los **11 números** y a las señas que se hacen con su misma forma de mano (**V, W, Z, O y Amarillo**)
   les da 520 variaciones más, un poco más fuertes (`--refuerzo-numeros 3`): eran las que más se
   confundían entre sí (2 y V, 3 y W, 5 y Amarillo).

   **El 1 y el 6, el 2 y el 7, el 3 y el 8, el 4 y el 9** tienen la misma forma de mano: en los videos, el
   6, el 7, el 8 y el 9 se hacen con la forma del 1, el 2, el 3 y el 4 **doblando dos veces los dedos**. Como
   hay un solo video de cada uno, el modelo anterior los separaba por detalles de cada grabación (la altura,
   el giro o el tamaño de la mano) y no por el movimiento: al quitarle al 6 el movimiento seguía diciendo 6,
   y al ponerle al 1 el movimiento del 6 seguía diciendo 1. `pares_movimiento.py` arma, con los 21 puntos de
   la mano, **videos contrafactuales**: el 6 con la mano quieta se entrena como 1, y el 1 con el movimiento
   del 6 (completo, más suave o con un solo doblez) se entrena como 6; lo mismo con 2/7, 3/8 y 4/9. Esos
   videos reemplazan la mayor parte del refuerzo de esos ocho números, así que los dos "estilos" de
   grabación aparecen en las dos clases y **lo único que los separa es el movimiento**
   (`--sin-pares-movimiento` lo desactiva).

   Además genera ejemplos de **«Sin seña»**: trozos de
   señas distintas pegados y cuadros sueltos revueltos. Entrena la red **Conv1D + GRU bidireccional** (BatchNormalization, SpatialDropout1D y
   Dropout; la GRU con `unroll=True` y `reset_after=True`), la exporta a TensorFlow Lite con
   `TFLITE_BUILTINS` (comprueba que no queden operaciones Flex y que el `.tflite` dé lo mismo que el
   modelo original) y la deja en `app/src/main/assets/gesto/senas/`. Escribe `informe_senas.txt`.
4. `evaluar_modelo.py` compara modelos con **las mismas pruebas** (sirve para decidir cuál va a la app),
   `evaluar_numeros.py` mide los números con la decisión de la app, eligiendo «Todo» o «Números», y
   `evaluar_movimiento.py` comprueba que 1/6, 2/7, 3/8 y 4/9 se separen **por el movimiento**.

   El modelo de la app se entrena con la semilla 11 (`--semilla 11`, la que trae el script) y las pruebas
   usan siempre la misma semilla (`--semilla-pruebas 7`), para que los informes de distintos modelos se
   puedan comparar.

Después, vuelve a compilar la app. **No hay que tocar código.**

**Si cambias `caracteristicas_secuencia.py` o `caracteristicas.py`, cambia también su gemelo en Kotlin y
vuelve a entrenar** (las pruebas `CaracteristicasSecuenciaTest` y `CaracteristicasManoTest` de la app lo
vigilan).

En la app, `SegmentadorSenas.kt` decide cuándo empieza y termina la seña: empieza cuando aparece una mano
y termina cuando las manos se bajan (medio segundo sin manos). Entonces `DecisionSena.kt` mira la seña
**cinco veces**, recortada de cinco maneras (completa, sin el 10 % del comienzo, sin el 10 % del final, sin
el 5 % de cada lado y sin el 10 % de cada lado), y **solo escribe la seña si las cinco respuestas coinciden
y la confianza promedio es de 85 % o más**. Si gana «Sin seña», no escribe nada y pide repetirla; si no
está segura, muestra las tres señas más probables para que el niño elija. Arriba de la cámara hay un
**selector «Todo · Letras · Números · Palabras»**: con un grupo elegido, la app solo considera las señas de
ese grupo (y «Sin seña»), así que un 2 no puede salir como V ni un 5 como Amarillo.

**Resultado del modelo que trae la app** (`informe_senas.txt`): 100 % con las señas originales y con la
validación, y **99,6 %** en la prueba de estrés, con variaciones más fuertes que las del entrenamiento
(top 3: 100 %); también **99,6 %** si a la prueba de estrés se le suma el aumento cinemático. Por grupos, en
la prueba de estrés: letras 99,4 %, números 97,6 % y palabras 99,8 %. Con la decisión de la app, de 1 710
señas de la prueba de estrés escribió el 95,1 % y acertó el **99,8 %** de las que escribió (las demás las
dejó como «no estoy seguro»); de 100 movimientos que no son seña, escribió **dos** como si fueran una seña.
Pesa 1 339 kB y tarda unos 0,5 ms por predicción en el computador (2,3 ms las cinco). Los errores más
frecuentes siguen siendo entre señas con la misma forma de mano (N y Ñ, 2 y V); por eso la app, cuando
reconoce una de ellas, muestra también la parecida («¿o era …?», ver `SenasParecidas.kt`).

**Los números que solo cambian por el movimiento** (`evaluar_movimiento.py`): para cada pareja se prueban
los dos videos originales, el video con movimiento sin el movimiento (debe salir la seña quieta) y el
video quieto con el movimiento de su pareja (debe salir la seña con movimiento), con 20 variaciones de
estrés por caso y la decisión de la app; la amplitud y el momento del movimiento son distintos de los del
entrenamiento. El modelo anterior escribía bien el 57,5 % de las 320 señas: el 6 sin movimiento lo seguía
llamando 6 y el 1 con el movimiento del 6 lo seguía llamando 1 (0 de 20 en los dos casos), y lo mismo con
2/7 y 3/8. El de la app escribe bien el **90,0 %** con «Todo» y el **98,1 %** con «Números» (6 sin
movimiento → 1: 19 de 20; 1 con movimiento → 6: 20 de 20). Lo más difícil sigue siendo el 3, que con
«Todo» a veces queda en «no estoy seguro» por su parecido con la W.

**Los números** (`evaluar_numeros.py`, 220 números de la prueba de estrés con la decisión de la app): con
«Todo», la red sin refuerzo escribía el 79,1 % y acertaba el 97,1 % (confundía el 5 con Amarillo y el 3 con
la W); con el refuerzo, el 90,0 % y el 99,0 %; el modelo de la app escribe el 82,3 % y acierta el 98,9 %.
Eligiendo «Números» arriba de la cámara, escribe el 94,1 % y acierta el 99,5 %. Escribe un poco menos que
el modelo anterior porque ya no se apoya en detalles de cada grabación (que en estas variaciones de los
mismos videos sí le servían) y, cuando el movimiento no se ve claro, prefiere decir «no estoy seguro».

### Comparación con el modelo anterior (mismas pruebas, `evaluar_modelo.py`)

| Prueba | Conv1D anterior (171 clases) | Conv1D + Bi-GRU, 50 por seña | Conv1D + Bi-GRU, 260 por seña | Conv1D + Bi-GRU + refuerzo de números | **+ contrafactuales de 1/6, 2/7, 3/8 y 4/9 (app)** |
|---|---|---|---|---|---|
| Estrés (1 predicción) | 99,3 % | 98,4 % | 99,2 % | **99,6 %** | **99,6 %** |
| Estrés + aumento cinemático | 96,0 % | 98,2 % | 99,1 % | **99,6 %** | **99,6 %** |
| Decisión de la app: se escriben / correctas | 95,5 % / 99,4 % | 91,8 % / 99,0 % | 93,9 % / 99,7 % | 94,4 % / **99,9 %** | **95,1 %** / 99,8 % |
| 100 movimientos que no son seña: escritos como seña | 25 | 4 | **1** | 2 | 2 |
| 1/6, 2/7, 3/8 y 4/9 separados por el movimiento (`evaluar_movimiento.py`, «Todo») | — | — | — | 57,5 % | **90,0 %** |
| Tamaño del `.tflite` | 2 002 kB | 1 339 kB | 1 339 kB | 1 339 kB | 1 339 kB |

La red anterior se caía más cuando la seña cambiaba de velocidad, de lugar o de ángulo (estrés +
cinemático) y escribía una seña en 25 de 100 movimientos que no eran seña. La nueva aguanta mejor esos
cambios y casi nunca escribe algo que no se hizo. **Ojo:** todas estas pruebas son variaciones de los
videos de la app (una sola persona); cuánto mejora con otra persona frente a la cámara se mide en el
celular.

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

- **Modelo único convolucional** (`entrenar_senas_cnn_anterior.py`, informe en la tabla de arriba): la
  primera versión del modelo único, una red Conv1D con 400 variaciones por seña y sin la clase «Sin seña».
  Al probarla con una persona frente a la cámara confundía señas y, como no tenía forma de decir «esto no
  es una seña», cualquier movimiento terminaba en una seña o en tres opciones. Por eso se pasó a la red
  Conv1D + Bi-GRU con el aumento cinemático, la clase «Sin seña» y la decisión con cinco recortes.

## Archivos

| Archivo | Para qué sirve |
|---|---|
| `extraer_senas.py` | Saca las dos manos y la cara, cuadro por cuadro, de los 171 videos de la app |
| `entrenar_senas.py` | Entrena y exporta el modelo de Seña a texto (`assets/gesto/senas/`) |
| `aumento_cinematico.py` | Aumento cinemático: tiempo deformado, desplazamiento, rotación 3D y ruido |
| `evaluar_modelo.py` | Compara modelos `.tflite` con las mismas pruebas |
| `evaluar_numeros.py` | Mide los números con la decisión de la app, con «Todo» y con «Números» |
| `pares_movimiento.py` | Arma los videos contrafactuales de 1/6, 2/7, 3/8 y 4/9 (la mano quieta o con el movimiento de la pareja) |
| `evaluar_movimiento.py` | Comprueba que 1/6, 2/7, 3/8 y 4/9 se separen por el movimiento |
| `caracteristicas_secuencia.py` | Convierte cada cuadro en 138 números y la seña en 32 cuadros (gemelo de la app) |
| `caracteristicas.py` | Convierte los 21 puntos de una mano en 63 números (gemelo de la app) |
| `informe_senas.txt` | Precisión y señas que más se confunden en el modelo de la app |
| `muestras/` | `senas_crudo.npz` (manos y cara de los 171 videos) y los datos de los modelos anteriores |
| `extraer_de_videos.py`, `entrenar_desde_videos.py`, `entrenar_clasificador.py`, `mano_sintetica.py` | Modelos anteriores de letras, números y prueba técnica (historia) |
| `entrenar_senas_cnn_anterior.py` | Modelo único convolucional anterior (historia) |
| `extraer_palabras.py`, `entrenar_palabras.py` | Modelo anterior de palabras (historia) |
| `informe_entrenamiento.txt`, `informe_letras.txt`, `informe_numeros.txt`, `informe_palabras.txt` | Informes de los modelos anteriores |
