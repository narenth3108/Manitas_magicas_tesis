#!/usr/bin/env python3
"""
¿El modelo separa POR EL MOVIMIENTO las señas que tienen la misma forma de mano (1/6, 2/7, 3/8, 4/9, A/10,
N/Ñ y 5/Amarillo)? Para cada par se prueban: los dos videos originales, el video con movimiento al que se le
quita el movimiento (debe decir la seña quieta) y el video quieto al que se le pone el movimiento (debe decir la
seña con movimiento); además, la A quieta del final de Tía. Cada caso con 20 variaciones de la prueba de
estrés y la decisión de la app (5 recortes, todos de acuerdo, confianza ≥ 0,85), con el selector en «Todo» y
en el grupo de la seña esperada (Letras, Números o Palabras).

    python evaluar_movimiento.py carpeta_modelo1 carpeta_modelo2 …
"""
import os, sys
os.environ.setdefault("TF_USE_LEGACY_KERAS", "1")
import numpy as np
from entrenar_senas import QUITADAS, cargar, conjunto_completo, decidir, vistas
from evaluar_modelo import Modelo
from evaluar_numeros import filtrar
from pares_movimiento import casos_de_prueba

AQUI = os.path.dirname(os.path.abspath(__file__))


def main():
    senas, ancho, alto = cargar(os.path.join(AQUI, "muestras", "senas_crudo.npz"))
    senas = [s for s in senas if s["palabra"] not in QUITADAS]          # señas que ya no están en la app
    nombres = [s["palabra"] for s in senas]
    def grupo(n):
        return "Números" if n.isdigit() else ("Letras" if len(n) == 1 else "Palabras")
    indices = {g: [i for i, n in enumerate(nombres) if grupo(n) == g] for g in ("Letras", "Números", "Palabras")}
    casos = casos_de_prueba(senas, ancho, alto)
    variaciones = [conjunto_completo([s], ancho, alto, 20, 40 + i, fuerza=1.3)[0] for i, (_, s, _) in enumerate(casos)]
    for carpeta in sys.argv[1:]:
        m = Modelo(carpeta).alinear(nombres)
        print(f"\n== {os.path.basename(os.path.normpath(carpeta))}")
        total = {"Todo": [0, 0], "Su grupo": [0, 0]}
        for (desc, _, esperada), seqs in zip(casos, variaciones):
            linea = f"  {desc:<34}"
            for modo in ("Todo", "Su grupo"):
                bien, dijo = 0, {}
                for f in seqs:
                    P = m(vistas(f))
                    if modo == "Su grupo":
                        P = filtrar(P, indices[grupo(nombres[esperada])], m.sin)
                    c, _, tipo = decidir(P, m.sin)
                    clave = nombres[c] if tipo == "sena" else ("duda" if tipo == "duda" else "sin seña")
                    dijo[clave] = dijo.get(clave, 0) + 1
                    bien += tipo == "sena" and c == esperada
                total[modo][0] += bien; total[modo][1] += len(seqs)
                resumen = ", ".join(f"{k} {v}" for k, v in sorted(dijo.items(), key=lambda kv: -kv[1]))
                linea += f" | {modo}: {bien:2d}/{len(seqs)} bien ({resumen})"
            print(linea)
        for modo, (b, n) in total.items():
            print(f"  TOTAL {modo}: {b}/{n} bien escritas ({b / n * 100:.1f} %)")


if __name__ == "__main__":
    main()
