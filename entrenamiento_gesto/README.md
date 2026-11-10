# Entrenamiento del clasificador de Seña a texto

Esta carpeta NO forma parte de la app: es el taller donde se entrenan los "cerebros" (modelos de
TensorFlow Lite) que la app usa para reconocer señas. Se corre en el computador con Python 3.10+.

```
pip install -r requirements.txt
```

## Cómo funciona (en una línea)

La cámara ve la mano → **MediaPipe** saca 21 puntos → `caracteristicas.py` los convierte en 63 números
(sin importar dónde está la mano ni qué tan cerca) → el **clasificador** dice qué seña es.
`caracteristicas.py` es gemelo de `CaracteristicasMano.kt` en la app: **si cambias uno, cambia el otro
y vuelve a entrenar** (hay una prueba en la app que lo vigila: `CaracteristicasManoTest`).

## Los dos modelos de la app

La pantalla **Seña a texto** tiene dos modos, y cada uno usa su propio modelo:

| Modo | Carpeta en la app | Señas |
|---|---|---|
| 🔤 Letras | `app/src/main/assets/gesto/letras/` | 22 letras: A B C D E F G H I K L M N O P Q R T U V W Y |
| 🔢 Números | `app/src/main/assets/gesto/numeros/` | 0 1 2 3 4 5 6 7 8 9 10 |

Se separaron porque algunas letras y números tienen casi la misma forma de mano (2 y V, 0 y O, 3 y W):
juntos en un solo modelo se confundían. Las letras **J, Ñ, S, X y Z** no están porque se hacen con
movimiento y este clasificador mira un solo cuadro.

Cada carpeta tiene tres archivos: `sena_clasificador.tflite` (el modelo), `etiquetas.txt` (una seña por
línea, en el mismo orden que las salidas del modelo) y `modelo_info.json` (estado: `sin_validar` o `validado`).

## 1. Entrenar desde los videos de la app (así se hicieron los modelos actuales)

```
python entrenar_desde_videos.py
```

Hace todo en un paso:

1. `extraer_de_videos.py` abre cada video de `app/src/main/res/raw/` (números y letras), le pasa
   MediaPipe a cada cuadro (el mismo `hand_landmarker.task` de la app) y se queda con los cuadros en que la
   **muñeca está quieta**: es el momento en que se sostiene la seña. Se descartan los cuadros en que la mano
   sube o baja y los que quedan lejos de la forma típica de la seña. Resultado: `muestras/letras.csv` y
   `muestras/numeros.csv`, con el mismo formato que el modo recolección de la app.
2. `entrenar_clasificador.py` entrena cada modelo y lo deja en su carpeta de la app.
3. Escribe `informe_entrenamiento.txt` (resumen) e `informe_letras.txt` / `informe_numeros.txt`
   (precisión y matriz de confusión de cada modelo).

Después, vuelve a compilar la app. **No hay que tocar código.**

> **Ojo con los números del informe.** Los videos son de **una sola persona** y hay **una sola toma por
> seña**, así que la validación se hace con el final de cada toma: la precisión sale optimista. La
> *prueba de estrés* (validación con espejo, giros de hasta ±25° y el doble de ruido) da una idea de la
> robustez, pero **la prueba real es con otras personas frente al celular**. Por eso la app muestra la
> etiqueta «🧪 Sin validar».

## 2. Mejorar los modelos con muestras grabadas en la app

**Necesitas:** la persona experta en LSC (o varias personas) y un celular con la app.

1. En la app: **Seña a texto → mantener presionado el título → modo recolección.**
2. Escribe el nombre de la seña **igual que en `etiquetas.txt`** (`A`, `B`, … o `0`, `1`, …), toca
   **Grabar** y haz la seña frente a la cámara (100 muestras por toma).
3. Para cada seña: **mínimo 3 tomas**, cambiando un poco el ángulo, la distancia y la posición; y si se
   puede, con **2 o más personas** (manos de niño y de adulto). Mientras más variedad, mejor generaliza.
4. **Enviar CSV** → copia el archivo a esta carpeta.
5. Entrena cada modelo juntando las muestras de los videos con las nuevas (separa letras y números en
   archivos distintos, o pasa los dos CSV y la carpeta de salida):
   ```
   python entrenar_clasificador.py --muestras muestras/letras.csv mis_letras.csv --salida ../app/src/main/assets/gesto/letras
   python entrenar_clasificador.py --muestras muestras/numeros.csv mis_numeros.csv --salida ../app/src/main/assets/gesto/numeros
   ```
   Con varias tomas por seña, el script separa la validación por **tomas completas** (no por cuadros
   sueltos), así que la precisión es más honesta.
6. Cuando la experta pruebe el modelo en el celular y lo apruebe, se marca como validado:
   ```
   python entrenar_clasificador.py --muestras ... --salida ... --validado-por "Nombre de la experta"
   ```
   La app quita la etiqueta «🧪 Sin validar».

### Cosas que conviene saber

- **Señas estáticas vs. con movimiento.** Este clasificador mira UN cuadro (la forma de la mano). Sirve
  para letras, números y palabras que se hacen sin mover la mano. Las señas con movimiento necesitan otro
  modelo que mire una secuencia de cuadros (por ejemplo, una LSTM): es el siguiente paso.
- **Mano izquierda / derecha:** el entrenamiento ya incluye espejo, no hace falta grabar las dos.
- Si el script avisa "pocas muestras" o "una sola toma", hazle caso: graba más.
- Las etiquetas salen tal cual las escribiste. Escríbelas siempre igual (`A`, no `a` y `A`).

## 3. Modelo de prueba técnica (historia)

```
python entrenar_clasificador.py --sintetico
```

Fue el primer paso: un modelo entrenado con manos **sintéticas** (puntos calculados con geometría, sin
fotos ni personas) que cuenta dedos levantados, de 0 a 5, para comprobar que la cadena completa
funcionaba en el celular. **No reconoce señas de la LSC** y ya no va dentro de la app; el comando lo deja
en `prueba_tecnica/`.

## Archivos

| Archivo | Para qué sirve |
|---|---|
| `entrenar_desde_videos.py` | Todo en un paso: muestras desde los videos + los dos modelos |
| `extraer_de_videos.py` | Saca las muestras (63 números por cuadro) de los videos de la app |
| `entrenar_clasificador.py` | Entrena y exporta un modelo (`--muestras` o `--sintetico`) |
| `caracteristicas.py` | Convierte los 21 puntos en 63 números (gemelo de la app) |
| `mano_sintetica.py` | Genera manos sintéticas para el modelo de prueba técnica |
| `muestras/` | `letras.csv` y `numeros.csv` sacados de los videos |
| `informe_entrenamiento.txt` | Resumen del último entrenamiento desde los videos |
| `informe_letras.txt`, `informe_numeros.txt` | Precisión y matriz de confusión de cada modelo |
