#!/usr/bin/env python3
"""
Entrena el clasificador de Seña a texto y lo exporta a TensorFlow Lite para la app.

Dos modos:

  1) Modelo de PRUEBA TÉCNICA (cuenta dedos 0-5, con manos sintéticas; NO es LSC):
         python entrenar_clasificador.py --sintetico

  2) Modelo con señas REALES (muestras grabadas con la experta en el modo recolección de la app):
         python entrenar_clasificador.py --muestras muestras/muestras_lsc.csv
     Se pueden dar varios archivos CSV, o una carpeta: --muestras carpeta/

Salida (por defecto directo en la app: ../app/src/main/assets/gesto/):
    sena_clasificador.tflite   el modelo
    etiquetas.txt              una seña por línea (mismo orden que las salidas del modelo)
    modelo_info.json           estado del modelo (prueba_tecnica / sin_validar / validado)
    (junto al script) informe_entrenamiento.txt  precisión y matriz de confusión

Después de entrenar, vuelve a compilar la app. No hay que tocar nada de código.
"""
import argparse
import csv
import datetime
import glob
import json
import os
import sys

import numpy as np

from caracteristicas import TAMANO
from mano_sintetica import ETIQUETAS_DEDOS, generar_conjunto

CARPETA_APP = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "gesto")


# ───────────────────────── Datos reales (CSV de la app) ─────────────────────────

def leer_csv(rutas):
    """Lee los CSV del modo recolección. Devuelve X (n,63), etiquetas (lista de str), en el orden del archivo."""
    archivos = []
    for r in rutas:
        archivos += sorted(glob.glob(os.path.join(r, "*.csv"))) if os.path.isdir(r) else [r]
    if not archivos:
        sys.exit("No encontré archivos CSV en: " + ", ".join(rutas))
    X, etiquetas = [], []
    for archivo in archivos:
        with open(archivo, newline="", encoding="utf-8") as f:
            lector = csv.reader(f)
            next(lector, None)  # encabezado
            for fila in lector:
                if len(fila) != TAMANO + 1:
                    continue
                try:
                    X.append([float(v) for v in fila[1:]])
                except ValueError:
                    continue
                etiquetas.append(fila[0].strip())
    return np.array(X, dtype=np.float32), etiquetas


def dividir_por_tomas(etiquetas, fraccion_val=0.2):
    """
    Separa entrenamiento y validación SIN mezclar cuadros de una misma toma.
    Los cuadros seguidos de una misma toma son casi iguales; si se repartieran al azar, la
    precisión saldría inflada. Una "toma" = filas seguidas con la misma etiqueta.
    """
    por_etiqueta = {}
    inicio = 0
    for i in range(1, len(etiquetas) + 1):
        if i == len(etiquetas) or etiquetas[i] != etiquetas[inicio]:
            por_etiqueta.setdefault(etiquetas[inicio], []).append((inicio, i))
            inicio = i
    entrenamiento, validacion, avisos = [], [], []
    for et, tomas in por_etiqueta.items():
        if len(tomas) >= 2:
            n_val = max(1, int(round(len(tomas) * fraccion_val)))
            for j, (a, b) in enumerate(tomas):
                (validacion if j >= len(tomas) - n_val else entrenamiento).extend(range(a, b))
        else:
            a, b = tomas[0]
            corte = a + int((b - a) * (1 - fraccion_val))
            entrenamiento.extend(range(a, max(a, corte - 10)))   # hueco de 10 cuadros entre una parte y otra
            validacion.extend(range(corte, b))
            avisos.append(et)
    return np.array(entrenamiento), np.array(validacion), avisos


# ───────────────────────── Aumento de datos ─────────────────────────

def augmentar(X, rng, veces, rotacion_grados):
    """
    Genera 'veces' copias de X con variaciones pequeñas, como las que habrá en la vida real:
      - espejo (mano izquierda vs derecha)
      - giro leve de la mano en el plano de la pantalla
      - ruido en los puntos (MediaPipe tiembla un poco; la profundidad z más que x, y)
    """
    puntos = X.reshape(-1, 21, 3)
    salida = []
    for _ in range(veces):
        p = puntos.copy()
        espejo = rng.random(len(p)) < 0.5
        p[espejo, :, 0] *= -1
        ang = np.deg2rad(rng.uniform(-rotacion_grados, rotacion_grados, size=len(p)))
        c, s = np.cos(ang)[:, None], np.sin(ang)[:, None]
        x, y = p[:, :, 0].copy(), p[:, :, 1].copy()
        p[:, :, 0] = c * x - s * y
        p[:, :, 1] = s * x + c * y
        p[:, :, 2] *= rng.uniform(0.7, 1.3, size=(len(p), 1))
        p += rng.normal(0, [0.012, 0.012, 0.03], size=p.shape)
        salida.append(p.reshape(len(p), TAMANO))
    return np.concatenate(salida).astype(np.float32)


# ───────────────────────── Modelo ─────────────────────────

def construir_modelo(n_clases):
    import tensorflow as tf
    modelo = tf.keras.Sequential([
        tf.keras.layers.Input(shape=(TAMANO,)),
        tf.keras.layers.Dense(128, activation="relu"),
        tf.keras.layers.Dropout(0.25),
        tf.keras.layers.Dense(64, activation="relu"),
        tf.keras.layers.Dropout(0.15),
        tf.keras.layers.Dense(n_clases, activation="softmax"),
    ])
    modelo.compile(optimizer=tf.keras.optimizers.Adam(1e-3),
                   loss="sparse_categorical_crossentropy", metrics=["accuracy"])
    return modelo


def exportar_tflite(modelo):
    import tensorflow as tf
    try:
        convertidor = tf.lite.TFLiteConverter.from_keras_model(modelo)
        return convertidor.convert()
    except Exception as e:  # algunas versiones de Keras 3 prefieren pasar por SavedModel
        print("  (from_keras_model falló, pruebo con SavedModel):", str(e)[:80])
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            modelo.export(d)
            return tf.lite.TFLiteConverter.from_saved_model(d).convert()


def probar_tflite(contenido, X):
    """Corre el .tflite con el intérprete de TensorFlow Lite (el mismo motor que usa la app)."""
    import tensorflow as tf
    interprete = tf.lite.Interpreter(model_content=contenido)
    interprete.allocate_tensors()
    e = interprete.get_input_details()[0]
    s = interprete.get_output_details()[0]
    salida = np.zeros((len(X), s["shape"][-1]), dtype=np.float32)
    for i in range(len(X)):
        interprete.set_tensor(e["index"], X[i:i + 1])
        interprete.invoke()
        salida[i] = interprete.get_tensor(s["index"])[0]
    return salida


def matriz_confusion(y_real, y_pred, n):
    m = np.zeros((n, n), dtype=int)
    for a, b in zip(y_real, y_pred):
        m[a, b] += 1
    return m


# ───────────────────────── Programa principal ─────────────────────────

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    modo = ap.add_mutually_exclusive_group(required=True)
    modo.add_argument("--sintetico", action="store_true", help="modelo de prueba técnica (cuenta dedos 0-5)")
    modo.add_argument("--muestras", nargs="+", metavar="CSV_O_CARPETA", help="muestras reales de la app")
    ap.add_argument("--salida", default=CARPETA_APP, help="carpeta de salida (por defecto: assets/gesto de la app)")
    ap.add_argument("--epocas", type=int, default=60)
    ap.add_argument("--semilla", type=int, default=7)
    ap.add_argument("--validado-por", default="", help="nombre de la persona experta que validó el modelo (marca estado=validado)")
    args = ap.parse_args()

    import tensorflow as tf
    tf.random.set_seed(args.semilla)
    rng = np.random.default_rng(args.semilla)
    os.makedirs(args.salida, exist_ok=True)

    # ---- datos
    avisos = []
    if args.sintetico:
        print("Generando manos sintéticas (prueba técnica)...")
        X_tr, y_tr = generar_conjunto(6000, semilla=args.semilla)
        X_va, y_va = generar_conjunto(1000, semilla=args.semilla + 1000)
        lineas_etiquetas = ETIQUETAS_DEDOS
        nombres = [l.split("|")[0] for l in lineas_etiquetas]
        X_tr_aug, y_tr_aug = X_tr, y_tr
        origen = "sintetico"
    else:
        X, etiquetas = leer_csv(args.muestras)
        if len(X) == 0:
            sys.exit("Los CSV no tienen muestras válidas.")
        nombres = sorted(set(etiquetas))
        if len(nombres) < 2:
            sys.exit("Se necesitan muestras de al menos 2 señas distintas. Hay: " + ", ".join(nombres))
        indice = {n: i for i, n in enumerate(nombres)}
        y = np.array([indice[e] for e in etiquetas], dtype=np.int64)
        print(f"Muestras: {len(X)}  |  señas: {', '.join(f'{n} ({int((y == indice[n]).sum())})' for n in nombres)}")
        pocas = [n for n in nombres if (y == indice[n]).sum() < 100]
        if pocas:
            print("  ⚠ Pocas muestras (menos de 100) de:", ", ".join(pocas), "- graba más tomas, con distintos ángulos y personas.")
        i_tr, i_va, avisos = dividir_por_tomas(etiquetas)
        if len(i_va) == 0:
            sys.exit("No alcanzan las muestras para separar un grupo de validación.")
        X_tr, y_tr, X_va, y_va = X[i_tr], y[i_tr], X[i_va], y[i_va]
        X_tr_aug = np.concatenate([X_tr, augmentar(X_tr, rng, 9, rotacion_grados=15)])
        y_tr_aug = np.concatenate([y_tr] + [y_tr] * 9)
        lineas_etiquetas = [f"{n}|{n}|{n}" for n in nombres]
        origen = "real"
        for n in avisos:
            print(f"  ⚠ De '{n}' hay una sola toma: la validación se hizo con el final de esa misma toma, "
                  "así que la precisión real será menor. Graba más tomas (idealmente con otra persona).")

    # ---- entrenamiento
    print(f"Entrenando con {len(X_tr_aug)} ejemplos, validando con {len(X_va)}...")
    modelo = construir_modelo(len(nombres))
    parar = tf.keras.callbacks.EarlyStopping(monitor="val_loss", patience=8, restore_best_weights=True)
    modelo.fit(X_tr_aug, y_tr_aug, validation_data=(X_va, y_va), epochs=args.epocas, batch_size=128,
               callbacks=[parar], verbose=2)

    # ---- exportar y comprobar el .tflite
    contenido = exportar_tflite(modelo)
    p_keras = modelo.predict(X_va, verbose=0)
    p_tflite = probar_tflite(contenido, X_va)
    diferencia = float(np.max(np.abs(p_keras - p_tflite)))
    pred = p_tflite.argmax(axis=1)
    precision = float((pred == y_va).mean())
    confusion = matriz_confusion(y_va, pred, len(nombres))
    print(f"\nPrecisión en validación (con el .tflite): {precision * 100:.1f}%   |   diferencia Keras↔TFLite: {diferencia:.2e}")

    # ---- guardar
    with open(os.path.join(args.salida, "sena_clasificador.tflite"), "wb") as f:
        f.write(contenido)
    with open(os.path.join(args.salida, "etiquetas.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(lineas_etiquetas) + "\n")

    if args.sintetico:
        estado = "prueba_tecnica"
        descripcion = ("Modelo de prueba: solo cuenta los dedos levantados (0 a 5). "
                       "Todavía NO reconoce señas de la LSC.")
    elif args.validado_por:
        estado = "validado"
        descripcion = f"Validado por {args.validado_por}."
    else:
        estado = "sin_validar"
        descripcion = "Entrenado con señas grabadas; pendiente de validación por la persona experta en LSC."
    info = {
        "version": 1,
        "estado": estado,
        "descripcion": descripcion,
        "datos": origen,
        "senas": [l.split("|")[0] for l in lineas_etiquetas],
        "caracteristicas": TAMANO,
        "muestras_entrenamiento": int(len(X_tr)),
        "muestras_validacion": int(len(X_va)),
        "precision_validacion": round(precision, 4),
        "fecha_entrenamiento": datetime.date.today().isoformat(),
    }
    if args.validado_por:
        info["validado_por"] = args.validado_por
    with open(os.path.join(args.salida, "modelo_info.json"), "w", encoding="utf-8") as f:
        json.dump(info, f, ensure_ascii=False, indent=2)

    # el informe NO va a assets (no tiene por qué viajar dentro de la app): queda junto al script
    carpeta_informe = os.path.dirname(os.path.abspath(__file__))
    with open(os.path.join(carpeta_informe, "informe_entrenamiento.txt"), "w", encoding="utf-8") as f:
        f.write(f"Estado: {estado}\nOrigen de los datos: {origen}\n")
        f.write(f"Entrenamiento: {len(X_tr)} muestras (x aumento) | Validación: {len(X_va)}\n")
        f.write(f"Precisión en validación: {precision * 100:.1f}%\n\nMatriz de confusión (filas = real, columnas = predicho)\n")
        f.write("            " + " ".join(f"{n[:8]:>8}" for n in nombres) + "\n")
        for i, n in enumerate(nombres):
            f.write(f"{n[:10]:>10}  " + " ".join(f"{v:>8}" for v in confusion[i]) + "\n")
        if avisos:
            f.write("\nAviso: una sola toma de: " + ", ".join(avisos) + "\n")

    print("\nMatriz de confusión (filas = real, columnas = predicho):")
    print("            " + " ".join(f"{n[:8]:>8}" for n in nombres))
    for i, n in enumerate(nombres):
        print(f"{n[:10]:>10}  " + " ".join(f"{v:>8}" for v in confusion[i]))
    print(f"\nListo. Archivos en: {os.path.abspath(args.salida)}")
    if estado != "validado":
        print("Recuerda: este modelo NO está validado por la experta; la app lo marca como 'Modelo de prueba'.")


if __name__ == "__main__":
    main()
