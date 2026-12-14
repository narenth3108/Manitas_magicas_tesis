#!/usr/bin/env python3
"""
¿Cuántas veces escribe una seña cuando la persona NO está haciendo ninguna? Compara modelos .tflite de Seña a
texto con 600 movimientos que no son seña (trozos de señas pegados y cuadros revueltos, ver `sin_sena` en
entrenar_senas.py): 300 normales y 300 «como otra persona». Se prueba sin filtrar y con cada grupo del
selector de la app (Palabras · Números · Letras), con la misma decisión que la app (5 recortes, confianza ≥ 0,85).

Las 600 son las mismas para todos los modelos (semillas fijas 501 y 502), y distintas de las de
entrenamiento. Menos es mejor.

    python evaluar_no_senas.py carpeta_modelo1 carpeta_modelo2 …
"""
import os
import sys

os.environ.setdefault("TF_USE_LEGACY_KERAS", "1")

from entrenar_senas import QUITADAS, cargar, decidir, sin_sena, vistas
from evaluar_modelo import Modelo
from prueba_grupos import GRUPOS, filtrar

AQUI = os.path.dirname(os.path.abspath(__file__))
NOMBRE_GRUPO = {"PALABRAS": "Palabras", "NUMEROS": "Números", "LETRAS": "Letras"}


def main():
    carpetas = sys.argv[1:]
    if not carpetas:
        print(__doc__)
        return
    senas, ancho, alto = cargar(os.path.join(AQUI, "muestras", "senas_crudo.npz"))
    senas = [s for s in senas if s["palabra"] not in QUITADAS]
    nombres = [s["palabra"] for s in senas]
    neg = (sin_sena(senas, ancho, alto, 300, 501, completa=True)
           + sin_sena(senas, ancho, alto, 300, 502, completa=True, persona=1.0))
    for carpeta in carpetas:
        m = Modelo(carpeta).alinear(nombres)
        partes = []
        for g in (None,) + GRUPOS:
            escritas = [0, 0]          # [normales, «como otra persona»]
            for i, f in enumerate(neg):
                p = m(vistas(f))
                if g:
                    p = filtrar(p, m.salidas, g)
                _, _, tipo = decidir(p, m.sin)
                escritas[i >= 300] += tipo == "sena"
            nombre = NOMBRE_GRUPO[g] if g else "sin filtrar"
            partes.append(f"{nombre}: {sum(escritas)}/600 ({escritas[0]} + {escritas[1]} «como otra persona»)")
        print(f"{os.path.basename(os.path.normpath(carpeta))}: escritas como seña  " + "   ".join(partes), flush=True)


if __name__ == "__main__":
    main()
