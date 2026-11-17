"""
Aumento cinemático de datos sobre los vectores YA NORMALIZADOS de Seña a texto.

Trabaja directamente sobre los cuadros de 138 números que arma caracteristicas_secuencia.py (gemelo de
CaracteristicasSecuencia.kt), sin tocar esa lógica. Por cada mano (k = 0 izquierda, 1 derecha) el bloque
de 69 números empieza en o = k * 69:

    o + 0         1 si la mano está en el cuadro (0 si no: entonces TODO el bloque vale 0)
    o + 1, o + 2  muñeca (punto 0) respecto al centro de la cara, en anchos de cara
    o + 3, o + 4  punta del índice (punto 8) respecto al centro de la cara, en anchos de cara
    o + 5         tamaño de la mano / ancho de la cara
    o + 6 … o+68  forma: los 21 puntos (x, y, z) respecto a la muñeca, divididos por el tamaño de la mano

Como la forma y la ubicación ya están normalizadas por escala, aquí NO se hace zoom. Se aplican:

  a) Deformación del tiempo: la duración total se estira o se encoge entre 80 % y 120 % y, además, cada
     tramo de la seña va a su propia velocidad (entre 0,8 y 1,2). Ojo: como la seña siempre se reparte en
     32 cuadros, estirarla de forma PAREJA no cambia nada; lo que sí cambia el resultado es que unos tramos
     vayan más rápido que otros, y eso es lo que se simula.
  b) Desplazamiento: un mismo corrimiento leve (± 0,15 anchos de cara) para toda la seña, sumado SOLO a la
     ubicación (muñeca e índice) de las manos que están.
  c) Rotación 3D leve (± 10° en cada eje, la misma para toda la seña) de la forma de cada mano alrededor de
     la muñeca, y ruido gaussiano (σ = 0,004) en la forma y la ubicación de las manos que están. La ubicación
     del índice se gira junto con la mano (giro en el plano de la imagen) para que siga siendo coherente.

Las manos ausentes quedan estrictamente en 0.0.
"""
import numpy as np

MANOS = 2
POR_MANO = 69
PUNTOS = 21
PASOS = 32
FORMA = 6                     # la forma empieza en o + 6


def _bloque(k):
    return k * POR_MANO


def deformar_tiempo(cuadros, rng, pasos=PASOS, duracion=(0.8, 1.2), velocidad=(0.8, 1.2), tramos=4):
    """
    cuadros: (n, 138), la seña completa (cuadros de la cámara, antes de llevarla a 32).
    Devuelve (pasos, 138) tomando cuadros reales (sin mezclar dos cuadros: así una mano que no está sigue
    valiendo 0 y nunca aparece "media mano").
    """
    cuadros = np.asarray(cuadros, dtype=np.float32)
    n = len(cuadros)
    if n == 1:
        return np.repeat(cuadros, pasos, axis=0)
    # Duración total (80 %–120 %): se simula con más o menos cuadros "vistos" antes de llevarla a 32
    m = max(2, int(round(n * rng.uniform(*duracion))))
    # Velocidad por tramos: cada tramo de la seña avanza a su propio ritmo
    v = rng.uniform(*velocidad, size=tramos)
    pos = np.linspace(0, tramos - 1, m - 1)
    rapidez = np.interp(pos, np.arange(tramos), v)
    tiempo = np.concatenate([[0.0], np.cumsum(1.0 / rapidez)])
    tiempo /= tiempo[-1]                                    # 0 … 1, avanzando a velocidades distintas
    salida_t = np.linspace(0, 1, pasos)
    fuente = np.interp(salida_t, tiempo, np.linspace(0, n - 1, m))
    idx = np.clip(np.round(fuente).astype(int), 0, n - 1)
    return cuadros[idx].copy()


def desplazar(seq, rng, maximo=0.15):
    """Suma el mismo corrimiento (dx, dy) a la muñeca y al índice de las manos que están, en toda la seña."""
    seq = seq.copy()
    dx, dy = rng.uniform(-maximo, maximo, size=2)
    for k in range(MANOS):
        o = _bloque(k)
        esta = seq[:, o] == 1.0
        seq[esta, o + 1] += dx
        seq[esta, o + 3] += dx
        seq[esta, o + 2] += dy
        seq[esta, o + 4] += dy
    return seq


def matriz_rotacion(ax, ay, az):
    cx, sx = np.cos(ax), np.sin(ax)
    cy, sy = np.cos(ay), np.sin(ay)
    cz, sz = np.cos(az), np.sin(az)
    rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return (rz @ ry @ rx).astype(np.float32)


def rotar_y_ruido(seq, rng, grados=10.0, ruido=0.004):
    """Gira la forma de cada mano (± grados en x, y, z) y le suma ruido; solo a las manos que están."""
    seq = seq.copy()
    for k in range(MANOS):
        o = _bloque(k)
        esta = seq[:, o] == 1.0
        if not esta.any():
            continue
        ax, ay, az = np.radians(rng.uniform(-grados, grados, size=3))
        R = matriz_rotacion(ax, ay, az)
        forma = seq[esta, o + FORMA:o + POR_MANO].reshape(-1, PUNTOS, 3)
        forma = forma @ R.T                                   # alrededor de la muñeca (que es el 0, 0, 0)
        forma += rng.normal(0, ruido, forma.shape).astype(np.float32)
        forma[:, 0, :] = 0.0                                  # la muñeca sigue siendo el origen
        seq[esta, o + FORMA:o + POR_MANO] = forma.reshape(-1, PUNTOS * 3)
        # El índice gira con la mano (giro en el plano de la imagen alrededor de la muñeca)
        c, s = np.cos(az), np.sin(az)
        vx = seq[esta, o + 3] - seq[esta, o + 1]
        vy = seq[esta, o + 4] - seq[esta, o + 2]
        seq[esta, o + 3] = seq[esta, o + 1] + vx * c - vy * s
        seq[esta, o + 4] = seq[esta, o + 2] + vx * s + vy * c
        # Ruido leve en la ubicación
        seq[esta, o + 1:o + 5] += rng.normal(0, ruido, (esta.sum(), 4)).astype(np.float32)
    return seq


def limpiar_ausentes(seq):
    """Las manos que no están quedan en 0.0 (todo su bloque)."""
    seq = seq.copy()
    for k in range(MANOS):
        o = _bloque(k)
        seq[seq[:, o] != 1.0, o:o + POR_MANO] = 0.0
    return seq


def aumentar(cuadros, rng, pasos=PASOS):
    """Una variación cinemática completa: (n, 138) → (pasos, 138)."""
    seq = deformar_tiempo(cuadros, rng, pasos)
    seq = desplazar(seq, rng)
    seq = rotar_y_ruido(seq, rng)
    return limpiar_ausentes(seq)


if __name__ == "__main__":
    # Comprobaciones rápidas
    rng = np.random.default_rng(0)
    n = 50
    f = np.zeros((n, 138), np.float32)
    f[:, 0] = 1.0                                             # solo está la mano izquierda
    f[:, 1:6] = rng.normal(0, 0.5, (n, 5))
    forma = rng.normal(0, 0.5, (n, 21, 3)).astype(np.float32)
    forma[:, 0] = 0
    f[:, 6:69] = forma.reshape(n, -1)
    a = aumentar(f, rng)
    assert a.shape == (32, 138)
    assert np.all(a[:, 69:] == 0.0), "la mano ausente debe quedar en 0"
    assert np.all(a[:, 0] == 1.0)
    # La rotación conserva el tamaño de la forma (salvo el ruido)
    r = rotar_y_ruido(f[:32].copy(), rng, ruido=0.0)
    d0 = np.linalg.norm(f[:32, 6:69].reshape(32, 21, 3), axis=2)
    d1 = np.linalg.norm(r[:, 6:69].reshape(32, 21, 3), axis=2)
    assert np.allclose(d0, d1, atol=1e-5)
    print("aumento_cinematico: comprobaciones OK")
