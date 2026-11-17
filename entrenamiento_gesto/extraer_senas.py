#!/usr/bin/env python3
"""
Saca de los VIDEOS de las señas de la app (app/src/main/res/raw/sena_*.mp4) lo que necesita el
modelo de Seña a texto: las 171 señas del diccionario (27 letras con la Ñ, los números del 0 al 10
y 133 palabras) en un solo modelo.

Muchas señas se hacen con MOVIMIENTO (casi todas las palabras y letras como la J, la Ñ, la S, la X
y la Z), algunas con las DOS manos y en un LUGAR del cuerpo (la boca, la frente, el pecho...). Por
eso, en cada cuadro del video se guarda:
  - las dos manos: los 21 puntos de cada una y si es la mano izquierda o la derecha
    (MediaPipe Hand Landmarker, el mismo hand_landmarker.task de la app);
  - la cara: su centro y su tamaño (MediaPipe Face Detector con face_detection_short_range.tflite,
    el mismo archivo que usa la app). La cara sirve de referencia para saber DÓNDE está cada mano.

Resultado: muestras/senas_crudo.npz, con todos los cuadros de todos los videos. De ahí,
entrenar_senas.py arma las secuencias (caracteristicas_secuencia.py) y entrena el modelo.

    python extraer_senas.py
    python entrenar_senas.py

Requisitos:  pip install mediapipe opencv-python
"""
import argparse
import os
import sys

import numpy as np

AQUI = os.path.dirname(os.path.abspath(__file__))
APP = os.path.join(AQUI, "..", "app", "src", "main")


def leer_senas(ruta_videos_senas):
    """Lee VideosSenas.kt y devuelve [(archivo, seña)] de todo el diccionario: palabras, letras y números."""
    import re
    texto = open(ruta_videos_senas, encoding="utf-8").read()
    pares = re.findall(r'"([^"]+)" to "(sena_[a-z0-9_]+)"', texto)
    vistos, salida = set(), []
    for palabra, archivo in pares:
        if archivo in vistos:
            continue                      # un video con dos nombres (sinónimos) se procesa una vez
        vistos.add(archivo)
        salida.append((archivo, palabra))
    return salida


def crear_detectores(modelo_manos, modelo_cara):
    from mediapipe.tasks.python import BaseOptions, vision
    manos = vision.HandLandmarker.create_from_options(vision.HandLandmarkerOptions(
        base_options=BaseOptions(model_asset_path=modelo_manos),
        running_mode=vision.RunningMode.VIDEO,
        num_hands=2,
        # Umbrales bajos: en los videos las manos ocupan poco espacio del cuadro (540 × 486)
        min_hand_detection_confidence=0.3,
        min_hand_presence_confidence=0.3,
        min_tracking_confidence=0.3,
    ))
    cara = vision.FaceDetector.create_from_options(vision.FaceDetectorOptions(
        base_options=BaseOptions(model_asset_path=modelo_cara),
        running_mode=vision.RunningMode.VIDEO,
        min_detection_confidence=0.5,
    ))
    return manos, cara


def procesar_video(ruta, manos, cara, tiempo_inicial_ms):
    """
    Devuelve un diccionario con, por cuadro:
      puntos[T, 2, 21, 3]  (NaN si esa mano no está). Posición 0 = mano izquierda, 1 = derecha,
                           según MediaPipe.
      cara[T, 4]           centro x, centro y, ancho, alto de la cara en 0..1 (NaN si no se vio)
    """
    import cv2
    import mediapipe as mp
    cap = cv2.VideoCapture(ruta)
    ancho, alto = int(cap.get(cv2.CAP_PROP_FRAME_WIDTH)), int(cap.get(cv2.CAP_PROP_FRAME_HEIGHT))
    fps = cap.get(cv2.CAP_PROP_FPS) or 30.0
    puntos, caras = [], []
    t = 0
    while True:
        ok, cuadro = cap.read()
        if not ok:
            break
        imagen = mp.Image(image_format=mp.ImageFormat.SRGB, data=cv2.cvtColor(cuadro, cv2.COLOR_BGR2RGB))
        marca = tiempo_inicial_ms + int(round(t * 1000.0 / fps))
        t += 1

        p = np.full((2, 21, 3), np.nan, dtype=np.float32)
        r = manos.detect_for_video(imagen, marca)
        for lm, lado in zip(r.hand_landmarks, r.handedness):
            k = 0 if lado[0].category_name == "Left" else 1
            if not np.isnan(p[k, 0, 0]):  # dos manos con el mismo lado: se queda la primera
                continue
            p[k] = [[q.x, q.y, q.z] for q in lm]
        puntos.append(p)

        c = np.full(4, np.nan, dtype=np.float32)
        rc = cara.detect_for_video(imagen, marca)
        if rc.detections:
            caja = max(rc.detections, key=lambda d: d.bounding_box.width).bounding_box
            c[:] = [(caja.origin_x + caja.width / 2) / ancho, (caja.origin_y + caja.height / 2) / alto,
                    caja.width / ancho, caja.height / alto]
        caras.append(c)
    cap.release()
    return np.array(puntos), np.array(caras), ancho, alto, fps, marca + 1000


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--videos", default=os.path.join(APP, "res", "raw"))
    ap.add_argument("--lista", default=os.path.join(APP, "java", "com", "manitasmagicas", "app", "ui",
                                                    "diccionario", "VideosSenas.kt"),
                    help="VideosSenas.kt de la app (de ahí sale qué video es de qué seña)")
    ap.add_argument("--modelo-manos", default=os.path.join(APP, "assets", "gesto", "hand_landmarker.task"))
    ap.add_argument("--modelo-cara", default=os.path.join(APP, "assets", "gesto", "face_detection_short_range.tflite"))
    ap.add_argument("--salida", default=os.path.join(AQUI, "muestras", "senas_crudo.npz"))
    ap.add_argument("--solo", nargs="*", help="procesar solo estos videos (para probar), p. ej. sena_mama")
    args = ap.parse_args()

    for ruta in (args.modelo_manos, args.modelo_cara, args.lista):
        if not os.path.exists(ruta):
            sys.exit(f"No encuentro {ruta}")

    palabras = leer_senas(args.lista)
    if args.solo:
        palabras = [p for p in palabras if p[0] in args.solo]
    manos, cara = crear_detectores(args.modelo_manos, args.modelo_cara)

    archivos, textos, inicios, todos_puntos, todas_caras = [], [], [], [], []
    tiempo, total = 0, 0
    for i, (archivo, palabra) in enumerate(palabras):
        ruta = os.path.join(args.videos, archivo + ".mp4")
        if not os.path.exists(ruta):
            print(f"  ⚠ No existe {ruta}; se omite.")
            continue
        puntos, caras, ancho, alto, fps, tiempo = procesar_video(ruta, manos, cara, tiempo)
        con_mano = int((~np.isnan(puntos[:, :, 0, 0])).any(axis=1).sum())
        con_cara = int((~np.isnan(caras[:, 0])).sum())
        print(f"  [{i + 1:3d}/{len(palabras)}] {palabra:<26} {len(puntos):4d} cuadros | "
              f"manos en {con_mano:4d} | cara en {con_cara:4d}", flush=True)
        archivos.append(archivo)
        textos.append(palabra)
        inicios.append(total)
        todos_puntos.append(puntos)
        todas_caras.append(caras)
        total += len(puntos)
    manos.close()
    cara.close()

    os.makedirs(os.path.dirname(args.salida), exist_ok=True)
    np.savez_compressed(
        args.salida,
        archivos=np.array(archivos), palabras=np.array(textos),
        inicios=np.array(inicios + [total]),
        puntos=np.concatenate(todos_puntos).astype(np.float32),
        caras=np.concatenate(todas_caras).astype(np.float32),
        ancho=ancho, alto=alto, fps=fps,
    )
    print(f"{len(archivos)} videos, {total} cuadros → {os.path.abspath(args.salida)}")


if __name__ == "__main__":
    main()
