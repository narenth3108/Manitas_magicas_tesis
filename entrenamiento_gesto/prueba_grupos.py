"""
Prueba de Seña a texto tal como la usa la app desde diciembre de 2026: con el selector
Palabras · Números · Letras (ya no hay «Todo»). Cada seña se prueba con el grupo al que pertenece
(una palabra con «Palabras», un número con «Números», una letra con «Letras»), igual que
DecisionSena.filtrar en la app: antes de decidir se dejan solo las señas del grupo y «Sin seña».

Se usa desde entrenar_senas.py (al final del entrenamiento) y desde evaluar_grupos.py (para comparar
modelos con las mismas señas de prueba).

Hay dos tipos de prueba:
  - "estrés": variaciones más fuertes que las del entrenamiento (fuerza 1,6), como en las pruebas anteriores;
  - "otra persona": además de la fuerza 1,3, la seña se hace con otra amplitud de movimiento y con la forma
    de la mano un poco distinta (ver `variar(..., persona=1)` en entrenar_senas.py). Es lo más parecido que
    se puede armar, sin videos de otras personas, a una seña hecha por alguien distinto al de los videos.

Ninguna de las dos reemplaza la prueba en el celular con personas reales.
"""
import numpy as np

CLAVE_SIN_SENA = "_sin_sena"
GRUPOS = ("PALABRAS", "NUMEROS", "LETRAS")


def grupo_de(clave):
    """Igual que DecisionSena.grupoDe (Kotlin): "0"…"10" números, una sola letra letras, lo demás palabras."""
    if clave == CLAVE_SIN_SENA:
        return None
    if clave and clave.isdigit():
        return "NUMEROS"
    if len(clave) == 1:
        return "LETRAS"
    return "PALABRAS"


def filtrar(probs, claves, grupo, quitar=()):
    """
    Igual que DecisionSena.filtrar: deja solo las señas del grupo (y «Sin seña») y reparte de nuevo la
    probabilidad para que sume 1. `quitar`: claves que tampoco se permiten (p. ej. «Silla» en un modelo
    viejo que todavía la tiene).
    """
    deja = np.array([(c == CLAVE_SIN_SENA or grupo_de(c) == grupo) and c not in quitar for c in claves])
    q = probs * deja[None, :]
    s = q.sum(axis=1, keepdims=True)
    s[s == 0] = 1.0
    return q / s


def probar(predecir, claves, secuencias, esperadas, vistas, decidir, quitar=()):
    """
    predecir(X) → probabilidades (n, clases) del modelo; claves: etiquetas del modelo (en su orden);
    secuencias: lista de señas completas (n_cuadros, 138); esperadas: la clave correcta de cada una.
    Devuelve, por clave, un diccionario con: bien (se escribió la correcta), mal (se escribió otra, con cuál),
    duda («No estoy seguro») y sin («No reconocí una seña»).
    """
    sin_idx = claves.index(CLAVE_SIN_SENA) if CLAVE_SIN_SENA in claves else -1
    res = {}
    for f, esperada in zip(secuencias, esperadas):
        r = res.setdefault(esperada, dict(n=0, bien=0, mal=0, duda=0, sin=0, errores={}))
        p = filtrar(predecir(vistas(f)), claves, grupo_de(esperada), quitar)
        clase, _, tipo = decidir(p, sin_idx)
        r["n"] += 1
        if tipo == "sena":
            if claves[clase] == esperada:
                r["bien"] += 1
            else:
                r["mal"] += 1
                r["errores"][claves[clase]] = r["errores"].get(claves[clase], 0) + 1
        elif tipo == "duda":
            r["duda"] += 1
        else:
            r["sin"] += 1
    return res


def resumir(res, solo=None):
    """Totales (bien, mal, duda, sin, n) de las claves en `solo` (o de todas)."""
    claves = [c for c in res if solo is None or c in solo]
    t = {k: sum(res[c][k] for c in claves) for k in ("n", "bien", "mal", "duda", "sin")}
    return t


def texto_resumen(nombre, t):
    n = max(1, t["n"])
    return (f"{nombre:<34} bien escritas {t['bien'] / n * 100:5.1f} %   otra seña {t['mal'] / n * 100:4.1f} %   "
            f"«no estoy seguro» {t['duda'] / n * 100:4.1f} %   «no reconocí» {t['sin'] / n * 100:4.1f} %   ({t['n']} señas)")
