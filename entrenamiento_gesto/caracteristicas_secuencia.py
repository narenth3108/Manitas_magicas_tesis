"""
Gemelo en Python de CaracteristicasSecuencia.kt (la app Android), para el modelo de PALABRAS.

Una palabra en LSC casi siempre lleva movimiento, puede usar las dos manos y se hace en un lugar
del cuerpo. Por eso el modelo de palabras no mira un cuadro sino la SEÑA COMPLETA:

  1. Por cada cuadro se arma un vector de 138 números (función `cuadro`):
     para cada mano (posición 0 = izquierda y 1 = derecha, según MediaPipe), 69 números:
       - 1 si la mano está en el cuadro (0 si no; entonces los otros 68 van en 0)
       - dónde está la muñeca respecto a la cara (x, y), medido en "anchos de cara"
       - dónde está la punta del dedo índice respecto a la cara (x, y), igual
       - qué tan grande se ve la mano respecto a la cara (da idea de qué tan adelante está)
       - la forma de la mano: los mismos 63 números de caracteristicas.py (letras y números)
     Medir todo respecto a la cara hace que no importe en qué parte de la imagen esté el niño
     ni qué tan cerca esté del celular.
  2. La seña (todos los cuadros desde que aparecen las manos hasta que se van) se lleva a
     exactamente PASOS = 32 cuadros con `remuestrear` (toma cuadros repartidos de manera pareja):
     así no importa si se hizo rápido o despacio.

Los dos archivos (este y el .kt) DEBEN hacer exactamente lo mismo: si cambias uno, cambia el otro
y vuelve a entrenar. Hay una prueba en la app que lo vigila (CaracteristicasSecuenciaTest).
"""
import numpy as np

from caracteristicas import BASE_DEDO_MEDIO, MUNECA, PUNTOS, TAMANO as TAMANO_FORMA, extraer

PUNTA_INDICE = 8
POR_MANO = 1 + 2 + 2 + 1 + TAMANO_FORMA      # 69
MANOS = 2
TAMANO_CUADRO = MANOS * POR_MANO              # 138
PASOS = 32


def cuadro(manos, cara, ancho, alto):
    """
    manos: lista de 2 elementos (izquierda, derecha); cada uno None o (x, y, z) con 21 valores
           como los entrega MediaPipe.
    cara:  (centro_x, centro_y, ancho_cara) en 0..1 (proporción de la imagen).
    Devuelve 138 floats. Si la cara no sirve, devuelve None.
    """
    cx, cy, cw = (np.float32(v) for v in cara)
    fx = cx * np.float32(ancho)
    fy = cy * np.float32(alto)
    fw = cw * np.float32(ancho)
    if not fw > 1.0:
        return None
    salida = np.zeros(TAMANO_CUADRO, dtype=np.float32)
    for k in range(MANOS):
        mano = manos[k]
        if mano is None:
            continue
        x, y, z = (np.asarray(v, dtype=np.float32) for v in mano)
        forma = extraer(x, y, z, ancho, alto)
        if forma is None:
            continue
        px = x[:PUNTOS] * np.float32(ancho)
        py = y[:PUNTOS] * np.float32(alto)
        pz = z[:PUNTOS] * np.float32(ancho)
        dx = px[BASE_DEDO_MEDIO] - px[MUNECA]
        dy = py[BASE_DEDO_MEDIO] - py[MUNECA]
        dz = pz[BASE_DEDO_MEDIO] - pz[MUNECA]
        escala = np.float32(np.sqrt(dx * dx + dy * dy + dz * dz))
        o = k * POR_MANO
        salida[o] = 1.0
        salida[o + 1] = (px[MUNECA] - fx) / fw
        salida[o + 2] = (py[MUNECA] - fy) / fw
        salida[o + 3] = (px[PUNTA_INDICE] - fx) / fw
        salida[o + 4] = (py[PUNTA_INDICE] - fy) / fw
        salida[o + 5] = escala / fw
        salida[o + 6:o + POR_MANO] = forma
    return salida


def indices_remuestreo(n, pasos=PASOS):
    """Qué cuadros tomar de una seña de n cuadros. Cuentas con enteros para que Kotlin dé igual."""
    if n <= 0:
        return []
    if pasos == 1:
        return [0]
    return [(2 * i * (n - 1) + (pasos - 1)) // (2 * (pasos - 1)) for i in range(pasos)]


def remuestrear(cuadros, pasos=PASOS):
    """cuadros: arreglo (n, 138). Devuelve (pasos, 138)."""
    cuadros = np.asarray(cuadros, dtype=np.float32)
    return cuadros[indices_remuestreo(len(cuadros), pasos)]
