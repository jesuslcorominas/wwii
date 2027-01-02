"""Checks of the relief tiles in the repo against the map grid: fit, budget, manifest and the
documented source. Standard library only; run from the repo root:

    python3 -I -m unittest discover -s tools/mapgen -p 'test_*.py'
"""

import json
import math
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import europe1939 as theatre  # noqa: E402
import mapgen  # noqa: E402
import relief  # noqa: E402

REPO = os.path.normpath(os.path.join(mapgen.HERE, "..", ".."))
TILES = os.path.join(REPO, "ui", "src", "commonMain", "composeResources", "files", "relief", theatre.MAP_ID)
MAP = os.path.join(REPO, "data", "maps", theatre.MAP_ID + ".json")
BUDGET_BYTES = 25 * 1000 * 1000

# Coastal cities: (map city id, a sea point a few km off its coast). The city must fall on land in the
# relief and the sea point on water; with the 1.7 km pixels of the finest level, a misplaced image
# fails. They spread over the whole frame to catch any error of the projection.
COAST = [
    ("lisbon", (-9.5, 38.6)),
    ("brest", (-4.75, 48.3)),
    ("gibraltar", (-5.5, 35.97)),
    ("bergen", (4.6, 60.4)),
    ("copenhagen", (12.75, 55.75)),
    ("valletta", (14.4, 36.05)),
    ("tunis", (10.4, 36.95)),
    ("naples", (14.2, 40.75)),
    ("athens", (23.6, 37.8)),
    ("helsinki", (24.9, 60.05)),
    ("istanbul", (28.9, 40.85)),
    ("alexandria", (29.92, 31.35)),
    ("varna", (28.1, 43.15)),
    ("odesa", (30.9, 46.35)),
    ("haifa", (34.85, 32.9)),
    ("arkhangelsk", (39.5, 64.9)),
]


def is_water(rgb):
    """Natural Earth water is light blue; its blue beats green by 13 or more, land by 3 at most."""
    r, g, b = rgb
    return b - g >= 10


class Tiles:
    def __init__(self):
        with open(os.path.join(TILES, relief.MANIFEST), encoding="utf-8") as f:
            self.manifest = json.load(f)
        self.cache = {}

    def level(self, z):
        return self.manifest["levels"][z]

    def pixel(self, z, px, py):
        size = self.manifest["tileSize"]
        name = f"{z}/{int(px) // size}_{int(py) // size}.png"
        if name not in self.cache:
            with open(os.path.join(TILES, name), "rb") as f:
                self.cache[name] = relief.decode_png(f.read())
        w, _, ch, pixels = self.cache[name]
        i = ((int(py) % size) * w + int(px) % size) * ch
        return tuple(pixels[i:i + ch])

    def lonlat_px(self, z, lon, lat):
        level = self.level(z)
        x, y = mapgen.project(lon, lat)
        frame = self.manifest["frameKm"]
        return (x - frame["xMin"]) / level["kmPerPixel"], (frame["yMax"] - y) / level["kmPerPixel"]

    def hex_px(self, z, q, r):
        """Centre of hex (q, r) with the manifest calibration only, as the UI computes it."""
        level = self.level(z)
        return (level["originX"] + level["hexWidth"] * (q + r / 2),
                level["originY"] + r * 0.75 * level["hexHeight"])


def city_coordinates():
    out = {}
    for city in theatre.CITIES:
        name, lon, lat = city[:3]
        out[theatre.CITY_IDS.get(name) or mapgen.slug(name)] = (lon, lat)
    return out


def city_hexes():
    with open(MAP, encoding="utf-8") as f:
        doc = json.load(f)
    return {h["city"]["id"]: (h["q"], h["r"]) for h in doc["hexes"] if "city" in h}


class FitTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tiles = Tiles()
        cls.coords = city_coordinates()
        cls.hexes = city_hexes()
        cls.finest = len(cls.tiles.manifest["levels"]) - 1

    def test_coastal_cities_are_on_land_and_their_sea_on_water(self):
        z = self.finest
        for city, sea in COAST:
            with self.subTest(city=city):
                self.assertFalse(is_water(self.tiles.pixel(z, *self.tiles.lonlat_px(z, *self.coords[city]))))
                self.assertTrue(is_water(self.tiles.pixel(z, *self.tiles.lonlat_px(z, *sea))))

    def test_the_hex_of_each_coastal_city_is_where_the_relief_puts_the_city(self):
        for z, level in enumerate(self.tiles.manifest["levels"]):
            for city, _ in COAST:
                with self.subTest(z=z, city=city):
                    hx, hy = self.tiles.hex_px(z, *self.hexes[city])
                    cx, cy = self.tiles.lonlat_px(z, *self.coords[city])
                    # The city lies in its hex, or was moved at most CITY_MAX_SHIFT_KM to free land.
                    limit = max(level["hexHeight"] / 2, theatre.CITY_MAX_SHIFT_KM / level["kmPerPixel"])
                    self.assertLessEqual(math.hypot(hx - cx, hy - cy), limit)

    def test_calibration_matches_the_grid_of_the_generator(self):
        for z, level in enumerate(self.tiles.manifest["levels"]):
            for q, r in ((0, 0), (10, 20), (-15, 40), (30, 5)):
                x, y = mapgen.axial_center(q, r)
                frame = self.tiles.manifest["frameKm"]
                expected = ((x - frame["xMin"]) / level["kmPerPixel"], (frame["yMax"] - y) / level["kmPerPixel"])
                for a, b in zip(self.tiles.hex_px(z, q, r), expected):
                    self.assertAlmostEqual(a, b, delta=0.01)

    def test_the_finest_level_covers_the_whole_board(self):
        level = self.tiles.level(self.finest)
        self.assertGreaterEqual(level["width"] * level["kmPerPixel"], mapgen.FRAME_W_KM)
        self.assertGreaterEqual(level["height"] * level["kmPerPixel"], mapgen.FRAME_H_KM)


class ManifestTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with open(os.path.join(TILES, relief.MANIFEST), encoding="utf-8") as f:
            cls.manifest = json.load(f)

    def test_total_size_is_within_budget(self):
        total = sum(os.path.getsize(os.path.join(root, f)) for root, _, files in os.walk(TILES) for f in files)
        self.assertLessEqual(total, BUDGET_BYTES)

    def test_every_tile_on_disk_is_in_the_manifest_and_back(self):
        on_disk = {
            os.path.relpath(os.path.join(root, f), TILES).replace(os.sep, "/")
            for root, _, files in os.walk(TILES) for f in files if f.endswith(".png")
        }
        self.assertEqual(on_disk, set(self.manifest["tiles"]))

    def test_tiles_have_the_pixels_of_the_manifest_and_no_metadata(self):
        for name, digest in self.manifest["tiles"].items():
            with self.subTest(tile=name):
                with open(os.path.join(TILES, name), "rb") as f:
                    data = f.read()
                self.assertEqual(relief.png_chunks(data), [b"IHDR", b"IDAT", b"IEND"])
                self.assertEqual(relief.pixel_hash(*relief.decode_png(data)), digest)

    def test_source_is_the_pinned_and_documented_raster(self):
        source = self.manifest["source"]
        self.assertEqual(source["version"], mapgen.NATURAL_EARTH_RASTER_VERSION)
        self.assertEqual(source["sha256"], mapgen.NATURAL_EARTH_RASTER_SHA256[theatre.RELIEF_IMAGE])
        self.assertEqual(source["license"], "public domain")

    def test_every_raster_has_a_documented_hash(self):
        doc = os.path.join(REPO, "docs", "mapa-europa-1939.md")
        with open(doc, encoding="utf-8") as f:
            text = f.read()
        for name, sha in mapgen.NATURAL_EARTH_RASTER_SHA256.items():
            self.assertIn(f"| `{name}.zip` | `{sha}` |", text)


if __name__ == "__main__":
    unittest.main()
