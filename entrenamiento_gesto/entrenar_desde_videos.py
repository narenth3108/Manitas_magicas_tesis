#!/usr/bin/env python3
"""
Todo en un paso: saca las muestras de los videos de la app y entrena los dos modelos de Seña a texto.

    python entrenar_desde_videos.py

1. extraer_de_videos.py   → muestras/letras.csv y muestras/numeros.csv
2. entrenar_clasificador.py → app/src/main/assets/gesto/letras/  y  app/src/main/assets/gesto/numeros/
3. informe_entrenamiento.txt (resumen de los dos modelos) + informe_letras.txt e informe_numeros.txt

Después, vuelve a compilar la app.

Requisitos:  pip install -r requirements.txt
"""
import datetime
import json
import os
import subprocess
import sys

from extraer_de_videos import APP, LETRAS_ESTATICAS, NUMEROS, extraer_todo

AQUI = os.path.dirname(os.path.abspath(__file__))
FUENTE = "videos de las señas de la app (una persona, una toma por seña)"
MODELOS = [
    ("letras", "Reconoce 22 letras: todas menos J, Ñ, S, X y Z, que llevan movimiento. "
               "Modelo aún sin validar con otras personas."),
    ("numeros", "Reconoce los números del 0 al 10. Modelo aún sin validar con otras personas."),
]


def main():
    print("1) Sacando las muestras de los videos…")
    resumen = extraer_todo(os.path.join(APP, "res", "raw"),
                           os.path.join(APP, "assets", "gesto", "hand_landmarker.task"),
                           NUMEROS + LETRAS_ESTATICAS, os.path.join(AQUI, "muestras"))

    infos = {}
    for nombre, descripcion in MODELOS:
        print(f"\n2) Entrenando el modelo de {nombre}…")
        subprocess.run([sys.executable, os.path.join(AQUI, "entrenar_clasificador.py"),
                        "--muestras", os.path.join(AQUI, "muestras", f"{nombre}.csv"),
                        "--descripcion", descripcion, "--fuente", FUENTE], check=True)
        with open(os.path.join(APP, "assets", "gesto", nombre, "modelo_info.json"), encoding="utf-8") as f:
            infos[nombre] = json.load(f)

    with open(os.path.join(AQUI, "informe_entrenamiento.txt"), "w", encoding="utf-8") as f:
        f.write(f"Entrenamiento desde los videos de la app — {datetime.date.today().isoformat()}\n")
        f.write(f"Fuente: {FUENTE}\n\n")
        f.write("Muestras sacadas de cada video (cuadros con la seña quieta):\n")
        f.write("  seña  cuadros  con mano  quietos\n")
        for et, total, det, quietos, ok in resumen:
            f.write(f"  {et:>4}  {total:7d}  {det:8d}  {quietos:7d}{'' if ok else '  (descartado)'}\n")
        f.write("\nModelos:\n")
        for nombre, info in infos.items():
            f.write(f"  {nombre}: {len(info['senas'])} señas | entrenamiento {info['muestras_entrenamiento']} | "
                    f"validación {info['muestras_validacion']} | precisión {info['precision_validacion'] * 100:.1f}% | "
                    f"estrés {info['precision_estres'] * 100:.1f}% | estado {info['estado']}\n")
        f.write("\nOjo: todas las muestras son de una sola persona y de una sola toma por seña. La validación se hace\n"
                "con el final de cada toma, así que la precisión es optimista. La prueba real es con otras\n"
                "personas (niños y adultos) frente al celular. Detalle y matrices: informe_letras.txt, informe_numeros.txt\n")
    print("\nListo. Resumen en informe_entrenamiento.txt. Vuelve a compilar la app.")


if __name__ == "__main__":
    main()
