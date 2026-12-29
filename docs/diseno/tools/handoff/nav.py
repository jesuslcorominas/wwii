"""Mapa de navegacion: diagrama de tarjetas y flechas (formato de diagrama del lienzo) y version Mermaid."""
import sys
from lib import *

CW, CH, XS, YS = 232, 64, 380, 84   # tarjeta, paso horizontal y vertical
STROKE = OUTL

# (titulo, fichero o nota, tipo, hijos, etiqueta de la flecha que llega)
def N(t, f='', k='screen', ch=(), lab=''):
    return {'t': t, 'f': f, 'k': k, 'ch': list(ch), 'lab': lab}

menus = N('Splash', 'Splash', ch=[
    N('Menú principal', 'Main', ch=[
        N('Partida', 'banda inferior', 'link', lab='Continuar'),
        N('Nueva partida', 'NuevaPartida · MenuTablet', ch=[
            N('Ficha de escenario', 'FichaEscenario', ch=[N('Partida', 'banda inferior', 'link', lab='Empezar')])]),
        N('Partidas online', 'MisPartidas', ch=[
            N('Buscar rival', 'BuscarRival', ch=[N('Partida', 'banda inferior', 'link', lab='al emparejar')]),
            N('Partida privada', 'CrearPrivada', ch=[
                N('Sala de espera', 'SalaEspera', ch=[N('Partida', 'banda inferior', 'link', lab='Empezar')])]),
            N('Sala de espera', 'Unirse con código', 'link', lab='Unirse'),
            N('Partida', 'banda inferior', 'link', lab='abrir'),
        ]),
        N('Reglamento y tutorial', 'Tutorial'),
        N('Ajustes', 'Ajustes', ch=[N('Perfil', 'Perfil')]),
    ])])

game = N('Carga de partida', 'CargaPartida', ch=[
    N('Despliegue inicial', 'Despliegue', lab='partida nueva', ch=[N('Tablero', 'al terminar', 'link')]),
    N('Tablero', 'Tablero · TableroVertical', lab='en curso', ch=[
        N('Refuerzos', 'Refuerzos'),
        N('Declarar combate', 'DeclararCombate', ch=[N('Combate', 'Combate')]),
        N('Transporte', 'Transporte'),
        N('Detalle de hex', 'DetalleHex', lab='pulsación larga'),
        N('Menú de partida', 'MenuPartida', ch=[
            N('Objetivos', 'Objetivos'), N('Reglamento', 'Tutorial', 'link'), N('Ajustes', 'Ajustes', 'link'),
            N('¿Rendirte?', 'diálogo', 'dialog', ch=[N('Fin de partida', 'FinPartida', 'link')]),
            N('Menú principal', 'Salir', 'link')]),
        N('Resumen de turno', 'ResumenTurno', 'state', lab='cambio de turno'),
        N('Turno de la IA', 'TurnoIA', 'state'),
        N('Turno del rival', 'TurnoRival', 'state', lab='online'),
        N('Pasa el dispositivo', 'PasaDispositivo', 'state', lab='hotseat'),
        N('Fin de partida', 'FinPartida', ch=[N('Nueva partida', 'NuevaPartida', 'link'), N('Menú principal', '', 'link')]),
    ])])

def layout(root, x0, y0):
    row = [0]
    def rec(n, d):
        n['x'] = x0 + d * XS
        if not n['ch']:
            n['y'] = y0 + row[0] * YS; row[0] += 1
        else:
            for c in n['ch']: rec(c, d + 1)
            n['y'] = (n['ch'][0]['y'] + n['ch'][-1]['y']) // 2
    rec(root, 0)
    return row[0]

arrows, cards, labels = [], [], []
mk = [0]
def seg(x1, y1, x2, y2, head=False, name='', hidden=False):
    """Segmento recto horizontal o vertical. (x1,y1)->(x2,y2) en direccion de la flecha."""
    aria = 'aria-hidden="true"' if hidden or not name else f'role="img" aria-label="{name}"'
    st = f'position: absolute; overflow: visible; fill: none; stroke: {STROKE}; stroke-width: 2; stroke-linecap: round; stroke-linejoin: round'
    h = 4 if head else 0
    if y1 == y2:
        n = abs(x2 - x1); left = min(x1, x2)
        path = f'M 0 4 L {n - h} 4' if x2 > x1 else f'M {n} 4 L {h} 4'
        box = f'width="{n}" height="8" viewBox="0 0 {n} 8" preserveAspectRatio="none" style="{st}; left: {left}px; top: {y1 - 4}px; width: {n}px; height: 8px"'
    else:
        n = abs(y2 - y1); top = min(y1, y2)
        path = f'M 4 0 L 4 {n - h}' if y2 > y1 else f'M 4 {n} L 4 {h}'
        box = f'width="8" height="{n}" viewBox="0 0 8 {n}" preserveAspectRatio="none" style="{st}; left: {x1 - 4}px; top: {top}px; width: 8px; height: {n}px"'
    if n == 0:
        return
    if head:
        mk[0] += 1; i = mk[0]
        defs = (f'<defs><marker id="dc-arrow-head-filled-{i}" orient="auto" markerWidth="5" markerHeight="5" refX="2" refY="2" overflow="visible">'
                f'<path d="M0 0 L4 2 L0 4 Z" fill="{STROKE}" stroke="none" style="stroke: none; fill: {STROKE}; fill: context-stroke"></path></marker></defs>')
        arrows.append(f'<svg {aria} {box}>{defs}<path d="{path}" marker-end="url(#dc-arrow-head-filled-{i})"></path></svg>')
    else:
        arrows.append(f'<svg {aria} {box}><path d="{path}"></path></svg>')

STY = {'screen': f'background: {SURF}; border: 1px solid {OUTV}',
       'state': f'background: {SURF}; border: 1px dashed {OUTL}',
       'dialog': f'background: {LOW}; border: 1px dotted {OUTL}',
       'link': f'background: transparent; border: 1.5px dashed {BRASS}'}

def draw(n):
    x, y = n['x'], n['y']
    t = ('→ ' + n['t']) if n['k'] == 'link' else n['t']
    col = ONPCONT if n['k'] == 'link' else TXT
    sub = f'<br><span style="font-size: 11px; color: {MUTED}; font-weight: 400">{n["f"]}</span>' if n['f'] else ''
    cards.append(f'<div style="position: absolute; left: {x}px; top: {y}px; width: {CW}px; height: {CH}px; box-sizing: border-box; padding: 8px 12px; '
                 f'display: flex; align-items: center; {STY[n["k"]]}; border-radius: 10px; color: {col}; font-size: 14px; line-height: 18px">'
                 f'<span><b>{t}</b>{sub}</span></div>')
    if not n['ch']:
        return
    px, py = x + CW, y + CH // 2
    xm = px + 24
    cys = [c['y'] + CH // 2 for c in n['ch']]
    if len(n['ch']) == 1 and cys[0] == py:
        c = n['ch'][0]
        seg(px, py, c['x'] - 1, py, True, f'De {n["t"]} a {c["t"]}')
        lab_for(c, px, py)
    else:
        seg(px, py, xm, py, hidden=True)
        top, bot = min(cys + [py]), max(cys + [py])
        seg(xm, top, xm, bot, hidden=True)
        for c, cy in zip(n['ch'], cys):
            seg(xm, cy, c['x'] - 1, cy, True, f'De {n["t"]} a {c["t"]}' + (f', {c["lab"]}' if c['lab'] else ''))
            lab_for(c, xm, cy)
    for c in n['ch']:
        draw(c)

def lab_for(c, x_from, y):
    if not c['lab']:
        return
    w = len(c['lab']) * 6 + 10
    gap_mid = (x_from + c['x']) // 2
    labels.append(f'<div style="position: absolute; left: {gap_mid - w // 2}px; top: {y - 24}px; width: {w}px; text-align: center; white-space: nowrap; font-size: 11px; line-height: 16px; color: {MUTED}">{c["lab"]}</div>')

X0 = 64
na = layout(menus, X0, 200)
yb = 200 + na * YS + 200
nb = layout(game, X0, yb)
draw(menus); draw(game)
W = X0 + 5 * XS + CW + 64
H = yb + nb * YS + 120
titles = (f'<div style="position: absolute; left: 64px; top: 48px; {COND}; font-weight: 700; font-size: 40px">Navegación</div>'
          f'<div style="position: absolute; left: 64px; top: 104px; width: 2000px; font-size: 14px; line-height: 20px; color: {SOFT}">Cada tarjeta es un artboard de la página Pantallas (nombre debajo). '
          f'Borde continuo: pantalla; discontinuo gris: estado del tablero; punteado: diálogo; discontinuo latón: salto a otra rama. «Atrás» del sistema vuelve siempre a la tarjeta de la izquierda; en el tablero abre el menú de partida.</div>'
          f'<div style="position: absolute; left: 64px; top: 164px; {LABEL}; color: {MUTED}">Menús · móvil en vertical, tablet en dos paneles</div>'
          f'<div style="position: absolute; left: 64px; top: {yb - 40}px; {LABEL}; color: {MUTED}">Partida · horizontal (vertical como alternativa)</div>')
root = (f'<div style="position: relative; width: {W}px; height: {H}px; background: #0d1116; color: {TXT}; font-family: Inter, system-ui, sans-serif">\n'
        + '\n'.join(arrows) + '\n' + '\n'.join(cards) + '\n' + '\n'.join(labels) + '\n' + titles + '\n</div>')
write('Navegacion.dc.html', 'Navegación', W, H, root)
print(W, H)

# Mermaid para el repo
lines = ['flowchart LR']
ids = {}
def mid(n):
    key = id(n)
    if key not in ids:
        ids[key] = f'n{len(ids)}'
    return ids[key]
def mm(n):
    t = ('→ ' + n['t']) if n['k'] == 'link' else n['t']
    shape = {'screen': '["{}"]', 'state': '("{}")', 'dialog': '{{"{}"}}', 'link': '>"{}"]'}[n['k']]
    lines.append(f'  {mid(n)}' + shape.format(t + (f"<br/><small>{n['f']}</small>" if n['f'] else '')))
    for c in n['ch']:
        lab = f'|{c["lab"]}|' if c['lab'] else ''
        lines.append(f'  {mid(n)} -->{lab} {mid(c)}')
        mm(c)
lines.append('  subgraph Menus'); mm(menus); lines.append('  end')
lines.append('  subgraph Partida'); mm(game); lines.append('  end')
open(sys.argv[1], 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
