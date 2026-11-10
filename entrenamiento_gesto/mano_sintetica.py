"""
Generador de manos SINTÉTICAS (no hay fotos ni personas: son puntos calculados con geometría).

Sirve para una sola cosa: tener un modelo de PRUEBA TÉCNICA que cuente los dedos levantados (0 a 5)
y así comprobar que toda la cadena de la app funciona (cámara -> MediaPipe -> TensorFlow Lite -> texto)
sin esperar a tener señas reales grabadas con la experta.

NO reconoce señas de la LSC. Un modelo de LSC se entrena con muestras reales (ver README.md).

La mano modelo usa las proporciones aproximadas de los 21 puntos de MediaPipe, con la distancia
muñeca -> base del dedo medio = 1. Convención de ejes (como en imagen): x a la derecha, y hacia abajo,
z hacia el fondo (z menor = más cerca de la cámara).
"""
import numpy as np

from caracteristicas import extraer

# Índices MediaPipe: 0 muñeca | 1-4 pulgar | 5-8 índice | 9-12 medio | 13-16 anular | 17-20 meñique
NOMBRES_DEDOS = ["pulgar", "indice", "medio", "anular", "menique"]

# Base (nudillo) de cada dedo largo y hacia dónde apunta cuando está estirado
_MCP = {
    "indice": np.array([-0.27, -0.97, 0.0]),
    "medio": np.array([0.00, -1.00, 0.0]),
    "anular": np.array([0.25, -0.94, 0.0]),
    "menique": np.array([0.47, -0.80, 0.0]),
}
_ABANICO_X = {"indice": -0.12, "medio": 0.0, "anular": 0.08, "menique": 0.20}
_LARGO = {  # largo de las 3 falanges
    "indice": np.array([0.41, 0.24, 0.20]),
    "medio": np.array([0.45, 0.26, 0.22]),
    "anular": np.array([0.42, 0.24, 0.20]),
    "menique": np.array([0.34, 0.20, 0.17]),
}
_FLEXION_MAX = np.deg2rad(np.array([80.0, 105.0, 65.0]))  # ángulos de un dedo bien cerrado

# Pulgar: 4 puntos (CMC, MCP, IP, punta) en tres posturas
_PULGAR_AFUERA = np.array([[-0.22, -0.18, -0.02], [-0.50, -0.42, -0.04], [-0.74, -0.62, -0.05], [-0.93, -0.78, -0.05]])
_PULGAR_ARRIBA = np.array([[-0.22, -0.20, -0.02], [-0.38, -0.50, -0.04], [-0.42, -0.75, -0.05], [-0.42, -0.95, -0.05]])
_PULGAR_DOBLADO = np.array([[-0.20, -0.20, -0.05], [-0.34, -0.46, -0.12], [-0.16, -0.64, -0.18], [0.06, -0.60, -0.18]])


def _dedo(nombre, extendido, rng):
    """4 puntos (nudillo, PIP, DIP, punta) de un dedo largo."""
    # cuánto se dobla: casi nada si está estirado, mucho si está cerrado
    c = rng.uniform(0.0, 0.15) if extendido else rng.uniform(0.70, 1.0)
    reparto = 1.0 + rng.uniform(-0.15, 0.15, size=3)           # cada articulación un poco distinta
    ang = np.cumsum(c * _FLEXION_MAX * reparto)
    d0 = np.array([_ABANICO_X[nombre] + rng.uniform(-0.07, 0.07), -1.0, 0.0])
    d0 /= np.linalg.norm(d0)
    normal = np.array([0.0, 0.0, -1.0])                         # la palma mira a la cámara
    p = _MCP[nombre] + rng.normal(0, 0.025, size=3)
    pts = [p.copy()]
    for k in range(3):
        d = np.cos(ang[k]) * d0 + np.sin(ang[k]) * normal
        p = p + _LARGO[nombre][k] * d * rng.uniform(0.93, 1.07)
        pts.append(p.copy())
    return np.array(pts)


def _pulgar(extendido, rng):
    if extendido:
        u = rng.uniform(0.0, 1.0)                               # mezcla "hacia afuera" y "hacia arriba"
        base = (1 - u) * _PULGAR_AFUERA + u * _PULGAR_ARRIBA
        t = rng.uniform(0.0, 0.2)
        pts = (1 - t) * base + t * _PULGAR_DOBLADO
    else:
        t = rng.uniform(0.8, 1.0)
        pts = (1 - t) * _PULGAR_AFUERA + t * _PULGAR_DOBLADO
    return pts + rng.normal(0, 0.02, size=pts.shape)


def mano_canonica(extendidos, rng):
    """21 puntos (21,3) con la palma mirando a la cámara. extendidos: dict nombre -> bool."""
    pts = np.zeros((21, 3))
    pts[1:5] = _pulgar(extendidos["pulgar"], rng)
    for i, nombre in enumerate(["indice", "medio", "anular", "menique"]):
        pts[5 + 4 * i: 9 + 4 * i] = _dedo(nombre, extendidos[nombre], rng)
    return pts


def _rotacion(yaw, pitch, roll):
    cy, sy, cp, sp, cr, sr = np.cos(yaw), np.sin(yaw), np.cos(pitch), np.sin(pitch), np.cos(roll), np.sin(roll)
    ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])      # girar la mano (ver el dorso)
    rx = np.array([[1, 0, 0], [0, cp, -sp], [0, sp, cp]])      # inclinarla hacia adelante/atrás
    rz = np.array([[cr, -sr, 0], [sr, cr, 0], [0, 0, 1]])      # girarla en el plano de la pantalla
    return rz @ rx @ ry


def _elegir_dedos(k, rng):
    """Qué dedos están levantados para tener exactamente k. Mitad posturas típicas, mitad al azar."""
    if rng.random() < 0.5:
        tipicas = {
            0: [[]],
            1: [["indice"]],
            2: [["indice", "medio"]],
            3: [["indice", "medio", "anular"], ["pulgar", "indice", "medio"]],
            4: [["indice", "medio", "anular", "menique"]],
            5: [NOMBRES_DEDOS],
        }
        opciones = tipicas[k]
        elegidos = set(opciones[rng.integers(len(opciones))])
    else:
        elegidos = set(rng.choice(NOMBRES_DEDOS, size=k, replace=False))
    return {n: (n in elegidos) for n in NOMBRES_DEDOS}


def generar_muestra(k, rng):
    """Una muestra con k dedos levantados. Devuelve las 63 características (como las vería la app)."""
    pts = mano_canonica(_elegir_dedos(k, rng), rng)

    # Cómo está puesta la mano frente a la cámara
    de_espalda = rng.random() < 0.25
    yaw = np.deg2rad(rng.uniform(-60, 60) + (180 if de_espalda else 0))
    pitch = np.deg2rad(rng.uniform(-35, 35))
    roll = np.deg2rad(rng.uniform(-50, 50))
    pts = pts @ _rotacion(yaw, pitch, roll).T
    if rng.random() < 0.5:                                      # mano izquierda / derecha
        pts[:, 0] *= -1

    # MediaPipe estima la profundidad (z) peor que x, y: se exagera ese error
    pts[:, 2] *= rng.uniform(0.5, 1.5)
    pts += rng.normal(0, [0.015, 0.015, 0.04], size=pts.shape)

    # A coordenadas de imagen, como las entrega MediaPipe
    ancho, alto = (480, 640) if rng.random() < 0.8 else (640, 480)
    s = rng.uniform(60, 260)                                    # tamaño de la mano en píxeles
    cx = rng.uniform(0.25, 0.75) * ancho
    cy = rng.uniform(0.35, 0.80) * alto
    x = (cx + pts[:, 0] * s) / ancho
    y = (cy + pts[:, 1] * s) / alto
    z = pts[:, 2] * s / ancho
    return extraer(x, y, z, ancho, alto)


ETIQUETAS_DEDOS = [
    "dedos_0|0 dedos ✊|0",
    "dedos_1|1 dedo ☝️|1",
    "dedos_2|2 dedos ✌️|2",
    "dedos_3|3 dedos|3",
    "dedos_4|4 dedos|4",
    "dedos_5|5 dedos ✋|5",
]


def generar_conjunto(n_por_clase, semilla=0):
    """(X, y): X de forma (6*n_por_clase, 63), y con la cantidad de dedos (0..5)."""
    rng = np.random.default_rng(semilla)
    X, y = [], []
    for k in range(6):
        hechas = 0
        while hechas < n_por_clase:
            f = generar_muestra(k, rng)
            if f is None:
                continue
            X.append(f)
            y.append(k)
            hechas += 1
    X = np.stack(X).astype(np.float32)
    y = np.array(y, dtype=np.int64)
    orden = rng.permutation(len(y))
    return X[orden], y[orden]
