"""Piezas compartidas para generar artboards .dc.html del lienzo con el estilo de DESIGN.md."""
import os, re

OUT = os.environ.get('DC_OUT', '')
COUNTERS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'counters.py')

# Tokens (DESIGN.md)
BG = '#12161c'; LOW = '#161b22'; SURF = '#1c222b'; HIGH = '#262e39'
OUTL = '#6b7683'; OUTV = '#333d4a'; TXT = '#e8e4d8'; MUTED = '#9aa3ad'; SOFT = '#c3c8ce'
BRASS = '#d9a441'; ONB = '#1a1408'; PCONT = '#3a2f17'; ONPCONT = '#f0c674'; WARN = '#f0c674'
ERR = '#f2b8b5'; ERRC = '#3b1f1e'; PAPER = '#e9dfc4'; INK = '#2b2414'
SIDE = {'eje': ('#2c3137', '#0f1215', '#f2efe6'), 'occ': ('#3a6fb0', '#1d3a63', '#ffffff'),
        'urss': ('#ea7550', '#8a3219', '#2b1a14'), 'neutral': ('#ead9a6', '#7a6a3c', '#2b2414')}
SIDE_NAME = {'eje': 'Eje', 'occ': 'Occidentales', 'urss': 'URSS', 'neutral': 'Neutral'}
LABEL = "font-size: 11px; letter-spacing: 0.12em; text-transform: uppercase"
COND = "font-family: 'Barlow Condensed', sans-serif"

_g = {}
_code = open(COUNTERS, encoding='utf-8').read().split('os.makedirs(OUT')[0]
import sys as _s
_argv = _s.argv; _s.argv = ['x', '/dev/null']; exec(_code, _g); _s.argv = _argv

def html(svg):
    return re.sub(r'<(\w+)([^<>]*?)/>', r'<\1\2></\1>', svg)

def page(title, w, h, body, paper=False, interactive_js=None):
    link = '#7a5a12' if paper else TXT
    hover = '#4a3608' if paper else '#ffffff'
    js = interactive_js or 'class Component extends DCLogic {\n  renderVals() { return {}; }\n}'
    return f'''<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<title>{title}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link rel="preconnect" href="https://fonts.googleapis.com">
<link href="https://fonts.googleapis.com/css2?family=Barlow+Condensed:wght@500;600;700&amp;family=Inter:wght@400;500;600&amp;display=swap" rel="stylesheet">
<style>
body{{margin:0}}
a{{color:{link};text-decoration:none}}a:hover{{color:{hover}}}
</style>
</helmet>
{body}
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":{w},"height":{h}}}}}'>
{js}
</script>
</body>
</html>
'''

def write(name, title, w, h, body, **kw):
    open(os.path.join(OUT, name), 'w', encoding='utf-8').write(page(title, w, h, body, **kw))
    print('escrito', name)

# ---------- iconos de linea (24x24) ----------
ICON = {
    'back': '<path d="M15 6l-6 6 6 6"></path>',
    'chev': '<path d="M9 6l6 6-6 6"></path>',
    'close': '<path d="M6 6l12 12M18 6L6 18"></path>',
    'menu': '<path d="M4 7h16M4 12h16M4 17h16"></path>',
    'save': '<path d="M5 4h11l3 3v13H5z"></path><path d="M8 4v5h7V4M8 20v-6h8v6"></path>',
    'book': '<path d="M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2z"></path><path d="M4 19V5"></path>',
    'gear': '<circle cx="12" cy="12" r="3"></circle><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1"></path>',
    'flag': '<path d="M5 21V4M5 4h11l-2 4 2 4H5"></path>',
    'exit': '<path d="M14 4h5v16h-5M10 8l-4 4 4 4M6 12h10"></path>',
    'target': '<circle cx="12" cy="12" r="8"></circle><circle cx="12" cy="12" r="3"></circle>',
    'copy': '<rect x="8" y="8" width="12" height="12" rx="2"></rect><path d="M16 8V4H4v12h4"></path>',
    'share': '<path d="M12 3v12M7 8l5-5 5 5M5 13v7h14v-7"></path>',
    'user': '<circle cx="12" cy="8" r="4"></circle><path d="M4 21c1-4 4-6 8-6s7 2 8 6"></path>',
    'globe': '<circle cx="12" cy="12" r="9"></circle><path d="M3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18"></path>',
    'trash': '<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"></path>',
    'info': '<circle cx="12" cy="12" r="9"></circle><path d="M12 11v6M12 7.5v.5"></path>',
    'warn': '<path d="M12 3l10 18H2z"></path><path d="M12 10v5M12 18v.5"></path>',
    'wifi_off': '<path d="M3 3l18 18M8.5 16.5a5 5 0 0 1 7 0M5 13a10 10 0 0 1 5-2.7M19 13a10 10 0 0 0-3-2.1M2 9.5a15 15 0 0 1 4.5-2.8M22 9.5A15 15 0 0 0 11 5.6"></path><circle cx="12" cy="20" r=".8"></circle>',
    'clock': '<circle cx="12" cy="12" r="9"></circle><path d="M12 7v5l3 2"></path>',
    'bell': '<path d="M6 16V11a6 6 0 0 1 12 0v5l2 2H4z"></path><path d="M10 20a2 2 0 0 0 4 0"></path>',
    'check': '<path d="M5 12l5 5 9-10"></path>',
    'plus': '<path d="M12 5v14M5 12h14"></path>',
    'undo': '<path d="M9 7L4 12l5 5"></path><path d="M4 12h10a6 6 0 0 1 0 12"></path>',
    'refresh': '<path d="M20 11a8 8 0 1 0-2 6"></path><path d="M20 4v7h-7"></path>',
    'zoom_in': '<path d="M12 5v14M5 12h14"></path>',
    'zoom_out': '<path d="M5 12h14"></path>',
    'edit': '<path d="M4 20h4L19 9l-4-4L4 16z"></path>',
    'swords': '<path d="M4 4l10 10M14 14l-2 4 4-1M20 4L10 14M10 14l2 4-4-1"></path>',
    'volume': '<path d="M4 9h4l5-4v14l-5-4H4z"></path><path d="M16 9a4 4 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11"></path>',
    'text': '<path d="M4 7V5h16v2M12 5v14M9 19h6"></path>',
    'eye': '<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"></path><circle cx="12" cy="12" r="3"></circle>',
}

def icon(name, color=SOFT, size=22, sw=2):
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{sw}" '
            f'stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{ICON[name]}</svg>')

def spinner(size=18, color=BRASS, sw=2.5):
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" stroke-width="{sw}" '
            f'stroke-linecap="round" aria-hidden="true"><path d="M12 3a9 9 0 1 0 9 9"></path></svg>')

# ---------- piezas de menu (movil vertical) ----------
def m_root(inner, w=390, h=844):
    return (f'<div style="width: {w}px; height: {h}px; box-sizing: border-box; background: {BG}; color: {TXT}; '
            f'font-family: Inter, system-ui, sans-serif; display: flex; flex-direction: column; overflow: hidden">\n{inner}\n</div>')

def m_header(title, back=None, back_label='Volver', right=''):
    b = (f'<a href="{back}" aria-label="{back_label}" style="width: 44px; height: 44px; display: inline-flex; align-items: center; '
         f'justify-content: center; border-radius: 10px">{icon("back", TXT)}</a>') if back else '<span style="width: 8px"></span>'
    return (f'  <header style="display: flex; align-items: center; gap: 8px; padding: 16px 12px 8px; flex-shrink: 0">\n    {b}\n'
            f'    <h1 style="margin: 0; {COND}; font-weight: 600; font-size: 28px; flex-grow: 1">{title}</h1>{right}\n  </header>')

def label(text, extra=''):
    return f'<div style="{LABEL}; color: {MUTED}{extra}">{text}</div>'

def group(rows):
    """Lista agrupada: tarjeta con filas separadas por linea."""
    out = []
    for i, r in enumerate(rows):
        sep = f'border-bottom: 1px solid {OUTV}; ' if i < len(rows) - 1 else ''
        out.append(r.replace('__SEP__', sep))
    return (f'<div style="background: {SURF}; border: 1px solid {OUTV}; border-radius: 12px; display: flex; flex-direction: column; overflow: hidden">'
            + ''.join(out) + '</div>')

def row_nav(text, value='', href='#', ic=None, sub='', color=TXT):
    i = (icon(ic, color if color != TXT else SOFT) if ic else '')
    s = f'<span style="font-size: 12px; color: {MUTED}">{sub}</span>' if sub else ''
    v = f'<span style="font-size: 14px; color: {SOFT}">{value}</span>' if value else ''
    return (f'<a href="{href}" style="__SEP__display: flex; align-items: center; gap: 12px; min-height: 52px; padding: 8px 14px; box-sizing: border-box; color: {color}">'
            f'{i}<span style="display: flex; flex-direction: column; gap: 2px; flex-grow: 1"><span style="font-size: 15px">{text}</span>{s}</span>'
            f'{v}{icon("chev", MUTED, 18)}</a>')

def switch(on=True, disabled=False):
    track = BRASS if on else OUTV
    knob = ONB if on else MUTED
    x = 22 if on else 2
    op = '; opacity: 0.38' if disabled else ''
    return (f'<span role="switch" aria-checked="{"true" if on else "false"}" style="position: relative; width: 52px; height: 32px; '
            f'flex-shrink: 0; border-radius: 16px; background: {track}; display: inline-block{op}">'
            f'<span style="position: absolute; left: {x}px; top: 2px; width: 28px; height: 28px; border-radius: 14px; background: {knob}"></span></span>')

def row_switch(text, on=True, sub='', ic=None):
    i = icon(ic) if ic else ''
    s = f'<span style="font-size: 12px; color: {MUTED}; line-height: 1.35">{sub}</span>' if sub else ''
    return (f'<div style="__SEP__display: flex; align-items: center; gap: 12px; min-height: 52px; padding: 8px 14px; box-sizing: border-box">'
            f'{i}<span style="display: flex; flex-direction: column; gap: 2px; flex-grow: 1"><span style="font-size: 15px">{text}</span>{s}</span>{switch(on)}</div>')

def slider(pct, w='100%'):
    return (f'<span style="position: relative; display: block; width: {w}; height: 32px">'
            f'<span style="position: absolute; left: 0; right: 0; top: 14px; height: 4px; border-radius: 2px; background: {OUTV}"></span>'
            f'<span style="position: absolute; left: 0; width: {pct}%; top: 14px; height: 4px; border-radius: 2px; background: {BRASS}"></span>'
            f'<span style="position: absolute; left: calc({pct}% - 10px); top: 6px; width: 20px; height: 20px; border-radius: 10px; background: {BRASS}; box-shadow: 0 0 0 4px {PCONT}"></span></span>')

def row_slider(text, pct, value, lo='', hi='', ic=None):
    i = icon(ic) if ic else ''
    l = f'<span style="font-size: 12px; color: {MUTED}">{lo}</span>' if lo else ''
    r = f'<span style="font-size: 17px; color: {MUTED}">{hi}</span>' if hi else ''
    return (f'<div style="__SEP__display: flex; flex-direction: column; gap: 4px; padding: 10px 14px; box-sizing: border-box">'
            f'<div style="display: flex; align-items: center; gap: 12px">{i}<span style="font-size: 15px; flex-grow: 1">{text}</span>'
            f'<span style="font-size: 14px; color: {SOFT}; font-variant-numeric: tabular-nums">{value}</span></div>'
            f'<div style="display: flex; align-items: center; gap: 10px">{l}{slider(pct)}{r}</div></div>')

def segmented(options, sel, h=44, aria=''):
    out = []
    for i, o in enumerate(options):
        if i == sel:
            out.append(f'<button type="button" aria-pressed="true" style="min-height: {h}px; background: {BRASS}; border: 0; color: {ONB}; border-radius: 8px; font-family: inherit; font-size: 14px; font-weight: 600">{o}</button>')
        else:
            out.append(f'<button type="button" style="min-height: {h}px; background: transparent; border: 0; color: {SOFT}; border-radius: 8px; font-family: inherit; font-size: 14px">{o}</button>')
    return (f'<div role="group" aria-label="{aria}" style="display: grid; grid-template-columns: repeat({len(options)}, minmax(0, 1fr)); '
            f'background: {SURF}; border: 1px solid {OUTV}; border-radius: 10px; padding: 4px; gap: 4px">' + ''.join(out) + '</div>')

def btn(text, kind='primary', href=None, h=52, extra='', ic=None, disabled=False):
    st = {'primary': f'background: {BRASS}; color: {ONB}; border: 0',
          'secondary': f'background: {HIGH}; color: {TXT}; border: 1px solid {OUTV}',
          'ghost': f'background: transparent; color: {TXT}; border: 0',
          'danger': f'background: transparent; color: {ERR}; border: 1px solid #8c4a47'}[kind]
    if disabled:
        st += '; opacity: 0.38'
    i = icon(ic, ONB if kind == 'primary' else (ERR if kind == 'danger' else TXT), 20) if ic else ''
    base = (f'min-height: {h}px; display: flex; align-items: center; justify-content: center; gap: 8px; {st}; border-radius: 12px; '
            f'font-family: inherit; font-weight: 600; font-size: 15px; box-sizing: border-box; padding: 0 16px{extra}')
    if href and not disabled:
        return f'<a href="{href}" style="{base}">{i}{text}</a>'
    d = ' disabled' if disabled else ''
    return f'<button type="button"{d} style="{base}">{i}{text}</button>'

def side_dot(side, size=12):
    f, b, _ = SIDE[side]
    if side == 'eje':
        return f'<span style="width: {size}px; height: {size}px; border-radius: 2px; background: {f}; outline: 1.5px solid {SOFT}; display: inline-block; flex-shrink: 0"></span>'
    if side == 'occ':
        return f'<span style="width: {size}px; height: {size}px; border-radius: {size*0.4:.0f}px; background: {f}; display: inline-block; flex-shrink: 0"></span>'
    if side == 'urss':
        return f'<svg width="{size}" height="{size}" viewBox="0 0 12 12" aria-hidden="true" style="flex-shrink: 0"><path d="M3 0H9L12 3V9L9 12H3L0 9V3Z" fill="{f}"></path></svg>'
    return f'<span style="width: {size}px; height: {size}px; border-radius: 2px; background: {f}; outline: 1.5px dashed {b}; display: inline-block; flex-shrink: 0"></span>'

def chip(text, side=None, bg=HIGH, color=TXT, extra=''):
    d = side_dot(side, 10) if side else ''
    return (f'<span style="display: inline-flex; align-items: center; gap: 6px; background: {bg}; color: {color}; padding: 4px 8px; '
            f'border-radius: 6px; font-size: 12px{extra}">{d}{text}</span>')

# ---------- fichas en el mapa ----------
def counter(x, y, side, typ='tierra', sel=False, opacity=None, badge=''):
    f, b, ink = SIDE[side]
    if side == 'eje':
        body = f'<rect x="-13" y="-13" width="26" height="26" rx="1.5" fill="{f}" stroke="{b}" stroke-width="1.5"></rect>'
    elif side == 'occ':
        body = f'<rect x="-13" y="-13" width="26" height="26" rx="7" fill="{f}" stroke="{b}" stroke-width="1.5"></rect>'
    elif side == 'urss':
        body = f'<path d="M-7 -13H7L13 -7V7L7 13H-7L-13 7V-7Z" fill="{f}" stroke="{b}" stroke-width="1.5"></path>'
    else:
        body = (f'<rect x="-13" y="-13" width="26" height="26" rx="1.5" fill="{f}" stroke="{b}" stroke-width="1.5"></rect>'
                f'<rect x="-10" y="-10" width="20" height="20" fill="none" stroke="{b}" stroke-width="1" stroke-dasharray="3 2"></rect>')
    fn, k, dy = {'tierra': (_g['sil_tierra'], .5, .5), 'naval': (_g['sil_naval'], .5, 1.5), 'aerea': (_g['sil_aerea'], .52, 1.2)}[typ]
    sym = html(f'<g transform="translate(0 {dy}) scale({k})">{fn(ink, f)}</g>')
    ring = f'<rect x="-16" y="-16" width="32" height="32" rx="5" fill="none" stroke="{BRASS}" stroke-width="3"></rect>' if sel else ''
    op = f' opacity="{opacity}"' if opacity is not None else ''
    return f'<g transform="translate({x} {y})"{op}>{ring}{body}{sym}{badge}</g>'

def big_counter(side, typ, size=40):
    """Ficha suelta en un svg propio (para paneles)."""
    return (f'<svg width="{size}" height="{size}" viewBox="-15 -15 30 30" aria-hidden="true" style="flex-shrink: 0">'
            f'{counter(0, 0, side, typ)}</svg>')

def hexpath(x, y, fill='none', stroke='none', sw=2, dash='', op=None, fop=None):
    d = f' stroke-dasharray="{dash}"' if dash else ''
    o = f' fill-opacity="{fop}"' if fop is not None else ''
    return (f'<path transform="translate({x} {y})" d="M0 -22 L19.05 -11 L19.05 11 L0 22 L-19.05 11 L-19.05 -11 Z" '
            f'fill="{fill}"{o} stroke="{stroke}" stroke-width="{sw}"{d}></path>')

def hx(c, r):
    """Centro del hex (columna, fila) en la rejilla pointy-top de los mocks (38,1 x 33)."""
    return round(c * 38.1 + (0 if r % 2 else 19.05), 2), r * 33 + 22

def mapsvg(w, h, inner, pid='hexb', vx=0, label='Mapa', dim=0.0):
    d = f'<rect x="{vx}" width="{w}" height="{h}" fill="#12161c" fill-opacity="{dim}"></rect>' if dim else ''
    return (f'<svg width="{w}" height="{h}" viewBox="{vx} 0 {w} {h}" role="img" aria-label="{label}" style="display: block">'
            f'<defs><pattern id="{pid}" width="38.1" height="66" patternUnits="userSpaceOnUse">'
            f'<path d="M19.05 0 L38.1 11 L38.1 33 L19.05 44 L0 33 L0 11 Z M19.05 44 L19.05 66" fill="none" stroke="#3a3222" stroke-opacity="0.22" stroke-width="1"></path></pattern></defs>'
            f'<rect x="{vx}" width="{w}" height="{h}" fill="#a7c1cb"></rect>'
            '<path d="M0 70 C60 60 120 92 170 72 C220 52 255 22 290 0 L844 0 L844 346 L0 346 Z" fill="#ece3c9"></path>'
            '<path d="M0 300 C40 290 90 318 140 312 C190 306 240 330 270 346 L0 346 Z" fill="#e2d6b6"></path>'
            '<path d="M352 0 C340 40 362 80 345 120 C330 160 352 200 330 240 C316 270 322 310 312 346" fill="none" stroke="#4a7c92" stroke-width="3" stroke-linecap="round"></path>'
            f'<rect x="{vx}" width="{w}" height="{h}" fill="url(#{pid})"></rect>{inner}{d}</svg>')

def city(x, y, name, objective=False, capital=False):
    ring = f'<circle cx="{x}" cy="{y}" r="9" fill="none" stroke="#b07f1e" stroke-width="2"></circle>' if objective else ''
    dot = f'<circle cx="{x}" cy="{y}" r="5" fill="#3a3222"></circle>'
    return (f'{ring}{dot}<text x="{x}" y="{y + 24}" text-anchor="middle" font-size="10" font-family="Inter, sans-serif" '
            f'font-weight="600" fill="#3a3222" stroke="#ece3c9" stroke-width="3" paint-order="stroke">{name}</text>')

# ---------- tablero horizontal ----------
def phases(items, cur):
    out = []
    for i, it in enumerate(items):
        if i == cur:
            out.append(f'<li aria-current="step" style="background: {BRASS}; color: {ONB}; font-weight: 600; padding: 4px 10px; border-radius: 6px">{it}</li>')
        elif i < cur:
            out.append(f'<li style="color: {MUTED}; padding: 4px 8px">{it} ✓</li>')
        else:
            out.append(f'<li style="color: {MUTED}; padding: 4px 8px">{it}</li>')
    return (f'<ol aria-label="Fases del turno" style="list-style: none; margin: 0 0 0 8px; padding: 0; display: flex; align-items: center; gap: 4px; font-size: 12px">'
            + ''.join(out) + '</ol>')

def b_header(turn='Turno 3 / 6', season='Verano 1941', side='eje', who='tu turno', ph=None, cur=1, right='', who_extra='', menu='MenuPartida.dc.html'):
    ph = ph if ph is not None else ['Refuerzos', 'Movimiento', 'Combate']
    return (f'  <header style="height: 44px; flex-shrink: 0; display: flex; align-items: center; gap: 12px; padding: 0 8px 0 4px; background: {SURF}; border-bottom: 1px solid {OUTV}">\n'
            f'    <a href="{menu}" aria-label="Menú de partida" style="width: 44px; height: 44px; display: inline-flex; align-items: center; justify-content: center">{icon("menu", TXT, 20)}</a>\n'
            f'    <div style="display: flex; flex-direction: column; line-height: 1.1"><span style="{COND}; font-weight: 600; font-size: 17px">{turn}</span><span style="font-size: 11px; color: {MUTED}">{season}</span></div>\n'
            f'    <span style="display: flex; align-items: center; gap: 6px; background: {HIGH}; padding: 5px 10px; border-radius: 999px; font-size: 13px; font-weight: 600">{who_extra}{side_dot(side, 10)}{SIDE_NAME[side]} · {who}</span>\n'
            f'    {phases(ph, cur) if ph else ""}\n'
            f'    <div style="margin-left: auto; display: flex; align-items: center; gap: 10px; font-size: 12px; color: {SOFT}">{right}</div>\n'
            '  </header>')

def b_root(header, mapw, map_inner, panel, overlay=''):
    return m_root(header + f'\n  <div style="display: flex; flex-grow: 1; min-height: 0; position: relative">\n'
                  f'    <div style="position: relative; width: {mapw}px; height: 346px; flex-shrink: 0; overflow: hidden">{map_inner}</div>\n'
                  f'    {panel}\n{overlay}  </div>', 844, 390)

def panel(inner, label_='Panel', extra=''):
    return (f'<section aria-label="{label_}" style="flex-grow: 1; background: {SURF}; border-left: 1px solid {OUTV}; padding: 14px 16px; '
            f'display: flex; flex-direction: column; gap: 10px; box-sizing: border-box; min-width: 0{extra}">{inner}</section>')

def zoom_ctrl():
    b = (f'background: rgba(18,22,28,0.85); color: {TXT}; border: 1px solid {OUTV}; border-radius: 10px; width: 44px; height: 44px; '
         f'display: inline-flex; align-items: center; justify-content: center')
    return (f'<div style="position: absolute; right: 10px; bottom: 10px; display: flex; flex-direction: column; gap: 6px">'
            f'<button type="button" aria-label="Acercar" style="{b}">{icon("zoom_in", TXT, 20)}</button>'
            f'<button type="button" aria-label="Alejar" style="{b}">{icon("zoom_out", TXT, 20)}</button></div>')

def float_box(text, pos='left: 10px; bottom: 10px', extra=''):
    return (f'<div style="position: absolute; {pos}; background: rgba(18,22,28,0.88); border: 1px solid {OUTV}; border-radius: 8px; '
            f'padding: 6px 10px; font-size: 12px; color: {TXT}{extra}">{text}</div>')

def h2(text, size=22):
    return f'<h2 style="margin: 0; {COND}; font-weight: 600; font-size: {size}px">{text}</h2>'

def stat(label_, value, sub=''):
    s = f' <span style="font-size: 14px; color: {MUTED}">{sub}</span>' if sub else ''
    return (f'<div style="background: {HIGH}; border-radius: 8px; padding: 8px 10px"><div style="font-size: 11px; color: {MUTED}">{label_}</div>'
            f'<div style="{COND}; font-size: 22px; font-weight: 600">{value}{s}</div></div>')

# ---------- laminas ----------
def sheet_root(w, h, title, intro, inner, dark=True):
    bg, fg, mu = (('#0d1116', TXT, MUTED) if dark else (PAPER, INK, '#5a4f3a'))
    return (f'<div style="width: {w}px; height: {h}px; box-sizing: border-box; background: {bg}; color: {fg}; font-family: Inter, system-ui, sans-serif; '
            f'padding: 40px; display: flex; flex-direction: column; gap: 28px; overflow: hidden">\n'
            f'  <div style="display: flex; flex-direction: column; gap: 8px"><h2 style="margin: 0; {COND}; font-weight: 700; font-size: 34px">{title}</h2>'
            f'<p style="margin: 0; font-size: 14px; line-height: 1.5; color: {mu}; max-width: 980px">{intro}</p></div>\n{inner}\n</div>')

def spec_block(title, inner, note='', w=None):
    ww = f'width: {w}px; ' if w else ''
    n = f'<p style="margin: 0; font-size: 12px; line-height: 1.45; color: {MUTED}">{note}</p>' if note else ''
    return (f'<section style="{ww}display: flex; flex-direction: column; gap: 12px"><h3 style="margin: 0; {LABEL}; color: {MUTED}; font-weight: 500">{title}</h3>'
            f'{inner}{n}</section>')

def cell(caption, inner, w=None, align='flex-start'):
    ww = f'width: {w}px; ' if w else ''
    return (f'<div style="{ww}display: flex; flex-direction: column; gap: 8px; align-items: {align}">{inner}'
            f'<span style="font-size: 12px; color: {MUTED}">{caption}</span></div>')
