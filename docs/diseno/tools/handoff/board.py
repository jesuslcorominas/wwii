"""Pantallas y estados del tablero (horizontal 844x390) que faltaban."""
from lib import *

def P(c, r):
    return hx(c, r)

# Escena comun: frente polaco-sovietico
def cities():
    return (city(*P(2.5, 3), 'Varsovia', objective=True) + city(*P(10.5, 2), 'Minsk')
            + city(*P(10, 5), 'Kiev', objective=True))

def axis_units(moved=()):
    pos = [(3.5, 4, 'aerea'), (4.5, 4, 'tierra'), (5, 3, 'tierra'), (5, 5, 'tierra'), (2.5, 2, 'naval'), (4.5, 6, 'tierra')]
    return ''.join(counter(*P(c, r), 'eje', t, opacity=(0.5 if (c, r) in moved else None)) for c, r, t in pos)

def soviet_units():
    pos = [(8, 3, 'tierra'), (8, 5, 'tierra'), (8.5, 6, 'tierra'), (9.5, 4, 'aerea'), (9, 1, 'tierra')]
    return ''.join(counter(*P(c, r), 'urss', t) for c, r, t in pos)

def row(text, ic, href='#', sub='', color=TXT, sep=True):
    s = f'<span style="font-size: 11px; color: {MUTED}">{sub}</span>' if sub else ''
    b = f'border-bottom: 1px solid {OUTV}; ' if sep else ''
    return (f'<a href="{href}" style="{b}display: flex; align-items: center; gap: 12px; min-height: 44px; padding: 4px 4px; box-sizing: border-box; color: {color}">'
            f'{icon(ic, color if color != TXT else SOFT, 20)}<span style="display: flex; flex-direction: column; flex-grow: 1"><span style="font-size: 14px">{text}</span>{s}</span></a>')

# ---------------- Menu de partida ----------------
mp = panel(
    f'<div style="display: flex; align-items: center; justify-content: space-between">{h2("Partida")}'
    f'<a href="Tablero.dc.html" aria-label="Cerrar menú" style="width: 44px; height: 44px; margin: -10px -10px -10px 0; display: inline-flex; align-items: center; justify-content: center">{icon("close", TXT, 20)}</a></div>'
    f'<div style="font-size: 12px; color: {MUTED}; margin-top: -8px">Barbarroja 1941 · contra la IA</div>'
    '<div style="display: flex; flex-direction: column">'
    + row('Guardar partida', 'save', sub='Guardada hace 2 min · en online se guarda sola')
    + row('Objetivos', 'target', 'Objetivos.dc.html')
    + row('Reglamento', 'book', 'Tutorial.dc.html')
    + row('Ajustes', 'gear', 'Ajustes.dc.html')
    + row('Rendirse', 'flag', 'Contenedores.dc.html', color=ERR)
    + row('Salir al menú principal', 'exit', 'Main.dc.html', sep=False) + '</div>',
    'Menú de partida', '; width: 300px; flex-grow: 0')
m = mapsvg(544, 346, cities() + axis_units() + soviet_units(), 'hexmp', label='Mapa en pausa', dim=0.5)
write('MenuPartida.dc.html', 'Menú de partida', 844, 390, b_root(b_header(), 544, m, mp))

# ---------------- Objetivos (#17) ----------------
def ctrl(x, y, name, side):
    f, b, _ = SIDE[side]
    return (f'<circle cx="{x}" cy="{y}" r="10" fill="{f}" stroke="{b}" stroke-width="2"></circle>'
            f'<circle cx="{x}" cy="{y}" r="14" fill="none" stroke="#b07f1e" stroke-width="2.5"></circle>'
            f'<text x="{x}" y="{y + 28}" text-anchor="middle" font-size="10" font-family="Inter, sans-serif" font-weight="600" fill="#3a3222" stroke="#ece3c9" stroke-width="3" paint-order="stroke">{name}</text>')
objs = (ctrl(*P(2.5, 3), 'Varsovia', 'eje') + ctrl(*P(10.5, 1), 'Leningrado', 'urss') + ctrl(*P(12, 4), 'Moscú', 'urss')
        + ctrl(*P(10, 5), 'Kiev', 'eje') + ctrl(*P(12.5, 7), 'Járkov', 'urss') + ctrl(*P(5, 7), 'Bucarest', 'eje'))
mo = mapsvg(504, 346, objs, 'hexob', vx=0, label='Mapa con las ciudades objetivo coloreadas por quien las controla')
def bar(side, n, total=36):
    f, b, _ = SIDE[side]
    return (f'<div style="display: flex; align-items: center; gap: 8px; font-size: 13px">{side_dot(side)}<span style="width: 92px">{SIDE_NAME[side]}</span>'
            f'<span style="flex-grow: 1; height: 8px; background: {HIGH}; border-radius: 4px; display: block"><span style="display: block; height: 8px; width: {n / total * 100:.0f}%; background: {f}; border-radius: 4px; outline: 1.5px solid {SOFT if side == "eje" else f}"></span></span>'
            f'<b style="{COND}; font-size: 18px; width: 22px; text-align: right">{n}</b></div>')
def owned(side, names):
    return (f'<div style="display: flex; flex-direction: column; gap: 4px"><span style="display: flex; align-items: center; gap: 6px; font-size: 11px; color: {MUTED}">{side_dot(side, 10)}{SIDE_NAME[side].upper()}</span>'
            f'<span style="font-size: 12px; line-height: 1.45; color: {SOFT}">{names}</span></div>')
po = panel(
    f'<div style="display: flex; justify-content: space-between; align-items: baseline">{h2("Objetivos")}<span style="font-size: 12px; color: {MUTED}">36 ciudades</span></div>'
    + bar('eje', 15) + bar('occ', 11) + bar('urss', 10)
    + f'<div style="font-size: 12px; color: {SOFT}; background: {HIGH}; border-radius: 8px; padding: 8px 10px">Turno 7 de 18. Termina al final del turno 18.</div>'
    + '<div style="display: flex; flex-direction: column; gap: 8px; overflow: hidden">'
    + owned('eje', 'Berlín, Roma, Varsovia, Kiev, Bucarest…')
    + owned('occ', 'Londres, Gibraltar, Suez, Argel…') + owned('urss', 'Moscú, Leningrado, Járkov…') + '</div>',
    'Objetivos')
write('Objetivos.dc.html', 'Objetivos', 844, 390, b_root(b_header('Turno 7 / 18', 'Primavera 1942', cur=1), 504, mo + float_box('Toca un objetivo para centrarlo en el mapa', 'left: 10px; top: 10px'), po))

# ---------------- Detalle de hex (#22) ----------------
kx, ky = P(10, 5)
md = mapsvg(504, 346, cities() + axis_units() + soviet_units()
            + hexpath(kx, ky, fill=BRASS, stroke=BRASS, sw=3, fop=0.18)
            + counter(kx, ky, 'urss', 'tierra', badge=f'<g transform="translate(12 -12)"><circle r="8" fill="{BRASS}" stroke="{ONB}" stroke-width="1.5"></circle><text y="3.5" text-anchor="middle" font-family="Inter, sans-serif" font-weight="700" font-size="10" fill="{ONB}">3</text></g>'),
            'hexdh', label='Mapa: hex de Kiev seleccionado con tres fichas soviéticas')
def unit(side, typ, name, line, state=''):
    st = f'<span style="font-size: 11px; color: {WARN}">{state}</span>' if state else ''
    return (f'<div style="display: flex; align-items: center; gap: 10px; background: {HIGH}; border-radius: 8px; padding: 6px 8px">{big_counter(side, typ, 32)}'
            f'<span style="display: flex; flex-direction: column; flex-grow: 1"><span style="font-size: 13px; font-weight: 600">{name}</span><span style="font-size: 11px; color: {MUTED}">{line}</span></span>{st}</div>')
pd = panel(
    f'<div style="display: flex; justify-content: space-between; align-items: baseline">{h2("Kiev")}<span style="font-size: 12px; color: {MUTED}">Hex 10,5</span></div>'
    f'<div style="display: flex; gap: 6px; flex-wrap: wrap">{chip("Llanura")}{chip("Ciudad objetivo", bg=PCONT, color=ONPCONT)}{chip("Aeropuerto")}{chip("Río al oeste")}</div>'
    f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px; font-size: 12px">'
    f'<span style="color: {MUTED}">Territorio</span><span>URSS (SUN)</span><span style="color: {MUTED}">Controla</span><span style="display: flex; align-items: center; gap: 6px">{side_dot("urss", 10)}URSS</span></div>'
    + label('Fichas en el hex · 3')
    + unit('urss', 'tierra', 'Terrestre · SUN', 'Movimiento 5 · Combate 5')
    + unit('urss', 'tierra', 'Terrestre · SUN', 'Movimiento 5 · Combate 5', 'Ya movida')
    + unit('urss', 'aerea', 'Aérea · SUN', 'Movimiento 6 · Combate 4'),
    'Detalle del hex')
write('DetalleHex.dc.html', 'Detalle de hex', 844, 390, b_root(b_header(side='urss', cur=1), 504, md + zoom_ctrl(), pd))

# ---------------- Despliegue inicial (D16) ----------------
valid = [(2, 2), (2.5, 3), (2, 4), (2.5, 5), (3, 6), (1.5, 3), (1.5, 5), (3, 4), (3.5, 5), (3, 2)]
vh = ''.join(hexpath(*P(c, r), fill=BRASS, stroke='#8a6a24', sw=1.5, dash='4 3', fop=0.22) for c, r in valid)
placed = counter(*P(1.5, 3), 'eje', 'tierra') + counter(*P(2, 4), 'eje', 'aerea') + counter(*P(3.5, 5), 'eje', 'tierra')
dm = mapsvg(504, 346, vh + city(*P(2.5, 3), 'Varsovia', objective=True) + placed + soviet_units(), 'hexdp',
            label='Mapa: hexes del territorio propio resaltados donde se pueden colocar fichas')
def tray(typ, n, sel=False):
    st = f'background: {HIGH}; border: 2px solid {BRASS}' if sel else f'background: {HIGH}; border: 1px solid {OUTV}'
    return (f'<button type="button" aria-pressed="{"true" if sel else "false"}" style="{st}; border-radius: 10px; padding: 8px; font-family: inherit; color: {TXT}; display: flex; flex-direction: column; align-items: center; gap: 4px">'
            f'{big_counter("eje", typ, 40)}<span style="font-size: 12px"><b>×{n}</b></span></button>')
def tab(text, n, on=False):
    st = f'background: {BRASS}; color: {ONB}; font-weight: 600' if on else f'background: {HIGH}; color: {SOFT}'
    return f'<button type="button" aria-pressed="{"true" if on else "false"}" style="{st}; border: 0; border-radius: 999px; padding: 6px 10px; font-family: inherit; font-size: 12px; min-height: 32px">{text} · {n}</button>'
pdp = panel(
    h2('Despliegue inicial')
    + f'<div style="font-size: 12px; color: {SOFT}; line-height: 1.4">Elige una ficha y toca un hex resaltado de su territorio. Las reglas de colocación son las del reglamento.</div>'
    + f'<div style="display: flex; gap: 6px; flex-wrap: wrap">{tab("Alemania", 9, True)}{tab("Rumanía", 2)}{tab("Finlandia", 1)}</div>'
    + f'<div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px">{tray("tierra", 6, True)}{tray("aerea", 2)}{tray("naval", 1)}</div>'
    + f'<div style="margin-top: auto; display: flex; flex-direction: column; gap: 6px"><span style="font-size: 11px; color: {MUTED}; text-align: center">Quedan 12 fichas por colocar</span>'
    f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px">'
    + btn('Deshacer', 'secondary', h=44, extra='; font-size: 14px; border-radius: 10px')
    + btn('Terminar', 'primary', h=44, extra='; font-size: 14px; border-radius: 10px', disabled=True) + '</div></div>',
    'Despliegue')
write('Despliegue.dc.html', 'Despliegue inicial', 844, 390,
      b_root(b_header('Turno 1 / 6', 'Junio 1941', who='despliegue', ph=['Despliegue'], cur=0), 504, dm + zoom_ctrl(), pdp))

# ---------------- Turno de la IA (#25) ----------------
arrows = ''.join(f'<path d="M{a} {b} L{c} {d}" stroke="#8a3219" stroke-width="2.5" stroke-dasharray="5 4" fill="none" opacity="0.8"></path>'
                 for a, b, c, d in [(320, 121, 292, 121), (320, 187, 292, 187)])
ti_map = mapsvg(504, 346, cities() + axis_units() + soviet_units() + arrows, 'hexia', label='Mapa en solo lectura mientras juega la IA')
def log(text, t):
    return (f'<div style="display: flex; gap: 8px; font-size: 12px; line-height: 1.35"><span style="color: {MUTED}; width: 70px; flex-shrink: 0">{t}</span><span>{text}</span></div>')
progress = (f'<div style="display: flex; flex-direction: column; gap: 6px"><div style="display: flex; justify-content: space-between; font-size: 13px">'
            f'<span style="display: flex; align-items: center; gap: 8px">{spinner(16)}Moviendo fichas</span><span style="color: {MUTED}">4 de 11</span></div>'
            f'<span style="height: 4px; background: {HIGH}; border-radius: 2px; display: block"><span style="display: block; height: 4px; width: 36%; background: {BRASS}; border-radius: 2px"></span></span></div>')
pti = panel(
    h2('Turno de la URSS') + progress
    + label('Jugadas') + '<div style="display: flex; flex-direction: column; gap: 6px">'
    + log('Refuerzos: 3 fichas en Moscú', 'Refuerzos') + log('Avanza hacia Brest con 2 fichas', 'Movimiento') + log('Retira la aérea de Minsk', 'Movimiento') + '</div>'
    + f'<div style="margin-top: auto; display: flex; flex-direction: column; gap: 8px"><span style="font-size: 11px; color: {MUTED}">Puedes mover el mapa y consultar fichas; las órdenes vuelven en tu turno.</span>'
    + btn('Ir al final del turno', 'secondary', h=44, extra='; font-size: 14px; border-radius: 10px') + '</div>',
    'Turno de la IA')
write('TurnoIA.dc.html', 'Turno de la IA', 844, 390,
      b_root(b_header(side='urss', who='juega la IA', cur=1, who_extra=spinner(14)), 504, ti_map + zoom_ctrl(), pti))

# ---------------- Turno del rival online (#41) ----------------
tr_map = mapsvg(504, 346, cities() + axis_units() + soviet_units(), 'hexrv', label='Mapa en solo lectura durante el turno del rival')
ptr = panel(
    h2('Turno de marta_g')
    + f'<div style="background: {HIGH}; border-radius: 10px; padding: 10px 12px; display: flex; flex-direction: column; gap: 4px">'
    f'<span style="display: flex; align-items: center; gap: 8px; font-size: 13px">{icon("clock", WARN, 18)}<b style="color: {WARN}">Quedan 18 h</b></span>'
    f'<span style="font-size: 12px; color: {SOFT}">Tiene hasta mañana a las 21:40. Si no juega, pierde el turno.</span></div>'
    + f'<div style="display: flex; align-items: center; gap: 8px; font-size: 12px; color: {SOFT}">{icon("bell", SOFT, 18)}Te avisaremos cuando te toque.</div>'
    + label('Tu último turno') + '<div style="display: flex; flex-direction: column; gap: 6px">'
    + log('Tomaste Brest-Litovsk', 'Combate') + log('3 refuerzos en Berlín', 'Refuerzos') + '</div>'
    + f'<div style="margin-top: auto">' + btn('Volver a partidas online', 'secondary', href='MisPartidas.dc.html', h=44, extra='; font-size: 14px; border-radius: 10px') + '</div>',
    'Turno del rival')
write('TurnoRival.dc.html', 'Turno del rival', 844, 390,
      b_root(b_header('Turno 7 / 18', 'Primavera 1942', side='urss', who='marta_g', cur=1,
                      who_extra=icon('clock', SOFT, 14)), 504, tr_map + zoom_ctrl(), ptr))

# ---------------- Resumen de cambio de turno (#14/#16) ----------------
def ev(icon_html, title, sub):
    return (f'<div style="display: flex; gap: 12px; align-items: flex-start; padding: 10px 0; border-bottom: 1px solid {OUTV}">'
            f'<span style="width: 32px; height: 32px; border-radius: 8px; background: {HIGH}; display: inline-flex; align-items: center; justify-content: center; flex-shrink: 0">{icon_html}</span>'
            f'<span style="display: flex; flex-direction: column; gap: 2px"><span style="font-size: 14px; font-weight: 600">{title}</span><span style="font-size: 12px; color: {SOFT}">{sub}</span></span></div>')
dlg = (f'<div style="position: absolute; inset: 0; background: rgba(13,17,22,0.72); display: flex; align-items: center; justify-content: center">'
       f'<div role="dialog" aria-label="Resumen del cambio de turno" style="width: 520px; background: {SURF}; border: 1px solid {OUTV}; border-radius: 16px; padding: 18px 20px; display: flex; flex-direction: column; gap: 4px">'
       f'<div style="display: flex; justify-content: space-between; align-items: baseline">{h2("Turno 8 · Verano 1942", 24)}<span style="font-size: 12px; color: {MUTED}">3 novedades</span></div>'
       + ev(side_dot('occ', 14), 'Estados Unidos entra en guerra', 'Se une a los Occidentales.')
       + ev(icon('flag', SOFT, 18), 'Grecia se rinde', 'Sus territorios pasan a control del Eje.')
       + ev(side_dot('urss', 14), 'Kiev, liberada', 'La URSS recupera el control de la ciudad.')
       + f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; margin-top: 12px">'
       + btn('Ver en el mapa', 'secondary', h=44, extra='; font-size: 14px; border-radius: 10px')
       + btn('Continuar', 'primary', href='Tablero.dc.html', h=44, extra='; font-size: 14px; border-radius: 10px') + '</div></div></div>')
rm = mapsvg(624, 346, cities() + axis_units() + soviet_units(), 'hexrs', label='Mapa al fondo')
pr = panel(h2('Refuerzos'), 'Panel')
write('ResumenTurno.dc.html', 'Resumen de turno', 844, 390,
      b_root(b_header('Turno 8 / 18', 'Verano 1942', cur=0), 624, rm, pr, overlay=dlg))

# ---------------- Carga de partida ----------------
cl = (f'<div style="width: 844px; height: 390px; box-sizing: border-box; background: {BG}; color: {TXT}; font-family: Inter, system-ui, sans-serif; '
      f'display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 18px; overflow: hidden">'
      f'<svg width="56" height="64" viewBox="-60 -69 120 138" aria-hidden="true"><path d="M0 -64 L55.4 -32 L55.4 32 L0 64 L-55.4 32 L-55.4 -32 Z" fill="{PCONT}" stroke="{BRASS}" stroke-width="6"></path></svg>'
      f'<div style="display: flex; flex-direction: column; align-items: center; gap: 4px"><span style="{COND}; font-weight: 600; font-size: 28px">Barbarroja 1941</span>'
      f'<span style="font-size: 13px; color: {MUTED}">Turno 3 de 6 · contra la IA</span></div>'
      f'<div style="width: 360px; display: flex; flex-direction: column; gap: 8px"><span style="height: 4px; background: {HIGH}; border-radius: 2px; display: block">'
      f'<span style="display: block; height: 4px; width: 64%; background: {BRASS}; border-radius: 2px"></span></span>'
      f'<div style="display: flex; justify-content: space-between; font-size: 12px; color: {MUTED}"><span>Preparando el mapa…</span><span>64 %</span></div></div>'
      f'<div style="font-size: 12px; color: {SOFT}; max-width: 420px; text-align: center; line-height: 1.45">Consejo: mantén pulsada una ficha para ver su detalle sin seleccionarla.</div></div>')
write('CargaPartida.dc.html', 'Carga de partida', 844, 390, cl)
