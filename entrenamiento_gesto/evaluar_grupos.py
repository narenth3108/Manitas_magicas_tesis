#!/usr/bin/env python3
"""
Compara modelos .tflite de Seña a texto como los usa la app desde diciembre de 2026: cada seña con su
grupo del selector (Palabras · Números · Letras), con las MISMAS señas de prueba para todos los modelos.

  - «estrés»: variaciones más fuertes que las del entrenamiento (fuerza 1,6);
  - «otra persona»: fuerza 1,3 y siempre otra amplitud de movimiento y otra forma de la mano.
  - «otra persona, más fuerte»: lo mismo con fuerza 1,6 (más difícil que todo lo que se ve al entrenar).

Si un modelo viejo todavía tiene una seña que se quitó del diccionario (por ejemplo «Silla»), esa seña
no se permite (igual que si no estuviera), para comparar con el mismo diccionario.

    python evaluar_grupos.py carpeta_modelo1 carpeta_modelo2 …
"""
import os
import sys

os.environ.setdefault("TF_USE_LEGACY_KERAS", "1")
import numpy as np

from entrenar_senas import QUITADAS, REFUERZO_PALABRAS, cargar, conjunto_completo, decidir, vistas
from prueba_grupos import GRUPOS, grupo_de, probar, resumir, texto_resumen

AQUI = os.path.dirname(os.path.abspath(__file__))
SEMILLA_PRUEBAS = 7          # la misma de entrenar_senas.py (--semilla-pruebas)


class Modelo:
    def __init__(self, carpeta):
        import tensorflow as tf
        self.it = tf.lite.Interpreter(model_path=os.path.join(carpeta, "sena_clasificador.tflite"))
        self.it.allocate_tensors()
        self.ent = self.it.get_input_details()[0]["index"]
        self.sal = self.it.get_output_details()[0]["index"]
        lineas = open(os.path.join(carpeta, "etiquetas.txt"), encoding="utf-8").read().splitlines()
        self.claves = [l.split("|")[0] for l in lineas if l.strip()]

    def __call__(self, X):
        salida = []
        for x in X:
            self.it.set_tensor(self.ent, x[None].astype(np.float32))
            self.it.invoke()
            salida.append(self.it.get_tensor(self.sal)[0].copy())
        return np.array(salida)


def main():
    carpetas = sys.argv[1:]
    if not carpetas:
        print(__doc__)
        return
    senas, ancho, alto = cargar(os.path.join(AQUI, "muestras", "senas_crudo.npz"))
    senas = [s for s in senas if s["palabra"] not in QUITADAS]
    nombres = [s["palabra"] for s in senas]
    sp = SEMILLA_PRUEBAS
    pruebas = {
        "estrés": conjunto_completo(senas, ancho, alto, 10, sp + 3, fuerza=1.6),
        "otra persona": conjunto_completo(senas, ancho, alto, 10, sp + 5, fuerza=1.3, persona=1.0),
        "otra persona, más fuerte": conjunto_completo(senas, ancho, alto, 10, sp + 6, fuerza=1.6, persona=1.0),
    }
    fallaron = [n for n in REFUERZO_PALABRAS if n in nombres]
    resultados = {}
    for carpeta in carpetas:
        m = Modelo(carpeta)
        print(f"\n== {os.path.basename(os.path.normpath(carpeta))}  ({len(m.claves)} clases)")
        resultados[carpeta] = {}
        for prueba, (seqs, ys) in pruebas.items():
            res = probar(m, m.claves, seqs, [nombres[y] for y in ys], vistas, decidir, quitar=set(QUITADAS))
            resultados[carpeta][prueba] = res
            print(f"  Prueba «{prueba}»:")
            for g in GRUPOS:
                print("    " + texto_resumen(g.capitalize().replace("Numeros", "Números"),
                                         resumir(res, [n for n in nombres if grupo_de(n) == g])))
            print("    " + texto_resumen("Las que fallaron en el celular", resumir(res, fallaron)))
    if len(carpetas) >= 2:
        a, b = carpetas[0], carpetas[-1]
        print(f"\nSeñas que fallaron en el celular, «otra persona, más fuerte» (bien escritas de 10): "
              f"{os.path.basename(os.path.normpath(a))} → {os.path.basename(os.path.normpath(b))}")
        for n in fallaron:
            ra, rb = resultados[a]["otra persona, más fuerte"][n], resultados[b]["otra persona, más fuerte"][n]
            err = ", ".join(f"{k} {v}" for k, v in sorted(rb["errores"].items(), key=lambda kv: -kv[1]))
            print(f"  {n:<22} {ra['bien']:2d} → {rb['bien']:2d}" + (f"   (escribió otra: {err})" if err else ""))


if __name__ == "__main__":
    main()
