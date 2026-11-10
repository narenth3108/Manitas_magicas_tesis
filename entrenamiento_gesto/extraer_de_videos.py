#!/usr/bin/env python3
"""
Saca muestras de entrenamiento de los VIDEOS de las señas de la app (app/src/main/res/raw/sena_*.mp4).

Para cada video:
  1. MediaPipe (el mismo hand_landmarker.task de la app) busca la mano en cada cuadro.
  2. Se buscan los cuadros en que la mano está QUIETA: es el momento en que se sostiene la seña
     (se descartan los cuadros en que la mano sube, baja o cambia de forma).
  3. Cada cuadro quieto se convierte en 63 números con caracteristicas.py (igual que la app).

El resultado son dos CSV con el mismo formato que el modo recolección de la app
(etiqueta,f0,...,f62): muestras/letras.csv y muestras/numeros.csv. Se entrena igual que con
las muestras de la app (o todo de una vez con  python entrenar_desde_videos.py):

    python extraer_de_videos.py
    python entrenar_clasificador.py --muestras muestras/letras.csv
    python entrenar_clasificador.py --muestras muestras/numeros.csv

Solo tiene sentido para señas ESTÁTICAS (una forma de la mano quieta): números y letras.
Por defecto se toman los números del 0 al 10 y las 22 letras que se hacen con la mano quieta; las letras
J, Ñ, S, X y Z llevan movimiento y se dejan por fuera (el clasificador mira un solo cuadro).

Requisitos:  pip install mediapipe opencv-python
"""
import argparse
import csv
import os
import sys

import numpy as np

from caracteristicas import TAMANO, extraer

AQUI = os.path.dirname(os.path.abspath(__file__))
APP = os.path.join(AQUI, "..", "app", "src", "main")

NUMEROS = [str(i) for i in range(11)]
LETRAS_ESTATICAS = list("abcdefghiklmnopqrtuvwy")        # sin J, Ñ, S, X ni Z (tienen movimiento)
NOMBRE_ARCHIVO = {"ñ": "enie"}                            # sena_enie.mp4


def etiqueta_de(sena):
    """'a' -> 'A', '3' -> '3'"""
    return sena.upper()


def crear_detector(ruta_modelo):
    from mediapipe.tasks.python import BaseOptions, vision
    opciones = vision.HandLandmarkerOptions(
        base_options=BaseOptions(model_asset_path=ruta_modelo),
        running_mode=vision.RunningMode.IMAGE,
        num_hands=1,
        min_hand_detection_confidence=0.3,
        min_hand_presence_confidence=0.3,
        min_tracking_confidence=0.3,
    )
    return vision.HandLandmarker.create_from_options(opciones)


def puntos_del_video(ruta, detector):
    """Devuelve (puntos[T,21,3] con NaN donde no hubo mano, ancho, alto)."""
    import cv2
    import mediapipe as mp
    cap = cv2.VideoCapture(ruta)
    ancho, alto = int(cap.get(cv2.CAP_PROP_FRAME_WIDTH)), int(cap.get(cv2.CAP_PROP_FRAME_HEIGHT))
    puntos = []
    while True:
        ok, cuadro = cap.read()
        if not ok:
            break
        imagen = mp.Image(image_format=mp.ImageFormat.SRGB, data=cv2.cvtColor(cuadro, cv2.COLOR_BGR2RGB))
        r = detector.detect(imagen)
        if r.hand_landmarks:
            puntos.append([[p.x, p.y, p.z] for p in r.hand_landmarks[0]])
        else:
            puntos.append(np.full((21, 3), np.nan).tolist())
    cap.release()
    return np.array(puntos, dtype=np.float32), ancho, alto


def cuadros_quietos(puntos, ancho, alto, umbral=0.15, hueco=4):
    """
    Busca el tramo más largo en que la muñeca casi no se mueve: es cuando se sostiene la seña.
    (Se mira solo la muñeca porque, con los dedos hacia abajo o de lado, MediaPipe hace "temblar"
    los puntos de los dedos aunque la mano esté quieta.)
    Velocidad de un cuadro = desplazamiento de la muñeca medido en tamaños de mano (muñeca → base del dedo medio).
    Después se quitan los cuadros raros del tramo: los que quedan lejos de la forma típica de la seña.
    Devuelve la lista de (índice de cuadro, 63 características).
    """
    T = len(puntos)
    feats, muneca, escala = [None] * T, np.full((T, 2), np.nan), np.full(T, np.nan)
    for t in range(T):
        if np.isnan(puntos[t, 0, 0]):
            continue
        f = extraer(puntos[t, :, 0], puntos[t, :, 1], puntos[t, :, 2], ancho, alto)
        if f is None:
            continue
        feats[t] = f
        muneca[t] = (puntos[t, 0, 0] * ancho, puntos[t, 0, 1] * alto)
        escala[t] = np.hypot((puntos[t, 9, 0] - puntos[t, 0, 0]) * ancho, (puntos[t, 9, 1] - puntos[t, 0, 1]) * alto)

    quieto = np.zeros(T, dtype=bool)
    for t in range(1, T):
        if feats[t] is not None and feats[t - 1] is not None:
            quieto[t] = np.hypot(*(muneca[t] - muneca[t - 1])) / escala[t] < umbral

    mejor, inicio, fin, fallos = (0, -1), None, None, 0
    for t in range(T):
        if quieto[t]:
            inicio = t if inicio is None else inicio
            fin, fallos = t, 0
        elif inicio is not None:
            fallos += 1
            if fallos > hueco:
                if fin - inicio > mejor[1] - mejor[0]:
                    mejor = (inicio, fin)
                inicio, fallos = None, 0
    if inicio is not None and fin - inicio > mejor[1] - mejor[0]:
        mejor = (inicio, fin)

    tramo = [(t, feats[t]) for t in range(mejor[0], mejor[1] + 1) if feats[t] is not None]
    if not tramo:
        return []
    X = np.array([f for _, f in tramo])
    mediana = np.median(X, axis=0)
    dist = np.linalg.norm(X - mediana, axis=1) / np.sqrt(21)
    limite = max(0.10, 2.5 * float(np.median(dist)))
    return [(t, f) for (t, f), d in zip(tramo, dist) if d <= limite]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--videos", default=os.path.join(APP, "res", "raw"), help="carpeta con los sena_*.mp4")
    ap.add_argument("--modelo-manos", default=os.path.join(APP, "assets", "gesto", "hand_landmarker.task"))
    ap.add_argument("--senas", nargs="+", default=NUMEROS + LETRAS_ESTATICAS,
                    help="señas a extraer (nombre del video sin 'sena_'); por defecto números y letras estáticas")
    ap.add_argument("--salida", default=os.path.join(AQUI, "muestras"), help="carpeta donde quedan letras.csv y numeros.csv")
    ap.add_argument("--minimo", type=int, default=15, help="mínimo de cuadros quietos para aceptar un video")
    args = ap.parse_args()
    extraer_todo(args.videos, args.modelo_manos, args.senas, args.salida, args.minimo)


def extraer_todo(videos, modelo_manos, senas, carpeta_salida, minimo=15):
    """Extrae las muestras y escribe letras.csv y numeros.csv. Devuelve el resumen por seña."""
    if not os.path.exists(modelo_manos):
        sys.exit(f"No encuentro el modelo de MediaPipe: {modelo_manos} (compila la app una vez para descargarlo)")
    detector = crear_detector(modelo_manos)
    os.makedirs(carpeta_salida, exist_ok=True)

    filas = {"numeros": [], "letras": []}
    resumen = []
    for sena in senas:
        ruta = os.path.join(videos, f"sena_{NOMBRE_ARCHIVO.get(sena, sena)}.mp4")
        if not os.path.exists(ruta):
            print(f"  ⚠ No existe {ruta}; se omite.")
            continue
        puntos, ancho, alto = puntos_del_video(ruta, detector)
        detectados = int((~np.isnan(puntos[:, 0, 0])).sum())
        quietos = cuadros_quietos(puntos, ancho, alto)
        ok = len(quietos) >= minimo
        resumen.append((etiqueta_de(sena), len(puntos), detectados, len(quietos), ok))
        print(f"  {etiqueta_de(sena):>5}: {len(puntos):4d} cuadros | mano en {detectados:4d} | seña quieta en "
              f"{len(quietos):4d}  {'ok' if ok else 'DESCARTADO (pocos cuadros quietos)'}")
        if ok:
            grupo = "numeros" if sena.isdigit() else "letras"
            filas[grupo] += [[etiqueta_de(sena)] + [f"{v:.6f}" for v in f] for _, f in quietos]
    detector.close()

    for grupo, datos in filas.items():
        if not datos:
            continue
        ruta = os.path.join(carpeta_salida, f"{grupo}.csv")
        with open(ruta, "w", newline="", encoding="utf-8") as f:
            w = csv.writer(f)
            w.writerow(["etiqueta"] + [f"f{i}" for i in range(TAMANO)])
            w.writerows(datos)
        print(f"{len(datos)} muestras de {len(set(d[0] for d in datos))} señas → {os.path.abspath(ruta)}")
    return resumen


if __name__ == "__main__":
    main()
