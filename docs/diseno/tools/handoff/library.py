"""Biblioteca de componentes: laminas con cada componente y sus estados."""
from lib import *

def grid(cols, items, gap=24):
    return f'<div style="display: grid; grid-template-columns: repeat({cols}, minmax(0, 1fr)); gap: {gap}px; align-items: start">' + ''.join(items) + '</div>'

def rowlab(t):
    return f'<div style="font-size: 13px; font-weight: 600; color: {SOFT}; align-self: center">{t}</div>'

# ---------------- Botones ----------------
STATES = ['Normal', 'Pulsado', 'Foco', 'Deshabilitado', 'Cargando']
def bvar(kind, state, text):
    base = {'primary': (BRASS, ONB, '0', '#c08d2f'), 'secondary': (HIGH, TXT, f'1px solid {OUTV}', '#2f3845'),
            'ghost': ('transparent', TXT, '0', '#1f262f'), 'danger': ('transparent', ERR, '1px solid #8c4a47', '#2a1a1a')}[kind]
    bg, fg, border, pressed = base
    st = f'background: {bg}; color: {fg}; border: {border}'
    if state == 'Pulsado':
        st = f'background: {pressed}; color: {fg}; border: {border}'
    if state == 'Foco':
        st += f'; outline: 2px solid {WARN}; outline-offset: 2px'
    if state == 'Deshabilitado':
        st += '; opacity: 0.38'
    inner = text
    if state == 'Cargando':
        inner = spinner(18, fg) + f'<span style="position: absolute; width: 1px; height: 1px; overflow: hidden">{text}</span>'
    return (f'<button type="button" style="min-height: 52px; width: 100%; display: flex; align-items: center; justify-content: center; gap: 8px; {st}; '
            f'border-radius: 12px; font-family: inherit; font-weight: 600; font-size: 15px; position: relative">{inner}</button>')
def ibtn(state):
    st = f'background: rgba(18,22,28,0.85); border: 1px solid {OUTV}'
    if state == 'Pulsado': st = f'background: {HIGH}; border: 1px solid {OUTL}'
    if state == 'Foco': st += f'; outline: 2px solid {WARN}; outline-offset: 2px'
    if state == 'Deshabilitado': st += '; opacity: 0.38'
    return f'<button type="button" aria-label="Acercar" style="width: 44px; height: 44px; {st}; border-radius: 10px; display: inline-flex; align-items: center; justify-content: center">{icon("zoom_in", TXT, 20)}</button>'
rows = [rowlab('')] + [f'<div style="font-size: 12px; color: {MUTED}; text-align: center">{s}</div>' for s in STATES]
for kind, name, text in [('primary', 'Primario', 'Empezar'), ('secondary', 'Secundario', 'Deshacer'), ('ghost', 'Terciario', 'Cancelar'), ('danger', 'Peligro', 'Rendirse')]:
    rows += [rowlab(name)] + [bvar(kind, s, text) for s in STATES]
rows += [rowlab('Icono')] + [f'<div style="display: flex; justify-content: center">{ibtn(s)}</div>' for s in STATES]
bt = (f'<div style="display: grid; grid-template-columns: 120px repeat(5, minmax(0, 1fr)); gap: 16px 20px; align-items: center">' + ''.join(rows) + '</div>')
spec = grid(3, [
    spec_block('Tamaños', f'<div style="font-size: 13px; line-height: 1.6; color: {SOFT}">56 dp: acción de pie de pantalla<br>52 dp: acciones de menú<br>44 dp: paneles del tablero y diálogos (mínimo táctil)</div>'),
    spec_block('Forma y texto', f'<div style="font-size: 13px; line-height: 1.6; color: {SOFT}">Radio 12 dp (10 dp en 44). Inter 600, 15 sp (14 en 44). Icono opcional de 20 dp a la izquierda, separado 8 dp.</div>'),
    spec_block('Reglas', f'<div style="font-size: 13px; line-height: 1.6; color: {SOFT}">Un solo primario por pantalla o panel, abajo y a la derecha. Peligro solo para acciones destructivas, y siempre con confirmación.</div>'),
])
write('Botones.dc.html', 'Botones', 1200, 760, sheet_root(1200, 760, 'Botones',
      'Todos los botones con sus estados. Pulsado oscurece el fondo; el foco (teclado, mando o lector de pantalla) es un contorno de 2 dp en «warning» separado 2 dp; deshabilitado baja la opacidad al 38 %; cargando sustituye el texto por el indicador y mantiene el ancho.',
      bt + spec))

# ---------------- Controles ----------------
def field(state):
    lab = f'<label style="font-size: 12px; color: {ERR if state == "error" else MUTED}">Unirse con código</label>'
    border = {'vacio': OUTV, 'foco': BRASS, 'relleno': OUTV, 'error': ERR, 'deshabilitado': OUTV}[state]
    bw = '2px' if state in ('foco', 'error') else '1px'
    val = {'vacio': f'<span style="color: {MUTED}">p. ej. K7Q-29D</span>', 'foco': f'K7Q-2<span style="display: inline-block; width: 1.5px; height: 18px; background: {BRASS}; vertical-align: middle"></span>',
           'relleno': 'K7Q-29D', 'error': 'K7Q-29X', 'deshabilitado': f'<span style="color: {MUTED}">p. ej. K7Q-29D</span>'}[state]
    help_ = {'error': f'<span style="font-size: 12px; color: {ERR}; display: flex; align-items: center; gap: 6px">{icon("warn", ERR, 14)}No hay ninguna partida con ese código</span>',
             'foco': f'<span style="font-size: 12px; color: {MUTED}">7 caracteres, sin distinguir mayúsculas</span>'}.get(state, '')
    op = '; opacity: 0.38' if state == 'deshabilitado' else ''
    return (f'<div style="display: flex; flex-direction: column; gap: 6px{op}">{lab}<div style="min-height: 48px; box-sizing: border-box; background: {SURF}; border: {bw} solid {border}; '
            f'border-radius: 10px; padding: 0 12px; display: flex; align-items: center; font-size: 15px; letter-spacing: 0.08em">{val}</div>{help_}</div>')
fields = grid(5, [cell(s.capitalize(), field(s), align='stretch') for s in ['vacio', 'foco', 'relleno', 'error', 'deshabilitado']], 20)
switches = f'<div style="display: flex; gap: 28px; align-items: flex-start">' + cell('Activado', switch(True)) + cell('Desactivado', switch(False)) + cell('Deshabilitado', switch(True, True)) + '</div>'
sliders = f'<div style="display: flex; flex-direction: column; gap: 8px; width: 320px">{slider(70)}<span style="font-size: 12px; color: {MUTED}">Pista de 4 dp, mando de 20 dp con halo de 4 dp; área táctil de 44 dp de alto</span></div>'
segs = f'<div style="display: flex; flex-direction: column; gap: 10px; width: 360px">{segmented(["10 min", "24 h", "48 h"], 1, aria="Plazo")}{segmented(["Clásico", "Avanzado"], 0, aria="Reglamento")}</div>'
def pick(side, on):
    st = f'background: {HIGH}; border: 2px solid {BRASS}' if on else f'background: {SURF}; border: 1px solid {OUTV}'
    return f'<button type="button" style="min-height: 48px; padding: 0 16px; display: flex; align-items: center; gap: 8px; {st}; color: {TXT}; border-radius: 10px; font-family: inherit; font-size: 14px">{side_dot(side)}{SIDE_NAME[side]}</button>'
picks = f'<div style="display: flex; gap: 8px; flex-wrap: wrap">{pick("eje", True)}{pick("occ", False)}{pick("urss", False)}{pick("neutral", False)}</div>'
rowsx = f'<div style="width: 360px">' + group([row_nav('Escenario', 'Campaña completa'), row_switch('Música', False), row_nav('Perfil', 'Invitado', ic='user'), row_nav('Borrar cuenta', ic='trash', color=ERR)]) + '</div>'
def deadline(text, kind):
    c = {'ok': (HIGH, SOFT), 'warn': ('#3a2f17', WARN), 'err': (ERRC, ERR)}[kind]
    return f'<span style="display: inline-flex; align-items: center; gap: 6px; background: {c[0]}; color: {c[1]}; padding: 4px 8px; border-radius: 6px; font-size: 12px; font-weight: 600">{icon("clock", c[1], 14)}{text}</span>'
chips = (f'<div style="display: flex; flex-direction: column; gap: 10px">'
         f'<div style="display: flex; gap: 8px; flex-wrap: wrap">{chip("Tú", "eje")}{chip("marta_g", "urss")}{chip("IA", "occ")}{chip("Avanzado")}</div>'
         f'<div style="display: flex; gap: 8px; flex-wrap: wrap">{deadline("Quedan 3 h 12 min", "ok")}{deadline("Quedan 6 min", "warn")}{deadline("Turno perdido", "err")}</div>'
         f'<div style="display: flex; gap: 8px; flex-wrap: wrap; align-items: center"><span style="background: {BRASS}; color: {ONB}; font-size: 12px; font-weight: 600; padding: 3px 8px; border-radius: 999px">2 te toca</span>'
         f'<span style="background: {BRASS}; color: {ONB}; font-size: 11px; font-weight: 700; width: 20px; height: 20px; border-radius: 10px; display: inline-flex; align-items: center; justify-content: center">3</span></div></div>')
ctl = (spec_block('Campo de texto · estados', fields)
       + grid(3, [spec_block('Interruptor', switches), spec_block('Deslizador', sliders), spec_block('Segmentado', segs)])
       + grid(3, [spec_block('Selector de bando', picks, 'Forma + color + nombre: nunca solo color.'), spec_block('Filas de lista', rowsx, 'Mínimo 52 dp. Navegación con chevrón; peligro en «error».'),
                  spec_block('Chips, plazos e insignias', chips, 'Plazo: normal, menos de 1 h en «warning» y vencido en «error», siempre con icono y texto.')]))
write('Controles.dc.html', 'Controles', 1200, 1000, sheet_root(1200, 1000, 'Controles',
      'Entradas y selección. Todos tienen 44 dp de área táctil como mínimo, etiqueta visible y estado de foco. Los errores llevan icono y texto, no solo color.', ctl))

# ---------------- Contenedores ----------------
def game_card(title, deadline_html, chips_html, meta, border=OUTV, op=''):
    return (f'<div style="width: 350px; box-sizing: border-box; background: {SURF}; border: 1px solid {border}; border-radius: 12px; padding: 14px; display: flex; flex-direction: column; gap: 10px{op}">'
            f'<div style="display: flex; justify-content: space-between; align-items: baseline"><span style="{COND}; font-weight: 600; font-size: 20px">{title}</span>{deadline_html}</div>'
            f'<div style="display: flex; gap: 6px; flex-wrap: wrap">{chips_html}</div><div style="font-size: 12px; color: {MUTED}">{meta}</div></div>')
cards = (f'<div style="display: flex; gap: 20px; flex-wrap: wrap">'
         + cell('Te toca: borde latón', game_card('Campaña 1939', deadline('Quedan 3 h', 'warn'), chip('Tú', 'eje') + chip('marta_g', 'urss') + chip('IA', 'occ'), 'Turno 7 de 18 · plazo 24 h', BRASS))
         + cell('Esperando al rival', game_card('Norte de África', f'<span style="font-size: 12px; color: {MUTED}">Juega rival</span>', chip('Tú', 'occ') + chip('pablo_r', 'eje'), 'Turno 3 de 6 · plazo 48 h'))
         + cell('Terminada', game_card('Francia 1940', f'<span style="font-size: 12px; color: {SOFT}">Victoria</span>', chip('Tú', 'eje') + chip('lu_88', 'occ'), 'Hace 3 días', op='; opacity: 0.7'))
         + '</div>')
def dialog(title, body, actions, w=340):
    return (f'<div role="dialog" aria-label="{title}" style="width: {w}px; box-sizing: border-box; background: {SURF}; border: 1px solid {OUTV}; border-radius: 16px; padding: 20px; display: flex; flex-direction: column; gap: 12px">'
            f'{h2(title, 22)}<p style="margin: 0; font-size: 14px; line-height: 1.5; color: {SOFT}">{body}</p>'
            f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; margin-top: 4px">{actions}</div></div>')
sm = '; font-size: 14px; border-radius: 10px'
dialogs = (f'<div style="display: flex; gap: 20px; flex-wrap: wrap">'
           + cell('Confirmación destructiva', dialog('¿Rendirte?', 'La partida termina y cuenta como derrota. No se puede deshacer.', btn('Seguir jugando', 'secondary', h=44, extra=sm) + btn('Rendirse', 'danger', h=44, extra=sm)))
           + cell('Salir con cambios', dialog('¿Salir de la partida?', 'Se guardará al final de este turno. En hotseat, el siguiente jugador seguirá desde aquí.', btn('Quedarme', 'secondary', h=44, extra=sm) + btn('Salir', 'primary', h=44, extra=sm)))
           + cell('Aviso con una sola acción', dialog('Partida llena', 'Todos los huecos de esta partida están ocupados. Pide otro código a quien la creó.', '<span></span>' + btn('Entendido', 'primary', h=44, extra=sm)))
           + '</div>')
sheet_ = (f'<div style="width: 390px; height: 300px; background: {BG}; border: 1px solid {OUTV}; border-radius: 12px; position: relative; overflow: hidden">'
          f'<div style="position: absolute; left: 0; right: 0; bottom: 0; height: 220px; background: {SURF}; border-top: 1px solid {OUTV}; border-radius: 16px 16px 0 0; padding: 8px 16px 16px; box-sizing: border-box; display: flex; flex-direction: column; gap: 10px">'
          f'<span style="width: 40px; height: 4px; border-radius: 2px; background: {OUTL}; align-self: center"></span>{h2("Ficha seleccionada", 20)}'
          f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px">{stat("Movimiento", "3", "/ 5")}{stat("Combate", "5")}</div>'
          f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px">{btn("Deshacer", "secondary", h=44, extra=sm)}{btn("Mover", "primary", h=44, extra=sm)}</div></div></div>')
snack = (f'<div style="width: 360px; background: #e8e4d8; color: {ONB}; border-radius: 10px; padding: 0 8px 0 14px; min-height: 48px; display: flex; align-items: center; justify-content: space-between; font-size: 14px">'
         f'Partida guardada<button type="button" style="background: transparent; border: 0; color: #7a5a12; font-family: inherit; font-weight: 600; font-size: 14px; min-height: 44px; padding: 0 10px">Deshacer</button></div>')
offline = (f'<div style="width: 360px; background: {ERRC}; color: {ERR}; border: 1px solid #8c4a47; border-radius: 10px; padding: 10px 12px; display: flex; align-items: center; gap: 10px; font-size: 13px">'
           f'{icon("wifi_off", ERR, 20)}<span style="flex-grow: 1">Sin conexión. Las partidas online se actualizarán al volver.</span></div>')
tip = (f'<div style="position: relative; width: 260px; background: rgba(18,22,28,0.92); border: 1px solid {OUTV}; border-radius: 8px; padding: 8px 10px; font-size: 12px; line-height: 1.4">'
       f'Entrar en zona de control enemiga obliga a detenerse.</div>')
cont = (spec_block('Tarjeta de partida', cards)
        + spec_block('Diálogos', dialogs, 'Fondo con velo #0d1116 al 72 %. Ancho 340 dp en móvil, hasta 520 dp en horizontal. El botón de la acción va a la derecha; la destructiva usa el estilo peligro.')
        + grid(2, [spec_block('Hoja inferior (tablero vertical)', sheet_, 'Asa de 40 × 4 dp; arrastrar arriba la expande. Radio superior 16 dp.'),
                   spec_block('Avisos breves y banners', f'<div style="display: flex; flex-direction: column; gap: 14px">{snack}{offline}{tip}</div>',
                              'Snackbar: 4 s, encima de la barra inferior, con una acción como mucho. Banner de error: fijo hasta que cambia el estado. Ayuda del mapa: flotante, 85–92 % de opacidad.')]))
write('Contenedores.dc.html', 'Contenedores', 1200, 1180, sheet_root(1200, 1180, 'Contenedores y diálogos',
      'Tarjetas, diálogos, hoja inferior, avisos breves y banners. Sin sombras: la profundidad la dan las capas tonales y los bordes de 1 dp.', cont))

# ---------------- Progreso y estados de carga ----------------
spins = f'<div style="display: flex; gap: 28px; align-items: center">' + cell('24 dp', spinner(24)) + cell('48 dp', spinner(48, sw=2)) + cell('En botón', btn(spinner(18, ONB), 'primary', h=44, extra='; width: 140px')) + '</div>'
def linear(pct=None):
    if pct is None:
        return f'<span style="height: 4px; background: {HIGH}; border-radius: 2px; display: block; position: relative; overflow: hidden; width: 320px"><span style="position: absolute; left: 30%; width: 35%; height: 4px; background: {BRASS}; border-radius: 2px"></span></span>'
    return f'<span style="height: 4px; background: {HIGH}; border-radius: 2px; display: block; width: 320px"><span style="display: block; height: 4px; width: {pct}%; background: {BRASS}; border-radius: 2px"></span></span>'
lins = f'<div style="display: flex; flex-direction: column; gap: 18px">' + cell('Determinado: carga de partida (64 %)', linear(64)) + cell('Indeterminado: esperando al servidor', linear()) + '</div>'
def skel(w, h, r=6):
    return f'<span style="display: block; width: {w}; height: {h}px; border-radius: {r}px; background: {HIGH}"></span>'
skcard = (f'<div style="width: 350px; background: {SURF}; border: 1px solid {OUTV}; border-radius: 12px; padding: 14px; display: flex; flex-direction: column; gap: 10px">'
          f'<div style="display: flex; justify-content: space-between">{skel("160px", 18)}{skel("70px", 14)}</div><div style="display: flex; gap: 6px">{skel("50px", 22)}{skel("70px", 22)}{skel("40px", 22)}</div>{skel("180px", 12)}</div>')
skels = f'<div style="display: flex; flex-direction: column; gap: 10px">{skcard}{skcard}</div>'
def phase_demo(cur):
    return f'<div style="background: {SURF}; border: 1px solid {OUTV}; border-radius: 8px; padding: 6px 8px; display: inline-flex">{phases(["Refuerzos", "Movimiento", "Combate"], cur)}</div>'
ph = f'<div style="display: flex; flex-direction: column; gap: 10px">{phase_demo(0)}{phase_demo(1)}{phase_demo(2)}</div>'
who = (f'<div style="display: flex; flex-direction: column; gap: 10px">'
       f'<span style="display: inline-flex; align-items: center; gap: 6px; background: {HIGH}; padding: 5px 10px; border-radius: 999px; font-size: 13px; font-weight: 600; width: max-content">{side_dot("eje", 10)}Eje · tu turno</span>'
       f'<span style="display: inline-flex; align-items: center; gap: 6px; background: {HIGH}; padding: 5px 10px; border-radius: 999px; font-size: 13px; font-weight: 600; width: max-content">{spinner(14)}{side_dot("urss", 10)}URSS · juega la IA</span>'
       f'<span style="display: inline-flex; align-items: center; gap: 6px; background: {HIGH}; padding: 5px 10px; border-radius: 999px; font-size: 13px; font-weight: 600; width: max-content">{icon("clock", SOFT, 14)}{side_dot("occ", 10)}Occidentales · marta_g</span></div>')
prob = (f'<div style="display: flex; flex-direction: column; gap: 6px; width: 320px"><div style="display: flex; justify-content: space-between; font-size: 13px"><span>Probabilidad de ganar</span><b style="{COND}; font-size: 20px">64 %</b></div>'
        f'<div role="img" aria-label="Ganar 64, empate 9, perder 27" style="display: flex; height: 12px; border-radius: 6px; overflow: hidden"><span style="width: 64%; background: {BRASS}"></span><span style="width: 9%; background: {MUTED}"></span><span style="width: 27%; background: #4d5866"></span></div>'
        f'<div style="display: flex; gap: 12px; font-size: 11px; color: {MUTED}"><span>Ganar 64 %</span><span>Empate 9 %</span><span>Perder 27 %</span></div></div>')
def die(n, state='normal'):
    st = {'normal': f'background: {TXT}; color: {ONB}', 'win': f'background: {BRASS}; color: {ONB}', 'lose': f'background: {HIGH}; color: {MUTED}; border: 1px solid {OUTV}'}[state]
    return f'<span style="width: 44px; height: 44px; {st}; border-radius: 10px; display: inline-flex; align-items: center; justify-content: center; {COND}; font-weight: 700; font-size: 26px; box-sizing: border-box">{n}</span>'
dice = f'<div style="display: flex; gap: 18px">' + cell('Tirada', die(7)) + cell('Elimina', die(8, 'win')) + cell('Sin efecto', die(3, 'lose')) + '</div>'
prog = (grid(3, [spec_block('Indicador circular', spins), spec_block('Progreso lineal', lins), spec_block('Esqueleto de carga (listas)', skels, 'Para Mis partidas y el selector de escenario mientras llegan los datos. Sin animación de brillo si las animaciones están en «Ninguna».')])
        + grid(3, [spec_block('Fases del turno (HUD)', ph, 'La fase actual en latón; las hechas con ✓.'), spec_block('De quién es el turno', who, 'Propio, IA pensando (indicador) y rival online (reloj).'),
                   spec_block('Probabilidad y dados', prob + dice, 'Barra con texto siempre. Dado d10 a 44 dp: el resultado decisivo en latón.')]))
write('Progreso.dc.html', 'Progreso y turno', 1200, 860, sheet_root(1200, 860, 'Progreso, carga y turno',
      'Indicadores de espera y de estado de la partida. Más de 1 s de espera: indicador; más de 3 s o una cantidad conocida: progreso lineal con texto.', prog))

# ---------------- Estados vacio, error y sin conexion ----------------
def state_panel(ic, color, title, text, actions):
    return (f'<div style="width: 350px; height: 380px; background: {BG}; border: 1px solid {OUTV}; border-radius: 14px; padding: 24px; box-sizing: border-box; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 14px; text-align: center">'
            f'<span style="width: 72px; height: 72px; border-radius: 36px; background: {HIGH}; display: inline-flex; align-items: center; justify-content: center">{icon(ic, color, 34, 1.8)}</span>'
            f'{h2(title, 22)}<p style="margin: 0; font-size: 14px; line-height: 1.5; color: {SOFT}">{text}</p><div style="display: flex; flex-direction: column; gap: 8px; width: 100%">{actions}</div></div>')
sts = (f'<div style="display: flex; gap: 24px; flex-wrap: wrap">'
       + cell('Vacío: Partidas online', state_panel('globe', SOFT, 'Aún no tienes partidas online', 'Busca un rival o crea una partida privada y comparte el código.', btn('Buscar rival', 'primary', h=48) + btn('Crear con código', 'secondary', h=48)))
       + cell('Error de carga', state_panel('warn', ERR, 'No se pudo cargar', 'Comprueba la conexión e inténtalo de nuevo. Tus partidas no se han perdido.', btn('Reintentar', 'primary', h=48, ic='refresh')))
       + cell('Sin conexión', state_panel('wifi_off', ERR, 'Sin conexión', 'Puedes jugar contra la IA o en hotseat. Las partidas online necesitan conexión.', btn('Jugar sin conexión', 'secondary', h=48)))
       + '</div>')
write('Estados.dc.html', 'Estados vacíos y de error', 1200, 620, sheet_root(1200, 620, 'Estados vacíos, de error y sin conexión',
      'Cada lista o pantalla que depende de datos tiene estos tres estados además del de carga. Icono, título, una frase que diga qué hacer y una acción. Se aplican a Mis partidas, Buscar rival, Unirse con código y Sala de espera.', sts))

# ---------------- Avisos (#46) ----------------
AV = [('bell', BRASS, 'Te toca', 'Campaña 1939 · turno 7. Tienes hasta mañana a las 21:40.', 'Jugar'),
      ('clock', WARN, 'Tu plazo acaba pronto', 'Norte de África · quedan 10 min para jugar tu turno.', 'Jugar'),
      ('warn', ERR, 'Has perdido el turno', 'Campaña 1939 · venció el plazo. La partida sigue sin tus órdenes.', 'Ver'),
      ('flag', ERR, 'Abandono por inactividad', 'Francia 1940 · 3 turnos perdidos seguidos: la IA ocupa tu bando.', 'Ver'),
      ('user', SOFT, 'marta_g se ha unido', 'Partida K7Q-29D · la partida está completa.', 'Abrir'),
      ('target', BRASS, 'Fin de partida', 'Campaña 1939 · victoria de los Occidentales.', 'Resultado')]
def inapp(ic, c, t, txt, act):
    return (f'<div role="status" style="width: 360px; background: {SURF}; border: 1px solid {OUTV}; border-radius: 12px; padding: 10px 8px 10px 12px; display: flex; align-items: center; gap: 10px">'
            f'<span style="width: 36px; height: 36px; border-radius: 10px; background: {HIGH}; display: inline-flex; align-items: center; justify-content: center; flex-shrink: 0">{icon(ic, c, 20)}</span>'
            f'<span style="display: flex; flex-direction: column; gap: 2px; flex-grow: 1"><span style="font-size: 14px; font-weight: 600">{t}</span><span style="font-size: 12px; color: {SOFT}; line-height: 1.35">{txt}</span></span>'
            f'<button type="button" style="background: transparent; border: 0; color: {BRASS}; font-family: inherit; font-weight: 600; font-size: 13px; min-height: 44px; padding: 0 8px">{act}</button></div>')
def push(ic, c, t, txt, act):
    return (f'<div style="width: 360px; background: #f3f1ec; color: #1b1b1b; border-radius: 18px; padding: 12px 14px; display: flex; gap: 10px; align-items: flex-start">'
            f'<svg width="22" height="25" viewBox="-60 -69 120 138" aria-hidden="true" style="flex-shrink: 0"><path d="M0 -64 L55.4 -32 L55.4 32 L0 64 L-55.4 32 L-55.4 -32 Z" fill="{PCONT}" stroke="{BRASS}" stroke-width="10"></path></svg>'
            f'<span style="display: flex; flex-direction: column; gap: 2px"><span style="font-size: 12px; color: #6b6a65">WWII · ahora</span><span style="font-size: 14px; font-weight: 600">{t}</span>'
            f'<span style="font-size: 13px; line-height: 1.35">{txt}</span></span></div>')
av = (f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 40px">'
      + spec_block('Dentro de la app (tiempo real)', '<div style="display: flex; flex-direction: column; gap: 10px">' + ''.join(inapp(*a) for a in AV) + '</div>',
                   'Aparecen arriba, 4 s (el de plazo y el de turno perdido se quedan hasta tocarlos). Uno cada vez; si llegan varios, se apilan como «+2». En el tablero, debajo del HUD.')
      + spec_block('Notificación del sistema (opcional, pendiente de Blaze)', '<div style="display: flex; flex-direction: column; gap: 10px">' + ''.join(push(*a) for a in AV) + '</div>',
                   'Mismo título y texto. Al tocarla abre la partida. Solo si el usuario da permiso; se pide al entrar por primera vez en online, nunca al arrancar.')
      + '</div>')
write('Avisos.dc.html', 'Avisos', 1200, 900, sheet_root(1200, 900, 'Avisos de partida online',
      'Los seis avisos de #46, primero dentro de la app y después como notificación del sistema. El aspecto de la notificación lo pone cada sistema operativo: aquí solo se fija el texto.', av))

# ---------------- Mapa: estados de hex y elementos del tablero ----------------
def hexdemo(inner, cap):
    return cell(cap, f'<svg width="120" height="96" viewBox="-60 -48 120 96" aria-hidden="true" style="background: #ece3c9; border-radius: 8px">{inner}</svg>', align='center')
H = lambda **k: hexpath(0, 0, **k)
hexes = (f'<div style="display: flex; gap: 18px; flex-wrap: wrap">'
         + hexdemo(H(fill='none', stroke='#3a3222', sw=1), 'Normal')
         + hexdemo(H(fill=BRASS, stroke='#8a6a24', sw=1.5, fop=0.35), 'Alcance')
         + hexdemo(H(fill='#2b2414', stroke='#2b2414', sw=2, dash='4 3', fop=0.08), 'ZOC enemiga')
         + hexdemo(H(fill=BRASS, stroke=BRASS, sw=3, fop=0.18), 'Seleccionado')
         + hexdemo(H(fill=BRASS, stroke='#8a6a24', sw=1.5, dash='4 3', fop=0.22), 'Destino de despliegue')
         + hexdemo(H(fill=SIDE['urss'][0], stroke=SIDE['urss'][1], sw=2, fop=0.3), 'Objetivo de ataque')
         + hexdemo(H(fill='#d8d0b8', stroke='#3a3222', sw=1, fop=0.72), 'Fuera de juego')
         + hexdemo('<circle r="9" fill="none" stroke="#b07f1e" stroke-width="2"></circle><circle r="5" fill="#3a3222"></circle>', 'Ciudad objetivo')
         + '</div>')
arrows = (f'<svg width="360" height="80" viewBox="0 0 360 80" aria-hidden="true" style="background: #ece3c9; border-radius: 8px">'
          f'<path d="M20 26 L150 26" stroke="#1a1408" stroke-width="2.5" stroke-dasharray="5 4"></path><path d="M146 20 L156 26 L146 32" fill="none" stroke="#1a1408" stroke-width="2.5"></path>'
          f'<text x="20" y="50" font-size="11" font-family="Inter, sans-serif" fill="#3a3222">Movimiento previsto</text>'
          f'<path d="M200 26 L320 26" stroke="#1a1408" stroke-width="3"></path><path d="M312 18 L324 26 L312 34" fill="none" stroke="#1a1408" stroke-width="3"></path>'
          f'<text x="200" y="50" font-size="11" font-family="Inter, sans-serif" fill="#3a3222">Ataque declarado</text></svg>')
badges = (f'<svg width="416" height="112" viewBox="-20 -35 260 70" aria-hidden="true">'
          + counter(0, 0, 'eje', 'tierra') + counter(70, 0, 'eje', 'tierra', sel=True) + counter(140, 0, 'eje', 'tierra', opacity=0.45)
          + counter(210, 0, 'occ', 'naval', badge=f'<g transform="translate(12 -12)"><circle r="8" fill="{BRASS}" stroke="{ONB}" stroke-width="1.5"></circle><text y="3.5" text-anchor="middle" font-family="Inter, sans-serif" font-weight="700" font-size="10" fill="{ONB}">2</text></g>')
          + '</svg>')
hud = (f'<div style="width: 844px; background: {SURF}; border: 1px solid {OUTV}; border-radius: 8px; overflow: hidden">'
       f'<div style="height: 44px; display: flex; align-items: center; gap: 12px; padding: 0 8px 0 4px">'
       f'<span style="width: 44px; height: 44px; display: inline-flex; align-items: center; justify-content: center">{icon("menu", TXT, 20)}</span>'
       f'<div style="display: flex; flex-direction: column; line-height: 1.1"><span style="{COND}; font-weight: 600; font-size: 17px">Turno 3 / 6</span><span style="font-size: 11px; color: {MUTED}">Verano 1941</span></div>'
       f'<span style="display: flex; align-items: center; gap: 6px; background: {HIGH}; padding: 5px 10px; border-radius: 999px; font-size: 13px; font-weight: 600">{side_dot("eje", 10)}Eje · tu turno</span>'
       f'{phases(["Refuerzos", "Movimiento", "Combate"], 1)}<span style="margin-left: auto; font-size: 12px; color: {SOFT}">Fichas 38 · 31</span></div></div>'
       f'<div style="display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 8px; font-size: 12px; color: {MUTED}; width: 844px">'
       f'<span>① Menú de partida (44 dp)</span><span>② Turno y estación</span><span>③ Bando y de quién es el turno</span><span>④ Fases: la actual en latón</span><span>⑤ Contexto: recuento o reglamento</span></div>')
mapc = (spec_block('Barra superior del tablero (HUD) · 44 dp', hud)
        + spec_block('Estados de hex', hexes, 'Cada estado combina relleno, trazo y patrón: ninguno depende solo del color. Orden de capas: relieve, tintes de control, estados de hex, fronteras, ciudades, flechas, fichas, selección.')
        + grid(2, [spec_block('Flechas', arrows), spec_block('Fichas en el mapa', badges, 'Normal, seleccionada (anillo latón 3 dp), ya movida (45 %) y transporte con insignia de carga.')]))
write('HudMapa.dc.html', 'HUD y estados del mapa', 1200, 820, sheet_root(1200, 820, 'HUD y estados del mapa',
      'Las piezas que se dibujan sobre el mapa o alrededor de él. El mapa es papel claro: aquí van sobre su color. Medidas en dp a zoom de juego (hex de 44–56 dp).', mapc))
