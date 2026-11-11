#!/usr/bin/env python3
"""
Entrena el modelo de PALABRAS de Seña a texto y lo deja en la app (app/src/main/assets/gesto/palabras/).

Entrada: muestras/palabras_crudo.npz (lo genera extraer_palabras.py a partir de los videos de la app).

Cómo se entrena:
  1. De cada video se toma la seña: desde el primer cuadro en que aparece una mano hasta el último.
  2. Como hay UN solo video por palabra (una persona, una toma), cada seña se multiplica con
     variaciones realistas antes de entrenar (ver `variar`): mano izquierda o derecha (espejo),
     celular un poco girado, otra distancia, brazos más cortos y manos más pequeñas (niños),
     más rápido o más despacio, cuadros en que MediaPipe pierde la mano, temblor en los puntos y
     el momento en que se bajan las manos al final.
  3. Cada seña se convierte en 32 cuadros × 138 números (caracteristicas_secuencia.py, gemelo de
     CaracteristicasSecuencia.kt) y se entrena una red convolucional en el tiempo (Conv1D).
  4. Se exporta a TensorFlow Lite y se comprueba que el .tflite da lo mismo que el modelo original.

Archivos que deja en la carpeta de la app:
    sena_clasificador.tflite   el modelo (entrada [1, 32, 138], salida una probabilidad por palabra)
    etiquetas.txt              una palabra por línea, en el mismo orden que las salidas del modelo
    modelo_info.json           estado del modelo (sin_validar / validado)
Y aquí: informe_palabras.txt (precisión y palabras que más se confunden).

    python entrenar_palabras.py
    python entrenar_palabras.py --validado-por "Nombre de la experta"   (cuando ella lo apruebe)

OJO: la precisión que reporta este script se mide con variaciones de los MISMOS videos. Sirve para
saber si el modelo aprendió, no para saber qué tan bien funciona con otras personas: eso solo se
sabe probándolo en el celular con otras personas. Por eso el modelo queda «sin validar».
"""
import argparse
import datetime
import json
import os

import numpy as np

# Keras 3 (el que trae TensorFlow ≥ 2.16) no siempre logra pasar las capas Conv1D a TensorFlow Lite;
# si está instalado tf_keras (Keras 2), se usa ese. Así se entrenó el modelo de la app
# (Python 3.12, tensorflow 2.16.2 y tf_keras 2.16.0; la app usa TensorFlow Lite 2.16.1).
try:
    import tf_keras  # noqa: F401
    os.environ.setdefault("TF_USE_LEGACY_KERAS", "1")
except ImportError:
    pass

from caracteristicas_secuencia import (BASE_DEDO_MEDIO, MANOS, MUNECA, PASOS, POR_MANO, PUNTA_INDICE,
                                        PUNTOS, TAMANO_CUADRO, cuadro, indices_remuestreo)

AQUI = os.path.dirname(os.path.abspath(__file__))
SALIDA_APP = os.path.join(AQUI, "..", "app", "src", "main", "assets", "gesto", "palabras")
ESCALA_MINIMA_PX = 4.0


# ─────────────────────────── Datos ───────────────────────────

def cargar(ruta):
    d = np.load(ruta)
    ancho, alto = int(d["ancho"]), int(d["alto"])
    senas = []
    for i, (archivo, palabra) in enumerate(zip(d["archivos"], d["palabras"])):
        s, e = int(d["inicios"][i]), int(d["inicios"][i + 1])
        P = d["puntos"][s:e].astype(np.float32)           # (n, 2, 21, 3), NaN = no hay mano
        C = d["caras"][s:e].astype(np.float32)            # (n, 4)
        hay = ~np.isnan(P[:, :, 0, 0])
        cuadros_con_mano = np.where(hay.any(axis=1))[0]
        if len(cuadros_con_mano) < 8 or np.isnan(C[:, 0]).all():
            print(f"  ⚠ {palabra}: muy pocos cuadros con mano o sin cara; se omite")
            continue
        a, b = cuadros_con_mano[0], cuadros_con_mano[-1] + 1
        # La cámara de los videos está fija y la persona casi no se mueve: se usa la cara típica
        # del video (así no molesta cuando la mano tapa la cara y el detector se equivoca).
        cara = np.nanmedian(C[:, :3], axis=0)
        senas.append(dict(archivo=str(archivo), palabra=str(palabra), P=P[a:b], cara=cara))
    return senas, ancho, alto


def caracteristicas_px(X, Y, Z, presente, fx, fy, fw):
    """
    Versión vectorizada de caracteristicas_secuencia.cuadro, para muchos cuadros a la vez y con
    coordenadas ya en píxeles. X, Y, Z: (n, 2, 21); presente: (n, 2); fx, fy, fw: (n,).
    """
    n = X.shape[0]
    salida = np.zeros((n, TAMANO_CUADRO), dtype=np.float32)
    dx = X[:, :, BASE_DEDO_MEDIO] - X[:, :, MUNECA]
    dy = Y[:, :, BASE_DEDO_MEDIO] - Y[:, :, MUNECA]
    dz = Z[:, :, BASE_DEDO_MEDIO] - Z[:, :, MUNECA]
    escala = np.sqrt(dx * dx + dy * dy + dz * dz)
    ok = presente & (np.nan_to_num(escala) >= ESCALA_MINIMA_PX)
    for k in range(MANOS):
        m = ok[:, k]
        if not m.any():
            continue
        o = k * POR_MANO
        e = escala[m, k][:, None]
        w = fw[m]
        salida[m, o] = 1.0
        salida[m, o + 1] = (X[m, k, MUNECA] - fx[m]) / w
        salida[m, o + 2] = (Y[m, k, MUNECA] - fy[m]) / w
        salida[m, o + 3] = (X[m, k, PUNTA_INDICE] - fx[m]) / w
        salida[m, o + 4] = (Y[m, k, PUNTA_INDICE] - fy[m]) / w
        salida[m, o + 5] = escala[m, k] / w
        forma = np.empty((m.sum(), PUNTOS * 3), dtype=np.float32)
        forma[:, 0::3] = (X[m, k] - X[m, k, MUNECA][:, None]) / e
        forma[:, 1::3] = (Y[m, k] - Y[m, k, MUNECA][:, None]) / e
        forma[:, 2::3] = (Z[m, k] - Z[m, k, MUNECA][:, None]) / e
        salida[m, o + 6:o + POR_MANO] = forma
    return salida


def secuencia_limpia(sena, ancho, alto):
    """La seña tal cual (sin variaciones), con el mismo cálculo de la app (cuadro por cuadro)."""
    filas = []
    for p in sena["P"]:
        manos = [None if np.isnan(p[k, 0, 0]) else (p[k, :, 0], p[k, :, 1], p[k, :, 2]) for k in range(MANOS)]
        filas.append(cuadro(manos, sena["cara"], ancho, alto))
    filas = np.array(filas, dtype=np.float32)
    return filas[indices_remuestreo(len(filas))]


# ─────────────────────────── Variaciones ───────────────────────────

def variar(sena, ancho, alto, rng, fuerza=1.0):
    """
    Devuelve una versión distinta y realista de la seña, ya convertida en (PASOS, 138).
    fuerza = 1 para entrenar; > 1 para la prueba de estrés (variaciones más grandes que las del entrenamiento).
    """
    P = sena["P"]
    n = len(P)
    X = P[..., 0] * ancho
    Y = P[..., 1] * alto
    Z = P[..., 2] * ancho
    presente = ~np.isnan(X[:, :, 0])
    fx0, fy0, fw0 = sena["cara"][0] * ancho, sena["cara"][1] * alto, sena["cara"][2] * ancho

    # 1) Tiempo: se recorta un poco el inicio y el final, y se cambia la velocidad (no siempre pareja).
    a = int(rng.uniform(0, 0.12 * fuerza) * n)
    b = n - int(rng.uniform(0, 0.10 * fuerza) * n)
    if b - a < max(6, n // 2):
        a, b = 0, n
    m = int(rng.integers(18, 80))                       # cuadros que "vio" el celular (otro fps)
    t = np.linspace(0, 1, m)
    curva = rng.uniform(-0.15, 0.15) * fuerza
    t = np.clip(t + curva * np.sin(np.pi * t), 0, 1)
    idx = np.clip(np.round(a + t * (b - 1 - a)).astype(int), a, b - 1)
    X, Y, Z, presente = X[idx].copy(), Y[idx].copy(), Z[idx].copy(), presente[idx].copy()

    # 2) Espejo: la seña hecha con la otra mano (o la cámara en espejo). Se cambian de lugar las manos.
    if rng.random() < 0.5:
        X = ancho - X
        fx0 = ancho - fx0
        X, Y, Z, presente = X[:, ::-1], Y[:, ::-1], Z[:, ::-1], presente[:, ::-1]

    # 3) Cuerpo y manos de niño: brazos más cortos respecto a la cara y manos más pequeñas.
    brazo = rng.uniform(1 - 0.22 * fuerza, 1 + 0.10 * fuerza)
    for k in range(MANOS):
        tam = rng.uniform(1 - 0.18 * fuerza, 1 + 0.15 * fuerza)
        mx, my, mz = X[:, k, :1].copy(), Y[:, k, :1].copy(), Z[:, k, :1].copy()
        X[:, k] = mx + (X[:, k] - mx) * tam
        Y[:, k] = my + (Y[:, k] - my) * tam
        Z[:, k] = mz + (Z[:, k] - mz) * tam
        nx = fx0 + (mx - fx0) * brazo
        ny = fy0 + (my - fy0) * brazo
        X[:, k] += nx - mx
        Y[:, k] += ny - my
    # 4) Celular un poco girado (se gira todo alrededor de la cara)
    ang = np.radians(rng.uniform(-12, 12) * fuerza)
    c, s = np.cos(ang), np.sin(ang)
    X, Y = fx0 + (X - fx0) * c - (Y - fy0) * s, fy0 + (X - fx0) * s + (Y - fy0) * c
    # 5) Profundidad (z) menos confiable
    Z = Z * rng.uniform(1 - 0.3 * fuerza, 1 + 0.3 * fuerza)
    # 6) Temblor de MediaPipe en los puntos (proporcional al tamaño de la mano)
    tam_mano = np.nanmedian(np.hypot(X[:, :, 9] - X[:, :, 0], Y[:, :, 9] - Y[:, :, 0]))
    if not np.isfinite(tam_mano):
        tam_mano = 0.4 * fw0
    ruido = 0.035 * fuerza * tam_mano
    X = X + rng.normal(0, ruido, X.shape)
    Y = Y + rng.normal(0, ruido, Y.shape)
    Z = Z + rng.normal(0, 2 * ruido, Z.shape)
    # 7) Cuadros en que MediaPipe pierde una mano
    presente &= rng.random(presente.shape) > 0.06 * fuerza
    # 8) Al final se bajan las manos (en el celular la seña termina cuando las manos salen)
    if rng.random() < 0.4:
        pasos_bajar = int(rng.integers(2, 7))
        ultimo = len(X) - 1
        extra = [(X[ultimo], Y[ultimo] + (j + 1) * rng.uniform(0.25, 0.45) * fw0, Z[ultimo], presente[ultimo])
                 for j in range(pasos_bajar)]
        X = np.concatenate([X, np.array([e[0] for e in extra])])
        Y = np.concatenate([Y, np.array([e[1] for e in extra])])
        Z = np.concatenate([Z, np.array([e[2] for e in extra])])
        presente = np.concatenate([presente, np.array([e[3] for e in extra])])
        presente &= Y[:, :, MUNECA] < alto * 1.02          # la mano que ya salió de la imagen no cuenta

    # 9) La cara: el detector del celular no la ubica exactamente igual en cada cuadro
    k = len(X)
    fx = fx0 + rng.normal(0, 0.06 * fuerza * fw0) + rng.normal(0, 0.015 * fw0, k)
    fy = fy0 + rng.normal(0, 0.06 * fuerza * fw0) + rng.normal(0, 0.015 * fw0, k)
    fw = fw0 * rng.uniform(1 - 0.12 * fuerza, 1 + 0.15 * fuerza) * (1 + rng.normal(0, 0.02, k))

    f = caracteristicas_px(X.astype(np.float32), Y.astype(np.float32), Z.astype(np.float32), presente,
                           fx.astype(np.float32), fy.astype(np.float32), fw.astype(np.float32))
    return f[indices_remuestreo(len(f))]


def conjunto(senas, ancho, alto, por_sena, semilla, fuerza):
    rng = np.random.default_rng(semilla)
    Xs = np.empty((len(senas) * por_sena, PASOS, TAMANO_CUADRO), dtype=np.float32)
    ys = np.empty(len(senas) * por_sena, dtype=np.int64)
    i = 0
    for clase, sena in enumerate(senas):
        for _ in range(por_sena):
            Xs[i] = variar(sena, ancho, alto, rng, fuerza)
            ys[i] = clase
            i += 1
    return Xs, ys


# ─────────────────────────── Modelo ───────────────────────────

def construir_modelo(n_clases):
    import tensorflow as tf
    capas = tf.keras.layers
    entrada = capas.Input(shape=(PASOS, TAMANO_CUADRO))
    x = capas.Conv1D(128, 5, padding="same", activation="relu")(entrada)
    x = capas.Dropout(0.2)(x)
    x = capas.Conv1D(128, 5, padding="same", activation="relu")(x)
    x = capas.MaxPooling1D(2)(x)                                  # 32 → 16 cuadros
    x = capas.Conv1D(160, 3, padding="same", activation="relu")(x)
    x = capas.MaxPooling1D(2)(x)                                  # 16 → 8
    x = capas.Flatten()(x)                                        # conserva el ORDEN de los movimientos
    x = capas.Dropout(0.4)(x)
    x = capas.Dense(192, activation="relu")(x)
    x = capas.Dropout(0.3)(x)
    salida = capas.Dense(n_clases, activation="softmax")(x)
    modelo = tf.keras.Model(entrada, salida)
    modelo.compile(optimizer=tf.keras.optimizers.Adam(1e-3),
                   loss="sparse_categorical_crossentropy", metrics=["accuracy"])
    return modelo


def exportar_tflite(modelo):
    import tensorflow as tf
    try:
        return tf.lite.TFLiteConverter.from_keras_model(modelo).convert()
    except Exception as e:  # algunas versiones de Keras 3 prefieren pasar por SavedModel
        print("  (from_keras_model falló, pruebo con SavedModel):", str(e)[:80])
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            modelo.export(d)
            return tf.lite.TFLiteConverter.from_saved_model(d).convert()


def probar_tflite(contenido, X):
    import tensorflow as tf
    interprete = tf.lite.Interpreter(model_content=contenido)
    interprete.allocate_tensors()
    ent, sal = interprete.get_input_details()[0], interprete.get_output_details()[0]
    salida = []
    for x in X:
        interprete.set_tensor(ent["index"], x[None].astype(np.float32))
        interprete.invoke()
        salida.append(interprete.get_tensor(sal["index"])[0].copy())
    return np.array(salida)


# ─────────────────────────── Principal ───────────────────────────

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--crudo", default=os.path.join(AQUI, "muestras", "palabras_crudo.npz"))
    ap.add_argument("--salida", default=SALIDA_APP)
    ap.add_argument("--por-sena", type=int, default=260, help="variaciones de cada seña para entrenar")
    ap.add_argument("--epocas", type=int, default=40)
    ap.add_argument("--semilla", type=int, default=7)
    ap.add_argument("--validado-por", default="", help="nombre de quien probó y aprobó el modelo")
    args = ap.parse_args()

    import random
    import tensorflow as tf
    random.seed(args.semilla)
    np.random.seed(args.semilla)
    tf.random.set_seed(args.semilla)

    senas, ancho, alto = cargar(args.crudo)
    nombres = [s["palabra"] for s in senas]
    print(f"{len(senas)} palabras, cuadros por seña: {min(len(s['P']) for s in senas)}–{max(len(s['P']) for s in senas)}")

    # Comprobación: la versión vectorizada da lo mismo que el cálculo cuadro por cuadro (el de la app)
    s0 = senas[0]
    P = s0["P"]
    f_vec = caracteristicas_px(P[..., 0] * ancho, P[..., 1] * alto, P[..., 2] * ancho, ~np.isnan(P[:, :, 0, 0]),
                               *(np.full(len(P), v, np.float32) for v in (s0["cara"][0] * ancho, s0["cara"][1] * alto, s0["cara"][2] * ancho)))
    f_uno = np.array([cuadro([None if np.isnan(p[k, 0, 0]) else (p[k, :, 0], p[k, :, 1], p[k, :, 2]) for k in range(MANOS)],
                             s0["cara"], ancho, alto) for p in P])
    assert np.allclose(f_vec, f_uno, atol=1e-4), float(np.abs(f_vec - f_uno).max())

    print("Generando variaciones…", flush=True)
    X_tr, y_tr = conjunto(senas, ancho, alto, args.por_sena, args.semilla, fuerza=1.0)
    X_va, y_va = conjunto(senas, ancho, alto, 30, args.semilla + 1, fuerza=1.0)
    X_es, y_es = conjunto(senas, ancho, alto, 30, args.semilla + 2, fuerza=1.6)
    X_li = np.array([secuencia_limpia(s, ancho, alto) for s in senas])
    y_li = np.arange(len(senas))

    modelo = construir_modelo(len(senas))
    parar = tf.keras.callbacks.EarlyStopping(monitor="val_loss", patience=6, restore_best_weights=True)
    bajar = tf.keras.callbacks.ReduceLROnPlateau(monitor="val_loss", factor=0.5, patience=3, min_lr=1e-5)
    modelo.fit(X_tr, y_tr, validation_data=(X_va, y_va), epochs=args.epocas, batch_size=128,
               callbacks=[parar, bajar], verbose=2)

    contenido = exportar_tflite(modelo)
    p_keras = modelo.predict(X_es[:200], verbose=0)
    p_tflite_muestra = probar_tflite(contenido, X_es[:200])
    diferencia = float(np.max(np.abs(p_keras - p_tflite_muestra)))

    def medir(X, y):
        p = probar_tflite(contenido, X)
        top = np.argsort(-p, axis=1)
        return float((top[:, 0] == y).mean()), float((top[:, :3] == y[:, None]).any(axis=1).mean()), p

    acc_li, top3_li, _ = medir(X_li, y_li)
    acc_va, top3_va, _ = medir(X_va, y_va)
    acc_es, top3_es, p_es = medir(X_es, y_es)
    pred_es = p_es.argmax(axis=1)

    print(f"\nSeña original:            {acc_li * 100:5.1f} %  (top 3: {top3_li * 100:5.1f} %)")
    print(f"Validación (variaciones): {acc_va * 100:5.1f} %  (top 3: {top3_va * 100:5.1f} %)")
    print(f"Prueba de estrés:         {acc_es * 100:5.1f} %  (top 3: {top3_es * 100:5.1f} %)")
    print(f"Diferencia Keras↔TFLite:  {diferencia:.2e}")

    # Palabras que más se confunden en la prueba de estrés
    por_palabra = [(nombres[c], float((pred_es[y_es == c] == c).mean())) for c in range(len(senas))]
    confusiones = {}
    for real, pred in zip(y_es, pred_es):
        if real != pred:
            confusiones[(real, pred)] = confusiones.get((real, pred), 0) + 1
    peores = sorted(confusiones.items(), key=lambda kv: -kv[1])[:15]

    os.makedirs(args.salida, exist_ok=True)
    with open(os.path.join(args.salida, "sena_clasificador.tflite"), "wb") as f:
        f.write(contenido)
    with open(os.path.join(args.salida, "etiquetas.txt"), "w", encoding="utf-8") as f:
        for nombre in nombres:
            f.write(f"{nombre}|{nombre}|{nombre}\n")
    estado = "validado" if args.validado_por else "sin_validar"
    info = {
        "estado": estado,
        "descripcion": "Palabras del diccionario. Entrenado con los videos de la app (una persona, una toma por "
                       "palabra): sin probar todavía con otras personas.",
        "tipo": "secuencia",
        "pasos": PASOS,
        "tamano_cuadro": TAMANO_CUADRO,
        "senas": len(nombres),
        "fuente": "videos de las señas de la app (res/raw)",
        "precision_original": round(acc_li, 4),
        "precision_validacion": round(acc_va, 4),
        "precision_estres": round(acc_es, 4),
        "precision_estres_top3": round(top3_es, 4),
        "fecha": datetime.date.today().isoformat(),
    }
    if args.validado_por:
        info["validado_por"] = args.validado_por
        info["descripcion"] = ""
    with open(os.path.join(args.salida, "modelo_info.json"), "w", encoding="utf-8") as f:
        json.dump(info, f, ensure_ascii=False, indent=2)

    with open(os.path.join(AQUI, "informe_palabras.txt"), "w", encoding="utf-8") as f:
        f.write("Modelo de PALABRAS (Seña a texto) — entrenado con los videos de la app\n")
        f.write(f"Fecha: {info['fecha']}   |   TensorFlow {tf.__version__}\n\n")
        f.write(f"Palabras: {len(nombres)}   |   Entrada: {PASOS} cuadros × {TAMANO_CUADRO} números\n")
        f.write(f"Entrenamiento: {len(X_tr)} secuencias ({args.por_sena} variaciones por palabra)\n")
        f.write(f"Tamaño del .tflite: {len(contenido) / 1024:.1f} kB\n\n")
        f.write(f"Seña original (sin variaciones):  {acc_li * 100:5.1f} %   top 3: {top3_li * 100:5.1f} %\n")
        f.write(f"Validación (otras variaciones):   {acc_va * 100:5.1f} %   top 3: {top3_va * 100:5.1f} %\n")
        f.write(f"Prueba de estrés (variaciones más fuertes que las del entrenamiento):\n")
        f.write(f"                                  {acc_es * 100:5.1f} %   top 3: {top3_es * 100:5.1f} %\n")
        f.write(f"Diferencia Keras ↔ TFLite: {diferencia:.2e}\n\n")
        f.write("OJO: todo sale de UN video por palabra (una persona). Estos números dicen que el modelo\n"
                "aprendió las señas de los videos; con otras personas (y con niños) hay que medirlo en el celular.\n\n")
        f.write("Palabras con menos aciertos en la prueba de estrés:\n")
        for nombre, acierto in sorted(por_palabra, key=lambda t: t[1])[:15]:
            f.write(f"  {nombre:<26} {acierto * 100:5.1f} %\n")
        f.write("\nConfusiones más frecuentes en la prueba de estrés (real → dijo el modelo, veces):\n")
        for (real, pred), veces in peores:
            f.write(f"  {nombres[real]:<26} → {nombres[pred]:<26} {veces}\n")
    print(f"\nListo → {os.path.abspath(args.salida)}  (informe_palabras.txt)")


if __name__ == "__main__":
    main()
