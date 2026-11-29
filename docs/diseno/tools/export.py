"""Exporta el lienzo a ficheros estáticos: un PNG por artboard, index.html y README.md.

Uso (desde tools/): python3 export.py ../mocks ../export
Desde la raíz del repo: python3 docs/diseno/tools/export.py docs/diseno/mocks docs/diseno/export

Renderiza cada artboard de mocks/ con Chrome sin interfaz, sustituyendo el runtime del lienzo
por export/shim.js y las imágenes subidas al lienzo por sus ficheros de map/ y counters/.
Solo regenera el PNG de un artboard cuando cambia su contenido (huella en export/manifest.json),
para no reescribir binarios iguales en el historial.

Necesita Google Chrome (o la ruta que indique la variable CHROME) y Pillow.
Las fuentes se cargan de Google Fonts, así que hace falta red al exportar.
"""
import hashlib, html, json, os, re, shutil, subprocess, sys, tempfile
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SHIM = os.path.join(HERE, 'export', 'shim.js')
DESIGN = os.path.normpath(os.path.join(HERE, '..'))
CHROME = os.environ.get('CHROME', '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome')
VERSION = '1'  # súbelo si cambia el render (shim, escala o cuantización) para forzar la regeneración

# Imágenes subidas al lienzo -> fichero de origen en el paquete
BLOBS = {
    '307066c2b3a67ef2262e65ff9f8bc666': 'map/europa-referencia.svg',
    '8b863ce6ad4d33d08163cc234ab4ec59': 'map/escenario-francia-1940.svg',
    '4200a6dc6449bf65628af769d8ff6403': 'map/escenario-barbarroja-1941.svg',
    '19c223e532b55eef431824d9db7fc5dc': 'map/escenario-norte-de-africa.svg',
    '476db681d7d780a69442f78e2ed43a17': 'counters/_hoja.svg',
    'df2dbecb4fff7fc8c4e50272ff9c1bbb': 'counters/_estados.svg',
}
BLOB_RE = re.compile(r'/_blob/([0-9a-f]{32})')
LINK_RE = re.compile(r'href="([A-Za-z]+)\.dc\.html"')


def fingerprint(source, scale):
    h = hashlib.sha256()
    h.update(f'{VERSION}|{scale}|'.encode())
    h.update(source.encode())
    h.update(open(SHIM, 'rb').read())
    for blob in sorted(set(BLOB_RE.findall(source))):
        h.update(open(os.path.join(DESIGN, BLOBS[blob]), 'rb').read())
    return h.hexdigest()


def prepare(source):
    page = source.replace('src="./support.js"', 'src="' + 'file://' + SHIM + '"')
    def blob(m):
        rel = BLOBS.get(m.group(1))
        if rel is None:
            sys.exit(f'imagen del lienzo sin fichero de origen: {m.group(1)} (añádela a BLOBS)')
        return 'file://' + os.path.join(DESIGN, rel)
    return BLOB_RE.sub(blob, page)


def shoot(page, w, h, scale, out):
    with tempfile.TemporaryDirectory() as tmp:
        src = os.path.join(tmp, 'board.html')
        open(src, 'w', encoding='utf-8').write(page)
        raw = os.path.join(tmp, 'shot.png')
        subprocess.run([
            CHROME, '--headless=new', '--disable-gpu', '--hide-scrollbars',
            '--allow-file-access-from-files', f'--force-device-scale-factor={scale}',
            f'--window-size={w},{h}', '--virtual-time-budget=8000',
            f'--screenshot={raw}', 'file://' + src,
        ], check=True, capture_output=True)
        img = Image.open(raw).convert('RGB').crop((0, 0, w * scale, h * scale))
        img.quantize(colors=256, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).save(out, optimize=True)


def main(mocks, out):
    canvas = json.load(open(os.path.join(mocks, 'canvas.json'), encoding='utf-8'))
    os.makedirs(os.path.join(out, 'png'), exist_ok=True)
    manifest_path = os.path.join(out, 'manifest.json')
    manifest = json.load(open(manifest_path)) if os.path.exists(manifest_path) else {}
    boards, changed = [], 0
    for fname, b in canvas['boards'].items():
        name = fname.removesuffix('.dc.html')
        source = open(os.path.join(mocks, fname), encoding='utf-8').read()
        w, h = int(b['w']), int(b['h'])
        scale = 2 if max(w, h) <= 1200 else 1
        png = os.path.join(out, 'png', name + '.png')
        key = fingerprint(source, scale)
        if manifest.get(name) != key or not os.path.exists(png):
            shoot(prepare(source), w, h, scale, png)
            manifest[name] = key
            changed += 1
        links = sorted({l for l in LINK_RE.findall(source) if l != name})
        boards.append({**b, 'name': name, 'links': links})
    for gone in set(manifest) - {b['name'] for b in boards}:
        manifest.pop(gone)
        p = os.path.join(out, 'png', gone + '.png')
        if os.path.exists(p):
            os.remove(p)
    json.dump(manifest, open(manifest_path, 'w'), indent=2, sort_keys=True)
    pages = [(p, sorted([b for b in boards if b['page'] == p['id']], key=lambda b: (b['y'], b['x']))) for p in canvas['pages']]
    open(os.path.join(out, 'index.html'), 'w', encoding='utf-8').write(index_html(pages))
    open(os.path.join(out, 'README.md'), 'w', encoding='utf-8').write(readme(pages))
    print(f'artboards {len(boards)}, regenerados {changed}')


def index_html(pages):
    titles = {b['name']: b['title'] for _, bs in pages for b in bs}
    nav = ''.join(f'<a href="#{p["id"]}">{html.escape(p["name"])}</a>' for p, _ in pages)
    body = []
    for p, bs in pages:
        cards = []
        for b in bs:
            links = ''.join(f'<a href="#{l}">{html.escape(titles.get(l, l))}</a>' for l in b['links'] if l in titles)
            cards.append(
                f'<figure id="{b["name"]}"><a href="png/{b["name"]}.png"><img src="png/{b["name"]}.png" '
                f'alt="{html.escape(b["title"])}" width="{b["w"]}" height="{b["h"]}" loading="lazy"></a>'
                f'<figcaption><strong>{html.escape(b["title"])}</strong><code>{b["name"]}</code>'
                + (f'<span class="to">Lleva a: {links}</span>' if links else '') + '</figcaption></figure>')
        body.append(f'<section id="{p["id"]}"><h2>{html.escape(p["name"])}</h2><div class="grid">{"".join(cards)}</div></section>')
    return f'''<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Lienzo de diseño WWII</title>
<style>
:root{{--bg:#12161c;--surface:#1c222b;--outline:#333d4a;--text:#e8e4d8;--muted:#9aa3ad;--primary:#d9a441}}
*{{box-sizing:border-box}}
body{{margin:0;background:var(--bg);color:var(--text);font:15px/1.5 Inter,system-ui,sans-serif}}
header{{position:sticky;top:0;z-index:1;background:var(--bg);border-bottom:1px solid var(--outline);padding:12px 16px;display:flex;flex-wrap:wrap;gap:8px 20px;align-items:baseline}}
header h1{{margin:0;font-size:20px}}
header nav{{display:flex;flex-wrap:wrap;gap:4px 16px}}
a{{color:var(--primary)}}
main{{padding:16px;max-width:1600px;margin:0 auto}}
p.note{{color:var(--muted);max-width:70ch}}
h2{{margin:32px 0 12px;font-size:18px}}
.grid{{display:flex;flex-wrap:wrap;gap:24px;align-items:flex-start}}
figure{{margin:0;background:var(--surface);border:1px solid var(--outline);border-radius:10px;padding:10px;max-width:100%}}
figure img{{display:block;max-width:100%;height:auto;max-height:80vh;width:auto}}
figcaption{{display:flex;flex-direction:column;gap:2px;margin-top:8px;font-size:13px;max-width:420px}}
figcaption code{{color:var(--muted)}}
.to a{{margin-right:10px;white-space:nowrap}}
figure:target{{outline:2px solid var(--primary)}}
</style>
</head>
<body>
<header><h1>Lienzo de diseño</h1><nav>{nav}</nav></header>
<main>
<p class="note">Copia estática del lienzo, generada con <code>tools/export.py</code> desde <code>mocks/</code>. Manda <code>DESIGN.md</code>; el índice de pantallas e issues está en <code>HANDOFF.md</code> y el mapa de navegación en <code>navegacion.md</code>. Cifras, turnos y nombres de los mocks son ilustrativos.</p>
{"".join(body)}
</main>
</body>
</html>
'''


def readme(pages):
    lines = ['# Lienzo exportado', '',
             'Copia estática del lienzo: un PNG por artboard. Se genera con `../tools/export.py`; no se edita a mano.',
             'Abre `index.html` en el navegador para verlo con navegación entre pantallas.', '']
    for p, bs in pages:
        lines += [f'## {p["name"]}', '']
        for b in bs:
            lines += [f'### {b["title"]} (`{b["name"]}`)', '', f'![{b["title"]}](png/{b["name"]}.png)', '']
    return '\n'.join(lines)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
