"""Pantallas de menu en movil vertical que faltaban: ajustes, perfil, partida privada, sala, ficha de escenario y splash."""
from lib import *

def body(inner, pad='8px 20px 24px', gap=20):
    return f'  <div style="padding: {pad}; display: flex; flex-direction: column; gap: {gap}px; flex-grow: 1; min-height: 0">\n{inner}\n  </div>'

def sec(title, inner):
    return f'    <section style="display: flex; flex-direction: column; gap: 8px">{label(title)}{inner}</section>'

# ---------------- Ajustes (#23) ----------------
aj = body('\n'.join([
    sec('Sonido', group([
        row_switch('Efectos de sonido', True, ic='volume'),
        row_slider('Volumen', 70, '70 %'),
        row_switch('Música', False),
        row_switch('Vibración', True, sub='Al confirmar acciones y al tirar los dados'),
    ])),
    sec('Animaciones', segmented(['Completas', 'Rápidas', 'Ninguna'], 0, aria='Animaciones')
        + f'<div style="font-size: 12px; color: {MUTED}">Ninguna también respeta «Reducir movimiento» del sistema.</div>'),
    sec('Idioma', group([row_nav('Idioma', 'Español', ic='globe')])),
    sec('Accesibilidad', group([
        row_slider('Tamaño del texto', 40, '115 %', lo='A', hi='A', ic='text'),
        row_switch('Tramas de bando en el mapa', True, sub='Añade rayado al tinte de cada bando: no depende solo del color', ic='eye'),
    ])),
    sec('Cuenta y app', group([row_nav('Perfil', 'Invitado', href='Perfil.dc.html', ic='user'), row_nav('Créditos y licencias', 'v0.1.0', ic='info')])),
]), gap=18)
write('Ajustes.dc.html', 'Ajustes', 390, 844, m_root(m_header('Ajustes', 'Main.dc.html') + '\n' + aj))

# ---------------- Perfil (#39) ----------------
avatar = (f'<div style="display: flex; align-items: center; gap: 14px">'
          f'<span aria-hidden="true" style="width: 64px; height: 64px; border-radius: 32px; background: {PCONT}; color: {ONPCONT}; display: inline-flex; align-items: center; justify-content: center; {COND}; font-weight: 700; font-size: 30px">C</span>'
          f'<div style="display: flex; flex-direction: column; gap: 4px; flex-grow: 1"><span style="font-size: 12px; color: {MUTED}">Nombre visible</span>'
          f'<span style="display: flex; align-items: center; gap: 8px; {COND}; font-weight: 600; font-size: 24px">Comandante 4821</span></div>'
          f'<button type="button" aria-label="Cambiar nombre" style="width: 44px; height: 44px; background: {HIGH}; border: 1px solid {OUTV}; border-radius: 10px; display: inline-flex; align-items: center; justify-content: center">{icon("edit", TXT, 20)}</button></div>')
guest = (f'<div style="background: {PCONT}; border: 1px solid #6b5420; border-radius: 12px; padding: 14px; display: flex; flex-direction: column; gap: 12px">'
         f'<div style="display: flex; flex-direction: column; gap: 4px"><span style="font-weight: 600; font-size: 15px; color: {ONPCONT}">Cuenta de invitado</span>'
         f'<span style="font-size: 13px; line-height: 1.45">Tus partidas online están ligadas a este dispositivo. Vincula una cuenta para no perderlas si cambias de móvil.</span></div>'
         + btn('Continuar con Google', 'secondary', h=48, extra='; font-weight: 500')
         + btn('Continuar con Apple', 'secondary', h=48, extra='; font-weight: 500')
         + f'<span style="font-size: 11px; color: {MUTED}">Botones oficiales de cada proveedor en la app; aquí solo su sitio.</span></div>')
stats = (f'<div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px">'
         + stat('Partidas', '23') + stat('Victorias', '11') + stat('Abandonos', '0') + '</div>')
def side_bar(side, n, v, pct):
    f = SIDE[side][0]
    return (f'<div style="display: flex; flex-direction: column; gap: 4px"><div style="display: flex; justify-content: space-between; font-size: 13px">'
            f'<span style="display: flex; align-items: center; gap: 8px">{side_dot(side)}{SIDE_NAME[side]}</span><span style="color: {SOFT}">{n} partidas · {v} victorias</span></div>'
            f'<span style="height: 6px; border-radius: 3px; background: {HIGH}; display: block"><span style="display: block; height: 6px; width: {pct}%; border-radius: 3px; background: {f}; outline: 1.5px solid {SOFT if side == "eje" else f}"></span></span></div>')
by_side = '<div style="display: flex; flex-direction: column; gap: 10px">' + side_bar('eje', 10, 5, 50) + side_bar('occ', 7, 4, 57) + side_bar('urss', 6, 2, 33) + '</div>'
danger = (f'<div style="display: flex; flex-direction: column; gap: 6px">' + btn('Borrar cuenta', 'danger', h=48, ic='trash')
          + f'<span style="font-size: 12px; color: {MUTED}; line-height: 1.4">Borra tu perfil, tus estadísticas y tus partidas online. No se puede deshacer.</span></div>')
pf = body('\n'.join([avatar, guest, sec('Estadísticas', stats), sec('Por bando · % de victorias', by_side), danger]), gap=18)
write('Perfil.dc.html', 'Perfil', 390, 844, m_root(m_header('Perfil', 'Ajustes.dc.html') + '\n' + pf))

# ---------------- Crear partida privada (#42) ----------------
def card_opt(title, sub, on=False):
    st = f'background: {HIGH}; border: 2px solid {BRASS}' if on else f'background: {SURF}; border: 2px solid {OUTV}'
    return (f'<button type="button" aria-pressed="{"true" if on else "false"}" style="text-align: left; {st}; color: {TXT}; border-radius: 12px; padding: 10px 12px; font-family: inherit; display: flex; flex-direction: column; gap: 4px; min-height: 76px">'
            f'<span style="font-weight: 600; font-size: 15px">{title}</span><span style="font-size: 12px; color: {SOFT}; line-height: 1.35">{sub}</span></button>')
players = ('<div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px">'
           + card_opt('2', '1 contra 1. La IA lleva el tercer bando') + card_opt('3', 'Un bando cada uno. La IA cubre huecos', True)
           + card_opt('4', 'Occidentales repartidos. Solo personas') + '</div>')
def side_pick(sel):
    out = []
    for s in ['eje', 'occ', 'urss']:
        on = s == sel
        st = f'background: {HIGH}; border: 2px solid {BRASS}' if on else f'background: {SURF}; border: 1px solid {OUTV}'
        out.append(f'<button type="button" aria-pressed="{"true" if on else "false"}" style="min-height: 48px; display: flex; align-items: center; justify-content: center; gap: 8px; {st}; color: {TXT}; border-radius: 10px; font-family: inherit; font-size: 14px">{side_dot(s)}{SIDE_NAME[s]}</button>')
    return '<div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px">' + ''.join(out) + '</div>'
cp = body('\n'.join([
    sec('Jugadores', players),
    sec('Partida', group([row_nav('Escenario', 'Campaña completa')])),
    sec('Reglamento', segmented(['Clásico', 'Avanzado'], 1, aria='Reglamento')),
    sec('Plazo por turno', segmented(['10 min', '24 h', '48 h'], 1, aria='Plazo por turno')),
    sec('Tu bando', side_pick('eje')),
]), gap=18)
foot = f'  <div style="padding: 12px 20px 28px; flex-shrink: 0">{btn("Crear y obtener código", "primary", href="SalaEspera.dc.html", h=56)}</div>'
write('CrearPrivada.dc.html', 'Crear partida privada', 390, 844, m_root(m_header('Partida privada', 'MisPartidas.dc.html') + '\n' + cp + '\n' + foot))

# ---------------- Sala de espera (#42) ----------------
code = (f'<div style="background: {SURF}; border: 1px solid {OUTV}; border-radius: 14px; padding: 16px; display: flex; flex-direction: column; gap: 12px; align-items: center">'
        f'<span style="font-size: 12px; color: {MUTED}">Código de la partida</span>'
        f'<span style="{COND}; font-weight: 700; font-size: 48px; letter-spacing: 0.12em; line-height: 1">K7Q-29D</span>'
        f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; width: 100%">'
        + btn('Copiar', 'secondary', h=44, ic='copy') + btn('Compartir', 'secondary', h=44, ic='share') + '</div>'
        f'<span style="font-size: 12px; color: {MUTED}; text-align: center">Quien lo introduzca en «Unirse con código» ocupa un hueco libre.</span></div>')
def seat(side, name, state, kind):
    st = {'ok': f'<span style="display: flex; align-items: center; gap: 6px; font-size: 13px; color: {SOFT}">{icon("check", BRASS, 18)}{state}</span>',
          'wait': f'<span style="display: flex; align-items: center; gap: 6px; font-size: 13px; color: {MUTED}">{spinner(16)}{state}</span>'}[kind]
    act = btn('Rellenar con IA', 'secondary', h=40, extra='; font-size: 13px; padding: 0 12px; border-radius: 10px') if kind == 'wait' else ''
    return (f'<div style="__SEP__display: flex; align-items: center; gap: 12px; min-height: 60px; padding: 8px 14px; box-sizing: border-box">{side_dot(side, 14)}'
            f'<span style="display: flex; flex-direction: column; gap: 2px; flex-grow: 1"><span style="font-size: 12px; color: {MUTED}">{SIDE_NAME[side]}</span>'
            f'<span style="font-size: 15px; font-weight: 600">{name}</span>{st}</span>{act}</div>')
seats = group([seat('eje', 'Tú', 'Anfitrión', 'ok'), seat('occ', 'marta_g', 'Se ha unido', 'ok'), seat('urss', 'Hueco libre', 'Esperando jugador', 'wait')])
info = f'<div style="display: flex; gap: 6px; flex-wrap: wrap">{chip("Campaña completa")}{chip("Avanzado")}{chip("Plazo 24 h")}{chip("3 jugadores")}</div>'
se = body('\n'.join([code, sec('Bandos · 2 de 3', seats), info]), gap=18)
foot = (f'  <div style="padding: 12px 20px 28px; flex-shrink: 0; display: flex; flex-direction: column; gap: 8px">'
        f'<span style="font-size: 12px; color: {MUTED}; text-align: center">Falta 1 jugador. Espera o rellena el hueco con la IA.</span>'
        + btn('Empezar partida', 'primary', h=56, disabled=True) + btn('Cancelar partida', 'ghost', h=48) + '</div>')
write('SalaEspera.dc.html', 'Sala de espera', 390, 844, m_root(m_header('Sala de espera', 'MisPartidas.dc.html') + '\n' + se + '\n' + foot))

# ---------------- Ficha de escenario (#28/#29) ----------------
prev = (f'<img src="/_blob/4200a6dc6449bf65628af769d8ff6403" alt="Vista previa del escenario Barbarroja 1941" '
        f'style="width: 350px; height: 162px; object-fit: cover; display: block; border-radius: 12px; border: 1px solid {OUTV}">')
meta = f'<div style="display: flex; gap: 6px; flex-wrap: wrap">{chip("6 turnos")}{chip("Verano 1941 – verano 1942")}{chip("~330 hexes")}</div>'
ctx = (f'<p style="margin: 0; font-size: 14px; line-height: 1.5; color: {SOFT}">Junio de 1941. Alemania y sus aliados atacan la Unión Soviética '
       f'a lo largo de toda la frontera, del Báltico al mar Negro.</p>')
def side_row(side, nations, role, on):
    st = f'background: {HIGH}; border: 2px solid {BRASS}' if on else f'background: {SURF}; border: 1px solid {OUTV}'
    return (f'<button type="button" aria-pressed="{"true" if on else "false"}" style="text-align: left; {st}; color: {TXT}; border-radius: 12px; padding: 10px 14px; font-family: inherit; display: flex; align-items: center; gap: 12px; min-height: 60px">'
            f'{side_dot(side, 16)}<span style="display: flex; flex-direction: column; gap: 2px; flex-grow: 1"><span style="font-weight: 600; font-size: 15px">{SIDE_NAME[side]} · {role}</span>'
            f'<span style="font-size: 12px; color: {MUTED}; letter-spacing: 0.04em">{nations}</span></span></button>')
sides = ('<div style="display: flex; flex-direction: column; gap: 8px">' + side_row('eje', 'DEU · ITA · FIN · HUN · ROU', 'ataca', True)
         + side_row('urss', 'SUN', 'defiende', False) + '</div>')
# Como en la app: la meta a la vista y las ciudades plegadas (15 en data/setup/barbarroja-1941.json).
obj = (f'<div style="display: flex; flex-direction: column; gap: 6px"><span style="font-size: 14px; font-weight: 600">Al acabar el último turno (10):</span>'
       f'<span style="display: flex; gap: 8px; font-size: 14px; line-height: 1.45; color: {MUTED}"><span aria-hidden="true">•</span>Vence la coalición que controle al menos 8 de las 15 ciudades objetivo.</span>'
       f'<button type="button" aria-expanded="false" style="min-height: 44px; padding: 0; background: transparent; border: 0; color: {TXT}; font-family: inherit; font-size: 14px; font-weight: 600; display: flex; align-items: center; justify-content: space-between">Ver ciudades'
       f'<span style="display: inline-flex; transform: rotate(90deg)">{icon("chev", MUTED, 20)}</span></button></div>')
fe = body('\n'.join([prev, meta, ctx, sec('Elige bando', sides), sec('Cómo se gana', obj)]), pad='4px 20px 16px', gap=16)
foot = (f'  <div style="padding: 12px 20px 28px; flex-shrink: 0; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px">'
        + btn('Reglamento', 'secondary', href='Tutorial.dc.html', h=56) + btn('Empezar', 'primary', href='Despliegue.dc.html', h=56) + '</div>')
write('FichaEscenario.dc.html', 'Ficha de escenario', 390, 844, m_root(m_header('Barbarroja 1941', 'NuevaPartida.dc.html') + '\n' + fe + '\n' + foot))

# ---------------- Splash ----------------
logo = (f'<svg width="120" height="138" viewBox="-60 -69 120 138" aria-hidden="true">'
        f'<path d="M0 -64 L55.4 -32 L55.4 32 L0 64 L-55.4 32 L-55.4 -32 Z" fill="none" stroke="{BRASS}" stroke-width="5"></path>'
        f'<path d="M0 -50 L43.3 -25 L43.3 25 L0 50 L-43.3 25 L-43.3 -25 Z" fill="{PCONT}"></path>'
        f'<text x="0" y="14" text-anchor="middle" font-family="Barlow Condensed, Arial Narrow, sans-serif" font-weight="700" font-size="40" fill="{ONPCONT}" letter-spacing="1">WWII</text></svg>')
sp = f'  <div style="flex-grow: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 20px">{logo}</div>'
write('Splash.dc.html', 'Splash', 390, 844, m_root(sp))
