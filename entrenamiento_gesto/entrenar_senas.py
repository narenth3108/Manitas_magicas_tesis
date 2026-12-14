#!/usr/bin/env python3
"""
Entrena el modelo de Seña a texto y lo deja en la app (app/src/main/assets/gesto/senas/).

Es UN solo modelo para las 170 señas del diccionario (27 letras, los números del 0 al 10 y 132 palabras)
más una clase extra, «Sin seña», para los movimientos que no son ninguna seña (así la app no escribe nada).
«Silla» se quitó del diccionario (diciembre de 2026): se hace igual que «Sentarse» y se confundían (ver QUITADAS).

Entrada: muestras/senas_crudo.npz (lo genera extraer_senas.py a partir de los videos de la app).

Cómo se entrena:
  1. De cada video se toma la seña: desde el primer cuadro en que aparece una mano hasta el último.
  2. Como hay UN solo video por seña, cada seña se multiplica (por defecto 260 veces) combinando:
       - variaciones realistas de la escena (ver `variar`): otra mano (espejo), celular girado, brazos más
         cortos y manos de niño, cuadros perdidos, temblor de MediaPipe, manos bajando al final, y le puede
         faltar hasta el 25 % del comienzo y el 20 % del final (como cuando la cámara ve la mano tarde)…
       - el aumento cinemático sobre los vectores ya normalizados (aumento_cinematico.py): tiempo
         deformado (80 %–120 %, por tramos), desplazamiento de ± 0,15 anchos de cara en la ubicación,
         rotación 3D de ± 10° y ruido de 0,004 en las manos que están (las ausentes quedan en 0).
  3. Señas que solo cambian por el movimiento (1/6, 2/7, 3/8, 4/9, A/10, N/Ñ y 5/Amarillo, ver
     pares_movimiento.py): con un solo video por seña, el modelo las separaba por detalles de cada grabación y
     no por el movimiento. Se arman videos "contrafactuales" con los puntos de la mano (el 6 con la mano quieta
     → 1; el 1 con el movimiento del 6 → 6) para que lo único que las separe sea el movimiento, y se agregan
     como ejemplos de A los tramos quietos en A del final de Prima y Hermana.
     Además, 1 820 ejemplos de «Sin seña» (7 × 260): trozos de señas pegados y cuadros revueltos. (Hasta el
     1 de diciembre eran 1 040; con el refuerzo de todas las señas el modelo empezó a escribir como seña más
     movimientos que no lo eran, y con más «Sin seña» se corrigió.)
  3b. Señas que fallaron en la prueba en el celular (diciembre de 2026, ver REFUERZO_PALABRAS): se les dan más
     ejemplos, y también a las señas con que se confundían, para que el modelo aprenda la frontera entre ellas.
  3b'. Todas las señas (diciembre de 2026, --refuerzo-todas): 260 variaciones más de cada una, "como otra persona"
     y un poco más fuertes, para que no solo las señas que fallaron aguanten las diferencias entre personas.
  3c. "Otra persona" (--persona): en parte de los ejemplos la seña se hace con más o menos amplitud de
     movimiento y con la forma de la mano un poco distinta (cada dedo corrido un poco, igual en toda la seña),
     como la haría alguien distinto a la persona de los videos.
  4. Cada seña son 32 cuadros × 138 números (caracteristicas_secuencia.py, gemelo de
     CaracteristicasSecuencia.kt). El modelo es Conv1D + GRU bidireccional (--modelo gru, por defecto)
     o la red convolucional anterior (--modelo cnn), para comparar.
  5. Se exporta a TensorFlow Lite SOLO con operaciones estándar (TFLITE_BUILTINS, sin Flex): la GRU va
     "desenrollada" (unroll=True). Se comprueba que el .tflite da lo mismo que el modelo original.
  6. Se mide también la decisión que toma la app (ver DecisionSena.kt): 5 recortes de la seña, las 5
     predicciones deben coincidir y la confianza promedio debe pasar el umbral (0,85).
  7. Seguir entrenando (--continuar): al terminar se guardan los pesos de la red en
     muestras/pesos_senas.weights.h5. Con --continuar la red NO empieza de cero: carga esos pesos y sigue
     aprendiendo con variaciones nuevas (otra --semilla) y una tasa de aprendizaje menor (--tasa). El modelo
     de la app salió así, en dos rondas (diciembre de 2026): la primera desde cero (60 épocas) y la segunda
     desde los pesos de la primera con --semilla 12.

Archivos que deja en la carpeta de la app:
    sena_clasificador.tflite   el modelo (entrada [1, 32, 138], salida una probabilidad por clase)
    etiquetas.txt              una clase por línea, en el mismo orden que las salidas (la última: Sin seña)
    modelo_info.json           datos del modelo (tipo, arquitectura, umbral, precisión, fecha)
Y aquí: informe_senas.txt (precisión y señas que más se confunden) y muestras/pesos_senas.weights.h5 (los
pesos de la red, para seguir entrenándola).

    python entrenar_senas.py                       # Conv1D + Bi-GRU, 260 variaciones por seña (primera ronda)
    python entrenar_senas.py --continuar muestras/pesos_senas.weights.h5 --semilla 13   # otra ronda más desde el modelo de la app (12 ya se usó)
    python entrenar_senas.py --refuerzo-todas 1 --negativos 4   # como el primer reentrenamiento del 1 de diciembre (solo las que fallaron)
    python entrenar_senas.py --persona 0 --refuerzo-todas 1 --refuerzo-palabras 1 --negativos 4 --quitar ""   # como el de noviembre
    python entrenar_senas.py --por-sena 50         # la misma red con 50 variaciones por seña
    python entrenar_senas.py --refuerzo-numeros 1  # sin el refuerzo de los números (y sus señas parecidas)
    python entrenar_senas.py --sin-pares-movimiento  # sin los contrafactuales (1/6, 2/7, 3/8, 4/9, A/10, N/Ñ, 5/Amarillo)
    python entrenar_senas.py --recorte-inicio 0.12 --recorte-fin 0.10 --negativos 2 --persona 0 --refuerzo-todas 1 --refuerzo-palabras 1 --quitar ""   # como el del 25 de noviembre
    python entrenar_senas.py --modelo cnn          # la red convolucional anterior, para comparar
    python evaluar_modelo.py carpeta1 carpeta2 …   # compara modelos con las mismas pruebas
    python evaluar_movimiento.py carpeta1 …         # ¿separa por el movimiento las señas con la misma forma?
    python evaluar_grupos.py carpeta1 carpeta2 …    # compara modelos como los usa la app (Palabras · Números · Letras)
    python evaluar_no_senas.py carpeta1 carpeta2 …  # ¿cuántas veces escribe una seña cuando no hay seña? (600 movimientos)

Con 50 variaciones por seña la red ya mejora a la anterior; con 260 fue mejor en todas las pruebas
(ver README.md) y el .tflite pesa lo mismo, por eso es la que lleva la app.

La precisión que reporta este script se mide con variaciones de los mismos videos: dice si el modelo
aprendió las señas, no cómo le va con otras personas. Eso se mide en el celular.
"""
import argparse
import datetime
import json
import os

import numpy as np

# Keras 3 (el que trae TensorFlow ≥ 2.16) no siempre logra pasar las capas Conv1D a TensorFlow Lite;
# si está instalado tf_keras (Keras 2), se usa ese. Así se entrenó el modelo de la app
# (Python 3.12, tensorflow 2.16.2 y tf_keras 2.16.0; la app usa TensorFlow Lite 2.16.1).
try:
    import tf_keras  # noqa: F401
    os.environ.setdefault("TF_USE_LEGACY_KERAS", "1")
except ImportError:
    pass

from aumento_cinematico import aumentar
from pares_movimiento import casos_de_prueba, fuentes_contrafactuales
from caracteristicas_secuencia import (BASE_DEDO_MEDIO, MANOS, MUNECA, PASOS, POR_MANO, PUNTA_INDICE,
                                        PUNTOS, TAMANO_CUADRO, cuadro, indices_remuestreo)

AQUI = os.path.dirname(os.path.abspath(__file__))
SALIDA_APP = os.path.join(AQUI, "..", "app", "src", "main", "assets", "gesto", "senas")
ESCALA_MINIMA_PX = 4.0

CLAVE_SIN_SENA = "_sin_sena"          # la última salida del modelo: "no es ninguna seña"
# Señas que se hacen con la forma de mano de algún número (ver SenasParecidas.kt en la app)
PARECIDAS_A_NUMEROS = {"V", "Z", "W", "O", "Amarillo"}
UMBRAL_CONFIANZA = 0.85               # igual que DecisionSena.UMBRAL_CONFIANZA (Kotlin)

# Señas que ya no están en el diccionario de la app (se quitan del entrenamiento aunque su video siga en el .npz)
QUITADAS = {
    "Silla": "se hace igual que «Sentarse» y el modelo las confundía",
}

# Señas que fallaron en la prueba en el celular (1 de diciembre de 2026): no se escribían o salía otra.
# Se les dan más ejemplos (--refuerzo-palabras), "de otra persona" y un poco más variados.
REFUERZO_PALABRAS = [
    "Enojado", "Comer", "Calor", "Adiós", "Buenos días", "Buenas noches", "Gracias", "No",
    "No entender", "Repetir", "Ayudar", "Trabajar en grupo", "Participar", "Biblioteca", "Cafetería",
    "Lápiz", "Borrador", "Maleta", "Cartuchera", "Compañero", "Restaurante", "Sala", "Cocina", "Estufa",
    "Cama", "Mesa", "Vaso", "Jabón", "Toalla", "Bañarse", "Guardar juguetes", "Cabeza", "Cabello", "Oreja",
    "Boca", "Diente", "Cuello", "Hombros", "Espalda", "Me duele la cabeza", "Peligro", "Cuidar", "Saltar",
    "Leer", "Caballo", "Pez", "Amarillo", "M", "Ñ", "T", "R", "P", "X", "Z",
]
# Con qué se confundían (lo que escribía la app → la seña que era). Esas señas también reciben el refuerzo,
# para que la frontera quede en la mitad y el modelo no se incline hacia un lado.
CONFUNDIDAS = {
    "Calor": "Gato", "Repetir": "Boca", "Participar": "Limpiar", "Borrador": "Escribir", "Cartuchera": "Frío",
    "Cama": "Cerrar", "Mesa": "Abrir", "Vaso": "Escribir", "Boca": "Papá", "Diente": "Papá", "Leer": "Borrador",
}
VISTAS = [(0, 0), (10, 0), (0, 10), (5, 5), (10, 10)]   # % que se quita al comienzo y al final (igual que DecisionSena.VISTAS)


# ─────────────────────────── Datos ───────────────────────────

def cargar(ruta):
    d = np.load(ruta)
    ancho, alto = int(d["ancho"]), int(d["alto"])
    senas = []
    for i, (archivo, palabra) in enumerate(zip(d["archivos"], d["palabras"])):
        s, e = int(d["inicios"][i]), int(d["inicios"][i + 1])
        P = d["puntos"][s:e].astype(np.float32)           # (n, 2, 21, 3), NaN = no hay mano
        C = d["caras"][s:e].astype(np.float32)            # (n, 4)
        hay = ~np.isnan(P[:, :, 0, 0])
        cuadros_con_mano = np.where(hay.any(axis=1))[0]
        if len(cuadros_con_mano) < 8 or np.isnan(C[:, 0]).all():
            print(f"  ⚠ {palabra}: muy pocos cuadros con mano o sin cara; se omite")
            continue
        a, b = cuadros_con_mano[0], cuadros_con_mano[-1] + 1
        # La cámara de los videos está fija y la persona casi no se mueve: se usa la cara típica
        # del video (así no molesta cuando la mano tapa la cara y el detector se equivoca).
        cara = np.nanmedian(C[:, :3], axis=0)
        senas.append(dict(archivo=str(archivo), palabra=str(palabra), P=P[a:b], cara=cara))
    return senas, ancho, alto


def caracteristicas_px(X, Y, Z, presente, fx, fy, fw):
    """
    Versión vectorizada de caracteristicas_secuencia.cuadro, para muchos cuadros a la vez y con
    coordenadas ya en píxeles. X, Y, Z: (n, 2, 21); presente: (n, 2); fx, fy, fw: (n,).
    """
    n = X.shape[0]
    salida = np.zeros((n, TAMANO_CUADRO), dtype=np.float32)
    dx = X[:, :, BASE_DEDO_MEDIO] - X[:, :, MUNECA]
    dy = Y[:, :, BASE_DEDO_MEDIO] - Y[:, :, MUNECA]
    dz = Z[:, :, BASE_DEDO_MEDIO] - Z[:, :, MUNECA]
    escala = np.sqrt(dx * dx + dy * dy + dz * dz)
    ok = presente & (np.nan_to_num(escala) >= ESCALA_MINIMA_PX)
    for k in range(MANOS):
        m = ok[:, k]
        if not m.any():
            continue
        o = k * POR_MANO
        e = escala[m, k][:, None]
        w = fw[m]
        salida[m, o] = 1.0
        salida[m, o + 1] = (X[m, k, MUNECA] - fx[m]) / w
        salida[m, o + 2] = (Y[m, k, MUNECA] - fy[m]) / w
        salida[m, o + 3] = (X[m, k, PUNTA_INDICE] - fx[m]) / w
        salida[m, o + 4] = (Y[m, k, PUNTA_INDICE] - fy[m]) / w
        salida[m, o + 5] = escala[m, k] / w
        forma = np.empty((m.sum(), PUNTOS * 3), dtype=np.float32)
        forma[:, 0::3] = (X[m, k] - X[m, k, MUNECA][:, None]) / e
        forma[:, 1::3] = (Y[m, k] - Y[m, k, MUNECA][:, None]) / e
        forma[:, 2::3] = (Z[m, k] - Z[m, k, MUNECA][:, None]) / e
        salida[m, o + 6:o + POR_MANO] = forma
    return salida


def secuencia_limpia(sena, ancho, alto):
    """La seña tal cual (sin variaciones), con el mismo cálculo de la app (cuadro por cuadro)."""
    filas = []
    for p in sena["P"]:
        manos = [None if np.isnan(p[k, 0, 0]) else (p[k, :, 0], p[k, :, 1], p[k, :, 2]) for k in range(MANOS)]
        filas.append(cuadro(manos, sena["cara"], ancho, alto))
    filas = np.array(filas, dtype=np.float32)
    return filas[indices_remuestreo(len(filas))]


# ─────────────────────────── Variaciones ───────────────────────────

RECORTE_PRUEBAS = (0.12, 0.10)   # recorte máximo del inicio y del final en las pruebas (por la fuerza)


def variar(sena, ancho, alto, rng, fuerza=1.0, completa=False, recorte=RECORTE_PRUEBAS, persona=0.0):
    """
    Devuelve una versión distinta y realista de la seña, ya convertida en (PASOS, 138).
    fuerza = 1 para entrenar; > 1 para la prueba de estrés (variaciones más grandes que las del entrenamiento).
    recorte = (máximo del inicio, máximo del final), en fracción de la seña, antes de multiplicar por la fuerza.
    persona = probabilidad (0 a 1) de hacer la seña "como otra persona": otra amplitud del movimiento y la
              forma de la mano un poco distinta (ver el paso 3b).
    """
    P = sena["P"]
    n = len(P)
    X = P[..., 0] * ancho
    Y = P[..., 1] * alto
    Z = P[..., 2] * ancho
    presente = ~np.isnan(X[:, :, 0])
    fx0, fy0, fw0 = sena["cara"][0] * ancho, sena["cara"][1] * alto, sena["cara"][2] * ancho

    # 1) Tiempo: se recorta un poco el inicio y el final, y se cambia la velocidad (no siempre pareja).
    a = int(rng.uniform(0, min(0.3, recorte[0] * fuerza)) * n)
    b = n - int(rng.uniform(0, min(0.3, recorte[1] * fuerza)) * n)
    if b - a < max(6, n // 2):
        a, b = 0, n
    m = int(rng.integers(18, 80))                       # cuadros que "vio" el celular (otro fps)
    t = np.linspace(0, 1, m)
    curva = rng.uniform(-0.15, 0.15) * fuerza
    t = np.clip(t + curva * np.sin(np.pi * t), 0, 1)
    idx = np.clip(np.round(a + t * (b - 1 - a)).astype(int), a, b - 1)
    X, Y, Z, presente = X[idx].copy(), Y[idx].copy(), Z[idx].copy(), presente[idx].copy()

    # 2) Espejo: la seña hecha con la otra mano (o la cámara en espejo). Se cambian de lugar las manos.
    if rng.random() < 0.5:
        X = ancho - X
        fx0 = ancho - fx0
        X, Y, Z, presente = X[:, ::-1], Y[:, ::-1], Z[:, ::-1], presente[:, ::-1]

    # 3) Cuerpo y manos de niño: brazos más cortos respecto a la cara y manos más pequeñas.
    brazo = rng.uniform(1 - 0.22 * fuerza, 1 + 0.10 * fuerza)
    for k in range(MANOS):
        tam = rng.uniform(1 - 0.18 * fuerza, 1 + 0.15 * fuerza)
        mx, my, mz = X[:, k, :1].copy(), Y[:, k, :1].copy(), Z[:, k, :1].copy()
        X[:, k] = mx + (X[:, k] - mx) * tam
        Y[:, k] = my + (Y[:, k] - my) * tam
        Z[:, k] = mz + (Z[:, k] - mz) * tam
        nx = fx0 + (mx - fx0) * brazo
        ny = fy0 + (my - fy0) * brazo
        X[:, k] += nx - mx
        Y[:, k] += ny - my
    # 3b) Otra persona: cada quien hace la seña a su manera.
    if persona > 0:
        # En el celular cabe mucho menos que en los videos (unas 3,5 caras de ancho en vez de 6,5): la persona
        # hace la seña más cerca de la cara. Se acerca cada mano hacia la cara (la forma no cambia).
        if rng.random() < persona:
            cerca = rng.uniform(0.55, 0.85)
            for k in range(MANOS):
                mx, my = X[:, k, :1].copy(), Y[:, k, :1].copy()
                X[:, k] += fx0 + (mx - fx0) * cerca - mx
                Y[:, k] += fy0 + (my - fy0) * cerca - my
        for k in range(MANOS):
            pk = presente[:, k]
            if pk.sum() < 2:
                continue
            # Movimiento más corto o más largo (la misma seña, con más o menos amplitud), alrededor de su centro
            if rng.random() < persona:
                amp = rng.uniform(0.7, 1.35)
                cx, cy = X[pk, k, 0].mean(), Y[pk, k, 0].mean()
                X[:, k] += ((X[:, k, 0] - cx) * (amp - 1))[:, None]
                Y[:, k] += ((Y[:, k, 0] - cy) * (amp - 1))[:, None]
            # La forma de la mano un poco distinta: cada punto corrido un poco, IGUAL en toda la seña
            # (no es temblor: es otra mano haciendo la misma forma). La muñeca no se mueve.
            if rng.random() < persona:
                tam = float(np.median(np.hypot(X[pk, k, 9] - X[pk, k, 0], Y[pk, k, 9] - Y[pk, k, 0])))
                corrido = rng.normal(0, 0.05 * tam, (PUNTOS, 3))
                corrido[0] = 0
                X[:, k] += corrido[:, 0]
                Y[:, k] += corrido[:, 1]
                Z[:, k] += corrido[:, 2]
    # 4) Celular un poco girado (se gira todo alrededor de la cara)
    ang = np.radians(rng.uniform(-12, 12) * fuerza)
    c, s = np.cos(ang), np.sin(ang)
    X, Y = fx0 + (X - fx0) * c - (Y - fy0) * s, fy0 + (X - fx0) * s + (Y - fy0) * c
    # 5) Profundidad (z) menos confiable
    Z = Z * rng.uniform(1 - 0.3 * fuerza, 1 + 0.3 * fuerza)
    # 6) Temblor de MediaPipe en los puntos (proporcional al tamaño de la mano)
    tam_mano = np.nanmedian(np.hypot(X[:, :, 9] - X[:, :, 0], Y[:, :, 9] - Y[:, :, 0]))
    if not np.isfinite(tam_mano):
        tam_mano = 0.4 * fw0
    ruido = 0.035 * fuerza * tam_mano
    X = X + rng.normal(0, ruido, X.shape)
    Y = Y + rng.normal(0, ruido, Y.shape)
    Z = Z + rng.normal(0, 2 * ruido, Z.shape)
    # 7) Cuadros en que MediaPipe pierde una mano
    presente &= rng.random(presente.shape) > 0.06 * fuerza
    # 8) Al final se bajan las manos (en el celular la seña termina cuando las manos salen)
    if rng.random() < 0.4:
        pasos_bajar = int(rng.integers(2, 7))
        ultimo = len(X) - 1
        extra = [(X[ultimo], Y[ultimo] + (j + 1) * rng.uniform(0.25, 0.45) * fw0, Z[ultimo], presente[ultimo])
                 for j in range(pasos_bajar)]
        X = np.concatenate([X, np.array([e[0] for e in extra])])
        Y = np.concatenate([Y, np.array([e[1] for e in extra])])
        Z = np.concatenate([Z, np.array([e[2] for e in extra])])
        presente = np.concatenate([presente, np.array([e[3] for e in extra])])
        presente &= Y[:, :, MUNECA] < alto * 1.02          # la mano que ya salió de la imagen no cuenta

    # 8b) Otra persona en el celular: lo que queda fuera de la imagen no se ve. Se arma un marco como el de la
    #     cámara de la app (la cara arriba, unas 3,5 caras de ancho): la mano que tiene más de la mitad de sus
    #     puntos fuera, en ese cuadro no está. La seña empieza y termina donde se ve una mano (como en la app).
    if persona > 0 and rng.random() < 0.7 * persona:
        cx = fx0 + rng.normal(0, 0.3) * fw0
        medio = rng.uniform(1.6, 2.2) * fw0
        arriba, abajo = fy0 - rng.uniform(1.4, 1.9) * fw0, fy0 + rng.uniform(2.0, 2.8) * fw0
        fuera = (np.abs(X - cx) > medio) | (Y < arriba) | (Y > abajo)
        visible = presente & (fuera.mean(axis=2) <= 0.5)
        con_mano = np.where(visible.any(axis=1))[0]
        if len(con_mano) >= 8:
            a, b = con_mano[0], con_mano[-1] + 1
            X, Y, Z, presente = X[a:b], Y[a:b], Z[a:b], visible[a:b]

    # 9) La cara: el detector del celular no la ubica exactamente igual en cada cuadro
    k = len(X)
    fx = fx0 + rng.normal(0, 0.06 * fuerza * fw0) + rng.normal(0, 0.015 * fw0, k)
    fy = fy0 + rng.normal(0, 0.06 * fuerza * fw0) + rng.normal(0, 0.015 * fw0, k)
    fw = fw0 * rng.uniform(1 - 0.12 * fuerza, 1 + 0.15 * fuerza) * (1 + rng.normal(0, 0.02, k))

    f = caracteristicas_px(X.astype(np.float32), Y.astype(np.float32), Z.astype(np.float32), presente,
                           fx.astype(np.float32), fy.astype(np.float32), fw.astype(np.float32))
    if completa:
        return f                                   # todos los cuadros (para el aumento cinemático o los recortes)
    return f[indices_remuestreo(len(f))]


def lotes(X, y, tam, semilla):
    """
    Entrega el entrenamiento a la red por lotes de `tam`, en otro orden en cada época, sin copiar todo X a
    TensorFlow (X puede estar en float16; cada lote se pasa a float32).
    """
    import tensorflow as tf
    rng_l = np.random.default_rng(semilla)

    def generador():
        orden = rng_l.permutation(len(X))
        for i in range(0, len(orden), tam):
            j = np.sort(orden[i:i + tam])
            yield X[j].astype(np.float32), y[j]

    firma = (tf.TensorSpec((None,) + X.shape[1:], tf.float32), tf.TensorSpec((None,), tf.as_dtype(y.dtype)))
    return tf.data.Dataset.from_generator(generador, output_signature=firma).prefetch(4)


def conjunto(senas, ancho, alto, por_sena, semilla, fuerza, cinematico=True, recorte=RECORTE_PRUEBAS, persona=0.0):
    """Variaciones de cada seña, ya en (PASOS, 138)."""
    rng = np.random.default_rng(semilla)
    Xs = np.empty((len(senas) * por_sena, PASOS, TAMANO_CUADRO), dtype=np.float32)
    ys = np.empty(len(senas) * por_sena, dtype=np.int64)
    i = 0
    for clase, sena in enumerate(senas):
        for _ in range(por_sena):
            f = variar(sena, ancho, alto, rng, fuerza, completa=True, recorte=recorte, persona=persona)
            Xs[i] = aumentar(f, rng) if cinematico else f[indices_remuestreo(len(f))]
            ys[i] = clase
            i += 1
    return Xs, ys


def conjunto_completo(senas, ancho, alto, por_sena, semilla, fuerza, persona=0.0):
    """Variaciones con TODOS sus cuadros (para medir la decisión de la app con 5 recortes)."""
    rng = np.random.default_rng(semilla)
    seqs, ys = [], []
    for clase, sena in enumerate(senas):
        for _ in range(por_sena):
            seqs.append(variar(sena, ancho, alto, rng, fuerza, completa=True, persona=persona))
            ys.append(clase)
    return seqs, np.array(ys)


# ─────────────────────────── Clase «Sin seña» ───────────────────────────

def sin_sena(senas, ancho, alto, cantidad, semilla, fuerza=1.0, completa=False, persona=0.0):
    """
    Ejemplos de movimientos que NO son una seña, armados con pedazos de los videos:
      - mezcla: tres pedazos de tres señas distintas pegados (cambios bruscos que ninguna seña tiene);
      - revoltijo: cuadros sueltos de muchas señas en desorden (formas que saltan sin sentido).
    No se usan manos quietas: una mano quieta puede ser una letra (A, B, C…).
    persona: igual que en `variar`. Desde el 1 de diciembre los pedazos también se hacen "como otra persona",
    para que el modelo no aprenda que esas variaciones quieren decir "es una seña".
    """
    rng = np.random.default_rng(semilla)
    salida = []
    for i in range(cantidad):
        if i % 2 == 0:
            partes = []
            for j in rng.choice(len(senas), 3, replace=False):
                f = variar(senas[j], ancho, alto, rng, fuerza, completa=True, persona=persona)
                largo = max(4, int(len(f) * rng.uniform(0.25, 0.4)))
                inicio = int(rng.integers(0, max(1, len(f) - largo)))
                partes.append(f[inicio:inicio + largo])
            f = np.concatenate(partes)
        else:
            cuadros = []
            for j in rng.choice(len(senas), 8, replace=False):
                g = variar(senas[j], ancho, alto, rng, fuerza, completa=True, persona=persona)
                cuadros.append(g[rng.integers(0, len(g), size=int(rng.integers(3, 8)))])
            f = np.concatenate(cuadros)
            f = f[rng.permutation(len(f))]
        salida.append(f if completa else aumentar(f, rng))
    return salida if completa else np.array(salida, dtype=np.float32)


# ─────────────────────────── Decisión de la app (5 recortes) ───────────────────────────

def vistas(cuadros):
    """Los 5 recortes de la seña que usa la app (DecisionSena.VISTAS), cada uno llevado a 32 cuadros."""
    n = len(cuadros)
    salida = []
    for ini, fin in VISTAS:
        a = n * ini // 100
        b = n - n * fin // 100
        if b - a < min(8, n):
            a, b = 0, n
        salida.append(cuadros[a:b][indices_remuestreo(b - a)])
    return np.array(salida, dtype=np.float32)


def decidir(probs, sin_sena_idx, umbral=UMBRAL_CONFIANZA, acuerdo=len(VISTAS)):
    """
    probs: (5, clases). Igual que DecisionSena.decidir (Kotlin). Devuelve (clase, confianza, tipo):
      tipo = "sena" (se escribe), "sin_sena" (no se escribe nada) o "duda" (se muestran opciones).
    """
    media = probs.mean(axis=0)
    mejor = int(media.argmax())
    votos = int((probs.argmax(axis=1) == mejor).sum())
    if mejor == sin_sena_idx:
        return mejor, float(media[mejor]), "sin_sena"
    if votos >= acuerdo and media[mejor] >= umbral:
        return mejor, float(media[mejor]), "sena"
    return mejor, float(media[mejor]), "duda"


# ─────────────────────────── Modelo ───────────────────────────

def construir_gru(n_clases):
    """
    Conv1D + GRU bidireccional. Las convoluciones ven movimientos cortos (unos pocos cuadros); la GRU
    recorre la seña hacia adelante y hacia atrás y resume el orden de esos movimientos.
    Para que TensorFlow Lite la convierta solo con operaciones estándar (sin Flex), la GRU va
    desenrollada (unroll=True: 16 pasos fijos) y con reset_after=True (la versión estándar de Keras 2).
    """
    import tensorflow as tf
    capas = tf.keras.layers
    entrada = capas.Input(shape=(PASOS, TAMANO_CUADRO))
    x = capas.Conv1D(128, 5, padding="same", use_bias=False)(entrada)
    x = capas.BatchNormalization()(x)
    x = capas.Activation("relu")(x)
    x = capas.SpatialDropout1D(0.2)(x)
    x = capas.Conv1D(128, 3, padding="same", use_bias=False)(x)
    x = capas.BatchNormalization()(x)
    x = capas.Activation("relu")(x)
    x = capas.MaxPooling1D(2)(x)                                  # 32 → 16 cuadros
    x = capas.SpatialDropout1D(0.2)(x)
    x = capas.Bidirectional(capas.GRU(96, unroll=True, reset_after=True))(x)
    x = capas.Dropout(0.4)(x)
    x = capas.Dense(128, activation="relu")(x)
    x = capas.Dropout(0.3)(x)
    salida = capas.Dense(n_clases, activation="softmax")(x)
    modelo = tf.keras.Model(entrada, salida)
    modelo.compile(optimizer=tf.keras.optimizers.Adam(1e-3),
                   loss="sparse_categorical_crossentropy", metrics=["accuracy"])
    return modelo


def construir_cnn(n_clases):
    """La red convolucional anterior (Conv1D), para comparar."""
    import tensorflow as tf
    capas = tf.keras.layers
    entrada = capas.Input(shape=(PASOS, TAMANO_CUADRO))
    x = capas.Conv1D(128, 5, padding="same", activation="relu")(entrada)
    x = capas.Dropout(0.2)(x)
    x = capas.Conv1D(128, 5, padding="same", activation="relu")(x)
    x = capas.MaxPooling1D(2)(x)                                  # 32 → 16 cuadros
    x = capas.Conv1D(160, 3, padding="same", activation="relu")(x)
    x = capas.MaxPooling1D(2)(x)                                  # 16 → 8
    x = capas.Flatten()(x)                                        # conserva el ORDEN de los movimientos
    x = capas.Dropout(0.4)(x)
    x = capas.Dense(192, activation="relu")(x)
    x = capas.Dropout(0.3)(x)
    salida = capas.Dense(n_clases, activation="softmax")(x)
    modelo = tf.keras.Model(entrada, salida)
    modelo.compile(optimizer=tf.keras.optimizers.Adam(1e-3),
                   loss="sparse_categorical_crossentropy", metrics=["accuracy"])
    return modelo


def exportar_tflite(modelo):
    """Solo operaciones estándar de TensorFlow Lite (TFLITE_BUILTINS): la app no necesita Flex."""
    import tensorflow as tf
    conversor = tf.lite.TFLiteConverter.from_keras_model(modelo)
    conversor.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS]
    contenido = conversor.convert()
    interprete = tf.lite.Interpreter(model_content=contenido)
    ops = sorted({o["op_name"] for o in interprete._get_ops_details()})
    assert not any(o.lower().startswith("flex") for o in ops), ops
    return contenido, ops


def probar_tflite(contenido, X):
    import tensorflow as tf
    interprete = tf.lite.Interpreter(model_content=contenido)
    interprete.allocate_tensors()
    ent, sal = interprete.get_input_details()[0], interprete.get_output_details()[0]
    salida = []
    for x in X:
        interprete.set_tensor(ent["index"], x[None].astype(np.float32))
        interprete.invoke()
        salida.append(interprete.get_tensor(sal["index"])[0].copy())
    return np.array(salida)


# ─────────────────────────── Principal ───────────────────────────

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--crudo", default=os.path.join(AQUI, "muestras", "senas_crudo.npz"))
    ap.add_argument("--salida", default=SALIDA_APP)
    ap.add_argument("--por-sena", type=int, default=260, help="variaciones de cada seña para entrenar")
    ap.add_argument("--modelo", choices=["gru", "cnn"], default="gru")
    ap.add_argument("--sin-cinematico", action="store_true", help="no usar el aumento cinemático")
    ap.add_argument("--sin-clase-reposo", action="store_true", help="no agregar la clase «Sin seña»")
    ap.add_argument("--refuerzo-numeros", type=int, default=3,
                    help="los números (y las señas con su misma forma de mano) se multiplican esta cantidad de veces más")
    ap.add_argument("--sin-pares-movimiento", action="store_true",
                    help="no armar los contrafactuales de las señas que solo cambian por el movimiento (ver pares_movimiento.py)")
    ap.add_argument("--recorte-inicio", type=float, default=0.25,
                    help="cuánto puede faltar del comienzo de la seña en el entrenamiento (antes era 0,12): "
                         "así la reconoce aunque la cámara se pierda el principio")
    ap.add_argument("--recorte-fin", type=float, default=0.20, help="lo mismo para el final (antes era 0,10)")
    ap.add_argument("--negativos", type=int, default=7,
                    help="ejemplos de «Sin seña» = este número × --por-sena (7 → 1 820; hasta el 1 de diciembre era 4)")
    ap.add_argument("--quitar", default=",".join(QUITADAS),
                    help="señas que no se entrenan (separadas por coma; por defecto las que ya no están en la app)")
    ap.add_argument("--persona", type=float, default=0.5,
                    help="probabilidad de hacer cada variación \"como otra persona\" (0 = como el modelo de noviembre)")
    ap.add_argument("--refuerzo-todas", type=int, default=2,
                    help="TODAS las señas se multiplican esta cantidad de veces más, \"como otra persona\" "
                         "(1 = sin refuerzo, como el primer reentrenamiento del 1 de diciembre)")
    ap.add_argument("--refuerzo-palabras", type=int, default=2,
                    help="las señas que fallaron en el celular (y con las que se confundían) se multiplican esta "
                         "cantidad de veces más (1 = sin refuerzo)")
    ap.add_argument("--epocas", type=int, default=60)
    ap.add_argument("--informe", default=os.path.join(AQUI, "informe_senas.txt"))
    ap.add_argument("--semilla", type=int, default=11, help="semilla del entrenamiento (11 = primera ronda del modelo de la app; la segunda ronda "
                         "siguió desde esos pesos con --continuar y --semilla 12)")
    ap.add_argument("--pesos", default=os.path.join(AQUI, "muestras", "pesos_senas.weights.h5"),
                    help="dónde se guardan los pesos de la red al terminar (para poder seguir entrenándola)")
    ap.add_argument("--continuar", default="",
                    help="pesos (.weights.h5) de un entrenamiento anterior: la red sigue aprendiendo desde ahí, con "
                         "ejemplos nuevos (use otra --semilla) y una tasa de aprendizaje menor (--tasa)")
    ap.add_argument("--tasa", type=float, default=3e-4, help="tasa de aprendizaje inicial al usar --continuar")
    ap.add_argument("--semilla-pruebas", type=int, default=7,
                    help="semilla de las pruebas de estrés, de la decisión y de las no-señas (fija, para comparar modelos)")
    args = ap.parse_args()

    import random
    import tensorflow as tf
    random.seed(args.semilla)
    np.random.seed(args.semilla)
    tf.random.set_seed(args.semilla)

    senas, ancho, alto = cargar(args.crudo)
    quitar = {q.strip() for q in args.quitar.split(",") if q.strip()}
    if quitar:
        senas = [s for s in senas if s["palabra"] not in quitar]
        print(f"Se quitan: {', '.join(sorted(quitar))}")
    nombres = [s["palabra"] for s in senas]
    n_letras = sum(1 for n in nombres if len(n) == 1 and not n.isdigit())
    n_numeros = sum(1 for n in nombres if n.isdigit())
    n_palabras = len(nombres) - n_letras - n_numeros
    print(f"{len(senas)} señas, cuadros por seña: {min(len(s['P']) for s in senas)}–{max(len(s['P']) for s in senas)}")

    # Comprobación: la versión vectorizada da lo mismo que el cálculo cuadro por cuadro (el de la app)
    s0 = senas[0]
    P = s0["P"]
    f_vec = caracteristicas_px(P[..., 0] * ancho, P[..., 1] * alto, P[..., 2] * ancho, ~np.isnan(P[:, :, 0, 0]),
                               *(np.full(len(P), v, np.float32) for v in (s0["cara"][0] * ancho, s0["cara"][1] * alto, s0["cara"][2] * ancho)))
    f_uno = np.array([cuadro([None if np.isnan(p[k, 0, 0]) else (p[k, :, 0], p[k, :, 1], p[k, :, 2]) for k in range(MANOS)],
                             s0["cara"], ancho, alto) for p in P])
    assert np.allclose(f_vec, f_uno, atol=1e-4), float(np.abs(f_vec - f_uno).max())

    cinematico = not args.sin_cinematico
    con_reposo = not args.sin_clase_reposo
    n_senas = len(senas)
    n_clases = n_senas + (1 if con_reposo else 0)
    sin_idx = n_senas if con_reposo else -1

    print("Generando variaciones…", flush=True)
    rec = (args.recorte_inicio, args.recorte_fin)
    X_tr, y_tr = conjunto(senas, ancho, alto, args.por_sena, args.semilla, fuerza=1.0, cinematico=cinematico, recorte=rec,
                          persona=args.persona)
    # Las partes del entrenamiento se juntan una sola vez al final (así no se copia todo en cada paso).
    partes_X, partes_y = [X_tr], [y_tr]
    if args.refuerzo_numeros > 1:
        # Los números se confunden con letras y palabras de la misma forma de mano (2/V, 3/W, 5/Amarillo, 0/O…):
        # se les dan más ejemplos, un poco más variados, y también a esas señas parecidas para que el modelo
        # aprenda la frontera entre ellas sin inclinarse hacia un lado.
        refuerzo = [k for k, n in enumerate(nombres) if n.isdigit() or n in PARECIDAS_A_NUMEROS]
        extra = args.por_sena * (args.refuerzo_numeros - 1)
        # Señas que solo cambian por el movimiento (1/6, 2/7, 3/8, 4/9, A/10, N/Ñ, 5/Amarillo): la mayor parte del
        # refuerzo sale de los videos contrafactuales (y, para la A, de los tramos quietos de Prima y Hermana), para
        # que los dos "estilos" de grabación aparezcan en las dos clases y solo el movimiento las separe. A, N y Ñ
        # no estaban en el refuerzo de los números: reciben el mismo número de variaciones de más.
        pares = {} if args.sin_pares_movimiento else fuentes_contrafactuales(senas, ancho, alto)
        normales = [k for k in refuerzo if k not in pares]
        # Desde el 1 de diciembre (tercer entrenamiento) también "como otra persona": los números eran lo que
        # más bajaba en esa prueba.
        X_r, y_r = conjunto([senas[k] for k in normales], ancho, alto, extra, args.semilla + 20, fuerza=1.3,
                            cinematico=cinematico, recorte=rec, persona=max(args.persona, 0.8))
        partes_X.append(X_r)
        partes_y.append(np.array(normales)[y_r])
        for j, (k, fuentes) in enumerate(sorted(pares.items())):
            propias = extra // 4                       # más variaciones del video original
            otras = extra - propias                    # repartidas entre los contrafactuales
            partes = [(senas[k], propias)] + [(f, otras // len(fuentes) + (i < otras % len(fuentes)))
                                               for i, f in enumerate(fuentes)]
            for i, (fuente, n) in enumerate(partes):
                X_p, _ = conjunto([fuente], ancho, alto, n, args.semilla + 200 + 10 * j + i, fuerza=1.3,
                                  cinematico=cinematico, recorte=rec, persona=max(args.persona, 0.8))
                partes_X.append(X_p)
                partes_y.append(np.full(len(X_p), k))
        print(f"Refuerzo: {len(refuerzo)} señas ({', '.join(nombres[k] for k in refuerzo)}) con {extra} variaciones más cada una"
              + (f"; {', '.join(nombres[k] for k in sorted(pares))} con videos contrafactuales" if pares else ""),
              flush=True)
    if args.refuerzo_todas > 1:
        # Todas las señas (1 de diciembre de 2026, segundo entrenamiento): más ejemplos "como otra persona" y un poco más variados
        # (fuerza 1,3), para que el modelo aguante las diferencias entre personas en TODAS las señas, no solo
        # en las que fallaron en el celular.
        extra = args.por_sena * (args.refuerzo_todas - 1)
        X_r, y_r = conjunto(senas, ancho, alto, extra, args.semilla + 40, fuerza=1.3, cinematico=cinematico,
                            recorte=rec, persona=max(args.persona, 0.8))
        partes_X.append(X_r)
        partes_y.append(y_r)
        print(f"Refuerzo de todas las señas: {extra} variaciones más cada una", flush=True)
    reforzadas = []
    if args.refuerzo_palabras > 1:
        # Las señas que fallaron en el celular y las señas con que se confundían: más ejemplos, más variados
        # (fuerza 1,3) y casi siempre "como otra persona".
        objetivo = set(REFUERZO_PALABRAS) | set(CONFUNDIDAS.values())
        reforzadas = [k for k, n in enumerate(nombres) if n in objetivo]
        extra = args.por_sena * (args.refuerzo_palabras - 1)
        X_r, y_r = conjunto([senas[k] for k in reforzadas], ancho, alto, extra, args.semilla + 30, fuerza=1.3,
                            cinematico=cinematico, recorte=rec, persona=max(args.persona, 0.8))
        partes_X.append(X_r)
        partes_y.append(np.array(reforzadas)[y_r])
        print(f"Refuerzo de palabras: {len(reforzadas)} señas con {extra} variaciones más cada una", flush=True)
    X_va, y_va = conjunto(senas, ancho, alto, 30, args.semilla + 1, fuerza=1.0, cinematico=cinematico, recorte=rec,
                          persona=args.persona)
    sp = args.semilla_pruebas
    X_es, y_es = conjunto(senas, ancho, alto, 30, sp + 2, fuerza=1.6, cinematico=False)
    X_ec, y_ec = conjunto(senas, ancho, alto, 30, sp + 4, fuerza=1.6, cinematico=True)
    X_li = np.array([secuencia_limpia(s, ancho, alto) for s in senas])
    y_li = np.arange(n_senas)
    if con_reposo:
        n_neg = args.negativos * args.por_sena
        partes_X.append(sin_sena(senas, ancho, alto, n_neg, args.semilla + 10, persona=args.persona))
        partes_y.append(np.full(n_neg, sin_idx))
        X_va = np.concatenate([X_va, sin_sena(senas, ancho, alto, 60, args.semilla + 11)])
        y_va = np.concatenate([y_va, np.full(60, sin_idx)])
    # Se guardan en float16 (la mitad de memoria) y se le pasan a la red por lotes (ver `lotes`): con el refuerzo de
    # todas las señas son más de 100 000 secuencias, y copiarlas enteras a TensorFlow no cabe en un computador de 8 GB.
    total = sum(len(p) for p in partes_X)
    X_tr = np.empty((total,) + partes_X[0].shape[1:], dtype=np.float16)
    i = 0
    while partes_X:
        p = partes_X.pop(0)
        X_tr[i:i + len(p)] = p
        i += len(p)
        del p
    y_tr = np.concatenate(partes_y)
    del partes_y
    print(f"Entrenamiento: {len(X_tr)} secuencias  |  validación: {len(X_va)}", flush=True)

    modelo = (construir_gru if args.modelo == "gru" else construir_cnn)(n_clases)
    if args.continuar:
        # Seguir entrenando: la misma red, con los pesos que ya aprendió, ve variaciones NUEVAS (otra semilla).
        modelo.load_weights(args.continuar)
        tf.keras.backend.set_value(modelo.optimizer.learning_rate, args.tasa)
        print(f"Sigue desde {args.continuar} (tasa de aprendizaje {args.tasa})", flush=True)
    parar = tf.keras.callbacks.EarlyStopping(monitor="val_loss", patience=8, restore_best_weights=True)
    bajar = tf.keras.callbacks.ReduceLROnPlateau(monitor="val_loss", factor=0.5, patience=3, min_lr=1e-5)
    modelo.fit(lotes(X_tr, y_tr, 64, args.semilla), validation_data=(X_va, y_va), epochs=args.epocas,
               callbacks=[parar, bajar], verbose=2)

    if args.pesos:
        os.makedirs(os.path.dirname(os.path.abspath(args.pesos)), exist_ok=True)
        modelo.save_weights(args.pesos)
    contenido, ops = exportar_tflite(modelo)
    p_keras = modelo.predict(X_es[:200], verbose=0)
    p_tflite_muestra = probar_tflite(contenido, X_es[:200])
    diferencia = float(np.max(np.abs(p_keras - p_tflite_muestra)))

    def medir(X, y):
        p = probar_tflite(contenido, X)
        top = np.argsort(-p, axis=1)
        return float((top[:, 0] == y).mean()), float((top[:, :3] == y[:, None]).any(axis=1).mean()), p

    acc_li, top3_li, _ = medir(X_li, y_li)
    acc_va, top3_va, _ = medir(X_va[y_va != sin_idx], y_va[y_va != sin_idx])
    acc_es, top3_es, p_es = medir(X_es, y_es)
    acc_ec, top3_ec, _ = medir(X_ec, y_ec)
    pred_es = p_es.argmax(axis=1)

    # La decisión de la app: 5 recortes, todos de acuerdo y confianza ≥ umbral
    seqs_d, y_d = conjunto_completo(senas, ancho, alto, 10, sp + 3, fuerza=1.6)
    tipos, aciertos = {"sena": 0, "sin_sena": 0, "duda": 0}, 0
    for f, y in zip(seqs_d, y_d):
        clase, conf, tipo = decidir(probar_tflite(contenido, vistas(f)), sin_idx)
        tipos[tipo] += 1
        aciertos += tipo == "sena" and clase == y
    escritas = tipos["sena"]
    decision = dict(total=int(len(y_d)), escritas=int(escritas), aciertos=int(aciertos),
                    sin_sena=int(tipos["sin_sena"]), duda=int(tipos["duda"]))
    if con_reposo:
        negativos = sin_sena(senas, ancho, alto, 100, sp + 12, fuerza=1.3, completa=True)
        neg_tipos = {"sena": 0, "sin_sena": 0, "duda": 0}
        for f in negativos:
            neg_tipos[decidir(probar_tflite(contenido, vistas(f)), sin_idx)[2]] += 1
        decision["negativos"] = {k: int(v) for k, v in neg_tipos.items()}

    # ¿Separa por el movimiento las señas con la misma forma? (casos distintos de los de entrenamiento: otra
    # amplitud y otro momento del movimiento, y la A quieta del final de Tía, que no se usa para entrenar)
    movimiento = []
    for i, (desc, fuente, esperada) in enumerate(casos_de_prueba(senas, ancho, alto)):
        seqs, _ = conjunto_completo([fuente], ancho, alto, 20, 40 + i, fuerza=1.3)
        bien = sum(1 for f in seqs if (lambda r: r[2] == "sena" and r[0] == esperada)(
            decidir(probar_tflite(contenido, vistas(f)), sin_idx)))
        movimiento.append((desc, bien, len(seqs)))

    # Como la usa la app desde diciembre de 2026: cada seña se prueba con SU grupo (Palabras · Números · Letras).
    #   - estrés: las mismas señas de la prueba de la decisión (fuerza 1,6);
    #   - otra persona: fuerza 1,3 y SIEMPRE otra amplitud de movimiento y otra forma de la mano.
    from prueba_grupos import GRUPOS, grupo_de, probar, resumir, texto_resumen
    claves_modelo = nombres + ([CLAVE_SIN_SENA] if con_reposo else [])
    seqs_p, y_p = conjunto_completo(senas, ancho, alto, 10, sp + 5, fuerza=1.3, persona=1.0)
    pruebas_grupo = {
        "estrés": probar(lambda X: probar_tflite(contenido, X), claves_modelo, seqs_d,
                         [nombres[y] for y in y_d], vistas, decidir),
        "otra persona": probar(lambda X: probar_tflite(contenido, X), claves_modelo, seqs_p,
                               [nombres[y] for y in y_p], vistas, decidir),
    }
    fallaron = [n for n in REFUERZO_PALABRAS if n in nombres]
    lineas_grupo = []
    resumen_grupo = {}
    for prueba, res in pruebas_grupo.items():
        lineas_grupo.append(f"  Prueba «{prueba}»:")
        resumen_grupo[prueba] = {}
        for g in GRUPOS:
            tg = resumir(res, [n for n in nombres if grupo_de(n) == g])
            resumen_grupo[prueba][g.lower()] = round(tg["bien"] / max(1, tg["n"]), 4)
            lineas_grupo.append("    " + texto_resumen(g.capitalize().replace("Numeros", "Números"), tg))
        tf_ = resumir(res, fallaron)
        resumen_grupo[prueba]["fallaron_en_el_celular"] = round(tf_["bien"] / max(1, tf_["n"]), 4)
        lineas_grupo.append("    " + texto_resumen("Las que fallaron en el celular", tf_))
    for linea in lineas_grupo:
        print(linea)

    print(f"\nModelo: {args.modelo}  |  {args.por_sena} variaciones por seña  |  cinemático: {cinematico}  |  Sin seña: {con_reposo}")
    print(f"Seña original:            {acc_li * 100:5.1f} %  (top 3: {top3_li * 100:5.1f} %)")
    print(f"Validación (variaciones): {acc_va * 100:5.1f} %  (top 3: {top3_va * 100:5.1f} %)")
    print(f"Prueba de estrés:         {acc_es * 100:5.1f} %  (top 3: {top3_es * 100:5.1f} %)")
    print(f"Estrés + cinemático:      {acc_ec * 100:5.1f} %  (top 3: {top3_ec * 100:5.1f} %)")
    print(f"Decisión de la app:       {decision}")
    print(f"Diferencia Keras↔TFLite:  {diferencia:.2e}  |  {len(contenido) / 1024:.0f} kB  |  ops: {', '.join(ops)}")
    for desc, bien, n in movimiento:
        print(f"  Movimiento · {desc:<34} {bien:2d}/{n}")

    # Señas que más se confunden en la prueba de estrés
    por_palabra = [(nombres[c], float((pred_es[y_es == c] == c).mean())) for c in range(n_senas)]
    confusiones = {}
    for real, pred in zip(y_es, pred_es):
        if real != pred:
            confusiones[(real, pred)] = confusiones.get((real, pred), 0) + 1
    peores = sorted(confusiones.items(), key=lambda kv: -kv[1])[:15]

    os.makedirs(args.salida, exist_ok=True)
    with open(os.path.join(args.salida, "sena_clasificador.tflite"), "wb") as f:
        f.write(contenido)
    with open(os.path.join(args.salida, "etiquetas.txt"), "w", encoding="utf-8") as f:
        for nombre in nombres:
            f.write(f"{nombre}|{nombre}|{nombre}\n")
        if con_reposo:
            f.write(f"{CLAVE_SIN_SENA}|Sin seña|\n")
    info = {
        "estado": "validado",
        "descripcion": f"Las {len(nombres)} señas del diccionario: {n_letras} letras, {n_numeros} números (0 a 10) y "
                       f"{n_palabras} palabras" + (", más la clase «Sin seña»." if con_reposo else "."),
        "tipo": "secuencia",
        "arquitectura": "Conv1D + GRU bidireccional" if args.modelo == "gru" else "Conv1D",
        "clase_sin_sena": CLAVE_SIN_SENA if con_reposo else None,
        "umbral_confianza": UMBRAL_CONFIANZA,
        "vistas": len(VISTAS),
        "pasos": PASOS,
        "tamano_cuadro": TAMANO_CUADRO,
        "senas": len(nombres),
        "fuente": "videos de las señas de la app (res/raw)",
        "precision_original": round(acc_li, 4),
        "precision_validacion": round(acc_va, 4),
        "precision_estres": round(acc_es, 4),
        "precision_estres_top3": round(top3_es, 4),
        "precision_estres_cinematico": round(acc_ec, 4),
        "decision_app": decision,
        "prueba_movimiento": {desc: f"{bien}/{n}" for desc, bien, n in movimiento},
        "prueba_por_grupo": resumen_grupo,
        "quitadas": sorted(quitar),
        "otra_persona": args.persona,
        "refuerzo_palabras": args.refuerzo_palabras,
        "refuerzo_todas": args.refuerzo_todas,
        "fecha": datetime.date.today().isoformat(),
    }
    with open(os.path.join(args.salida, "modelo_info.json"), "w", encoding="utf-8") as f:
        json.dump(info, f, ensure_ascii=False, indent=2)

    with open(args.informe, "w", encoding="utf-8") as f:
        f.write(f"Modelo de Seña a texto ({len(nombres)} señas: {n_letras} letras, {n_numeros} números y {n_palabras} palabras)"
                " — entrenado con los videos de la app\n")
        f.write(f"Arquitectura: {info['arquitectura']}  |  aumento cinemático: {'sí' if cinematico else 'no'}  |  "
                f"clase «Sin seña»: {'sí' if con_reposo else 'no'}\n")
        f.write(f"Fecha: {info['fecha']}   |   TensorFlow {tf.__version__}\n\n")
        f.write(f"Señas: {len(nombres)}   |   Entrada: {PASOS} cuadros × {TAMANO_CUADRO} números\n")
        f.write(f"Entrenamiento: {len(X_tr)} secuencias ({args.por_sena} variaciones por seña"
                + (f"; {args.refuerzo_todas * args.por_sena} para todas las señas" if args.refuerzo_todas > 1 else "")
                + (f"; {args.por_sena * (args.refuerzo_palabras - 1)} más para las {len(reforzadas)} del refuerzo de palabras" if reforzadas else "")
                + f"; «otra persona» con probabilidad {args.persona})\n")
        if args.continuar:
            f.write(f"Siguió entrenando desde {args.continuar} (tasa de aprendizaje {args.tasa}, semilla {args.semilla})\n")
        if quitar:
            motivos = ", ".join(q + (" (" + QUITADAS[q] + ")" if q in QUITADAS else "") for q in sorted(quitar))
            f.write(f"Señas quitadas: {motivos}\n")
        f.write(f"Tamaño del .tflite: {len(contenido) / 1024:.1f} kB\n\n")
        f.write(f"Seña original (sin variaciones):  {acc_li * 100:5.1f} %   top 3: {top3_li * 100:5.1f} %\n")
        f.write(f"Validación (otras variaciones):   {acc_va * 100:5.1f} %   top 3: {top3_va * 100:5.1f} %\n")
        f.write(f"Prueba de estrés (variaciones más fuertes que las del entrenamiento):\n")
        f.write(f"                                  {acc_es * 100:5.1f} %   top 3: {top3_es * 100:5.1f} %\n")
        f.write(f"Estrés + aumento cinemático:      {acc_ec * 100:5.1f} %   top 3: {top3_ec * 100:5.1f} %\n")
        f.write(f"Diferencia Keras ↔ TFLite: {diferencia:.2e}   |   operaciones: {', '.join(ops)}\n\n")
        f.write(f"Decisión de la app (5 recortes, todos de acuerdo, confianza ≥ {UMBRAL_CONFIANZA}), "
                f"{decision['total']} señas de la prueba de estrés:\n")
        f.write(f"  se escribieron {decision['escritas']} ({decision['escritas'] / decision['total'] * 100:.1f} %), "
                f"de ellas correctas {decision['aciertos']} "
                f"({decision['aciertos'] / max(1, decision['escritas']) * 100:.1f} %); "
                f"«no estoy seguro»: {decision['duda']}; «sin seña»: {decision['sin_sena']}\n")
        if con_reposo:
            f.write(f"  Movimientos que no son seña (100): {decision['negativos']}\n")
        f.write("\n")
        f.write("Señas que solo cambian por el movimiento (decisión sin filtrar por grupo, 20 variaciones de estrés por caso):\n")
        for desc, bien, n in movimiento:
            f.write(f"  {desc:<36} {bien:2d}/{n} bien escritas\n")
        b_mov, n_mov = sum(b for _, b, _ in movimiento), sum(n for _, _, n in movimiento)
        f.write(f"  Total: {b_mov}/{n_mov} ({b_mov / max(1, n_mov) * 100:.1f} %)\n\n")
        f.write("Como la usa la app (cada seña con su grupo: Palabras · Números · Letras), 10 variaciones por seña:\n")
        for linea in lineas_grupo:
            f.write(linea + "\n")
        f.write("\nSeñas que fallaron en el celular, prueba «otra persona» (bien escritas de 10):\n")
        res_p = pruebas_grupo["otra persona"]
        for n in fallaron:
            r = res_p[n]
            errores = ", ".join(f"{k} {v}" for k, v in sorted(r["errores"].items(), key=lambda kv: -kv[1]))
            f.write(f"  {n:<22} {r['bien']:2d}/{r['n']}   duda {r['duda']}   sin seña {r['sin']}"
                    + (f"   escribió otra: {errores}" if errores else "") + "\n")
        f.write("\nEstos números se miden con variaciones de los videos de la app: dicen que el modelo aprendió las señas,\n"
                "no cuánto acierta con otras personas. Eso se mide en el celular.\n\n")
        f.write("Señas con menos aciertos en la prueba de estrés:\n")
        for nombre, acierto in sorted(por_palabra, key=lambda t: t[1])[:15]:
            f.write(f"  {nombre:<26} {acierto * 100:5.1f} %\n")
        f.write("\nConfusiones más frecuentes en la prueba de estrés (real → dijo el modelo, veces):\n")
        for (real, pred), veces in peores:
            f.write(f"  {nombres[real]:<26} → {nombres[pred]:<26} {veces}\n")
    print(f"\nListo → {os.path.abspath(args.salida)}  ({os.path.basename(args.informe)})")


if __name__ == "__main__":
    main()
