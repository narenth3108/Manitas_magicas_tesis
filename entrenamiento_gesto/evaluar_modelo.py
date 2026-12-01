#!/usr/bin/env python3
"""
Compara modelos .tflite de Seña a texto con las MISMAS pruebas (para elegir cuál va a la app):

  - prueba de estrés: variaciones más fuertes que las del entrenamiento (mismas semillas para todos);
  - estrés + aumento cinemático;
  - decisión de la app (5 recortes, todos de acuerdo, confianza ≥ 0,85): cuántas se escriben y cuántas bien;
  - movimientos que no son seña: cuántos escribiría como si fueran una seña;
  - simulación del celular con los videos (cara cuadro a cuadro, 30/15/10 cuadros por segundo, espejo).

    python evaluar_modelo.py carpeta_modelo1 carpeta_modelo2 …
"""
import os
import sys

os.environ.setdefault("TF_USE_LEGACY_KERAS", "1")
import numpy as np
import tensorflow as tf

from caracteristicas_secuencia import cuadro, indices_remuestreo
from entrenar_senas import (CLAVE_SIN_SENA, QUITADAS, cargar, conjunto, conjunto_completo, decidir, sin_sena, vistas)

AQUI = os.path.dirname(os.path.abspath(__file__))


class Modelo:
    def __init__(self, carpeta):
        self.it = tf.lite.Interpreter(model_path=os.path.join(carpeta, "sena_clasificador.tflite"))
        self.it.allocate_tensors()
        self.ent = self.it.get_input_details()[0]["index"]
        self.sal = self.it.get_output_details()[0]["index"]
        lineas = open(os.path.join(carpeta, "etiquetas.txt"), encoding="utf-8").read().splitlines()
        self.claves = [l.split("|")[0] for l in lineas if l.strip()]
        self.sin = self.claves.index(CLAVE_SIN_SENA) if CLAVE_SIN_SENA in self.claves else -1
        self.kb = os.path.getsize(os.path.join(carpeta, "sena_clasificador.tflite")) / 1024
        self.orden = None
        self.salidas = list(self.claves)       # qué seña es cada salida (cambia con alinear)

    def alinear(self, nombres):
        """
        Para comparar modelos con listas de señas distintas (p. ej. uno viejo que todavía tiene «Silla»):
        las salidas se ponen en el orden de `nombres` (y «Sin seña» al final); las señas que el modelo tiene
        de más se descartan y la probabilidad se reparte de nuevo entre las demás.
        """
        self.orden = [self.claves.index(n) for n in nombres] + ([self.claves.index(CLAVE_SIN_SENA)] if self.sin >= 0 else [])
        self.sin = len(nombres) if self.sin >= 0 else -1
        self.salidas = list(nombres) + ([CLAVE_SIN_SENA] if self.sin >= 0 else [])
        return self

    def __call__(self, X):
        salida = []
        for x in X:
            self.it.set_tensor(self.ent, x[None].astype(np.float32))
            self.it.invoke()
            salida.append(self.it.get_tensor(self.sal)[0].copy())
        salida = np.array(salida)
        if self.orden is not None:
            salida = salida[:, self.orden]
            salida /= salida.sum(axis=1, keepdims=True)
        return salida


def simular_celular(m, d, paso, espejo):
    W, H = int(d["ancho"]), int(d["alto"])
    ok_simple = ok_app = escritas = 0
    usadas = 0
    for i, pal in enumerate(d["palabras"]):
        if str(pal) not in m.salidas:
            continue                                     # seña que ya no está en la app (p. ej. Silla)
        usadas += 1
        s, e = d["inicios"][i], d["inicios"][i + 1]
        P = d["puntos"][s:e][::paso].copy()
        C = d["caras"][s:e][::paso].copy()
        if espejo:
            P[..., 0] = 1 - P[..., 0]
            P = P[:, ::-1]
            C[:, 0] = 1 - C[:, 0]
        cara, filas, grabando = None, [], False
        for p, c in zip(P, C):
            if not np.isnan(c[0]):
                cara = c[:3].copy() if cara is None else cara + 0.4 * (c[:3] - cara)
            manos = [None if np.isnan(p[k, 0, 0]) else (p[k, :, 0], p[k, :, 1], p[k, :, 2]) for k in range(2)]
            f = cuadro(manos, cara, W, H) if cara is not None else None
            hay = f is not None and (f[0] == 1 or f[69] == 1)
            if not grabando and not hay:
                continue
            grabando = True
            filas.append((f if f is not None else np.zeros(138, np.float32), hay))
        ult = max(j for j, (_, h) in enumerate(filas) if h)
        seq = np.array([f for f, _ in filas[:ult + 1]])
        ok_simple += m.salidas[int(m(seq[indices_remuestreo(len(seq))][None])[0].argmax())] == pal
        clase, _, tipo = decidir(m(vistas(seq)), m.sin)
        escritas += tipo == "sena"
        ok_app += tipo == "sena" and m.salidas[clase] == pal
    n = usadas
    return ok_simple / n, escritas / n, ok_app / max(1, escritas)


def main():
    carpetas = sys.argv[1:]
    senas, ancho, alto = cargar(os.path.join(AQUI, "muestras", "senas_crudo.npz"))
    senas = [s for s in senas if s["palabra"] not in QUITADAS]          # señas que ya no están en la app
    nombres = [s["palabra"] for s in senas]
    X_es, y_es = conjunto(senas, ancho, alto, 30, 9, fuerza=1.6, cinematico=False)
    X_ec, y_ec = conjunto(senas, ancho, alto, 30, 11, fuerza=1.6, cinematico=True)
    seqs_d, y_d = conjunto_completo(senas, ancho, alto, 10, 10, fuerza=1.6)
    negativos = sin_sena(senas, ancho, alto, 100, 19, fuerza=1.3, completa=True)
    d = np.load(os.path.join(AQUI, "muestras", "senas_crudo.npz"))
    for carpeta in carpetas:
        m = Modelo(carpeta).alinear(nombres)
        acc_es = float((m(X_es).argmax(1) == y_es).mean())
        acc_ec = float((m(X_ec).argmax(1) == y_ec).mean())
        tipos = {"sena": 0, "duda": 0, "sin_sena": 0}
        bien = 0
        for f, y in zip(seqs_d, y_d):
            clase, _, tipo = decidir(m(vistas(f)), m.sin)
            tipos[tipo] += 1
            bien += tipo == "sena" and clase == y
        neg = {"sena": 0, "duda": 0, "sin_sena": 0}
        for f in negativos:
            neg[decidir(m(vistas(f)), m.sin)[2]] += 1
        print(f"\n== {os.path.basename(os.path.normpath(carpeta))}  ({m.kb:.0f} kB, {len(m.claves)} clases)")
        print(f"  Estrés (1 predicción):           {acc_es * 100:5.1f} %")
        print(f"  Estrés + cinemático:             {acc_ec * 100:5.1f} %")
        print(f"  Decisión de la app ({len(y_d)} señas): se escriben {tipos['sena'] / len(y_d) * 100:5.1f} %, "
              f"correctas {bien / max(1, tipos['sena']) * 100:5.1f} % de las escritas; "
              f"duda {tipos['duda']}, sin seña {tipos['sin_sena']}")
        print(f"  No-señas (100): escritas como seña {neg['sena']}, duda {neg['duda']}, «sin seña» {neg['sin_sena']}")
        for paso in (1, 2, 3):
            for espejo in (False, True):
                a, cob, prec = simular_celular(m, d, paso, espejo)
                print(f"  Celular {30 // paso:2d} fps espejo={espejo!s:5}: 1 predicción {a * 100:5.1f} %  |  "
                      f"app: escribe {cob * 100:5.1f} %, correctas {prec * 100:5.1f} %")


if __name__ == "__main__":
    main()
