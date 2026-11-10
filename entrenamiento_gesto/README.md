# Entrenamiento del clasificador de Seña a texto

Esta carpeta NO forma parte de la app: es el taller donde se entrena el "cerebro" (un modelo de
TensorFlow Lite) que la app usa para reconocer señas. Se corre en el computador con Python 3.10+.

```
pip install -r requirements.txt
```

## Cómo funciona (en una línea)

La cámara ve la mano → **MediaPipe** saca 21 puntos → `caracteristicas.py` los convierte en 63 números
(sin importar dónde está la mano ni qué tan cerca) → el **clasificador** dice qué seña es.
`caracteristicas.py` es gemelo de `CaracteristicasMano.kt` en la app: **si cambias uno, cambia el otro
y vuelve a entrenar** (hay una prueba en la app que lo vigila: `CaracteristicasManoTest`).

## 1. Modelo de prueba técnica (el que ya viene en la app)

```
python entrenar_clasificador.py --sintetico
```

Entrena con manos **sintéticas** (puntos calculados con geometría, sin fotos ni personas) para contar
dedos levantados, de 0 a 5. Sirve para comprobar que la cadena completa funciona. **No reconoce señas
de la LSC.** El número de precisión que imprime (≈99 %) se mide con manos sintéticas del mismo
generador: **no dice nada sobre manos reales**; la prueba de verdad es hacerlo con la mano frente al celular.

## 2. Modelo con señas reales de la LSC

**Necesitas:** la persona experta en LSC y un celular con la app.

1. En la app: **Seña a texto → mantener presionado el título → modo recolección.**
2. Escribe el nombre de la seña, toca **Grabar** y la experta la hace frente a la cámara (100 muestras por toma).
3. Para cada seña: **mínimo 3 tomas** (idealmente 5+), cambiando un poco el ángulo, la distancia y la posición;
   y si se puede, con **2 o más personas** (manos de niño y de adulto). Mientras más variedad, mejor generaliza.
4. **Enviar CSV** → copia el archivo(s) a esta carpeta (por ejemplo a `muestras/`).
5. Entrena:
   ```
   python entrenar_clasificador.py --muestras muestras/
   ```
   Se pueden dar varios CSV o una carpeta. Escribe los 3 archivos directamente en
   `app/src/main/assets/gesto/` (reemplazan al modelo de prueba) y el informe con la matriz de confusión
   en `informe_entrenamiento.txt`.
6. Vuelve a compilar la app. **No hay que tocar código.**
7. Cuando la experta pruebe el modelo y lo apruebe:
   ```
   python entrenar_clasificador.py --muestras muestras/ --validado-por "Nombre de la experta"
   ```
   Eso marca el modelo como validado y la app quita la etiqueta "🧪 Modelo de prueba". Sin ese paso,
   la app siempre muestra que el modelo no está validado.

### Cosas que conviene saber

- **Señas estáticas vs. con movimiento.** Este clasificador mira UN cuadro (la forma de la mano). Sirve
  para letras del alfabeto, números y palabras que se hacen sin mover la mano. Las señas con movimiento
  necesitan otro modelo que mire una secuencia de cuadros: es el siguiente paso.
- **La precisión que reporta el script es optimista** si todas las muestras salieron de la misma persona
  y la misma sesión. El script separa validación por *tomas* completas para no inflar el número, pero la
  prueba real es con otra persona y otro día.
- **Mano izquierda / derecha:** el entrenamiento ya incluye espejo, no hace falta grabar las dos.
- Si el script avisa "pocas muestras" o "una sola toma", hazle caso: graba más.
- Las etiquetas salen tal cual las escribiste en la app. Escríbelas siempre igual (`hola`, no `Hola` y `hola`).

## Archivos

| Archivo | Para qué sirve |
|---|---|
| `entrenar_clasificador.py` | Entrena y exporta el modelo (`--sintetico` o `--muestras`) |
| `caracteristicas.py` | Convierte los 21 puntos en 63 números (gemelo de la app) |
| `mano_sintetica.py` | Genera manos sintéticas para el modelo de prueba |
| `informe_entrenamiento.txt` | Último informe: precisión y matriz de confusión |
