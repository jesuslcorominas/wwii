"""Fin de partida (#17, #23): la portada de periodico, copiada de la que dibuja la app.

Manda el codigo de ui/.../ui/gameover: la hoja y las medidas salen de NewspaperFront.kt, las acciones de
GameScreens.kt y el dibujo de NewspaperPicture.kt (DEFENCE_FROM_EAST). Los textos son los de una campana
jugada hasta el final. La app ajusta la cabecera y el resultado al ancho; aqui van ya a su tamano. Si cambia la portada, se cambia aqui despues.
"""
from math import hypot
from lib import *

NP_PAPER = '#f1e7d0'; NP_INK = '#1c1812'; NP_FADED = '#5a4e3b'
PRINTED = "font-family: 'Playfair Display', serif; font-weight: 800"
FONTS = 'family=Barlow+Condensed:wght@500;600;700&amp;'

# ---------- dibujo, en una hoja de 320 x 110 ----------
W, H = 320, 110

def stroke(d, color, width, extra=''):
    return f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{width}"{extra}></path>'

def front_line(x, bend):
    """Un frente de arriba abajo, con la panza de `bend` en el centro: sus dos curvas de Bezier."""
    return [((x, -2), (x - 8, 14), (x + bend, 22), (x + bend, 55)),
            ((x + bend, 55), (x + bend, 88), (x - 8, 94), (x, H + 2))]

def to_d(curves):
    start = curves[0][0]
    return f'M{start[0]} {start[1]}' + ''.join(f'C{b[0]} {b[1]} {c[0]} {c[1]} {d[0]} {d[1]}' for _, b, c, d in curves)

def walk(curves, steps=400):
    """Puntos del trazo con la distancia recorrida hasta cada uno."""
    out, total, last = [], 0, None
    for a, b, c, d in curves:
        for i in range(steps + 1):
            t = i / steps; u = 1 - t
            p = tuple(u**3 * a[k] + 3 * u * u * t * b[k] + 3 * u * t * t * c[k] + t**3 * d[k] for k in (0, 1))
            if last: total += hypot(p[0] - last[0], p[1] - last[1])
            out.append((total, p)); last = p
    return out

def wire(curves, width):
    """El frente con sus dientes a la derecha."""
    out, gap, tooth = [stroke(to_d(curves), NP_INK, width)], 13, 3
    way = walk(curves)
    at = gap / 2
    while at < way[-1][0]:
        i = next(i for i, (dist, _) in enumerate(way) if dist >= at)
        (x, y), (x0, y0), (x1, y1) = way[i][1], way[i - 2][1], way[min(i + 2, len(way) - 1)][1]
        n = hypot(x1 - x0, y1 - y0); ax, ay = (x1 - x0) / n, (y1 - y0) / n
        out.append(f'<path d="M{x - ax * tooth:.1f} {y - ay * tooth:.1f}L{x + ax * tooth:.1f} {y + ay * tooth:.1f}'
                   f'L{x + ay * tooth * 1.7:.1f} {y - ax * tooth * 1.7:.1f}Z" fill="{NP_INK}"></path>')
        at += gap
    return ''.join(out)

def town(x, y):
    return (f'<circle cx="{x}" cy="{y}" r="4.4" fill="{NP_PAPER}"></circle>'
            f'<circle cx="{x}" cy="{y}" r="3.6" fill="none" stroke="{NP_INK}" stroke-width="1.2"></circle>'
            f'<circle cx="{x}" cy="{y}" r="1.5" fill="{NP_INK}"></circle>')

def sea():
    coast = 'M66 -2C54 16 82 26 70 44C60 60 36 58 41 78C45 92 60 98 54 112'
    waves = ''.join(f'<g transform="translate({-7 * i} 0)">{stroke(coast, NP_FADED, round(0.9 - i * 0.12, 2))}</g>' for i in range(1, 6))
    return waves + stroke(coast, NP_INK, 1.8)

def turn_back(top):
    """Una flecha que llega por la derecha, no alcanza el frente y se vuelve."""
    way = f'M304 {top}L214 {top + 2}C192 {top + 4} 192 {top + 26} 214 {top + 27}L262 {top + 26}'
    y = top + 26
    return (stroke(way, NP_INK, 6, ' stroke-linejoin="round"')
            + f'<path d="M261 {y - 8.1:.1f}L261 {y + 8.1:.1f}L274 {y}Z" fill="{NP_INK}"></path>')

def defence_from_east():
    line = front_line(160, 14)
    area = to_d(line) + 'L118 112C112 75 124 35 118 -2Z'
    slants = ''.join(f'M{x} {H}L{x + H} 0' for x in range(-H, W, 5))
    return (f'<svg viewBox="0 0 {W} {H}" aria-hidden="true" style="display: block; width: 100%; box-sizing: border-box; border: 1px solid {NP_INK}">'
            f'<defs><clipPath id="detras"><path d="{area}"></path></clipPath></defs>' + sea()
            + f'<g clip-path="url(#detras)">{stroke(slants, NP_FADED, 0.7)}</g>'
            + wire(line, 4) + town(96, 30) + town(100, 82) + town(140, 56) + town(290, 53)
            + turn_back(16) + turn_back(64) + '</svg>')

# ---------- la hoja ----------
RULE = f'<div style="height: 1px; background: {NP_INK}"></div>'

def ink(text, style, tag='div'):
    return f'<{tag} style="margin: 0; {style}; text-align: center">{text}</{tag}>'

date = (f'<div>{RULE}<div style="display: flex; justify-content: space-between; gap: 8px; padding: 6px 0; font-size: 12px; font-weight: 500; line-height: 1.2; color: {NP_FADED}">'
        f'<span>Edición extraordinaria</span><span>May–ago 1945</span></div>{RULE}<div style="height: 2px"></div>{RULE}</div>')
brief = 'flex: 1 1 0; margin: -1px 0; font-size: 13px; line-height: 1.45'
briefs = (f'<div style="display: flex; flex-direction: column; gap: 8px">{RULE}<div style="display: flex; gap: 12px">'
          f'<div style="{brief}">Szeged, Ioánina y Ruse, tomadas en los últimos combates.</div>'
          f'<div style="width: 1px; background: {NP_INK}"></div>'
          f'<div style="{brief}">Al callar las armas, Helsinki y Copenhague seguían en manos del Eje.</div></div></div>')
sheet = (f'    <article style="background: {NP_PAPER}; color: {NP_INK}; padding: 8px 16px; display: flex; flex-direction: column; gap: 8px">\n'
         + '\n'.join([
             ink('El Parte de Guerra', f'{PRINTED}; font-size: 38px; line-height: 51px; white-space: nowrap'),
             date,
             ink('VICTORIA', f'{COND}; font-weight: 700; font-size: 101px; line-height: 67px; padding: 12px 0 11px', 'h1'),
             ink('Europa ha resistido', f'{PRINTED}; font-size: 28px; line-height: 37px'),
             defence_from_east(),
             ink('El Reich pide el armisticio y las campanas anuncian el final de la guerra.', 'font-size: 16px; line-height: 1.5; position: relative; top: -2px; margin-bottom: -5px'),
             briefs])
         + '\n    </article>')

# ---------- las acciones, fuera de la hoja ----------
def second(text, href):
    return btn(text, 'secondary', href=href, h=56, extra='; font-size: 14px; border-radius: 10px')

actions = ('  <div style="padding: 16px 24px; flex-shrink: 0; display: flex; flex-direction: column; gap: 8px">'
           '<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px">'
           + second('Más información', '#') + second('Menú', 'Main.dc.html') + '</div>'
           + btn('Nueva partida', 'primary', href='NuevaPartida.dc.html', h=56, extra='; font-size: 16px') + '</div>')
body = f'  <div style="padding: 12px 12px 0; flex-grow: 1; min-height: 0">\n{sheet}\n  </div>\n{actions}'

write('FinPartida.dc.html', 'Fin de partida', 390, 844, m_root(body))
name = os.path.join(OUT, 'FinPartida.dc.html')
text = open(name, encoding='utf-8').read()
assert text.count(FONTS) == 1
open(name, 'w', encoding='utf-8').write(text.replace(FONTS, FONTS + 'family=Playfair+Display:wght@800&amp;'))
