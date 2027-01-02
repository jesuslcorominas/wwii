"""Tests of the map retouches. Standard library only, no Natural Earth; run from the repo root:

    python3 -I -m unittest discover -s tools/mapgen -p 'test_*.py'

testdata/retouches holds a small made-up map (base.json), the same map retouched in the editor
(draft.json) and the retouches the editor exports from one to the other (retouches.json). The map
editor's tests check the export side with the same files.
"""

import copy
import json
import os
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import mapgen  # noqa: E402
import retouches  # noqa: E402

TESTDATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "testdata", "retouches")


def read(name):
    with open(os.path.join(TESTDATA, name), encoding="utf-8") as f:
        return json.load(f)


def applied(doc, data):
    hexes, rivers = retouches.from_document(doc)
    errors = retouches.apply(hexes, rivers, retouches.parse(data, doc["id"]))
    return hexes, rivers, errors


class RoundTripTest(unittest.TestCase):
    def test_applying_the_exported_retouches_to_the_base_gives_the_draft(self):
        hexes, rivers, errors = applied(read("base.json"), read("retouches.json"))
        self.assertEqual([], errors)
        want_hexes, want_rivers = retouches.from_document(read("draft.json"))
        self.assertEqual(want_hexes, hexes)
        self.assertEqual(want_rivers, rivers)

    def test_empty_retouches_leave_the_map_untouched(self):
        base = read("base.json")
        hexes, rivers, errors = applied(base, {"formatVersion": 1, "map": "test-map"})
        self.assertEqual([], errors)
        self.assertEqual(retouches.from_document(base), (hexes, rivers))

    def test_empty_sections_leave_the_map_untouched(self):
        base = read("base.json")
        data = dict(retouches.empty(), formatVersion=1, map="test-map")
        hexes, rivers, errors = applied(base, data)
        self.assertEqual([], errors)
        self.assertEqual(retouches.from_document(base), (hexes, rivers))

    def test_a_removed_hex_can_come_back(self):
        data = {"formatVersion": 1, "map": "test-map",
                "hexes": {"removed": [[3, 1]], "added": [{"q": 3, "r": 1, "terrain": "lake"}]}}
        hexes, _, errors = applied(read("base.json"), data)
        self.assertEqual([], errors)
        self.assertEqual({"terrain": "lake"}, hexes[(3, 1)])

    def test_rivers_left_without_land_are_dropped(self):
        data = {"formatVersion": 1, "map": "test-map", "hexes": {"changed": [{"q": 3, "r": 3, "terrain": "sea"}]}}
        _, rivers, errors = applied(read("base.json"), data)
        self.assertEqual([], errors)
        self.assertNotIn(((3, 2), (3, 3)), rivers)


class ErrorsTest(unittest.TestCase):
    def errors_of(self, **sections):
        data = dict({"formatVersion": 1, "map": "test-map"}, **sections)
        return applied(read("base.json"), data)[2]

    def assertOneError(self, errors, *parts):
        self.assertEqual(1, len(errors), errors)
        for part in parts:
            self.assertIn(part, errors[0])

    def test_removing_or_changing_a_missing_hex(self):
        self.assertOneError(self.errors_of(hexes={"removed": [[9, 9]]}), "hex (9, 9) to remove")
        self.assertOneError(self.errors_of(hexes={"changed": [{"q": 9, "r": 9, "mountain": True}]}),
                            "hex (9, 9) to change")

    def test_adding_a_hex_that_exists(self):
        self.assertOneError(self.errors_of(hexes={"added": [{"q": 0, "r": 0, "terrain": "sea"}]}),
                            "hex (0, 0) to add is already")

    def test_land_without_territory_and_land_features_on_water(self):
        self.assertOneError(self.errors_of(hexes={"added": [{"q": 9, "r": 9, "terrain": "land"}]}),
                            "land hex (9, 9) needs a territory")
        self.assertOneError(self.errors_of(hexes={"changed": [{"q": 0, "r": 0, "mountain": True}]}),
                            "hex (0, 0) is sea but sets mountain")
        self.assertOneError(self.errors_of(hexes={"changed": [{"q": 0, "r": 0, "terrain": "swamp"}]}),
                            "unknown terrain 'swamp'")

    def test_cities(self):
        self.assertOneError(self.errors_of(cities={"removed": ["nowhere"]}), "city nowhere to remove")
        add = {"q": 1, "r": 2, "id": "kilo", "name": "Kilo", "kind": "city"}
        self.assertOneError(self.errors_of(cities={"added": [dict(add, q=0, r=0)]}),
                            "city kilo at (0, 0) is not on a land hex")
        self.assertOneError(self.errors_of(cities={"added": [dict(add, q=9, r=9)]}), "city kilo at (9, 9)")
        self.assertOneError(self.errors_of(cities={"added": [dict(add, q=0, r=1)]}),
                            "the hex already has city alfa")
        self.assertOneError(self.errors_of(cities={"added": [dict(add, id="bravo")]}),
                            "city id bravo is already used at (4, 1)")

    def test_straits(self):
        self.assertOneError(self.errors_of(straits={"removed": [[0, 0]]}), "strait at (0, 0) to remove")
        self.assertOneError(self.errors_of(straits={"added": [{"q": 1, "r": 2, "shores": [[0, 2], [2, 2]]}]}),
                            "strait at (1, 2) is not on a sea hex")
        self.assertOneError(self.errors_of(straits={"added": [{"q": 4, "r": 3, "shores": [[3, 3], [0, 1]]}]}),
                            "strait at (4, 3) needs two land shores")

    def test_rivers(self):
        self.assertOneError(self.errors_of(rivers={"removed": [{"a": [0, 1], "b": [1, 1]}]}),
                            "river (0, 1)-(1, 1) to remove")
        self.assertOneError(self.errors_of(rivers={"added": [{"a": [1, 2], "b": [0, 2]}]}),
                            "river (0, 2)-(1, 2) to add is already")
        self.assertOneError(self.errors_of(rivers={"added": [{"a": [0, 1], "b": [3, 1]}]}),
                            "not neighbours")
        self.assertOneError(self.errors_of(rivers={"added": [{"a": [3, 1], "b": [2, 1]}]}),
                            "needs land on both sides")

    def test_every_error_is_reported(self):
        errors = self.errors_of(hexes={"removed": [[9, 9]]}, cities={"removed": ["nowhere"]})
        self.assertEqual(2, len(errors))


class LoadTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.path = os.path.join(self.dir.name, "test-map.retouches.json")

    def tearDown(self):
        self.dir.cleanup()

    def write(self, data):
        with open(self.path, "w", encoding="utf-8") as f:
            json.dump(data, f)

    def assertStops(self, *parts):
        with self.assertRaises(SystemExit) as raised:
            retouches.load(self.path, "test-map")
        for part in parts:
            self.assertIn(part, str(raised.exception.code))

    def test_the_test_data_loads(self):
        data = read("retouches.json")
        self.write(data)
        loaded = retouches.load(self.path, "test-map")
        self.assertEqual(data["hexes"]["changed"], loaded["hexes"]["changed"])

    def test_a_missing_file_stops_with_its_path(self):
        self.assertStops("Missing retouches file", self.path)

    def test_a_file_of_another_map_stops(self):
        self.write({"formatVersion": 1, "map": "other"})
        self.assertStops("map 'other', not of 'test-map'")

    def test_another_format_version_stops(self):
        self.write({"formatVersion": 2, "map": "test-map"})
        self.assertStops("formatVersion 2 is not supported")

    def test_unknown_keys_and_bad_sections_stop(self):
        self.write({"formatVersion": 1, "map": "test-map", "terrain": []})
        self.assertStops("unknown keys ['terrain']")
        self.write({"formatVersion": 1, "map": "test-map", "hexes": {"moved": []}})
        self.assertStops("hexes must be an object")

    def test_malformed_entries_stop_naming_the_entry(self):
        cases = [
            ({"cities": {"added": [{"q": 0, "r": 0, "id": "x"}]}}, "cities.added entry", "missing name"),
            ({"hexes": {"changed": [{"r": 1}]}}, "hexes.changed entry", "missing q"),
            ({"hexes": {"removed": [[1]]}}, "hexes.removed entry [1]", "expected [q, r]"),
            ({"rivers": {"added": [{"a": [0, 0]}]}}, "rivers.added entry", "missing b"),
            ({"straits": {"added": [{"q": 0, "r": 0, "shores": [[0, 1]]}]}}, "straits.added entry", "[q, r] pairs"),
            ({"cities": {"removed": [3]}}, "cities.removed entry 3", "expected a city id"),
        ]
        for sections, *parts in cases:
            with self.subTest(sections=sections):
                self.write(dict({"formatVersion": 1, "map": "test-map"}, **sections))
                self.assertStops(*parts)

    def test_invalid_json_stops(self):
        with open(self.path, "w", encoding="utf-8") as f:
            f.write("{")
        self.assertStops("is not valid JSON")


def generator_of(doc):
    """A generator holding the map `doc`, as if it had just built its rivers; no Natural Earth."""
    gen = mapgen.Generator.__new__(mapgen.Generator)
    gen.warnings, gen.errors = [], []
    gen.hexes, rivers = retouches.from_document(doc)
    gen.rivers = sorted(rivers)
    gen.straits = {c: (f"strait {c}", tuple(h["strait"][0]), tuple(h["strait"][1]))
                   for c, h in gen.hexes.items() if "strait" in h}
    return gen


def theatre_of(doc, **extra):
    """Patches the theatre module with the territories and id of `doc`."""
    values = {
        "MAP_ID": doc["id"],
        "MAP_NAME": doc["name"],
        "TERRITORIES": [(t["id"], t["nation"], t["kind"], t["name"]) for t in doc["territories"]],
        "OBJECTIVE_CITIES": [],
    }
    values.update(extra)
    return mock.patch.multiple(mapgen.theatre, **values)


class GeneratorTest(unittest.TestCase):
    def test_the_generator_applies_the_retouches_and_writes_the_draft(self):
        base, draft = read("base.json"), read("draft.json")
        gen = generator_of(base)
        with theatre_of(base):
            gen.apply_retouches(read("retouches.json"))
            gen.check_cities()
            doc = gen.document()
        self.assertEqual([], gen.errors)
        self.assertEqual(draft["territories"], doc["territories"])  # AB is now discontiguous
        self.assertEqual(draft["hexes"], doc["hexes"])
        self.assertEqual(draft["rivers"], doc["rivers"])

    def test_the_declared_file_is_read_from_the_generator_folder(self):
        base = read("base.json")
        gen = generator_of(base)
        name = os.path.relpath(os.path.join(TESTDATA, "retouches.json"), mapgen.HERE)
        with theatre_of(base, RETOUCHES=name):
            gen.apply_retouches()
        self.assertEqual([], gen.errors)
        self.assertEqual(retouches.from_document(read("draft.json"))[0], gen.hexes)

    def test_without_a_declared_file_nothing_changes(self):
        base = read("base.json")
        gen = generator_of(base)
        with theatre_of(base, RETOUCHES=None):
            gen.apply_retouches()
        self.assertEqual(retouches.from_document(base)[0], gen.hexes)

    def test_a_retouch_that_does_not_fit_is_an_error_of_the_run(self):
        base = read("base.json")
        gen = generator_of(base)
        with theatre_of(base):
            gen.apply_retouches({"formatVersion": 1, "map": "test-map", "hexes": {"removed": [[9, 9]]}})
        self.assertEqual(["retouches: hex (9, 9) to remove is not on the map"], gen.errors)

    def test_removing_an_objective_city_is_an_error(self):
        base = read("base.json")
        gen = generator_of(base)
        with theatre_of(base, OBJECTIVE_CITIES=["Gamma"]):
            gen.apply_retouches({"formatVersion": 1, "map": "test-map", "cities": {"removed": ["gamma"]}})
            gen.check_cities()
        self.assertEqual(["objective city Gamma is not on the map"], gen.errors)

    def test_an_airport_on_a_city_hex_is_an_error(self):
        base = read("base.json")
        gen = generator_of(base)
        with theatre_of(base):
            gen.apply_retouches({"formatVersion": 1, "map": "test-map",
                                 "hexes": {"changed": [{"q": 2, "r": 2, "airport": True}]}})
            gen.check_cities()
        self.assertEqual(["airport at (2, 2) is not on free land: the hex has city gamma"], gen.errors)


class EuropeTest(unittest.TestCase):
    def test_the_europe_retouches_are_empty_and_leave_the_map_untouched(self):
        europe = os.path.join(mapgen.HERE, "..", "..", "data", "maps", "europe-1939.json")
        with open(europe, encoding="utf-8") as f:
            doc = json.load(f)
        data = retouches.load(os.path.join(mapgen.HERE, mapgen.theatre.RETOUCHES), mapgen.theatre.MAP_ID)
        self.assertEqual(retouches.empty(), data)
        hexes, rivers = retouches.from_document(doc)
        self.assertEqual([], retouches.apply(hexes, rivers, data))
        self.assertEqual(retouches.from_document(doc), (hexes, rivers))


class InputUntouchedTest(unittest.TestCase):
    def test_parse_does_not_keep_references_that_apply_mutates(self):
        data = read("retouches.json")
        before = copy.deepcopy(data)
        applied(read("base.json"), data)
        self.assertEqual(before, data)


if __name__ == "__main__":
    unittest.main()
