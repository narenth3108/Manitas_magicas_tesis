"""
Números que tienen la MISMA forma de la mano y solo se diferencian por el movimiento:
    1 y 6 · 2 y 7 · 3 y 8 · 4 y 9
En los videos de la app, el 6, el 7, el 8 y el 9 se hacen con la forma del 1, el 2, el 3 y el 4, doblando
dos veces los dedos extendidos.

Problema: como hay un solo video por seña, el modelo puede separar el 1 del 6 por detalles de cada
grabación (cómo quedó la mano ese día: un poco más alta, más girada, más grande…) en vez de por el
movimiento. Se comprobó con el modelo del 24 de noviembre: al quitarle al 6 el movimiento, seguía diciendo 6,
y al ponerle al 1 el movimiento del 6, seguía diciendo 1 (lo mismo con 2/7 y 3/8).

Solución (sin grabar videos nuevos): se arman videos "contrafactuales" a partir de los puntos de la mano:
  - el video del 6 con la mano quieta durante el movimiento  → se entrena como 1;
  - el video del 1 con el movimiento de los dedos del 6       → se entrena como 6 (también más suave o con un
                                                                  solo doblez).
Así los dos "estilos" de grabación aparecen en las dos clases, y lo único que separa el 1 del 6 es el
movimiento. Todo se hace sobre los 21 puntos de MediaPipe (antes de calcular las características).
"""
import numpy as np

PARES_MOVIMIENTO = {"6": "1", "7": "2", "8": "3", "9": "4"}   # seña con movimiento → seña quieta (misma forma)
PUNTAS = [4, 8, 12, 16, 20]


def _mano(P):
    """La mano que hace la seña (posición 0 o 1 de MediaPipe): la que más aparece."""
    return int(np.isfinite(P[:, 1, 0, 0]).sum() >= np.isfinite(P[:, 0, 0, 0]).sum())


def _escala(ancho, alto):
    return np.array([ancho, alto, ancho], dtype=np.float32)


def extension(P, ancho, alto):
    """Por cuadro: largo medio de los dedos que quedan extendidos al final, en tamaños de mano (NaN sin mano)."""
    Q = P[:, _mano(P)] * _escala(ancho, alto)
    esc = np.linalg.norm(Q[:, 9] - Q[:, 0], axis=1)
    d = np.linalg.norm(Q[:, PUNTAS] - Q[:, :1], axis=2) / esc[:, None]
    fin = np.nanmedian(d[-15:], axis=0)
    return d[:, fin > 1.55].mean(axis=1)


def mano_formada(e, base):
    """Primer cuadro desde el que los dedos ya están extendidos (3 cuadros seguidos cerca o por encima del final)."""
    ok = np.isfinite(e) & (e > base - 0.08)
    return next((t for t in range(len(e) - 2) if ok[t:t + 3].all()), None)


def ventana_movimiento(P, ancho, alto, caida=0.12, margen=3):
    """
    Cuadros (a, b) en que los dedos extendidos se doblan, después de formada la mano.
    None si la seña no tiene ese movimiento (1, 2, 3 y 4).
    """
    e = extension(P, ancho, alto)
    base = np.nanmedian(e[-15:])
    formada = mano_formada(e, base)
    if formada is None:
        return None
    dobla = [t for t in range(formada, len(e)) if np.isfinite(e[t]) and e[t] < base - caida]
    if not dobla:
        return None
    return max(formada, dobla[0] - margen), min(len(e), dobla[-1] + margen + 1)


def _forma(Q):
    """Q: (n, 21, 3) en píxeles → muñeca (n, 3), tamaño de la mano (n,), forma relativa a la muñeca (n, 21, 3)."""
    m = Q[:, 0]
    esc = np.linalg.norm(Q[:, 9] - Q[:, 0], axis=1)
    return m, esc, (Q - m[:, None]) / esc[:, None, None]


def quitar_movimiento(P, ancho, alto):
    """El video de la seña con movimiento (p. ej. el 6) con la mano quieta durante el movimiento → la seña quieta (1)."""
    a, b = ventana_movimiento(P, ancho, alto)
    k = _mano(P)
    S = _escala(ancho, alto)
    m, esc, F = _forma(P[:, k] * S)
    final = np.nanmedian(F[-15:], axis=0)
    antes = F[a - 1] if a > 0 and np.isfinite(F[a - 1]).all() else final
    w = np.linspace(0, 1, b - a)[:, None, None]          # pasa suave de la forma de antes a la final, sin doblar
    R = P.copy()
    R[a:b, k] = (m[a:b, None] + esc[a:b, None, None] * ((1 - w) * antes[None] + w * final[None])) / S
    return R


def poner_movimiento(P_quieta, P_mov, ancho, alto, amplitud=1.0, solo_uno=False, retraso=0):
    """
    Copia cómo se doblan los dedos en P_mov (p. ej. el 6) sobre la seña quieta P_quieta (p. ej. el 1), con la
    muñeca, el tamaño y la orientación de P_quieta → el 6 hecho "a la manera" del video del 1.
      amplitud  < 1: dobleces más suaves;  solo_uno: solo el primer doblez;  retraso: cuadros de más antes del movimiento.
    """
    S = _escala(ancho, alto)
    a, b = ventana_movimiento(P_mov, ancho, alto)
    e_mov = extension(P_mov, ancho, alto)
    if solo_uno:
        # se corta en el punto más extendido entre el primer doblez y el segundo
        base = np.nanmedian(e_mov[-15:])
        e = np.nan_to_num(e_mov[a:b], nan=base)
        abajo = e < base - 0.12
        inicios = [t for t in range(1, len(e)) if abajo[t] and not abajo[t - 1]]
        fin1 = next((t for t in range(inicios[0], len(e)) if not abajo[t]), None) if inicios else None
        if len(inicios) >= 2 and fin1 is not None:
            b = a + fin1 + int(np.argmax(e[fin1:inicios[1]])) + 1
    km, kq = _mano(P_mov), _mano(P_quieta)
    _, _, Fm = _forma(P_mov[:, km] * S)
    final_m = np.nanmedian(Fm[-15:], axis=0)
    cambio = np.nan_to_num(Fm[a:b] - final_m[None]) * amplitud     # cuánto se aleja cada punto de la forma final
    e = extension(P_quieta, ancho, alto)
    formada = mano_formada(e, np.nanmedian(e[-15:]))
    t0 = max(formada + 3, int(round(a / len(P_mov) * len(P_quieta)))) + retraso
    t0 = min(t0, len(P_quieta) - (b - a))
    m, esc, F = _forma(P_quieta[:, kq] * S)
    R = P_quieta.copy()
    t = np.arange(t0, t0 + (b - a))
    R[t, kq] = (m[t, None] + esc[t, None, None] * (F[t] + cambio)) / S
    return R


def fuentes_contrafactuales(senas, ancho, alto):
    """
    {índice de clase: [señas armadas]} para los pares 1/6, 2/7, 3/8 y 4/9. Cada seña armada es un dict como los
    de `cargar` (P, cara…), con el video de donde salió.
    """
    nombres = [s["palabra"] for s in senas]
    fuentes = {}
    for mov, quieta in PARES_MOVIMIENTO.items():
        if mov not in nombres or quieta not in nombres:
            continue
        km, kq = nombres.index(mov), nombres.index(quieta)
        sm, sq = senas[km], senas[kq]
        if ventana_movimiento(sm["P"], ancho, alto) is None or ventana_movimiento(sq["P"], ancho, alto) is not None:
            print(f"  ⚠ {mov}/{quieta}: no se encontró el movimiento esperado; no se arman contrafactuales")
            continue
        quieta_de_mov = quitar_movimiento(sm["P"], ancho, alto)
        fuentes[kq] = [dict(sm, palabra=quieta, archivo=sm["archivo"] + "_quieto", P=quieta_de_mov)]
        fuentes[km] = [
            dict(sq, palabra=mov, archivo=sq["archivo"] + "_con_movimiento",
                 P=poner_movimiento(sq["P"], sm["P"], ancho, alto)),
            dict(sq, palabra=mov, archivo=sq["archivo"] + "_con_movimiento_suave",
                 P=poner_movimiento(sq["P"], sm["P"], ancho, alto, amplitud=0.6)),
            dict(sq, palabra=mov, archivo=sq["archivo"] + "_con_un_doblez",
                 P=poner_movimiento(sq["P"], sm["P"], ancho, alto, solo_uno=True)),
            dict(sm, palabra=mov, archivo=sm["archivo"] + "_suave",
                 P=poner_movimiento(quieta_de_mov, sm["P"], ancho, alto, amplitud=0.6)),
        ]
    return fuentes


def casos_de_prueba(senas, ancho, alto):
    """
    Casos para medir si el modelo usa el movimiento (distintos de los de entrenamiento: otra amplitud y otro momento).
    Lista de (descripción, seña armada, clase esperada).
    """
    nombres = [s["palabra"] for s in senas]
    casos = []
    for mov, quieta in PARES_MOVIMIENTO.items():
        if mov not in nombres or quieta not in nombres:
            continue
        km, kq = nombres.index(mov), nombres.index(quieta)
        sm, sq = senas[km], senas[kq]
        casos += [
            (f"{mov} (video original)", sm, km),
            (f"{quieta} (video original)", sq, kq),
            (f"{mov} sin movimiento → {quieta}", dict(sm, P=quitar_movimiento(sm["P"], ancho, alto)), kq),
            (f"{quieta} con el movimiento del {mov} → {mov}",
             dict(sq, P=poner_movimiento(sq["P"], sm["P"], ancho, alto, amplitud=0.8, retraso=4)), km),
        ]
    return casos
