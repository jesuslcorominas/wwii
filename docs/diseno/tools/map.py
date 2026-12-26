"""Mapa de referencia de estilo: geografia Natural Earth 1:50m (dominio publico),
proyeccion Lambert conica conforme, rejilla hexagonal pointy-top propia.
Uso: python3 -I map.py <dir_ne> <dir_salida>"""
import json, math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from proj import P

NE, OUT = sys.argv[1], sys.argv[2]
os.makedirs(OUT, exist_ok=True)

# ---------------- parametros de rejilla ----------------
HEX_W = 110.0                     # km entre lados opuestos (ancho del hex pointy-top)
R_HEX = HEX_W / math.sqrt(3)      # radio (centro-vertice)
ROW_H = 1.5 * R_HEX
X_MIN, X_MAX = -2460.0, 2200.0
Y_MIN, Y_MAX = -2240.0, 2420.0
S = 0.5                            # px por km en el SVG de referencia
COLS = int((X_MAX - X_MIN) / HEX_W)
ROWS = int((Y_MAX - Y_MIN - 2 * R_HEX) / ROW_H) + 1
W_PX = (COLS * HEX_W + HEX_W / 2) * S
H_PX = ((ROWS - 1) * ROW_H + 2 * R_HEX) * S

def hex_center_km(i, j):
    return X_MIN + HEX_W / 2 + (i + 0.5 * (j % 2)) * HEX_W, Y_MAX - R_HEX - j * ROW_H
def to_px(x, y):
    return (x - X_MIN) * S, (Y_MAX - y) * S
def hex_pts_px(i, j, scale=1.0):
    cx, cy = to_px(*hex_center_km(i, j)); r = R_HEX * S * scale
    return [(cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a))) for a in (-90, -30, 30, 90, 150, 210)]
def path_of(pts, close=True):
    return 'M' + 'L'.join(f'{x:.1f} {y:.1f}' for x, y in pts) + ('Z' if close else '')

# ---------------- geometria ----------------
def load(name):
    return json.load(open(os.path.join(NE, name + '.geojson')))['features']
def rings_of(geom):
    t, c = geom['type'], geom['coordinates']
    if t == 'Polygon': return [c]
    if t == 'MultiPolygon': return c
    return []
def lines_of(geom):
    t, c = geom['type'], geom['coordinates']
    if t == 'LineString': return [c]
    if t == 'MultiLineString': return c
    return []
def in_bbox(ring):
    return any(-28 < lo < 62 and 20 < la < 76 for lo, la in ring)
def proj_ring(ring, tol=4.0):
    out = []; last = None
    for lo, la in ring:
        p = P(lo, la)
        if last is None or math.dist(p, last) >= tol:
            out.append(p); last = p
    return out
def pip(pt, ring):
    x, y = pt; inside = False; n = len(ring)
    for k in range(n):
        x1, y1 = ring[k]; x2, y2 = ring[(k + 1) % n]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            inside = not inside
    return inside
class Poly:
    def __init__(self, rings):
        self.rings = rings
        xs = [p[0] for p in rings[0]]; ys = [p[1] for p in rings[0]]
        self.bb = (min(xs), min(ys), max(xs), max(ys))
    def contains(self, pt):
        x, y = pt; a, b, c, d = self.bb
        if not (a <= x <= c and b <= y <= d): return False
        if not pip(pt, self.rings[0]): return False
        return not any(pip(pt, h) for h in self.rings[1:])

land = []
for f in load('ne_50m_land'):
    for poly in rings_of(f['geometry']):
        if in_bbox(poly[0]):
            land.append(Poly([proj_ring(r) for r in poly]))
countries = []
for f in load('ne_50m_admin_0_countries'):
    a3 = f['properties'].get('ADM0_A3')
    for poly in rings_of(f['geometry']):
        if in_bbox(poly[0]):
            countries.append((a3, Poly([proj_ring(r, 6) for r in poly])))
lakes = []
for f in load('ne_50m_lakes'):
    if f['properties'].get('scalerank', 9) <= 4:
        for poly in rings_of(f['geometry']):
            if in_bbox(poly[0]): lakes.append(Poly([proj_ring(r) for r in poly]))
RIVERS = {'Rhine', 'Danube', 'Elbe', 'Oder', 'Vistula', 'Dnipro', 'Dnieper', 'Don', 'Volga', 'Dniester',
          'Seine', 'Loire', 'Rhône', 'Po', 'Neman', 'Daugava', 'Nile', 'Ebro', 'Tagus', 'Western Dvina',
          'Bug', 'Western Bug', 'Southern Bug', 'Prut', 'Tisza', 'Sava', 'Dvina', 'Northern Dvina', 'Desna', 'Oka'}
rivers = []
for f in load('ne_50m_rivers_lake_centerlines'):
    nm = f['properties'].get('name_en') or f['properties'].get('name') or ''
    if nm in RIVERS:
        for ln in lines_of(f['geometry']):
            if in_bbox(ln): rivers.append(proj_ring(ln, 6))

# ---------------- naciones (aprox. 1939, solo referencia de estilo) ----------------
A3 = {
 'DEU':'DEU','AUT':'DEU','CZE':'DEU','SVK':'DEU','POL':'POL','LTU':'SUN','LVA':'SUN','EST':'SUN','BLR':'SUN',
 'UKR':'SUN','MDA':'SUN','RUS':'SUN','KAZ':'SUN','GEO':'SUN','ARM':'SUN','AZE':'SUN',
 'ITA':'ITA','SMR':'ITA','VAT':'ITA','ALB':'ITA','LBY':'ITA','MLT':'GBR',
 'FRA':'FRA','MCO':'FRA','AND':'FRA','MAR':'FRA','DZA':'FRA','TUN':'FRA','SYR':'FRA','LBN':'FRA',
 'GBR':'GBR','EGY':'GBR','ISR':'GBR','PSX':'GBR','PSE':'GBR','JOR':'GBR','CYP':'GBR','CYN':'GBR','GIB':'GBR',
 'IRL':'IRL','NLD':'NLD','BEL':'BEL','LUX':'BEL','DNK':'DNK','NOR':'NOR','SWE':'SWE','FIN':'FIN','ALD':'FIN',
 'CHE':'CHE','LIE':'CHE','ESP':'ESP','PRT':'ESP','HUN':'HUN','ROU':'ROU','BGR':'BGR','GRC':'GRC',
 'SRB':'YUG','HRV':'YUG','BIH':'YUG','MNE':'YUG','MKD':'YUG','SVN':'YUG','KOS':'YUG','TUR':'TUR',
}
SIDE = {'DEU':'eje','ITA':'eje','FIN':'eje','HUN':'eje','ROU':'eje','BGR':'eje',
        'GBR':'occ','FRA':'occ','NOR':'occ','NLD':'occ','BEL':'occ','GRC':'occ','DNK':'occ',
        'SUN':'urss','POL':'urss','YUG':'urss','ESP':'neutral','SWE':'neutral','CHE':'neutral','TUR':'neutral','IRL':'neutral'}
TINT = {'eje':('#2c3137',0.24),'occ':('#3a6fb0',0.34),'urss':('#ea7550',0.32),'neutral':('#c9a23f',0.30)}

def nation_at(pt, lonlat):
    lo, la = lonlat
    for a3, poly in countries:
        if poly.contains(pt):
            n = A3.get(a3)
            if a3 == 'RUS' and lo < 23 and la > 54: n = 'DEU'      # Prusia Oriental
            if n in ('FRA','ITA') and lo < 25 and la < 30.8: return None   # Sahara fuera de juego
            if n == 'GBR' and lo > 24 and la < 29.3: return None
            return n
    return None

# inversa aproximada para lon/lat del centro (busqueda local)
def inv(x, y):
    lo, la = 18.0, 50.0
    for _ in range(40):
        px, py = P(lo, la); dx, dy = x - px, y - py
        if abs(dx) < 0.5 and abs(dy) < 0.5: break
        e = 0.01; ax = (P(lo + e, la)[0] - px) / e; by = (P(lo, la + e)[1] - py) / e
        lo += dx / ax; la += dy / by
    return lo, la

hexes = {}
for j in range(ROWS):
    for i in range(COLS):
        c = hex_center_km(i, j)
        samples = [c] + [(c[0] + 0.5 * R_HEX * math.cos(math.radians(a)), c[1] + 0.5 * R_HEX * math.sin(math.radians(a))) for a in range(30, 390, 60)]
        landn = sum(1 for s in samples if any(p.contains(s) for p in land) and not any(l.contains(s) for l in lakes))
        is_land = landn >= 4
        nat = nation_at(c, inv(*c)) if is_land else None
        if is_land and nat is None:
            # centro en mar o sin pais: toma el pais de alguna muestra
            for s in samples[1:]:
                nat = nation_at(s, inv(*s))
                if nat: break
        hexes[(i, j)] = {'land': is_land, 'nat': nat, 'll': inv(*c)}

# montanas: (lon, lat, radio km)
MOUNT = [(6.8,45.9,90),(8.5,46.4,90),(10.3,46.5,90),(12.3,47.0,90),(14.0,47.2,70),(0.5,42.7,80),(-1.0,42.9,60),(2.0,42.5,50),
 (19.5,49.3,70),(22.5,49.0,60),(24.5,47.8,70),(25.6,46.5,70),(25.2,45.4,70),(23.0,45.4,60),(17.8,44.0,90),(19.5,42.7,70),(16.5,44.8,60),
 (24.0,42.7,70),(25.5,42.7,60),(21.3,40.0,70),(22.0,39.0,60),(12.5,43.5,70),(14.3,41.8,70),(16.0,39.5,60),
 (8.0,61.5,120),(10.5,63.8,100),(14.5,66.5,110),(17.5,68.5,100),(-5.5,31.5,120),(-2.5,33.0,100),(3.5,36.2,80),(7.0,35.2,70),
 (33.5,37.5,110),(36.5,38.5,100),(40.0,39.5,110),(43.5,42.8,140),(30.0,40.0,60),(-4.0,40.6,60),(-3.5,37.1,60),(-4.8,57.0,90),(34.2,44.7,40)]
def is_mount(ll, c):
    for lo, la, r in MOUNT:
        if math.dist(c, P(lo, la)) <= r: return True
    return False
for k, h in hexes.items():
    h['mount'] = h['land'] and h['nat'] is not None and is_mount(h['ll'], hex_center_km(*k))

# ciudades: nombre, lon, lat, tipo (N=capital nacion, T=capital territorio, C=ciudad), objetivo
CITIES = [
 ('Londres',-0.13,51.51,'N',1),('Liverpool',-2.98,53.41,'C',1),('Glasgow',-4.25,55.86,'C',0),('Dublín',-6.26,53.35,'N',0),
 ('París',2.35,48.86,'N',1),('Marsella',5.37,43.3,'C',1),('Burdeos',-0.58,44.84,'C',0),('Brest',-4.49,48.39,'C',0),
 ('Bruselas',4.35,50.85,'N',0),('Amberes',4.4,51.22,'C',1),('Ámsterdam',4.9,52.37,'N',0),('Róterdam',4.48,51.92,'C',0),
 ('Copenhague',12.57,55.68,'N',0),('Oslo',10.75,59.91,'N',0),('Narvik',17.43,68.44,'C',1),('Trondheim',10.4,63.43,'C',0),('Bergen',5.32,60.39,'C',0),
 ('Estocolmo',18.07,59.33,'N',0),('Helsinki',24.94,60.17,'N',1),
 ('Berlín',13.4,52.52,'N',1),('Hamburgo',9.99,53.55,'C',1),('Essen',7.01,51.46,'C',1),('Múnich',11.58,48.14,'C',0),('Viena',16.37,48.21,'C',1),
 ('Praga',14.42,50.08,'C',0),('Königsberg',20.5,54.7,'C',0),
 ('Roma',12.5,41.9,'N',1),('Milán',9.19,45.46,'C',1),('Nápoles',14.27,40.85,'C',0),('Palermo',13.36,38.12,'C',0),('Tirana',19.82,41.33,'T',0),
 ('Berna',7.45,46.95,'N',0),('Madrid',-3.7,40.42,'N',0),('Barcelona',2.17,41.39,'C',0),('Sevilla',-5.98,37.39,'C',0),('Lisboa',-9.14,38.72,'C',0),
 ('Gibraltar',-5.35,36.14,'T',1),('Malta',14.51,35.9,'T',1),
 ('Varsovia',21.01,52.23,'N',1),('Budapest',19.04,47.5,'N',1),('Bucarest',26.1,44.43,'N',0),('Ploiești',26.02,44.94,'C',1),('Sofía',23.32,42.7,'N',0),
 ('Belgrado',20.46,44.82,'N',1),('Atenas',23.73,37.98,'N',1),
 ('Moscú',37.62,55.75,'N',1),('Leningrado',30.3,59.94,'C',1),('Stalingrado',44.5,48.7,'C',1),('Kiev',30.52,50.45,'C',1),('Smolensk',32.05,54.78,'C',1),
 ('Stalino',37.8,48.0,'C',1),('Sebastopol',33.52,44.6,'C',1),('Grozni',45.69,43.32,'C',1),('Murmansk',33.08,68.97,'C',1),
 ('Járkov',36.23,49.99,'C',0),('Kursk',36.19,51.73,'C',0),('Minsk',27.56,53.9,'C',0),('Riga',24.1,56.95,'C',0),('Odesa',30.73,46.48,'C',0),
 ('Rostov',39.7,47.23,'C',0),('Arcángel',40.54,64.54,'C',0),('Gorki',44.0,56.33,'C',0),('Vorónezh',39.2,51.67,'C',0),
 ('Ankara',32.85,39.93,'N',0),('Estambul',28.98,41.01,'C',0),('Esmirna',27.14,38.42,'C',0),('Damasco',36.29,33.51,'T',0),('Beirut',35.5,33.89,'T',0),
 ('Jerusalén',35.22,31.77,'T',0),('Amán',35.93,31.95,'T',0),
 ('Suez',32.55,29.97,'C',1),('El Cairo',31.24,30.04,'T',0),('Alejandría',29.92,31.2,'C',0),('Tobruk',23.96,32.08,'C',1),('Bengasi',20.07,32.12,'C',0),
 ('Trípoli',13.19,32.89,'T',1),('Túnez',10.18,36.81,'T',0),('Argel',3.06,36.75,'T',1),('Orán',-0.64,35.7,'C',0),('Rabat',-6.84,34.02,'T',0),
 ('Casablanca',-7.59,33.57,'C',0),
]
STRAITS = [('Gibraltar',-5.6,35.95),('Dover',1.45,51.0),('Øresund',12.9,56.35),('Sicilia',15.6,38.25),('Dardanelos',26.4,40.2),('Bósforo',29.05,41.15),('Kerch',36.5,45.3)]
SEAS = [('OCÉANO ATLÁNTICO',-17,46,0),('MAR DEL NORTE',3.5,56.5,0),('MAR BÁLTICO',19.2,57.8,-25),('MAR MEDITERRÁNEO',17.5,35.0,0),
        ('MAR NEGRO',34.0,43.3,0),('MAR DE NORUEGA',2,66,0),('MAR TIRRENO',11.3,39.6,0),('MAR EGEO',25.0,38.6,0),('GOLFO DE BOTNIA',20.5,63.2,-55)]

# ---------------- dibujo ----------------
INK='#2b2414'; PAPER='#ece3c9'; SEA='#a7c1cb'; SEA_DEEP='#93b1bd'; COAST='#5f5238'; RIVER='#4a7c92'
FONT="'Barlow Condensed','Arial Narrow',Arial,sans-serif"

def build(view=None, region=None, title=None):
    """view=(x,y,w,h) en px; region=set de hexes jugables (resto atenuado)."""
    o = []
    vx, vy, vw, vh = view or (0, 0, W_PX, H_PX)
    o.append(f'<svg xmlns="http://www.w3.org/2000/svg" width="{vw:.0f}" height="{vh:.0f}" viewBox="{vx:.1f} {vy:.1f} {vw:.1f} {vh:.1f}">')
    o.append('<defs>')
    o.append('<clipPath id="land">' + ''.join(f'<path d="{path_of([to_px(*p) for p in pl.rings[0]])}"/>' for pl in land) + '</clipPath>')
    o.append(f'<pattern id="hatch" width="8" height="8" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><rect width="8" height="8" fill="#d8d0b8"/><path d="M0 0V8" stroke="#b9ae90" stroke-width="2.5"/></pattern>')
    o.append('</defs>')
    o.append(f'<rect x="{vx}" y="{vy}" width="{vw}" height="{vh}" fill="{SEA}"/>')
    # rejilla en el mar, muy suave
    sea_grid = ''.join(path_of(hex_pts_px(*k)) for k, h in hexes.items() if not h['land'])
    o.append(f'<path d="{sea_grid}" fill="none" stroke="#ffffff" stroke-opacity="0.28" stroke-width="0.6"/>')
    # tierra
    o.append('<g fill="%s" stroke="none">' % PAPER + ''.join(f'<path d="{path_of([to_px(*p) for p in pl.rings[0]])}"/>' for pl in land) + '</g>')
    # tinte de control por hex (recortado a la costa)
    groups = {}
    for k, h in hexes.items():
        if h['land'] and h['nat']:
            groups.setdefault(SIDE.get(h['nat']), []).append(path_of(hex_pts_px(*k)))
    o.append('<g clip-path="url(#land)">')
    for side, paths in groups.items():
        if side is None: continue
        col, op = TINT[side]
        o.append(f'<path d="{"".join(paths)}" fill="{col}" fill-opacity="{op}"/>')
    off = [path_of(hex_pts_px(*k)) for k, h in hexes.items() if h['land'] and not h['nat']]
    o.append(f'<path d="{"".join(off)}" fill="url(#hatch)"/>')
    land_grid = ''.join(path_of(hex_pts_px(*k)) for k, h in hexes.items() if h['land'])
    o.append(f'<path d="{land_grid}" fill="none" stroke="{INK}" stroke-opacity="0.22" stroke-width="0.7"/>')
    o.append('</g>')
    # lagos
    o.append(f'<g fill="{SEA}" stroke="{COAST}" stroke-width="0.8">' + ''.join(f'<path d="{path_of([to_px(*p) for p in pl.rings[0]])}"/>' for pl in lakes) + '</g>')
    # costa
    o.append(f'<g fill="none" stroke="{COAST}" stroke-width="1.1" stroke-linejoin="round">' + ''.join(f'<path d="{path_of([to_px(*p) for p in pl.rings[0]])}"/>' for pl in land) + '</g>')
    # rios
    o.append(f'<g fill="none" stroke="{RIVER}" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">' + ''.join(f'<path d="{path_of([to_px(*p) for p in r], False)}"/>' for r in rivers) + '</g>')
    # fronteras por lados de hex
    def nb(i, j, d):
        even = j % 2 == 0
        return {0:(i+1,j), 1:(i if even else i+1, j+1), 2:(i-1 if even else i, j+1)}[d]
    edge_v = {0:(1,2), 1:(2,3), 2:(3,4)}   # E, SE, SW
    nat_b, side_b = [], []
    for (i, j), h in hexes.items():
        if not (h['land'] and h['nat']): continue
        pts = hex_pts_px(i, j)
        for d in range(3):
            n2 = hexes.get(nb(i, j, d))
            if not n2 or not (n2['land'] and n2['nat']) or n2['nat'] == h['nat']: continue
            a, b = edge_v[d]; seg = f'M{pts[a][0]:.1f} {pts[a][1]:.1f}L{pts[b][0]:.1f} {pts[b][1]:.1f}'
            (side_b if SIDE.get(n2['nat']) != SIDE.get(h['nat']) else nat_b).append(seg)
    o.append(f'<path d="{"".join(nat_b)}" stroke="{INK}" stroke-opacity="0.55" stroke-width="1.3" stroke-dasharray="4 3" fill="none"/>')
    o.append(f'<path d="{"".join(side_b)}" stroke="{INK}" stroke-opacity="0.85" stroke-width="2.4" stroke-linecap="round" fill="none"/>')
    # montanas
    m = []
    for k, h in hexes.items():
        if h['mount']:
            cx, cy = to_px(*hex_center_km(*k))
            m.append(f'M{cx-9:.1f} {cy+5:.1f}l5 -8l3 4l3 -6l7 10')
    o.append(f'<path d="{"".join(m)}" fill="none" stroke="#6e5c3a" stroke-width="1.5" stroke-linejoin="round" stroke-linecap="round"/>')
    # estrechos
    for nm, lo, la in STRAITS:
        cx, cy = to_px(*P(lo, la))
        o.append(f'<g transform="translate({cx:.1f} {cy:.1f})"><circle r="7" fill="#ffffff" stroke="{RIVER}" stroke-width="1.6"/><path d="M-3.5 0H3.5M1 -2.5L3.5 0L1 2.5M-1 -2.5L-3.5 0L-1 2.5" stroke="{RIVER}" stroke-width="1.4" fill="none"/></g>')
    # mares
    for nm, lo, la, rot in SEAS:
        cx, cy = to_px(*P(lo, la))
        o.append(f'<text x="{cx:.1f}" y="{cy:.1f}" transform="rotate({rot} {cx:.1f} {cy:.1f})" text-anchor="middle" font-family="{FONT}" font-style="italic" font-size="15" letter-spacing="3" fill="#2a4b5a">{nm}</text>')
    # ciudades
    for nm, lo, la, t, obj in CITIES:
        cx, cy = to_px(*P(lo, la))
        g = [f'<g transform="translate({cx:.1f} {cy:.1f})">']
        if obj: g.append('<circle r="8.5" fill="none" stroke="#b07f1e" stroke-width="2"/>')
        if t == 'N':
            g.append(f'<circle r="6" fill="{INK}"/><path d="M0 -4.2L1.2 -1.3L4.2 -1.3L1.8 0.6L2.6 3.6L0 1.9L-2.6 3.6L-1.8 0.6L-4.2 -1.3L-1.2 -1.3Z" fill="{PAPER}"/>')
        elif t == 'T':
            g.append(f'<rect x="-4" y="-4" width="8" height="8" fill="{INK}" transform="rotate(45)"/>')
        else:
            g.append(f'<circle r="3.6" fill="{INK}"/>')
        size = 14 if t == 'N' else 12
        weight = 700 if t == 'N' else 600
        lab = nm.upper() if t == 'N' else nm
        # junto al borde derecho, la etiqueta va a la izquierda para no cortarse
        at = 'x="-11" text-anchor="end"' if cx > W_PX - 60 else 'x="11"'
        g.append(f'<text {at} y="4.5" font-family="{FONT}" font-size="{size}" font-weight="{weight}" fill="{INK}" stroke="{PAPER}" stroke-width="3" paint-order="stroke" stroke-linejoin="round">{lab}</text>')
        g.append('</g>'); o.append(''.join(g))
    # zona fuera de escenario
    if region is not None:
        outside = ''.join(path_of(hex_pts_px(*k)) for k in hexes if k not in region)
        o.append(f'<path d="{outside}" fill="#e9e4d6" fill-opacity="0.72"/>')
        # contorno de la zona jugable
        edges = []
        for (i, j) in region:
            pts = hex_pts_px(i, j)
            even = j % 2 == 0
            nbs = [(i+1,j),(i if even else i+1,j+1),(i-1 if even else i,j+1),(i-1,j),(i-1 if even else i,j-1),(i if even else i+1,j-1)]
            for d, q in enumerate(nbs):
                if q not in region:
                    a, b = (1,2,3,4,5,0)[d], (2,3,4,5,0,1)[d]
                    edges.append(f'M{pts[a][0]:.1f} {pts[a][1]:.1f}L{pts[b][0]:.1f} {pts[b][1]:.1f}')
        o.append(f'<path d="{"".join(edges)}" stroke="#b07f1e" stroke-width="3" fill="none" stroke-linecap="round"/>')
    o.append('</svg>')
    return '\n'.join(o)

open(os.path.join(OUT, 'europa-referencia.svg'), 'w').write(build())

SCEN = {
 'francia-1940': [(-5.6,42.3),(11.8,42.3),(11.8,53.6),(-5.6,53.6)],
 'barbarroja-1941': [(14.0,43.6),(40.5,43.6),(40.5,61.2),(14.0,61.2)],
 'norte-de-africa': [(8.0,29.4),(37.0,29.4),(37.0,38.6),(8.0,38.6)],
}
frames = {}
for name, box in SCEN.items():
    dens = []
    for k in range(4):
        (a, b), (c, d) = box[k], box[(k + 1) % 4]
        for t in range(20): dens.append(P(a + (c - a) * t / 20, b + (d - b) * t / 20))
    region = {k for k in hexes if pip(hex_center_km(*k), dens)}
    xs = [to_px(*hex_center_km(*k))[0] for k in region]; ys = [to_px(*hex_center_km(*k))[1] for k in region]
    pad = 40; x0, x1, y0, y1 = min(xs) - pad, max(xs) + pad, min(ys) - pad, max(ys) + pad
    # encuadre de camara 2.16:1 (movil horizontal) centrado en la region
    w, h = x1 - x0, y1 - y0; ar = 844 / 390
    if w / h < ar: nw = h * ar; x0 -= (nw - w) / 2; w = nw
    else: nh = w / ar; y0 -= (nh - h) / 2; h = nh
    if w > W_PX: w = W_PX; h = w / ar
    if h > H_PX: h = H_PX; w = h * ar
    x0 = max(0, min(x0, W_PX - w)); y0 = max(0, min(y0, H_PX - h))
    frames[name] = (x0, y0, w, h, len(region))
    open(os.path.join(OUT, f'escenario-{name}.svg'), 'w').write(build((x0, y0, w, h), region))

land_hexes = sum(1 for h in hexes.values() if h['land'] and h['nat'])
json.dump({'cols': COLS, 'rows': ROWS, 'hex_km': HEX_W, 'land_hexes_jugables': land_hexes,
           'total_hexes': len(hexes), 'px_por_km': S, 'size_px': [round(W_PX), round(H_PX)],
           'escenarios': {k: {'frame_px': [round(v) for v in f[:4]], 'hexes': f[4]} for k, f in frames.items()}},
          open(os.path.join(OUT, 'map-stats.json'), 'w'), indent=1, ensure_ascii=False)
print(open(os.path.join(OUT, 'map-stats.json')).read())
