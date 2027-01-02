"""Tests of the generator's input checks. Standard library only; run from the repo root:

    python3 -I -m unittest discover -s tools/mapgen -p 'test_*.py'
"""

import hashlib
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import mapgen  # noqa: E402


class NaturalEarthChecksumTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.path = os.path.join(self.dir.name, "ne_test.geojson")
        with open(self.path, "wb") as f:
            f.write(b'{"type": "FeatureCollection", "features": []}')
        with open(self.path, "rb") as f:
            self.sha = hashlib.sha256(f.read()).hexdigest()

    def tearDown(self):
        self.dir.cleanup()

    def test_the_expected_file_passes(self):
        mapgen.check_natural_earth(self.path, "ne_test", expected=self.sha)

    def test_a_different_file_stops_with_both_hashes(self):
        with self.assertRaises(SystemExit) as raised:
            mapgen.check_natural_earth(self.path, "ne_test", expected="0" * 64)
        message = str(raised.exception.code)
        self.assertIn("expected SHA-256: " + "0" * 64, message)
        self.assertIn("actual SHA-256:   " + self.sha, message)
        self.assertIn("docs/mapa-europa-1939.md#regenerar", message)

    def test_a_missing_file_stops_with_its_path(self):
        with self.assertRaises(SystemExit) as raised:
            mapgen.check_natural_earth(os.path.join(self.dir.name, "nope.geojson"), "nope")
        self.assertIn("Missing", str(raised.exception.code))

    def test_a_file_without_a_known_hash_stops(self):
        with self.assertRaises(SystemExit) as raised:
            mapgen.check_natural_earth(self.path, "ne_unknown")
        self.assertIn("No SHA-256 known", str(raised.exception.code))

    def test_load_features_checks_the_hash_before_parsing(self):
        os.rename(self.path, os.path.join(self.dir.name, "ne_50m_land.geojson"))
        with self.assertRaises(SystemExit) as raised:
            mapgen.load_features(self.dir.name, "ne_50m_land")
        self.assertIn("is not the Natural Earth", str(raised.exception.code))

    def test_every_input_file_has_a_documented_hash(self):
        doc = os.path.join(os.path.dirname(mapgen.HERE), "..", "docs", "mapa-europa-1939.md")
        with open(doc, encoding="utf-8") as f:
            text = f.read()
        for name, sha in mapgen.NATURAL_EARTH_SHA256.items():
            self.assertIn(f"| `{name}.geojson` | `{sha}` |", text)


if __name__ == "__main__":
    unittest.main()
