"""Genera docs/diseno/tokens/tokens.json (formato DTCG) desde la cabecera YAML de DESIGN.md.

Uso: python3 tokens.py ../DESIGN.md ../tokens/tokens.json
Necesita PyYAML. Los alias {grupo.nombre} se conservan tal cual (sintaxis DTCG).

DTCG solo admite px y rem en las dimensiones. DESIGN.md mide en dp y sp, así que se emite px
(1 dp = 1 sp = 1 px en la densidad de referencia, mdpi) y la medida original se guarda en
$extensions["com.wwii.compose"] para que el tema de Compose use la unidad correcta. El interletrado
en em se pasa a px con el tamaño de su estilo y conserva el em en la misma extensión.
Ver ../tokens/README.md.

Los tokens de movimiento reflejan la tabla «Movimiento» de DESIGN.md: si cambia una, cambia la otra.
"""
import json, re, sys
import yaml

EXT = 'com.wwii.compose'
DIM = re.compile(r'^(-?\d+(?:\.\d+)?)(dp|sp)$')
EM = re.compile(r'^(-?\d+(?:\.\d+)?)em$')
TYPO_KEYS = {'fontFamily', 'fontSize', 'fontWeight', 'lineHeight', 'letterSpacing'}
DASH = re.compile(r'^\d+(?:\.\d+)?(?: \d+(?:\.\d+)?)+$')


def num(x):
    x = round(float(x), 2)
    return int(x) if x == int(x) else x


def typed(key, value):
    if isinstance(value, str) and value.startswith('#'):
        return {'$type': 'color', '$value': value}
    if value == 'transparent':
        return {'$type': 'color', '$value': '#00000000'}
    if isinstance(value, str) and DIM.match(value):
        n, _ = DIM.match(value).groups()
        return {'$type': 'dimension', '$value': f'{num(n)}px', '$extensions': {EXT: value}}
    if key.endswith('Dash') and isinstance(value, str) and DASH.match(value):
        return {'$type': 'strokeStyle', '$value': {'dashArray': [f'{num(p)}px' for p in value.split()], 'lineCap': 'butt'},
                '$extensions': {EXT: ' '.join(p + 'dp' for p in value.split())}}
    if isinstance(value, (int, float)) and not isinstance(value, bool):
        return {'$type': 'number', '$value': value}
    return {'$value': value}


def group(d):
    return {k: (group(v) if isinstance(v, dict) else typed(k, v)) for k, v in d.items()}


def typography(spec):
    value, original = dict(spec), {}
    size = None
    m = DIM.match(str(spec.get('fontSize', '')))
    if m:
        size = float(m.group(1))
        value['fontSize'] = f'{num(size)}px'
        original['fontSize'] = spec['fontSize']
    m = EM.match(str(spec.get('letterSpacing', '')))
    if m and size:
        value['letterSpacing'] = f'{num(float(m.group(1)) * size)}px'
        original['letterSpacing'] = spec['letterSpacing']
    for extra in set(value) - TYPO_KEYS:  # p. ej. textTransform, que DTCG no recoge
        original[extra] = value.pop(extra)
    token = {'$type': 'typography', '$value': value}
    if original:
        token['$extensions'] = {EXT: original}
    return token


def main(src, dst):
    text = open(src, encoding='utf-8').read()
    front = yaml.safe_load(text.split('---')[1])
    out = {'$description': 'Generado desde DESIGN.md con tools/tokens.py. No editar a mano. '
                           'Medidas en px (1 dp = 1 px); la unidad de Compose está en $extensions["com.wwii.compose"].'}
    for key in ('colors', 'rounded', 'spacing', 'components'):
        out[key] = group(front.get(key, {}))
    out['typography'] = {name: typography(spec) for name, spec in front.get('typography', {}).items()}
    out['motion'] = {
        'easing': {
            'standard': {'$type': 'cubicBezier', '$value': [0.2, 0, 0, 1]},
            'decelerate': {'$type': 'cubicBezier', '$value': [0, 0, 0, 1]},
            'accelerate': {'$type': 'cubicBezier', '$value': [0.3, 0, 1, 1]},
        },
        'duration': {
            'press': {'$type': 'duration', '$value': '100ms'},
            'enter': {'$type': 'duration', '$value': '250ms'},
            'exit': {'$type': 'duration', '$value': '200ms'},
            'counter-per-hex': {'$type': 'duration', '$value': '120ms'},
            'counter-max': {'$type': 'duration', '$value': '600ms'},
            'dice': {'$type': 'duration', '$value': '600ms'},
            'screen': {'$type': 'duration', '$value': '300ms'},
        },
    }
    json.dump(out, open(dst, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
    open(dst, 'a', encoding='utf-8').write('\n')
    print('tokens', sum(len(v) for k, v in out.items() if isinstance(v, dict)))


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
