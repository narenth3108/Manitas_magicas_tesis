#!/usr/bin/env python3
"""
Cómo le va a cada modelo con los NÚMEROS en Seña a texto, con la decisión de la app (5 recortes, todos de
acuerdo y confianza ≥ 0,85), eligiendo «Todo» o «Números» arriba de la cámara.

    python evaluar_numeros.py carpeta_modelo1 carpeta_modelo2 …
"""
import os, sys
os.environ.setdefault("TF_USE_LEGACY_KERAS", "1")
import numpy as np
from entrenar_senas import QUITADAS, cargar, conjunto_completo, decidir, vistas
from evaluar_modelo import Modelo

AQUI = os.path.dirname(os.path.abspath(__file__))


def filtrar(P, permitidas, sin):
    Q = np.zeros_like(P)
    idx = list(permitidas) + ([sin] if sin >= 0 else [])
    Q[:, idx] = P[:, idx]
    return Q / Q.sum(axis=1, keepdims=True)


def main():
    senas, ancho, alto = cargar(os.path.join(AQUI, "muestras", "senas_crudo.npz"))
    senas = [s for s in senas if s["palabra"] not in QUITADAS]          # señas que ya no están en la app
    nombres = [s["palabra"] for s in senas]
    numeros = [i for i, n in enumerate(nombres) if n.isdigit()]
    pruebas = {f: conjunto_completo(senas, ancho, alto, 20, s, fuerza=f) for f, s in ((1.0, 21), (1.6, 22))}
    for carpeta in sys.argv[1:]:
        m = Modelo(carpeta).alinear(nombres)
        print(f"\n== {os.path.basename(os.path.normpath(carpeta))}")
        for fuerza, (S, Y) in pruebas.items():
            for modo in ("Todo", "Números"):
                t = {"sena": 0, "duda": 0, "sin_sena": 0}; bien = 0; mal = {}
                sel = [k for k, y in enumerate(Y) if y in numeros]
                for k in sel:
                    P = m(vistas(S[k]))
                    if modo == "Números":
                        P = filtrar(P, numeros, m.sin)
                    c, _, tipo = decidir(P, m.sin)
                    t[tipo] += 1
                    if tipo == "sena":
                        if c == Y[k]: bien += 1
                        else: mal[f"{nombres[Y[k]]}→{nombres[c]}"] = mal.get(f"{nombres[Y[k]]}→{nombres[c]}", 0) + 1
                n = len(sel)
                print(f"  fuerza {fuerza} · {modo:8s}: escribe {t['sena'] / n * 100:5.1f} %  correctas {bien / max(1, t['sena']) * 100:5.1f} %"
                      f"  ({bien} de {n} bien escritas)  duda {t['duda']}  sin seña {t['sin_sena']}  errores {mal}")


if __name__ == "__main__":
    main()
