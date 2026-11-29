"""Genera las fichas SVG (64x64) por nacion, tipo y bando + una hoja resumen."""
import os, sys
OUT = sys.argv[1]
SIDES = {  # fill, borde, tinta
 'eje':     ('#2c3137', '#0f1215', '#f2efe6'),
 'occ':     ('#3a6fb0', '#1d3a63', '#ffffff'),
 'urss':    ('#ea7550', '#8a3219', '#2b1a14'),
 'neutral': ('#ead9a6', '#7a6a3c', '#2b2414'),
}
SIDE_NAME = {'eje':'Eje','occ':'Aliados occidentales','urss':'URSS','neutral':'Neutral'}

def body(side):
    f,b,_ = SIDES[side]
    if side=='eje':   # cuadrado, esquinas vivas
        return f'<rect x="3" y="3" width="58" height="58" rx="3" fill="{f}" stroke="{b}" stroke-width="3"/>'
    if side=='occ':   # esquinas muy redondeadas
        return f'<rect x="3" y="3" width="58" height="58" rx="16" fill="{f}" stroke="{b}" stroke-width="3"/>'
    if side=='urss':  # chaflan (octogono)
        return f'<path d="M15 3H49L61 15V49L49 61H15L3 49V15Z" fill="{f}" stroke="{b}" stroke-width="3" stroke-linejoin="round"/>'
    return (f'<rect x="3" y="3" width="58" height="58" rx="3" fill="{f}" stroke="{b}" stroke-width="3"/>'
            f'<rect x="8" y="8" width="48" height="48" rx="1" fill="none" stroke="{b}" stroke-width="2" stroke-dasharray="5 4"/>')

# Emblemas propios, dibujados en un disco de r=11 centrado en (0,0). Sin simbologia prohibida.
def disc(inner):
    return (f'<g><circle r="11" fill="#ffffff"/><g clip-path="url(#ec)">{inner}</g>'
            f'<circle r="11" fill="none" stroke="#111" stroke-width="1.5"/></g>')
def roundel(*cols):  # de fuera a dentro
    rs=[11,7.3,3.7]; return ''.join(f'<circle r="{rs[i]}" fill="{c}"/>' for i,c in enumerate(cols))
def hstripes(*cols):
    n=len(cols); h=22/n; return ''.join(f'<rect x="-11" y="{-11+i*h:.2f}" width="22" height="{h+0.1:.2f}" fill="{c}"/>' for i,c in enumerate(cols))
def vstripes(*cols):
    n=len(cols); w=22/n; return ''.join(f'<rect x="{-11+i*w:.2f}" y="-11" width="{w+0.1:.2f}" height="22" fill="{c}"/>' for i,c in enumerate(cols))
def nordic(bg, cross, inner=None):
    s=f'<rect x="-11" y="-11" width="22" height="22" fill="{bg}"/><rect x="-11" y="-2.6" width="22" height="5.2" fill="{cross}"/><rect x="-5.6" y="-11" width="5.2" height="22" fill="{cross}"/>'
    if inner: s+=f'<rect x="-11" y="-1.2" width="22" height="2.4" fill="{inner}"/><rect x="-4.2" y="-11" width="2.4" height="22" fill="{inner}"/>'
    return s
def star(r=6.5, fill='#fff', cx=0, cy=0):
    import math
    pts=[]
    for i in range(10):
        a=-math.pi/2+i*math.pi/5; rr=r if i%2==0 else r*0.4
        pts.append(f'{cx+rr*math.cos(a):.2f},{cy+rr*math.sin(a):.2f}')
    return f'<polygon points="{" ".join(pts)}" fill="{fill}"/>'
def balken():  # cruz de brazos rectos (emblema de vehiculo), no esvastica
    return ('<rect x="-11" y="-11" width="22" height="22" fill="#ffffff"/>'
            '<path d="M-3.5 -9H3.5V-3.5H9V3.5H3.5V9H-3.5V3.5H-9V-3.5H-3.5Z" fill="#111"/>'
            '<path d="M-1.8 -9H1.8V-1.8H9V1.8H1.8V9H-1.8V1.8H-9V-1.8H-1.8Z" fill="#111"/>')
def balken2():
    return ('<rect x="-11" y="-11" width="22" height="22" fill="#d9d6cf"/>'
            '<path d="M-4.6 -10H4.6V-4.6H10V4.6H4.6V10H-4.6V4.6H-10V-4.6H-4.6Z" fill="#fff"/>'
            '<path d="M-2.4 -10H2.4V-2.4H10V2.4H2.4V10H-2.4V2.4H-10V-2.4H-2.4Z" fill="#111"/>')
def checker():
    s='<rect x="-11" y="-11" width="22" height="22" fill="#fff"/>'
    for i in range(4):
        for j in range(4):
            if (i+j)%2==0: s+=f'<rect x="{-11+i*5.5}" y="{-11+j*5.5}" width="5.5" height="5.5" fill="#c8102e"/>'
    return s
def crescent():
    return ('<rect x="-11" y="-11" width="22" height="22" fill="#d21f2b"/><circle cx="-1.5" r="6" fill="#fff"/>'
            '<circle cx="0.3" r="4.8" fill="#d21f2b"/>'+star(3,'#fff',4.6,0))
def swiss():
    return '<rect x="-11" y="-11" width="22" height="22" fill="#d52b1e"/><rect x="-6" y="-2" width="12" height="4" fill="#fff"/><rect x="-2" y="-6" width="4" height="12" fill="#fff"/>'
def triangle_nl():
    return '<rect x="-11" y="-11" width="22" height="22" fill="#fff"/><polygon points="0,-8 7.5,5.5 -7.5,5.5" fill="#f28c00" stroke="#111" stroke-width="0.8"/>'
def usa():
    return '<rect x="-11" y="-11" width="22" height="22" fill="#1f3a6d"/>'+star(8,'#fff')+'<circle r="2.2" fill="#c8102e"/>'
def urss_star():
    return '<rect x="-11" y="-11" width="22" height="22" fill="#fff"/>'+star(9,'#c8102e')

NATIONS = [  # codigo, nombre, bando, emblema
 ('DEU','Alemania','eje',balken2()),
 ('ITA','Italia','eje',roundel('#009246','#ffffff','#ce2b37')),
 ('FIN','Finlandia','eje',nordic('#ffffff','#003580')),
 ('HUN','Hungría','eje',hstripes('#ce2939','#ffffff','#477050')),
 ('ROU','Rumanía','eje',roundel('#002b7f','#fcd116','#ce1126')),
 ('BGR','Bulgaria','eje',hstripes('#ffffff','#00966e','#d62612')),
 ('GBR','Reino Unido','occ',roundel('#012169','#ffffff','#c8102e')),
 ('FRA','Francia','occ',roundel('#ce1126','#ffffff','#002395')),
 ('USA','EEUU','occ',usa()),
 ('NOR','Noruega','occ',nordic('#ba0c2f','#ffffff','#00205b')),
 ('NLD','Holanda','occ',triangle_nl()),
 ('BEL','Bélgica','occ',roundel('#ef3340','#fdda24','#111111')),
 ('GRC','Grecia','occ',roundel('#0d5eaf','#ffffff','#0d5eaf')),
 ('SUN','URSS','urss',urss_star()),
 ('POL','Polonia','urss',checker()),
 ('YUG','Yugoslavia','urss',hstripes('#0c4076','#ffffff','#c6363c')),
 ('ESP','España','neutral',hstripes('#aa151b','#f1bf00','#f1bf00','#aa151b')),
 ('SWE','Suecia','neutral',nordic('#006aa7','#fecc00')),
 ('CHE','Suiza','neutral',swiss()),
 ('TUR','Turquía','neutral',crescent()),
]
# Neutrales: a que bando pasan segun quien los invada
NEUTRAL_SIDES = {'ESP':['eje','occ'],'SWE':['eje','urss'],'CHE':['eje','occ'],'TUR':['eje','urss']}

# Siluetas de tipo (centradas en 0,0; unos 42 x 30 de caja). Igual para todas las naciones:
# la nacion la dicen el emblema y el codigo. `bg` es el color del cuerpo, para los huecos.
def sil_tierra(ink, bg):  # carro de perfil mirando a la derecha
    return (f'<g fill="{ink}"><rect x="-19" y="1.5" width="37" height="9" rx="4.5"/>'
            f'<path d="M-18 2L-15.5 -3.5H14L17.5 2Z"/><path d="M-9 -3.5L-7 -9.5H5L7.5 -3.5Z"/>'
            f'<rect x="6" y="-8" width="15" height="2.2"/><rect x="-5.5" y="-12" width="4.5" height="2.6"/></g>'
            + ''.join(f'<circle cx="{x}" cy="6" r="2.1" fill="{bg}"/>' for x in (-14, -8.5, -3, 2.5, 8, 13.3)))

def sil_naval(ink, bg):  # buque de guerra de perfil: torres a proa y popa, puente y chimenea
    return (f'<g fill="{ink}"><path d="M-22 0.5L22 -0.5L17.5 8.5H-17Z"/>'
            f'<rect x="-6" y="-6" width="10" height="7"/><rect x="-3.5" y="-11.5" width="5" height="5.6"/>'
            f'<path d="M5.5 -7.5H9.5L8.5 0.5H5.5Z"/>'
            f'<rect x="-16" y="-2.5" width="6" height="3"/><rect x="-21" y="-1.9" width="5.5" height="1.3"/>'
            f'<rect x="11" y="-2.5" width="6" height="3"/><rect x="16.5" y="-1.9" width="5.5" height="1.3"/>'
            f'<rect x="-1.6" y="-14.5" width="1.3" height="3.2"/></g>'
            f'<path d="M-15 4.5H14" stroke="{bg}" stroke-width="1" opacity=".55"/>')

def sil_aerea(ink, bg):  # caza en planta, morro arriba
    w = 'M-2.5 -5L-20.5 -2.2L-20.5 1.2L-2.5 2.2Z'
    t = 'M-1.4 8L-8 9.6L-8 12.2L-1.4 11.8Z'
    return (f'<g fill="{ink}"><path d="M0 -15.5C2 -15.5 2.7 -12 2.7 -8L1.6 11H-1.6L-2.7 -8C-2.7 -12 -2 -15.5 0 -15.5Z"/>'
            f'<path d="{w}"/><path d="{w}" transform="scale(-1 1)"/>'
            f'<path d="{t}"/><path d="{t}" transform="scale(-1 1)"/>'
            f'<rect x="-5.5" y="-17" width="11" height="1.3" rx=".6"/></g>'
            f'<ellipse cx="0" cy="-6" rx="1.2" ry="2.6" fill="{bg}"/>')

SIL = {'tierra': (sil_tierra, 44, 1.15), 'naval': (sil_naval, 44, 1.15), 'aerea': (sil_aerea, 46, 1.0)}
def typesym(t, ink, bg):
    fn, cy, k = SIL[t]
    return f'<g transform="translate(32 {cy}) scale({k})">{fn(ink, bg)}</g>'

DEFS = '<defs><clipPath id="ec"><circle r="11"/></clipPath></defs>'
def counter(code, side, typ, emblem, x=0, y=0, extra=''):
    fill, _, ink = SIDES[side]
    return (f'<g transform="translate({x} {y})">{body(side)}'
            f'<g transform="translate(18 18)">{disc(emblem)}</g>'
            f'<text x="47" y="22.5" text-anchor="middle" font-family="Barlow Condensed, Arial Narrow, sans-serif" font-weight="700" font-size="11.5" fill="{ink}">{code}</text>'
            f'{typesym(typ, ink, fill)}{extra}</g>')
def svg(inner, w=64, h=64):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">{DEFS}{inner}</svg>\n'

TYPES=['tierra','naval','aerea']
os.makedirs(OUT, exist_ok=True)
n=0
for code,name,side,emb in NATIONS:
    sides=[side] + NEUTRAL_SIDES.get(code,[])
    for s in sides:
        for t in TYPES:
            fn = f'{code.lower()}-{t}' + ('' if s==side else f'-{s}') + '.svg'
            open(os.path.join(OUT,fn),'w').write(svg(counter(code,s,t,emb))); n+=1
print('fichas', n)

# Hoja resumen: filas por nacion, columnas por tipo; neutrales con sus variantes
F='font-family="Inter, Arial, sans-serif"'
rows=[]; y=70
cell=84
parts=[]
parts.append(f'<rect width="100%" height="100%" fill="#e9dfc4"/>')
parts.append(f'<text x="24" y="40" {F} font-size="22" font-weight="700" fill="#2b2414">Fichas · bando, nación y tipo</text>')
hdr=['Tierra','Mar','Aire']
for i,hn in enumerate(hdr): parts.append(f'<text x="{200+i*cell+32}" y="{y}" text-anchor="middle" {F} font-size="13" fill="#4a4030">{hn}</text>')
y+=14
cur=None
for code,name,side,emb in NATIONS:
    if side!=cur:
        cur=side; y+=10
        parts.append(f'<text x="24" y="{y+14}" {F} font-size="14" font-weight="700" fill="#2b2414">{SIDE_NAME[side]}</text>'); y+=24
    parts.append(f'<text x="24" y="{y+30}" {F} font-size="14" fill="#2b2414">{name}</text><text x="24" y="{y+48}" {F} font-size="11" fill="#5a4f3a">{code}</text>')
    for i,t in enumerate(TYPES): parts.append(counter(code,side,t,emb,200+i*cell,y))
    if code in NEUTRAL_SIDES:
        for k,s in enumerate(NEUTRAL_SIDES[code]):
            parts.append(counter(code,s,'tierra',emb,200+3*cell+24+k*cell,y))
    y+=cell
W=200+5*cell+60
parts.append(f'<text x="{200+3*cell+24}" y="{70}" {F} font-size="13" fill="#4a4030">Al entrar en guerra</text>')
open(os.path.join(OUT,'_hoja.svg'),'w').write(svg(''.join(parts), W, y+20))

# Hoja de estados
E=[]
E.append('<rect width="100%" height="100%" fill="#e9dfc4"/>')
emb=NATIONS[0][3]
labels=['Normal','Seleccionada','Ya movida','Transporta 1','Sin combatir aún']
E.append(counter('DEU','eje','tierra',emb,20,30))
E.append(counter('DEU','eje','tierra',emb,120,30,'<rect x="-3" y="-3" width="70" height="70" rx="6" fill="none" stroke="#d9a441" stroke-width="5"/>'))
E.append(f'<g opacity="0.45">{counter("DEU","eje","tierra",emb,220,30)}</g>')
E.append(counter('GBR','occ','naval',NATIONS[6][3],320,30,'<g transform="translate(58 6)"><circle r="10" fill="#d9a441" stroke="#1a1408" stroke-width="2"/><text y="4.5" text-anchor="middle" font-family="Inter, Arial, sans-serif" font-weight="700" font-size="13" fill="#1a1408">1</text></g>'))
E.append(counter('SUN','urss','tierra',NATIONS[13][3],420,30,'<g transform="translate(58 6)"><circle r="9" fill="#ffffff" stroke="#1a1408" stroke-width="2"/><path d="M-4 0L4 0M1 -3L4 0L1 3" stroke="#1a1408" stroke-width="2" fill="none"/></g>'))
for i,l in enumerate(labels): E.append(f'<text x="{52+i*100}" y="122" text-anchor="middle" {F} font-size="12" fill="#2b2414">{l}</text>')
open(os.path.join(OUT,'_estados.svg'),'w').write(svg(''.join(E), 520, 140))
