"""Genera docs/diseno/tokens/tokens.json (formato DTCG 2025.10) desde la cabecera YAML de DESIGN.md.

Uso: python3 tokens.py ../DESIGN.md ../tokens/tokens.json
Necesita PyYAML. Los alias {grupo.nombre} se conservan tal cual (sintaxis DTCG).

Sigue la especificación estable DTCG 2025.10 (módulos Format y Color):
- Los colores son objetos {colorSpace: "srgb", components, hex}; transparente lleva alpha 0.
- Las dimensiones son {value, unit} y solo admiten px y rem. DESIGN.md mide en dp y sp, así que se
  emite px (1 dp = 1 sp = 1 px en la densidad de referencia, mdpi) y la medida original se guarda
  en $extensions["com.wwii.compose"] para que el tema de Compose use la unidad correcta.
- Las duraciones son {value, unit: "ms"}.
- Los estilos de typography llevan siempre las cinco propiedades. El interletrado en em se pasa a
  px con el tamaño de su estilo y conserva el em en la extensión; sin interletrado, 0 px.
  Un fontSize sin unidad son unidades de la rejilla de la ficha (components.counter.size): sale en
  px sobre la ficha a tamaño de rejilla y la extensión guarda "<valor>/<rejilla>".
Ver ../tokens/README.md. validate_tokens.py comprueba el resultado.

Los tokens de movimiento reflejan la tabla «Movimiento» de DESIGN.md: si cambia una, cambia la otra.
"""
import json, re, sys

EXT = 'com.wwii.compose'
DIM = re.compile(r'^(-?\d+(?:\.\d+)?)(dp|sp)$')
EM = re.compile(r'^(-?\d+(?:\.\d+)?)em$')
HEX = re.compile(r'^#([0-9a-fA-F]{6})$')
TYPO_KEYS = ('fontFamily', 'fontSize', 'fontWeight', 'letterSpacing', 'lineHeight')
DASH = re.compile(r'^\d+(?:\.\d+)?(?: \d+(?:\.\d+)?)+$')


def num(x):
    x = round(float(x), 2)
    return int(x) if x == int(x) else x


def px(n):
    return {'value': num(n), 'unit': 'px'}


def ms(n):
    return {'value': n, 'unit': 'ms'}


def color(hex6, alpha=None):
    h = hex6.lower()
    value = {'colorSpace': 'srgb',
             'components': [round(int(h[i:i + 2], 16) / 255, 4) for i in (1, 3, 5)],
             'hex': h}
    if alpha is not None:
        value['alpha'] = alpha
    return {'$type': 'color', '$value': value}


def typed(key, value):
    if isinstance(value, str) and value.startswith('#'):
        if not HEX.match(value):
            sys.exit(f'color no admitido (solo #rrggbb): {key}: {value}')
        return color(value)
    if value == 'transparent':
        return color('#000000', alpha=0)
    if isinstance(value, str) and DIM.match(value):
        n, _ = DIM.match(value).groups()
        return {'$type': 'dimension', '$value': px(n), '$extensions': {EXT: value}}
    if key.endswith('Dash') and isinstance(value, str) and DASH.match(value):
        return {'$type': 'strokeStyle', '$value': {'dashArray': [px(p) for p in value.split()], 'lineCap': 'butt'},
                '$extensions': {EXT: ' '.join(p + 'dp' for p in value.split())}}
    if isinstance(value, (int, float)) and not isinstance(value, bool):
        return {'$type': 'number', '$value': value}
    if isinstance(value, str) and value.startswith('{') and value.endswith('}'):
        return {'$value': value}  # alias: hereda el tipo del token al que apunta
    sys.exit(f'valor sin tipo DTCG: {key}: {value!r}')


def group(d):
    return {k: (group(v) if isinstance(v, dict) else typed(k, v)) for k, v in d.items()}


def typography(name, spec, grid):
    value, original = {}, {}
    for key in ('fontFamily', 'fontWeight', 'lineHeight'):
        if key not in spec:
            sys.exit(f'typography.{name}: falta {key}')
        value[key] = spec[key]
    size = spec.get('fontSize')
    m = DIM.match(str(size))
    if m:
        size = float(m.group(1))
        original['fontSize'] = spec['fontSize']
    elif isinstance(size, (int, float)) and not isinstance(size, bool):
        original['fontSize'] = f'{num(size)}/{grid}'
    else:
        sys.exit(f'typography.{name}: fontSize no admitido: {size!r}')
    value['fontSize'] = px(size)
    spacing = spec.get('letterSpacing')
    if spacing is None:
        value['letterSpacing'] = px(0)
    else:
        m = EM.match(str(spacing))
        if not m:
            sys.exit(f'typography.{name}: letterSpacing debe ir en em: {spacing!r}')
        value['letterSpacing'] = px(float(m.group(1)) * size)
        original['letterSpacing'] = spacing
    for extra in sorted(set(spec) - set(TYPO_KEYS)):  # p. ej. textTransform o fontStyle, que DTCG no recoge
        original[extra] = spec[extra]
    token = {'$type': 'typography', '$value': {k: value[k] for k in TYPO_KEYS}}
    if original:
        token['$extensions'] = {EXT: original}
    return token


def build(front):
    """Construye el documento DTCG a partir de la cabecera ya leída de DESIGN.md."""
    grid = front.get('components', {}).get('counter', {}).get('size', 64)
    out = {'$description': 'Generado desde DESIGN.md con tools/tokens.py (DTCG 2025.10). No editar a mano. '
                           'Medidas en px (1 dp = 1 px); la unidad de Compose está en $extensions["com.wwii.compose"].'}
    for key in ('colors', 'rounded', 'spacing', 'components'):
        out[key] = group(front.get(key, {}))
    out['typography'] = {name: typography(name, spec, grid) for name, spec in front.get('typography', {}).items()}
    out['motion'] = {
        'easing': {
            'standard': {'$type': 'cubicBezier', '$value': [0.2, 0, 0, 1]},
            'decelerate': {'$type': 'cubicBezier', '$value': [0, 0, 0, 1]},
            'accelerate': {'$type': 'cubicBezier', '$value': [0.3, 0, 1, 1]},
        },
        'duration': {
            'press': {'$type': 'duration', '$value': ms(100)},
            'enter': {'$type': 'duration', '$value': ms(250)},
            'exit': {'$type': 'duration', '$value': ms(200)},
            'counter-per-hex': {'$type': 'duration', '$value': ms(120)},
            'counter-max': {'$type': 'duration', '$value': ms(600)},
            'dice': {'$type': 'duration', '$value': ms(600)},
            'screen': {'$type': 'duration', '$value': ms(300)},
        },
    }
    return out


def front_matter(path):
    import yaml  # solo hace falta para leer DESIGN.md
    with open(path, encoding='utf-8') as f:
        text = f.read()
    return yaml.safe_load(text.split('---')[1])


def render(doc):
    return json.dumps(doc, ensure_ascii=False, indent=2) + '\n'


def main(src, dst):
    doc = build(front_matter(src))
    with open(dst, 'w', encoding='utf-8') as f:
        f.write(render(doc))
    print('tokens', sum(len(v) for k, v in doc.items() if isinstance(v, dict)))


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
