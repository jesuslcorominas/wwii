"""Valida un fichero de tokens contra la especificación estable DTCG 2025.10 (Format y Color).

Uso: python3 validate_tokens.py ../tokens/tokens.json [--design ../DESIGN.md]

Sin opciones solo usa la biblioteca estándar: comprueba nombres, propiedades $, tipos, la forma de
cada $value y los alias (que resuelvan, sin ciclos y con el tipo esperado). Con --design además
regenera los tokens desde la cabecera de DESIGN.md con tokens.py y exige que el fichero sea
idéntico, para que nadie lo edite a mano ni olvide regenerarlo; esa opción necesita PyYAML.

Sale con 0 si todo está bien y con 1 si hay errores, uno por línea con la ruta del token.
No existe un JSON Schema oficial de DTCG, así que las reglas están aquí. Un $type que la
especificación no define es un error.

Es más estricto que la especificación en un punto: no admite $extends (herencia de grupos), $root
(token raíz de un grupo) ni referencias $ref (JSON Pointer). Un fichero que los use es válido en
DTCG pero aquí da error; tokens.py no los genera.
"""
import json, os, re, sys

TOKEN_PROPS = {'$value', '$type', '$description', '$extensions', '$deprecated'}
GROUP_PROPS = {'$type', '$description', '$extensions', '$deprecated'}
ALIAS = re.compile(r'^\{([^{}]+)\}$')
HEX6 = re.compile(r'^#[0-9a-fA-F]{6}$')
DIMENSION_UNITS = {'px', 'rem'}
DURATION_UNITS = {'ms', 's'}
FONT_WEIGHTS = {'thin', 'hairline', 'extra-light', 'ultra-light', 'light', 'normal', 'regular', 'book',
                'medium', 'semi-bold', 'demi-bold', 'bold', 'extra-bold', 'ultra-bold', 'black', 'heavy',
                'extra-black', 'ultra-black'}
STROKE_KEYWORDS = {'solid', 'dashed', 'dotted', 'double', 'groove', 'ridge', 'outset', 'inset'}
LINE_CAPS = {'round', 'butt', 'square'}
# Rango de cada componente por espacio de color: (mín, máx, máx excluido). None = sin límite.
RGB = [(0, 1, False)] * 3
COLOR_SPACES = {
    'srgb': RGB, 'srgb-linear': RGB, 'display-p3': RGB, 'a98-rgb': RGB, 'prophoto-rgb': RGB,
    'rec2020': RGB, 'xyz-d65': RGB, 'xyz-d50': RGB,
    'hsl': [(0, 360, True), (0, 100, False), (0, 100, False)],
    'hwb': [(0, 360, True), (0, 100, False), (0, 100, False)],
    'lab': [(0, 100, False), (None, None, False), (None, None, False)],
    'lch': [(0, 100, False), (0, None, False), (0, 360, True)],
    'oklab': [(0, 1, False), (None, None, False), (None, None, False)],
    'oklch': [(0, 1, False), (0, None, False), (0, 360, True)],
}


def is_num(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool)


def one_of(v, allowed):
    """True si v es un texto de allowed. Una lista u objeto no se busca: no es hashable."""
    return isinstance(v, str) and v in allowed


class Validator:
    def __init__(self, doc):
        self.doc = doc
        self.errors = []
        self.tokens = {}  # ruta -> (token, tipo heredado del grupo o None)

    def error(self, path, msg):
        self.errors.append(f'{path or "(raíz)"}: {msg}')

    # ---- estructura ----

    def collect(self, node, path, inherited):
        if not isinstance(node, dict):
            self.error(path, 'un grupo o token debe ser un objeto')
            return
        is_token = '$value' in node
        allowed = TOKEN_PROPS if is_token else GROUP_PROPS
        for key, child in node.items():
            if key.startswith('$'):
                if key not in allowed:
                    self.error(path, f'propiedad no admitida en {"token" if is_token else "grupo"}: {key}')
                continue
            if is_token:
                self.error(path, f'un token no puede contener hijos: {key}')
                continue
            if '{' in key or '}' in key or '.' in key:
                self.error(f'{path}.{key}' if path else key, 'el nombre no puede contener {, } ni .')
        self.check_common(node, path)
        own = node.get('$type')
        if own is not None and not one_of(own, VALUE_CHECKS):
            self.error(path, f'$type desconocido: {own!r}')
            own = None
        if is_token:
            self.tokens[path] = (node, own or inherited)
            return
        if path and not any(not k.startswith('$') for k in node):
            self.error(path, 'grupo vacío (¿token sin $value?)')
        for key, child in node.items():
            if not key.startswith('$') and not ('{' in key or '}' in key or '.' in key):
                self.collect(child, f'{path}.{key}' if path else key, own or inherited)

    def check_common(self, node, path):
        if '$description' in node and not isinstance(node['$description'], str):
            self.error(path, '$description debe ser un texto')
        if '$extensions' in node and not isinstance(node['$extensions'], dict):
            self.error(path, '$extensions debe ser un objeto')
        if '$deprecated' in node and not isinstance(node['$deprecated'], (bool, str)):
            self.error(path, '$deprecated debe ser booleano o texto')

    # ---- tipos y alias ----

    def type_of(self, path, seen=()):
        """Tipo de un token: el suyo, el del grupo o, si es un alias, el del destino."""
        if path in seen:
            return None  # el ciclo lo informa check_alias
        token, typ = self.tokens[path]
        if typ:
            return typ
        target = self.alias_target(token['$value'])
        if target is None:
            return None
        if target not in self.tokens:
            return None  # el error de alias roto se da al validar el valor
        return self.type_of(target, seen + (path,))

    @staticmethod
    def alias_target(value):
        if isinstance(value, str):
            m = ALIAS.match(value)
            if m:
                return m.group(1)
        return None

    def check_alias(self, path, value, expected, seen=()):
        """Si value es un alias, comprueba que resuelve a un token del tipo esperado. Devuelve True si lo era."""
        target = self.alias_target(value)
        if target is None:
            return False
        if target not in self.tokens:
            self.error(path, f'alias a un token que no existe: {value}')
            return True
        chain = (path,)
        node = target
        while True:  # detecta ciclos siguiendo la cadena de alias
            if node in chain:
                self.error(path, 'referencia circular: ' + ' -> '.join(chain + (node,)))
                return True
            chain += (node,)
            nxt = self.alias_target(self.tokens[node][0]['$value'])
            if nxt is None or nxt not in self.tokens:
                break
            node = nxt
        actual = self.type_of(target)
        if expected and actual and actual != expected:
            self.error(path, f'alias {value} es de tipo {actual}, se esperaba {expected}')
        return True

    def validate(self):
        self.collect(self.doc, '', None)
        for path, (token, _) in self.tokens.items():
            value = token['$value']
            typ = self.type_of(path)
            if self.alias_target(value) is not None:
                self.check_alias(path, value, typ)
                continue
            if typ is None:
                self.error(path, 'no se puede determinar el tipo (falta $type)')
                continue
            VALUE_CHECKS[typ](self, path, value)
        return self.errors

    # ---- valores ----

    def sub(self, path, value, typ):
        """Valor de una propiedad de un compuesto: alias del tipo esperado o valor literal."""
        if not self.check_alias(path, value, typ):
            VALUE_CHECKS[typ](self, path, value)

    def v_color(self, path, v):
        if not isinstance(v, dict):
            self.error(path, 'color: $value debe ser un objeto {colorSpace, components}')
            return
        extra = set(v) - {'colorSpace', 'components', 'alpha', 'hex'}
        if extra:
            self.error(path, f'color: propiedades no admitidas {sorted(extra)}')
        space = v.get('colorSpace')
        if not one_of(space, COLOR_SPACES):
            self.error(path, f'color: colorSpace no admitido: {space!r}')
            return
        comps = v.get('components')
        ranges = COLOR_SPACES[space]
        if not isinstance(comps, list) or len(comps) != len(ranges):
            self.error(path, f'color: components debe tener {len(ranges)} elementos')
            return
        for i, (c, (lo, hi, open_hi)) in enumerate(zip(comps, ranges)):
            if c == 'none':
                continue
            if not is_num(c):
                self.error(path, f'color: components[{i}] debe ser un número o "none"')
            elif (lo is not None and c < lo) or (hi is not None and (c >= hi if open_hi else c > hi)):
                self.error(path, f'color: components[{i}] = {c} fuera de rango para {space}')
        if 'alpha' in v and not (is_num(v['alpha']) and 0 <= v['alpha'] <= 1):
            self.error(path, 'color: alpha debe estar entre 0 y 1')
        if 'hex' in v:
            if not (isinstance(v['hex'], str) and HEX6.match(v['hex'])):
                self.error(path, 'color: hex debe ser #rrggbb')
            elif space == 'srgb' and all(is_num(c) for c in comps):
                expected = '#' + ''.join(f'{round(c * 255):02x}' for c in comps)
                if expected != v['hex'].lower():
                    self.error(path, f'color: hex {v["hex"]} no coincide con components ({expected})')

    def measure(self, path, v, units, name):
        if not (isinstance(v, dict) and set(v) == {'value', 'unit'}):
            self.error(path, f'{name}: $value debe ser un objeto {{value, unit}}')
            return
        if not is_num(v['value']):
            self.error(path, f'{name}: value debe ser un número')
        if not one_of(v['unit'], units):
            self.error(path, f'{name}: unit debe ser {" o ".join(sorted(units))}, no {v["unit"]!r}')

    def v_dimension(self, path, v):
        self.measure(path, v, DIMENSION_UNITS, 'dimension')

    def v_duration(self, path, v):
        self.measure(path, v, DURATION_UNITS, 'duration')

    def v_number(self, path, v):
        if not is_num(v):
            self.error(path, 'number: $value debe ser un número')

    def v_font_family(self, path, v):
        ok = isinstance(v, str) or (isinstance(v, list) and v and all(isinstance(x, str) for x in v))
        if not ok:
            self.error(path, 'fontFamily: $value debe ser un texto o una lista de textos')

    def v_font_weight(self, path, v):
        if is_num(v):
            if not 1 <= v <= 1000:
                self.error(path, 'fontWeight: debe estar entre 1 y 1000')
        elif not one_of(v, FONT_WEIGHTS):
            self.error(path, f'fontWeight: valor no admitido {v!r}')

    def v_cubic_bezier(self, path, v):
        if not (isinstance(v, list) and len(v) == 4 and all(is_num(x) for x in v)):
            self.error(path, 'cubicBezier: $value debe ser una lista de 4 números')
        elif not (0 <= v[0] <= 1 and 0 <= v[2] <= 1):
            self.error(path, 'cubicBezier: las coordenadas x deben estar entre 0 y 1')

    def v_stroke_style(self, path, v):
        if isinstance(v, str):
            if not one_of(v, STROKE_KEYWORDS):
                self.error(path, f'strokeStyle: palabra clave no admitida {v!r}')
            return
        if not (isinstance(v, dict) and set(v) == {'dashArray', 'lineCap'}):
            self.error(path, 'strokeStyle: $value debe ser una palabra clave o {dashArray, lineCap}')
            return
        if not (isinstance(v['dashArray'], list) and v['dashArray']):
            self.error(path, 'strokeStyle: dashArray debe ser una lista no vacía')
        else:
            for i, d in enumerate(v['dashArray']):
                self.sub(f'{path}.dashArray[{i}]', d, 'dimension')
        if not one_of(v['lineCap'], LINE_CAPS):
            self.error(path, f'strokeStyle: lineCap no admitido {v["lineCap"]!r}')

    def composite(self, path, v, name, props, optional=()):
        if not isinstance(v, dict):
            self.error(path, f'{name}: $value debe ser un objeto')
            return
        missing = [k for k in props if k not in v]
        if missing:
            self.error(path, f'{name}: faltan {", ".join(missing)}')
        extra = set(v) - set(props) - set(optional)
        if extra:
            self.error(path, f'{name}: propiedades no admitidas {sorted(extra)}')
        for key, typ in {**props, **dict(optional)}.items():
            if key in v:
                self.sub(f'{path}.{key}', v[key], typ)

    def v_typography(self, path, v):
        self.composite(path, v, 'typography', {'fontFamily': 'fontFamily', 'fontSize': 'dimension',
                                               'fontWeight': 'fontWeight', 'letterSpacing': 'dimension',
                                               'lineHeight': 'number'})

    def v_border(self, path, v):
        self.composite(path, v, 'border', {'color': 'color', 'width': 'dimension', 'style': 'strokeStyle'})

    def v_transition(self, path, v):
        self.composite(path, v, 'transition', {'duration': 'duration', 'delay': 'duration',
                                               'timingFunction': 'cubicBezier'})

    def v_shadow(self, path, v):
        items = v if isinstance(v, list) else [v]
        for i, item in enumerate(items):
            p = f'{path}[{i}]' if isinstance(v, list) else path
            if self.check_alias(p, item, 'shadow'):
                continue
            if isinstance(item, dict) and 'inset' in item and not isinstance(item['inset'], bool):
                self.error(p, 'shadow: inset debe ser booleano')
            self.composite(p, {k: x for k, x in item.items() if k != 'inset'} if isinstance(item, dict) else item,
                           'shadow', {'color': 'color', 'offsetX': 'dimension', 'offsetY': 'dimension',
                                      'blur': 'dimension', 'spread': 'dimension'})

    def v_gradient(self, path, v):
        if not (isinstance(v, list) and v):
            self.error(path, 'gradient: $value debe ser una lista no vacía')
            return
        for i, stop in enumerate(v):
            self.composite(f'{path}[{i}]', stop, 'gradient', {'color': 'color', 'position': 'number'})


VALUE_CHECKS = {
    'color': Validator.v_color, 'dimension': Validator.v_dimension, 'duration': Validator.v_duration,
    'number': Validator.v_number, 'fontFamily': Validator.v_font_family, 'fontWeight': Validator.v_font_weight,
    'cubicBezier': Validator.v_cubic_bezier, 'strokeStyle': Validator.v_stroke_style,
    'typography': Validator.v_typography, 'border': Validator.v_border, 'transition': Validator.v_transition,
    'shadow': Validator.v_shadow, 'gradient': Validator.v_gradient,
}


def validate(doc):
    """Lista de errores del documento (vacía si es válido)."""
    return Validator(doc).validate()


def check_generated(path, design):
    """Errores si el fichero no es exactamente lo que tokens.py genera desde DESIGN.md."""
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import tokens
    expected = tokens.render(tokens.build(tokens.front_matter(design)))
    with open(path, encoding='utf-8') as f:
        actual = f.read()
    if actual != expected:
        return [f'{path}: no coincide con lo que genera tools/tokens.py desde {design}; regenéralo, no lo edites a mano']
    return []


def main(argv):
    args = list(argv)
    design = None
    if '--design' in args:
        i = args.index('--design')
        if i + 1 >= len(args):
            sys.exit('uso: validate_tokens.py <tokens.json> [--design <DESIGN.md>]')
        design = args[i + 1]
        del args[i:i + 2]
    if len(args) != 1:
        sys.exit('uso: validate_tokens.py <tokens.json> [--design <DESIGN.md>]')
    path = args[0]
    try:
        with open(path, encoding='utf-8') as f:
            doc = json.load(f)
    except (OSError, ValueError) as e:
        print(f'{path}: no se puede leer como JSON: {e}')
        return 1
    errors = validate(doc)
    if design:
        errors += check_generated(path, design)
    for e in errors:
        print(e)
    print(f'{len(errors)} errores' if errors else f'{path}: válido (DTCG 2025.10)')
    return 1 if errors else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
