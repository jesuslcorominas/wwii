"""Genera docs/diseno/tokens/tokens.json (formato DTCG) desde la cabecera YAML de DESIGN.md.

Uso: python3 tokens.py ../DESIGN.md ../tokens/tokens.json
Necesita PyYAML. Los alias {grupo.nombre} se conservan tal cual (sintaxis DTCG).
Los tokens de movimiento reflejan la tabla «Movimiento» de DESIGN.md: si cambia una, cambia la otra.
"""
import json, re, sys
import yaml

src, dst = sys.argv[1], sys.argv[2]
text = open(src, encoding='utf-8').read()
front = yaml.safe_load(text.split('---')[1])

DIM = re.compile(r'^-?\d+(\.\d+)?(dp|sp|em)$')

def typed(value):
    if isinstance(value, str) and value.startswith('#'):
        return {'$type': 'color', '$value': value}
    if isinstance(value, str) and DIM.match(value):
        return {'$type': 'dimension', '$value': value}
    if isinstance(value, (int, float)) and not isinstance(value, bool):
        return {'$type': 'number', '$value': value}
    return {'$value': value}

def group(d):
    return {k: (group(v) if isinstance(v, dict) else typed(v)) for k, v in d.items()}

out = {'$description': 'Generado desde DESIGN.md con tools/tokens.py. No editar a mano.'}
for key in ('colors', 'rounded', 'spacing', 'components'):
    out[key] = group(front.get(key, {}))
out['typography'] = {name: {'$type': 'typography', '$value': spec} for name, spec in front.get('typography', {}).items()}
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
print('tokens', sum(len(v) for k, v in out.items() if isinstance(v, dict)))
