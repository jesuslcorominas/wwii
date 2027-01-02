"""Pruebas de validate_tokens.py y de la forma que genera tokens.py.

Uso (desde la raíz del repo): python3 -m unittest discover -s docs/diseno/tools -p 'test_*.py'
Solo biblioteca estándar; la prueba que regenera desde DESIGN.md se salta si no hay PyYAML.
"""
import contextlib, copy, io, json, os, sys, tempfile, unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import tokens  # noqa: E402
from validate_tokens import check_generated, main, validate  # noqa: E402

TOKENS = os.path.join(HERE, '..', 'tokens', 'tokens.json')
DESIGN = os.path.join(HERE, '..', 'DESIGN.md')


def load(path):
    with open(path, encoding='utf-8') as f:
        return json.load(f)

PX = {'value': 4, 'unit': 'px'}
RED = {'colorSpace': 'srgb', 'components': [1, 0, 0], 'hex': '#ff0000'}


def doc(**tokens_by_group):
    return {'g': tokens_by_group}


def tok(typ, value):
    return {'$type': typ, '$value': value} if typ else {'$value': value}


class RealFile(unittest.TestCase):
    def test_tokens_json_is_valid(self):
        self.assertEqual(validate(load(TOKENS)), [])

    def test_tokens_json_matches_design(self):
        try:
            import yaml  # noqa: F401
        except ImportError:
            self.skipTest('sin PyYAML')
        self.assertEqual(check_generated(TOKENS, DESIGN), [])

    def test_every_typography_style_is_complete(self):
        data = load(TOKENS)
        for name, style in data['typography'].items():
            self.assertEqual(set(style['$value']),
                             {'fontFamily', 'fontSize', 'fontWeight', 'letterSpacing', 'lineHeight'}, name)

    def test_main_exit_codes(self):
        with contextlib.redirect_stdout(io.StringIO()) as out:
            self.assertEqual(main([TOKENS]), 0)
        self.assertIn('válido', out.getvalue())


class Generator(unittest.TestCase):
    def test_color_and_transparent(self):
        self.assertEqual(tokens.typed('x', '#d9a441')['$value'],
                         {'colorSpace': 'srgb', 'components': [0.851, 0.6431, 0.2549], 'hex': '#d9a441'})
        self.assertEqual(tokens.typed('x', 'transparent')['$value'],
                         {'colorSpace': 'srgb', 'components': [0.0, 0.0, 0.0], 'hex': '#000000', 'alpha': 0})

    def test_dimension_keeps_compose_unit(self):
        t = tokens.typed('height', '44dp')
        self.assertEqual(t['$value'], {'value': 44, 'unit': 'px'})
        self.assertEqual(t['$extensions'], {tokens.EXT: '44dp'})

    def test_typography_defaults_and_grid_size(self):
        t = tokens.typography('c', {'fontFamily': 'F', 'fontSize': 11.5, 'fontWeight': 700, 'lineHeight': 1.0}, 64)
        self.assertEqual(t['$value']['fontSize'], {'value': 11.5, 'unit': 'px'})
        self.assertEqual(t['$value']['letterSpacing'], {'value': 0, 'unit': 'px'})
        self.assertEqual(t['$extensions'], {tokens.EXT: {'fontSize': '11.5/64'}})

    def test_typography_em_spacing(self):
        t = tokens.typography('l', {'fontFamily': 'F', 'fontSize': '11sp', 'fontWeight': 600, 'lineHeight': 1.2,
                                    'letterSpacing': '0.12em', 'textTransform': 'uppercase'}, 64)
        self.assertEqual(t['$value']['letterSpacing'], {'value': 1.32, 'unit': 'px'})
        self.assertEqual(t['$extensions'][tokens.EXT],
                         {'fontSize': '11sp', 'letterSpacing': '0.12em', 'textTransform': 'uppercase'})

    def test_typography_without_line_height_fails(self):
        with self.assertRaises(SystemExit):
            tokens.typography('x', {'fontFamily': 'F', 'fontSize': '12sp', 'fontWeight': 400}, 64)


class Validator(unittest.TestCase):
    def assertError(self, document, fragment):
        errors = validate(document)
        self.assertTrue(any(fragment in e for e in errors), f'{fragment!r} no está en {errors}')

    def test_valid_minimal(self):
        self.assertEqual(validate(doc(a=tok('color', RED), b=tok('dimension', PX), c=tok(None, '{g.a}'))), [])

    def test_color_as_string(self):
        self.assertError(doc(a=tok('color', '#ff0000')), 'color: $value debe ser un objeto')

    def test_color_out_of_range_and_hex_mismatch(self):
        self.assertError(doc(a=tok('color', {**RED, 'components': [2, 0, 0]})), 'fuera de rango')
        self.assertError(doc(a=tok('color', {**RED, 'hex': '#00ff00'})), 'no coincide')
        self.assertError(doc(a=tok('color', {**RED, 'hex': '#ff000000'})), 'hex debe ser #rrggbb')

    def test_dimension_as_string_and_bad_unit(self):
        self.assertError(doc(a=tok('dimension', '4px')), 'debe ser un objeto {value, unit}')
        self.assertError(doc(a=tok('dimension', {'value': 4, 'unit': 'dp'})), 'unit debe ser')

    def test_duration_unit(self):
        self.assertError(doc(a=tok('duration', {'value': 100, 'unit': 'px'})), 'unit debe ser ms o s')

    def test_typography_missing_property(self):
        value = {'fontFamily': 'F', 'fontSize': PX, 'fontWeight': 400, 'lineHeight': 1.2}
        self.assertError(doc(a=tok('typography', value)), 'faltan letterSpacing')

    def test_typography_sub_value_shape(self):
        value = {'fontFamily': 'F', 'fontSize': 11.5, 'fontWeight': 400, 'letterSpacing': PX, 'lineHeight': 1}
        self.assertError(doc(a=tok('typography', value)), 'a.fontSize: dimension')

    def test_font_weight_and_cubic_bezier(self):
        self.assertError(doc(a=tok('fontWeight', 'gordo')), 'fontWeight: valor no admitido')
        self.assertError(doc(a=tok('cubicBezier', [1.5, 0, 0, 1])), 'coordenadas x')

    def test_stroke_style(self):
        self.assertError(doc(a=tok('strokeStyle', {'dashArray': ['4px'], 'lineCap': 'butt'})), 'dashArray[0]')
        self.assertError(doc(a=tok('strokeStyle', {'dashArray': [PX], 'lineCap': 'flat'})), 'lineCap')

    def test_untyped_literal(self):
        self.assertError(doc(a=tok(None, 'algo')), 'no se puede determinar el tipo')

    def test_unknown_type(self):
        self.assertError(doc(a=tok('colour', RED)), '$type desconocido')

    def test_broken_alias_cycle_and_type_mismatch(self):
        self.assertError(doc(a=tok(None, '{g.nada}')), 'no existe')
        self.assertError(doc(a=tok(None, '{g.b}'), b=tok(None, '{g.a}')), 'referencia circular')
        self.assertError(doc(a=tok('color', RED), b=tok('dimension', '{g.a}')), 'se esperaba dimension')

    def test_names_and_props(self):
        self.assertError({'g': {'a.b': tok('color', RED)}}, 'el nombre no puede contener')
        self.assertError(doc(a={**tok('color', RED), '$unit': 'x'}), 'propiedad no admitida')
        self.assertError(doc(a={}), 'grupo vacío')

    def test_lists_and_objects_where_a_keyword_goes_are_errors_not_crashes(self):
        for bad in (['px'], {'u': 'px'}):
            with self.subTest(bad=bad):
                self.assertError(doc(a=tok('dimension', {'value': 4, 'unit': bad})), 'g.a: dimension: unit debe ser')
                self.assertError(doc(a=tok('duration', {'value': 4, 'unit': bad})), 'g.a: duration: unit debe ser')
                self.assertError(doc(a=tok('color', {**RED, 'colorSpace': bad})), 'g.a: color: colorSpace no admitido')
                self.assertError(doc(a=tok('strokeStyle', {'dashArray': [PX], 'lineCap': bad})),
                                 'g.a: strokeStyle: lineCap no admitido')
                self.assertError(doc(a=tok('fontWeight', bad)), 'g.a: fontWeight: valor no admitido')
                self.assertError(doc(a=tok('strokeStyle', bad)),
                                 'g.a: strokeStyle: $value debe ser una palabra clave o {dashArray, lineCap}')
                self.assertError(doc(a=tok(bad, RED)), 'g.a: $type desconocido')

    def test_main_reports_a_bad_keyword_without_a_traceback(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, 'tokens.json')
            with open(path, 'w', encoding='utf-8') as f:
                json.dump(doc(a=tok('dimension', {'value': 1, 'unit': ['px']})), f)
            with contextlib.redirect_stdout(io.StringIO()) as out:
                self.assertEqual(main([path]), 1)
        self.assertIn('g.a: dimension: unit debe ser', out.getvalue())

    def test_group_type_is_inherited(self):
        d = {'g': {'$type': 'dimension', 'a': {'$value': PX}}}
        self.assertEqual(validate(d), [])
        bad = copy.deepcopy(d)
        bad['g']['a']['$value'] = RED
        self.assertError(bad, 'dimension')


if __name__ == '__main__':
    unittest.main()
