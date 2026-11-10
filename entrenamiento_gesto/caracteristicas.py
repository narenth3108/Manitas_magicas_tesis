"""
Gemelo en Python de CaracteristicasMano.kt (la app Android).

Convierte los 21 puntos de MediaPipe en los 63 números que come el clasificador.
Los dos archivos DEBEN hacer exactamente lo mismo; si cambias uno, cambia el otro
y vuelve a entrenar el modelo.

Pasos (idénticos a la app):
 1. x, y (0..1) y z (misma escala que x) -> píxeles: x*ancho, y*alto, z*ancho.
 2. Se resta la muñeca (punto 0).
 3. Se divide entre la distancia muñeca -> base del dedo medio (punto 9).
 4. Resultado: 21 puntos x (x, y, z) = 63 números.
"""
import numpy as np

PUNTOS = 21
TAMANO = PUNTOS * 3
MUNECA = 0
BASE_DEDO_MEDIO = 9
ESCALA_MINIMA_PX = 4.0


def extraer(x, y, z, ancho, alto):
    """x, y, z: arreglos de 21 valores como los entrega MediaPipe. Devuelve 63 floats o None."""
    x = np.asarray(x, dtype=np.float32)
    y = np.asarray(y, dtype=np.float32)
    z = np.asarray(z, dtype=np.float32)
    if len(x) < PUNTOS or len(y) < PUNTOS or len(z) < PUNTOS or ancho <= 0 or alto <= 0:
        return None
    px = x[:PUNTOS] * np.float32(ancho)
    py = y[:PUNTOS] * np.float32(alto)
    pz = z[:PUNTOS] * np.float32(ancho)
    d = np.array([px[BASE_DEDO_MEDIO] - px[MUNECA],
                  py[BASE_DEDO_MEDIO] - py[MUNECA],
                  pz[BASE_DEDO_MEDIO] - pz[MUNECA]], dtype=np.float32)
    escala = np.float32(np.sqrt(np.sum(d * d)))
    if escala < ESCALA_MINIMA_PX:
        return None
    salida = np.empty(TAMANO, dtype=np.float32)
    salida[0::3] = (px - px[MUNECA]) / escala
    salida[1::3] = (py - py[MUNECA]) / escala
    salida[2::3] = (pz - pz[MUNECA]) / escala
    return salida
