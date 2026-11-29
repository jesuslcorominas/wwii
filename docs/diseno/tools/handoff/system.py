"""Esqueletos por formato de ventana e icono de la app."""
from lib import *

K = 1.3
def box(x, y, w, h, text, sub='', kind='region'):
    x, y, w, h = round(x * K), round(y * K), round(w * K), round(h * K)
    st = {'region': f'background: rgba(217,164,65,0.08); border: 1px dashed {BRASS}',
          'map': f'background: rgba(167,193,203,0.16); border: 1px dashed #a7c1cb',
          'bar': f'background: {HIGH}; border: 1px solid {OUTV}',
          'action': f'background: {BRASS}; border: 0; color: {ONB}'}[kind]
    col = ONB if kind == 'action' else TXT
    s = f'<span style="font-size: 10px; color: {ONB if kind == "action" else MUTED}">{sub}</span>' if sub else ''
    return (f'<div style="position: absolute; left: {x}px; top: {y}px; width: {w}px; height: {h}px; box-sizing: border-box; {st}; border-radius: 4px; '
            f'display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 2px; text-align: center; color: {col}; font-size: 11px; font-weight: 600; padding: 2px">{text}{s}</div>')

def frame(w, h, inner, title, note):
    w, h = round(w * K), round(h * K)
    return (f'<div style="display: flex; flex-direction: column; gap: 10px; width: {max(w, 220)}px">'
            f'<div style="position: relative; width: {w}px; height: {h}px; background: {BG}; border: 1px solid {OUTL}; border-radius: 6px; overflow: hidden">{inner}</div>'
            f'<div style="font-size: 14px; font-weight: 600">{title}</div><div style="font-size: 12px; line-height: 1.45; color: {MUTED}">{note}</div></div>')

# escala 0,5 (movil vertical 390x844 -> 195x422)
mv = (box(0, 0, 195, 34, 'Cabecera', '68 dp · atrás 44 + título 28 sp', 'bar')
      + box(10, 42, 175, 300, 'Contenido', 'margen 20 dp · secciones a 20 dp · se desplaza')
      + box(10, 352, 175, 28, 'Acción principal', '56 dp', 'action')
      + box(10, 384, 175, 24, 'Secundaria', '48 dp'))
# tablet 1194x834 a 0,36 -> 430x300
tb = (box(0, 0, 430, 30, 'Cabecera', '72 dp', 'bar')
      + box(20, 40, 230, 250, 'Mapa o vista previa', '≈ 640 dp', 'map')
      + box(259, 40, 151, 210, 'Lista y opciones', '420 dp · separación 24 dp')
      + box(259, 258, 151, 32, 'Acción principal', 'al pie', 'action'))
# tablero horizontal 844x390 a 0,6 -> 506x234
bh = (box(0, 0, 506, 26, 'HUD', '44 dp: menú · turno · bando · fases · contexto', 'bar')
      + box(0, 26, 374, 208, 'Mapa', 'todo lo que quede · zoom abajo a la derecha', 'map')
      + box(374, 26, 132, 170, 'Panel', '220–340 dp · más ancho en combate')
      + box(380, 202, 120, 26, 'Acciones', '44 dp', 'action'))
# tablero vertical 390x844 a 0,5
bv = (box(0, 0, 195, 36, 'HUD', '2 líneas', 'bar')
      + box(0, 36, 195, 210, 'Mapa', '≈ 50 % del alto', 'map')
      + box(0, 246, 195, 176, 'Hoja inferior', 'asa 40 × 4 · se expande')
      + box(10, 384, 175, 28, 'Acciones', '44 dp', 'action'))
# dialogo sobre tablero
dl = (box(0, 0, 506, 26, 'HUD', '', 'bar') + box(0, 26, 506, 208, '', '', 'map')
      + f'<div style="position: absolute; left: 0; top: {round(26 * K)}px; width: {round(506 * K)}px; height: {round(208 * K)}px; background: rgba(13,17,22,0.72)"></div>'
      + box(123, 50, 260, 160, 'Diálogo', '340 dp móvil · hasta 520 dp · radio 16')
      + box(133, 176, 115, 24, 'Secundaria', '44 dp') + box(258, 176, 115, 24, 'Principal', '44 dp', 'action'))
grid_ = (f'<div style="display: flex; gap: 48px; align-items: flex-start; flex-wrap: wrap">'
         + frame(195, 422, mv, 'Menú · móvil vertical', 'Una columna. Fijado en vertical. Botones de acción al pie, primario encima.')
         + frame(430, 300, tb, 'Menú · tablet, web y escritorio', 'Dos paneles: mapa a la izquierda y controles a la derecha (regla de lados, D10). O una columna centrada de 480–600 dp.')
         + frame(195, 422, bv, 'Tablero · vertical (alternativa)', 'Mapa arriba y hoja inferior. Las acciones, al pie de la hoja.')
         + '</div>'
         + f'<div style="display: flex; gap: 40px; align-items: flex-start; flex-wrap: wrap">'
         + frame(506, 234, bh, 'Tablero · horizontal (principal)', 'Mapa a la izquierda, panel a la derecha, acción principal abajo a la derecha, al alcance del pulgar.')
         + frame(506, 234, dl, 'Diálogo sobre el tablero', 'Velo al 72 %. Centrado. Nunca tapa el HUD.')
         + '</div>')
write('Esqueletos.dc.html', 'Esqueletos', 1500, 1360, sheet_root(1500, 1360, 'Esqueletos por formato de ventana',
      'Regiones y medidas de cada tipo de pantalla, sin arte. Toda pantalla nueva encaja en uno de estos cinco esqueletos. Dibujados a escala (0,65 en móvil, 0,47 en tablet, 0,78 en horizontal).', grid_))

# ---------------- Icono y splash ----------------
def hexicon(size, bg=BG, ring=BRASS, fill=PCONT, text=ONPCONT, radius='22%', mono=False):
    t = '' if mono else f'<text x="0" y="14" text-anchor="middle" font-family="Barlow Condensed, Arial Narrow, sans-serif" font-weight="700" font-size="40" fill="{text}" letter-spacing="1">WWII</text>'
    inner_fill = 'none' if mono else fill
    return (f'<svg width="{size}" height="{size}" viewBox="-108 -108 216 216" aria-hidden="true" style="border-radius: {radius}; background: {bg}; display: block">'
            f'<path d="M0 -64 L55.4 -32 L55.4 32 L0 64 L-55.4 32 L-55.4 -32 Z" fill="{inner_fill}" stroke="{ring}" stroke-width="{10 if mono else 6}"></path>{t}</svg>')
icons = (f'<div style="display: flex; gap: 40px; align-items: flex-end; flex-wrap: wrap">'
         + cell('Icono de tienda · 512 px (aquí 192)', hexicon(192))
         + cell('Máscara circular', hexicon(120, radius='50%'))
         + cell('Máscara redondeada (iOS)', hexicon(120, radius='22%'))
         + cell('Monocromo (icono temático)', hexicon(120, bg='#3b3f44', ring='#e8e4d8', mono=True))
         + cell('Notificación · 24 dp', f'<div style="background: {HIGH}; padding: 12px; border-radius: 8px">'
                f'<svg width="48" height="48" viewBox="-70 -70 140 140" aria-hidden="true"><path d="M0 -64 L55.4 -32 L55.4 32 L0 64 L-55.4 32 L-55.4 -32 Z" fill="#ffffff"></path></svg></div>')
         + '</div>')
layers = (f'<div style="display: flex; gap: 40px; align-items: flex-start">'
          + cell('Capa de fondo: #12161c liso', f'<div style="width: 120px; height: 120px; background: {BG}; border: 1px dashed {OUTL}"></div>')
          + cell('Capa frontal: hexágono en la zona segura (66 dp de 108)', f'<div style="position: relative; width: 120px; height: 120px; border: 1px dashed {OUTL}">'
                 f'<div style="position: absolute; left: 23px; top: 23px; width: 74px; height: 74px; border-radius: 37px; border: 1px dashed {BRASS}"></div>'
                 f'<div style="position: absolute; left: 0; top: 0">{hexicon(120, bg="transparent", radius="0")}</div></div>')
          + cell('Splash del sistema: icono centrado sobre #12161c', f'<div style="width: 120px; height: 220px; background: {BG}; border: 1px solid {OUTV}; border-radius: 12px; display: flex; align-items: center; justify-content: center">{hexicon(64, bg="transparent", radius="0")}</div>')
          + '</div>')
note = (f'<p style="margin: 0; font-size: 13px; line-height: 1.5; color: {SOFT}; max-width: 900px">El nombre del juego es provisional: el texto «WWII» del icono se sustituirá cuando haya nombre, sin cambiar el hexágono ni los colores. '
        f'El splash es el del sistema (Android 12+ y iOS): solo icono y color de fondo, sin texto ni animación propia. Si la carga pasa de 1 s, sigue la pantalla «Carga de partida» o el esqueleto de la lista.</p>')
write('Icono.dc.html', 'Icono y splash', 1200, 760, sheet_root(1200, 760, 'Icono de la app y splash',
      'Hexágono latón de la rejilla del juego sobre el fondo de la interfaz. Original y sin simbología militar real.', icons + layers + note))
