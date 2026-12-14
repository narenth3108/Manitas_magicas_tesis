# Entrenamiento del modelo de Seña a texto

Esta carpeta NO forma parte de la app: es el taller donde se entrena el "cerebro" (modelo de
TensorFlow Lite) que la app usa para reconocer señas. Se corre en el computador con Python 3.10+.

```
pip install -r requirements.txt
```

## El modelo de la app

La pantalla **Seña a texto** tiene **un solo modelo** para las **170 señas del diccionario**: las 27
letras del alfabeto manual (A–Z y Ñ, también la J, la Ñ, la S, la X y la Z, que llevan movimiento), los
números del 0 al 10 y las 132 palabras, **más una clase extra, «Sin seña»**, para los movimientos que no son
ninguna seña. Arriba de la cámara el niño elige **Palabras, Números o Letras** y la app solo busca en ese
grupo. Es una red **Conv1D + GRU bidireccional**. La app lo ejecuta con
el intérprete de TensorFlow Lite para Java (`org.tensorflow.lite.Interpreter`) desde Kotlin, solo con
operaciones estándar (sin Flex).

| Carpeta en la app | Señas | Qué mira el modelo |
|---|---|---|
| `app/src/main/assets/gesto/senas/` | 170: 27 letras, 11 números y 132 palabras, más «Sin seña» | la seña completa: 32 cuadros × 138 números (las dos manos y dónde están respecto a la cara) |

La carpeta tiene tres archivos: `sena_clasificador.tflite` (el modelo), `etiquetas.txt` (una seña por
línea, en el mismo orden que las salidas del modelo; la última es `_sin_sena`) y `modelo_info.json`
(arquitectura, tamaño de la entrada, umbral de confianza, precisión y fecha).

La app usa además `app/src/main/assets/gesto/face_detection_short_range.tflite` (detector de cara de
MediaPipe, ~230 kB): la cara es la referencia para saber **dónde** se hace la seña.

## 1 de diciembre de 2026: prueba en el celular y nuevo entrenamiento

Al probar la app en el celular, la mayoría de las señas funcionaron, pero **54 fallaban**: no se escribían
o salía otra. Eran 47 palabras (Enojado, Comer, Calor, Adiós, Buenos días, Buenas noches, Gracias, No,
No entender, Repetir, Ayudar, Trabajar en grupo, Participar, Biblioteca, Cafetería, Lápiz, Borrador, Maleta,
Cartuchera, Compañero, Restaurante, Sala, Cocina, Estufa, Cama, Mesa, Vaso, Jabón, Toalla, Bañarse, Guardar
juguetes, Cabeza, Cabello, Oreja, Boca, Diente, Cuello, Hombros, Espalda, Me duele la cabeza, Peligro,
Cuidar, Saltar, Leer, Caballo, Pez y Amarillo) y 7 letras (M, Ñ, T, R, P, X y Z). Algunas salían como otra:
Calor → Gato, Repetir → Boca, Participar → Limpiar, Borrador → Escribir, Cartuchera → Frío, Cama → Cerrar,
Mesa → Abrir, Silla → Sentarse, Vaso → Escribir, Cabello → 0, Boca y Diente → Papá, Leer → Borrador.

Qué se cambió:

1. **Se quitó «Silla»** del diccionario: se hace igual que «Sentarse». El video sigue en
   `senas_crudo.npz`, pero `entrenar_senas.py` no la entrena (`QUITADAS`). Ahora son **170 señas**.
2. **Ya no hay «Todo» en el selector.** En la app queda **Palabras · Números · Letras** y cada grupo solo busca
   entre sus señas (`DecisionSena.filtrar`): con Palabras nunca sale un número ni una letra (Cabello ya no
   puede salir como 0). Por eso las pruebas nuevas (`prueba_grupos.py`, `evaluar_grupos.py`) prueban cada
   seña con su grupo, como la usa la app.
3. **Variaciones de "otra persona"** (`--persona 0.5`): en la mitad de los ejemplos la seña se hace como la
   haría alguien distinto a la persona de los videos:
   - **más cerca de la cara**: en el celular caben unas 3,5 caras de ancho y en los videos 6,5 (medido en las
     capturas de la app), así que la persona hace la seña más recogida;
   - **lo que queda fuera de la imagen no se ve**: un marco como el de la cámara de la app; la mano que se
     sale, en ese cuadro no está, y la seña empieza y termina donde se ve una mano;
   - **otra amplitud de movimiento** (70 % a 135 %) y **la forma de la mano un poco distinta** (cada punto
     corrido un poco, igual durante toda la seña: no es temblor, es otra mano haciendo la misma forma).
4. **Más ejemplos de todas las señas** (`--refuerzo-todas 2`): las 170 reciben 260 variaciones más «como otra
   persona», y las 54 que fallaron y las 7 con que se confundían (Gato, Papá, Limpiar, Escribir, Frío, Cerrar
   y Abrir) otras 260 (`--refuerzo-palabras 2`, lista `REFUERZO_PALABRAS`).
5. **Más ejemplos de «Sin seña»** (`--negativos 7`: 1 820 en vez de 1 040). Con tantos ejemplos de señas, el
   modelo empezó a escribir como seña más movimientos que no lo eran; con más «Sin seña» se corrigió.
6. Como son más de 100 000 secuencias, el entrenamiento se guarda en float16 y se le pasa a la red por lotes
   (`lotes`), para que quepa en un computador de 8 GB.

Antes de entrenar, con el modelo del 30 de noviembre, la prueba de "otra persona" ya apuntaba a lo mismo que
el celular: de las 35 señas con menos aciertos, 16 eran de las que fallaron (46 %, cuando son el 32 % de
todas), y las dos peores, Mesa y Buenos días, estaban entre ellas.

**Resultados** (mismas pruebas para todos los modelos, sin «Silla»; `evaluar_modelo.py`, `evaluar_grupos.py`,
`evaluar_movimiento.py` y `evaluar_numeros.py`). La columna del medio es un primer reentrenamiento que solo
reforzaba las 54 señas (`--refuerzo-todas 1 --negativos 4`):

| Prueba | 30 de noviembre | 1 dic., solo las 54 | **1 dic., todas** |
|---|:-:|:-:|:-:|
| Estrés, una predicción (5 100) | 99,8 % | 99,9 % | **99,9 %** |
| Estrés + aumento cinemático (5 100) | 99,7 % | 99,8 % | **99,8 %** |
| Decisión de la app sin filtrar por grupo (1 700): se escriben / correctas | 99,1 % / 100 % | 99,4 % / 99,9 % | **99,4 % / 100 %** |
| Cada seña con su grupo, estrés: Palabras / Números / Letras | 99,6 % / 98,2 % / 100 % | 99,8 % / 98,2 % / 100 % | **99,8 % / 100 % / 100 %** |
| Cada seña con su grupo, «otra persona» | 96,3 % / 94,5 % / 97,8 % | 99,8 % / 97,3 % / 99,6 % | **99,9 % / 99,1 % / 99,6 %** |
| Cada seña con su grupo, «otra persona, más fuerte» | 96,4 % / 93,6 % / 98,1 % | 99,6 % / 96,4 % / 100 % | **99,8 % / 95,5 % / 100 %** |
| Las 54 que fallaron en el celular, «otra persona, más fuerte» | 95,9 % | 99,6 % | **99,8 %** |
| Señas con la misma forma separadas por el movimiento (580): sin filtrar / su grupo | 96,6 % / 97,6 % | 98,3 % / 98,8 % | **98,6 % / 99,3 %** |
| Números, estrés (220): escritos con «Números» (correctas) | 95,9 % (100 %) | 98,2 % (100 %) | **97,7 % (100 %)** |
| 100 movimientos que no son seña: escritos como seña | 5 | 3 | **2** |
| Tamaño | 1 339 kB | 1 338 kB | 1 338 kB |

Entrenamiento: 115 960 secuencias; se detuvo solo en la época 41 (de 60) porque la validación ya no
mejoraba. (`informe_senas.txt` es ahora el informe del modelo de la app, el de la segunda ronda de abajo.)

**Ojo con estos números.** Las pruebas de "otra persona" usan el mismo tipo de variaciones con que ahora se
entrena, así que era de esperar que el modelo nuevo subiera ahí: muestran que el modelo anterior era débil con
esas variaciones y que el nuevo ya no, pero **no dicen cuántas de las 54 señas funcionan ahora con una persona
real**. Eso solo se sabe probando en el celular. Si alguna sigue fallando, lo que más ayuda es tener
ejemplos reales de esas señas hechas por otras personas. El modo recolección de la app (abajo) todavía guarda
una sola imagen de la mano, así que para eso habría que cambiarlo para que guarde la seña completa.

Ese modelo («1 dic., todas») se siguió entrenando en dos rondas más; el de la app es el de la segunda ronda
(sección siguiente). Las secciones de abajo describen cómo se llegó al modelo del 30 de noviembre, que es la
base de todos estos.

## Seguir entrenando: dos rondas más (el modelo de la app)

Después se siguió entrenando la red para que reconozca mejor todas las señas, en dos rondas:

1. **Primera ronda** (desde cero, 60 épocas), con tres cambios en `entrenar_senas.py`:
   - los ejemplos de «Sin seña» también se hacen «como otra persona» (`sin_sena(..., persona=...)`), para que
     la red no aprenda que esas variaciones quieren decir "es una seña";
   - el refuerzo de los números y sus contrafactuales (1/6, 2/7, 3/8…) se hace casi siempre «como otra
     persona» (probabilidad 0,8), porque los números eran lo que más bajaba en la prueba «otra persona, más
     fuerte»;
   - al terminar se guardan los pesos de la red (`--pesos`, por defecto `muestras/pesos_senas.weights.h5`).
2. **Segunda ronda** (`--continuar`): la red no empieza de cero. Carga los pesos de la primera ronda y sigue
   aprendiendo con variaciones nuevas (`--semilla 12`) y una tasa de aprendizaje menor (`--tasa 0.0003`). Se
   detuvo sola en la época 11 y se quedó con la de mejor validación (la 3). **Este es el modelo de la app**, y
   sus pesos son los que quedan en `muestras/pesos_senas.weights.h5`.

**Resultados** (las mismas pruebas de la tabla anterior, más una prueba de 600 movimientos que no son seña,
`evaluar_no_senas.py`: 300 normales y 300 «como otra persona», con cada grupo del selector):

| Prueba | 1 dic., todas | **Segunda ronda (app)** |
|---|:-:|:-:|
| Estrés, una predicción (5 100) | 99,9 % | **99,9 %** |
| Estrés + aumento cinemático (5 100) | 99,8 % | **99,9 %** |
| Decisión de la app sin filtrar por grupo (1 700): se escriben / correctas | 99,4 % / 100 % | **99,5 % / 100 %** |
| Cada seña con su grupo, estrés: Palabras / Números / Letras | 99,8 % / 100 % / 100 % | **99,9 % / 100 % / 100 %** |
| Cada seña con su grupo, «otra persona» | 99,9 % / 99,1 % / 99,6 % | **99,8 % / 99,1 % / 99,3 %** |
| Cada seña con su grupo, «otra persona, más fuerte» | 99,8 % / 95,5 % / 100 % | **100 % / 96,4 % / 100 %** |
| Las 54 que fallaron en el celular, «otra persona, más fuerte» | 99,8 % | **100 %** |
| Señas con la misma forma separadas por el movimiento (580): sin filtrar / su grupo | 98,6 % / 99,3 % | **98,6 % / 99,7 %** |
| Números, estrés (220): escritos con «Números» (correctas) | 97,7 % (100 %) | **97,7 % (100 %)** |
| 100 movimientos que no son seña: escritos como seña | 2 | **2** |
| 600 movimientos que no son seña, escritos como seña: sin filtrar / Palabras / Números / Letras | 25 / 23 / 2 / 5 | **19 / 16 / 2 / 1** |
| Tamaño | 1 338 kB | 1 338 kB |

Lo que más cambió es que **escribe menos palabras cuando la persona no está haciendo una seña** (con
Palabras, 16 de 600 en vez de 23). En lo demás las dos quedan prácticamente iguales: las pruebas con
variaciones de los videos ya están cerca del 100 %, así que más rondas con las mismas variaciones casi no
cambian nada. Lo que de verdad dice si mejoró es volver a probar en el celular, y lo que más ayudaría ahora
son ejemplos reales de las señas hechas por otras personas.

Para hacer otra ronda desde el modelo de la app, conviene dejar el resultado en otra carpeta y compararlo
antes de reemplazar el de la app:

```
python entrenar_senas.py --continuar muestras/pesos_senas.weights.h5 --semilla 13 --salida ronda3 --pesos ronda3/pesos.weights.h5 --informe ronda3/informe.txt
python evaluar_grupos.py ../app/src/main/assets/gesto/senas ronda3
```

(Cada ronda con otra `--semilla`, para que vea variaciones nuevas. Sin `--salida`, el modelo nuevo reemplaza
directamente al de la app.)

## Entrenar el modelo desde los videos de la app

```
python extraer_senas.py
python entrenar_senas.py
```

Muchas señas llevan **movimiento** (casi todas las palabras y letras como la J o la Z), algunas usan **las
dos manos** y se hacen en un **lugar del cuerpo** (la boca, la frente, el pecho). Por eso el modelo no
mira un cuadro suelto sino la seña completa:

1. `extraer_senas.py` abre cada video de `app/src/main/res/raw/` (la lista sale de `VideosSenas.kt`: las
   170 señas) y, en cada cuadro, guarda las **dos manos** (MediaPipe Hand Landmarker, con cuál es la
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

   Con las letras pasaba lo mismo. La mano en **A** (puño con el pulgar arriba) es la misma del **10**, que
   se hace girándola, y la que queda quieta al final de **Prima, Tía y Hermana**; la **Ñ** es la N con
   movimiento y **Amarillo** es el 5 girando la mano. El 10, la Ñ y Amarillo sin movimiento seguían siendo 10,
   Ñ y Amarillo, y la A quieta recortada del final de Tía (una A real de otra grabación) solo salía como A en
   3 de 20 variaciones: el modelo la llamaba 10, Y o «no estoy seguro». Para estas parejas el movimiento
   incluye el recorrido de la muñeca, así que se quita y se pone moviendo también la muñeca
   (`quitar_movimiento_general` y `poner_movimiento_general`), y se agregan como ejemplos de A los tramos
   quietos en A del final de Prima y Hermana (videos reales). El de Tía se deja solo para la prueba.

   **Señas cortadas** (30 de noviembre): en la app, la seña empieza cuando la cámara ve la mano; si la mano
   entra tarde al cuadro, falta el comienzo. Por eso cada variación puede perder hasta el **25 % del
   comienzo** y el **20 % del final** (antes, 12 % y 10 %; `--recorte-inicio` y `--recorte-fin`).

   Además genera **1 040 ejemplos de «Sin seña»** (`--negativos 4`, cuatro por cada 260; antes eran 520): trozos de
   señas distintas pegados y cuadros sueltos revueltos. Entrena la red **Conv1D + GRU bidireccional** (BatchNormalization, SpatialDropout1D y
   Dropout; la GRU con `unroll=True` y `reset_after=True`), la exporta a TensorFlow Lite con
   `TFLITE_BUILTINS` (comprueba que no queden operaciones Flex y que el `.tflite` dé lo mismo que el
   modelo original) y la deja en `app/src/main/assets/gesto/senas/`. Escribe `informe_senas.txt`.
4. `evaluar_modelo.py` compara modelos con **las mismas pruebas** (sirve para decidir cuál va a la app),
   `evaluar_numeros.py` mide los números con la decisión de la app, eligiendo «Todo» o «Números», y
   `evaluar_movimiento.py` comprueba que las señas con la misma forma de mano (1/6, 2/7, 3/8, 4/9, A/10, N/Ñ
   y 5/Amarillo) se separen **por el movimiento**, y que la A quieta de Tía salga como A.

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
**selector «Palabras · Números · Letras»**: la app solo considera las señas del grupo elegido (y «Sin seña»),
así que un 2 no puede salir como V, ni un 5 como Amarillo, ni Cabello como 0. (Hasta el 30 de noviembre había
también una opción «Todo»; en las pruebas de abajo, «Todo» quiere decir sin filtrar por grupo.)

**Resultado del modelo del 30 de noviembre**: 100 % con las señas originales, 99,9 % en
la validación y **99,8 %** en la prueba de estrés, con variaciones más fuertes que las del entrenamiento
(top 3: 100 %); también **99,8 %** si a la prueba de estrés se le suma el aumento cinemático. Por grupos, en
la prueba de estrés: letras 99,6 %, números 98,5 % y palabras **100 %**. Con la decisión de la app, de 1 710
señas de la prueba de estrés escribió el **99,0 %** y acertó el **100 %** de las que escribió (las demás las
dejó como «no estoy seguro»); de 100 movimientos que no son seña, escribió **cuatro** como si fueran una
seña. Pesa 1 339 kB y tarda unos 0,5 ms por predicción en el computador (2,3 ms las cinco). Los 8 errores
de la prueba de estrés fueron todos entre señas con la misma forma de mano (W → 3, 2 → V, 7 → 2, 1 → 6); por
eso la app, cuando reconoce una de las parecidas, muestra también la otra («¿o era …?», ver
`SenasParecidas.kt`).

**Revisión seña por seña** (30 de noviembre): a cada una de las 171 señas se le aplicaron variaciones como
las de otra persona, distintas o más fuertes que las del entrenamiento: otro lugar (±0,35 anchos de cara),
mano de 0,75 a 1,3 veces más grande, brazos más cortos o más largos, de la mitad al doble de velocidad, la
mano girada ±25°, ruido en los dedos, todo junto, y la seña sin el 15–25 % del comienzo o del final. El
modelo anterior acertaba el 100 % en todas menos en las señas cortadas (89,6 %, con 8 señas mal escritas,
como Tía → Prima o Llamar a mamá → Mamá); el del 30 de noviembre acierta entre 98,7 % y 100 % en todas y **no escribe
ninguna seña equivocada**: cuando duda, dice «no estoy seguro».

**Las señas que solo cambian por el movimiento** (`evaluar_movimiento.py`): para cada pareja (1/6, 2/7,
3/8, 4/9, A/10, N/Ñ y 5/Amarillo) se prueban los dos videos originales, el video con movimiento sin el
movimiento (debe salir la seña quieta) y el video quieto con el movimiento de su pareja (debe salir la seña
con movimiento), más la A quieta del final de Tía; son 29 casos con 20 variaciones de estrés cada uno y la
decisión de la app, y la amplitud y el momento del movimiento son distintos de los del entrenamiento. Con
«Todo», el modelo del 24 de noviembre escribía bien el 50,9 % de las 580 señas y el que solo corregía los
números, el 69,8 %, y el que corregía también las letras, el 93,6 %; el del 30 de noviembre, el **96,6 %** (97,6 %
eligiendo el grupo de la seña), sin ninguna seña equivocada: los casos que no acierta quedan en «no estoy
seguro». Antes, el 10, la Ñ y Amarillo sin movimiento seguían saliendo como 10, Ñ y Amarillo (0 de 20);
ahora salen como A, N y 5 (20 de 20 cada uno). La A quieta de Tía, que el modelo no vio al entrenar, sale como A en **20 de 20** (antes 3 de 20
con «Todo» y 4 de 20 con «Letras», donde la confundía con la Y). Lo más difícil sigue siendo el 3, que con
«Todo» a veces queda en «no estoy seguro» por su parecido con la W.

**Los números** (`evaluar_numeros.py`, 220 números de la prueba de estrés con la decisión de la app): con
«Todo», la red sin refuerzo escribía el 79,1 % y acertaba el 97,1 % (confundía el 5 con Amarillo y el 3 con
la W); con el refuerzo, el 90,0 % y el 99,0 %; el modelo del 30 de noviembre escribe el 94,5 % y acierta el 99,5 %.
Eligiendo «Números» arriba de la cámara, escribe el **97,7 %** y acierta el **100 %**. Escribe un poco menos que el
modelo con refuerzo porque ya no se apoya en detalles de cada grabación (que en estas variaciones de los
mismos videos sí le servían) y, cuando el movimiento no se ve claro, prefiere decir «no estoy seguro».

### Comparación con el modelo anterior (mismas pruebas, `evaluar_modelo.py`)

| Prueba | Conv1D anterior (171 clases) | Conv1D + Bi-GRU, 260 por seña | + refuerzo de números | + contrafactuales de 1/6, 2/7, 3/8 y 4/9 | + contrafactuales de A/10, N/Ñ y 5/Amarillo | **+ señas cortadas y más «Sin seña» (30 nov.)** |
|---|---|---|---|---|---|---|
| Estrés (1 predicción) | 99,3 % | 99,2 % | 99,6 % | 99,6 % | 99,6 % | **99,8 %** |
| Estrés + aumento cinemático | 96,0 % | 99,1 % | 99,6 % | 99,6 % | 99,7 % | **99,8 %** |
| Decisión de la app: se escriben / correctas | 95,5 % / 99,4 % | 93,9 % / 99,7 % | 94,4 % / 99,9 % | 95,1 % / 99,8 % | 94,4 % / **100 %** | **99,0 % / 100 %** |
| 100 movimientos que no son seña: escritos como seña | 25 | **1** | 2 | 2 | 4 | 4 |
| Señas con la misma forma separadas por el movimiento (`evaluar_movimiento.py`, 580 señas, «Todo») | — | — | 50,9 % | 69,8 % | 93,6 % | **96,6 %** |
| Señas sin el 15–25 % del comienzo o del final (684) | — | — | — | — | 89,6 % | **98,7 %** |
| Tamaño del `.tflite` | 2 002 kB | 1 339 kB | 1 339 kB | 1 339 kB | 1 339 kB | 1 339 kB |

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
| `extraer_senas.py` | Saca las dos manos y la cara, cuadro por cuadro, de los videos de la app |
| `entrenar_senas.py` | Entrena y exporta el modelo de Seña a texto (`assets/gesto/senas/`); con `--continuar` sigue entrenando desde unos pesos guardados |
| `aumento_cinematico.py` | Aumento cinemático: tiempo deformado, desplazamiento, rotación 3D y ruido |
| `evaluar_modelo.py` | Compara modelos `.tflite` con las mismas pruebas (aunque tengan listas de señas distintas) |
| `evaluar_grupos.py` | Compara modelos como los usa la app: cada seña con su grupo (Palabras · Números · Letras), con la prueba de estrés y la de «otra persona» |
| `prueba_grupos.py` | El filtro por grupo (igual que `DecisionSena.filtrar`) y las cuentas de esas pruebas |
| `evaluar_numeros.py` | Mide los números con la decisión de la app, con «Todo» y con «Números» |
| `pares_movimiento.py` | Arma los videos contrafactuales de 1/6, 2/7, 3/8, 4/9, A/10, N/Ñ y 5/Amarillo (la mano quieta o con el movimiento de la pareja) y recorta la A quieta del final de Prima y Hermana |
| `evaluar_movimiento.py` | Comprueba que las señas con la misma forma de mano se separen por el movimiento |
| `evaluar_no_senas.py` | Cuenta cuántas veces el modelo escribe una seña con 600 movimientos que no son seña (sin filtrar y con cada grupo) |
| `caracteristicas_secuencia.py` | Convierte cada cuadro en 138 números y la seña en 32 cuadros (gemelo de la app) |
| `caracteristicas.py` | Convierte los 21 puntos de una mano en 63 números (gemelo de la app) |
| `informe_senas.txt` | Precisión y señas que más se confunden en el modelo de la app |
| `muestras/` | `senas_crudo.npz` (manos y cara de los 171 videos; «Silla» no se entrena), `pesos_senas.weights.h5` (los pesos de la red del modelo de la app, para seguir entrenándola con `--continuar`) y los datos de los modelos anteriores |
| `extraer_de_videos.py`, `entrenar_desde_videos.py`, `entrenar_clasificador.py`, `mano_sintetica.py` | Modelos anteriores de letras, números y prueba técnica (historia) |
| `entrenar_senas_cnn_anterior.py` | Modelo único convolucional anterior (historia) |
| `extraer_palabras.py`, `entrenar_palabras.py` | Modelo anterior de palabras (historia) |
| `informe_entrenamiento.txt`, `informe_letras.txt`, `informe_numeros.txt`, `informe_palabras.txt` | Informes de los modelos anteriores |
