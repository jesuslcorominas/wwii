"""Tests of the relief tiler with small synthetic rasters. Standard library only; run from the repo
root:

    python3 -I -m unittest discover -s tools/mapgen -p 'test_*.py'
"""

import json
import math
import os
import struct
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import relief  # noqa: E402


def tiff_bytes(width, height, channels, pixels, ifd_at_end=True):
    """A baseline TIFF like Natural Earth's: uncompressed, one row per strip, IFD after the data."""
    stride = width * channels
    data_off = 8
    ifd_off = data_off + len(pixels)
    entries = []
    extra = bytearray()

    def extra_at():
        return ifd_off + 2 + 12 * 9 + 4 + len(extra)

    bits = struct.pack("<" + "H" * channels, *([8] * channels))
    bits_val = bits if len(bits) <= 4 else None
    if bits_val is None:
        bits_off = extra_at()
        extra += bits
    offsets = struct.pack("<" + "I" * height, *(data_off + r * stride for r in range(height)))
    counts = struct.pack("<" + "I" * height, *([stride] * height))
    if height > 1:
        off_off = extra_at()
        extra += offsets
        cnt_off = extra_at()
        extra += counts

    def entry(tag, typ, n, value):
        entries.append(struct.pack("<HHI", tag, typ, n) + value.ljust(4, b"\0"))

    entry(256, 3, 1, struct.pack("<H", width))
    entry(257, 3, 1, struct.pack("<H", height))
    entry(258, 3, channels, bits_val if bits_val is not None else struct.pack("<I", bits_off))
    entry(259, 3, 1, struct.pack("<H", 1))
    entry(262, 3, 1, struct.pack("<H", 2 if channels == 3 else 1))
    entry(273, 4, height, offsets if height == 1 else struct.pack("<I", off_off))
    entry(277, 3, 1, struct.pack("<H", channels))
    entry(278, 3, 1, struct.pack("<H", 1))
    entry(279, 4, height, counts if height == 1 else struct.pack("<I", cnt_off))
    head = b"II" + struct.pack("<HI", 42, ifd_off)
    ifd = struct.pack("<H", len(entries)) + b"".join(entries) + struct.pack("<I", 0)
    return head + pixels + ifd + bytes(extra)


def write_zip(path, name, width, height, channels, pixels, lon0=0.5, lat0=9.5, step=1.0):
    """Zip with name.tif and its world file: pixel (0, 0) centred at (lon0, lat0)."""
    with zipfile.ZipFile(path, "w") as z:
        z.writestr(name + ".tif", tiff_bytes(width, height, channels, pixels))
        z.writestr(name + ".tfw", f"{step}\n0\n0\n{-step}\n{lon0}\n{lat0}\n")


class RasterTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.zip = os.path.join(self.dir.name, "r.zip")
        # 10 x 10 grey raster, 1 degree per pixel, value = 10 * row + col.
        self.pixels = bytes(10 * r + c for r in range(10) for c in range(10))
        write_zip(self.zip, "r", 10, 10, 1, self.pixels)

    def tearDown(self):
        self.dir.cleanup()

    def test_window_holds_the_requested_area_plus_margin(self):
        w = relief.read_raster_window(self.zip, "r", (3.0, 5.0), (4.0, 6.0), margin=1)
        self.assertEqual((w.width, w.height, w.channels), (6, 6, 1))
        self.assertEqual(w.sample(3.5, 5.5), [float(4 * 10 + 3)])

    def test_sample_is_exact_at_pixel_centres_and_bilinear_between(self):
        w = relief.read_raster_window(self.zip, "r", (0.0, 10.0), (0.0, 10.0))
        self.assertEqual(w.sample(2.5, 9.5), [2.0])
        self.assertEqual(w.sample(2.5, 7.5), [22.0])
        self.assertAlmostEqual(w.sample(3.0, 7.0)[0], 27.5)

    def test_rgb_rasters_keep_their_channels(self):
        rgb = bytes(v for p in range(4) for v in (p, 100 + p, 200 + p))
        write_zip(self.zip, "c", 2, 2, 3, rgb, lon0=0.5, lat0=1.5)
        w = relief.read_raster_window(self.zip, "c", (0.0, 2.0), (0.0, 2.0))
        self.assertEqual(w.sample(1.5, 1.5), [1.0, 101.0, 201.0])

    def test_compressed_tiffs_are_rejected(self):
        data = bytearray(tiff_bytes(2, 2, 1, bytes(4)))
        ifd = struct.unpack("<I", data[4:8])[0]
        for k in range(struct.unpack("<H", data[ifd:ifd + 2])[0]):
            pos = ifd + 2 + 12 * k
            if struct.unpack("<H", data[pos:pos + 2])[0] == 259:
                data[pos + 8:pos + 10] = struct.pack("<H", 5)
        with zipfile.ZipFile(self.zip, "w") as z:
            z.writestr("x.tif", bytes(data))
            z.writestr("x.tfw", "1\n0\n0\n-1\n0.5\n1.5\n")
        with self.assertRaises(relief.RasterError):
            relief.read_raster_window(self.zip, "x", (0.0, 2.0), (0.0, 2.0))


    def test_one_pixel_rasters_can_be_sampled(self):
        w = relief.Window(bytes([5, 9]), 1, 2, 1, 0.5, 1.5, 1.0, -1.0)
        self.assertEqual(w.sample(3.0, 1.0), [7.0])

    def test_a_tiff_without_size_tags_is_rejected(self):
        bad = b"II" + struct.pack("<HI", 42, 8) + struct.pack("<H", 0) + struct.pack("<I", 0)
        with zipfile.ZipFile(self.zip, "w") as z:
            z.writestr("x.tif", bad)
            z.writestr("x.tfw", "1\n0\n0\n-1\n0.5\n1.5\n")
        with self.assertRaises(relief.RasterError):
            relief.read_raster_window(self.zip, "x", (0.0, 2.0), (0.0, 2.0))


def wrap(lon):
    """Longitude in -180..180, as a real inverse projection gives it (180 comes out as -180)."""
    return ((lon + 180.0) % 360.0) - 180.0


class AntimeridianTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.zip = os.path.join(self.dir.name, "w.zip")
        # Whole world, 10 degrees per pixel: lon -180..180, lat -90..90.
        write_zip(self.zip, "w", 36, 18, 1, bytes(range(36)) * 18, lon0=-175.0, lat0=85.0, step=10.0)

    def tearDown(self):
        self.dir.cleanup()

    def frame(self, lon_west, lon_east):
        """Frame in degrees: x is the longitude before wrapping it, y the latitude."""
        return relief.Frame(lon_west, 50.0, lon_east - lon_west, 20.0, lambda x, y: (wrap(x), y))

    def test_windows_that_reach_the_antimeridian_without_crossing_it_are_read(self):
        # Columns read, with the default margin of 2 clamped to the raster.
        for lon_range, columns in (((170.0, 180.0), (32, 36)), ((-180.0, -170.0), (0, 4)), ((-180.0, 180.0), (0, 36))):
            with self.subTest(lon_range=lon_range):
                w = relief.read_raster_window(self.zip, "w", lon_range, (30.0, 50.0))
                first = round((w.lon0 + 175.0) / 10.0)
                self.assertEqual((first, first + w.width), columns)

    def test_windows_across_the_antimeridian_are_rejected(self):
        for lon_range in ((170.0, 190.0), (-190.0, -170.0), (175.0, -175.0)):
            with self.subTest(lon_range=lon_range), self.assertRaises(relief.RasterError):
                relief.read_raster_window(self.zip, "w", lon_range, (30.0, 50.0))

    def test_frames_that_reach_the_antimeridian_keep_a_continuous_range(self):
        self.assertEqual(self.frame(170.0, 180.0).lonlat_bounds()[0], (170.0, 180.0))
        self.assertEqual(self.frame(-180.0, -170.0).lonlat_bounds()[0], (-180.0, -170.0))
        self.assertEqual(self.frame(-180.0, 180.0).lonlat_bounds()[0], (-180.0, 180.0))

    def test_frames_across_the_antimeridian_are_rejected(self):
        with self.assertRaises(relief.RasterError):
            self.frame(170.0, 190.0).lonlat_bounds()


def polar(x, y):
    """A north polar projection in km: the pole at (0, 0), longitude 0 towards -y and 90 towards +x.
    On the pole it gives atan2(0, -0.0) = 180, a longitude that means nothing there."""
    lon = math.degrees(math.atan2(x, -y))
    return lon, 90.0 - math.hypot(x, y) / 111.0


class PoleTest(unittest.TestCase):
    def test_a_pole_on_a_corner_counts_only_for_the_latitude(self):
        lons, lats = relief.Frame(0.0, 0.0, 1000.0, 1000.0, polar).lonlat_bounds()
        self.assertEqual(lons, (0.0, 90.0))
        self.assertEqual(lats[1], 90.0)

    def test_a_pole_on_an_edge_gives_the_range_of_the_rest_when_it_does_not_cross_the_antimeridian(self):
        lons, lats = relief.Frame(-1000.0, 0.0, 2000.0, 1000.0, polar).lonlat_bounds()
        self.assertEqual(lons, (-90.0, 90.0))
        self.assertEqual(lats[1], 90.0)

    def test_a_pole_on_an_edge_whose_half_crosses_the_antimeridian_is_rejected(self):
        with self.assertRaises(relief.RasterError):
            relief.Frame(-1000.0, 1000.0, 2000.0, 1000.0, polar).lonlat_bounds()

    def test_a_pole_inside_the_frame_is_rejected(self):
        with self.assertRaises(relief.RasterError):
            relief.Frame(-1000.0, 1000.0, 2000.0, 2000.0, polar).lonlat_bounds()


class ImageTest(unittest.TestCase):
    def test_png_round_trip_for_grey_and_rgb(self):
        for channels in (1, 3):
            pixels = bytes((7 * i * i + 3 * i) % 256 for i in range(13 * 9 * channels))
            png = relief.encode_png(13, 9, channels, pixels)
            self.assertEqual(relief.decode_png(png), (13, 9, channels, pixels))

    def test_a_png_without_header_is_rejected(self):
        with self.assertRaises(ValueError):
            relief.decode_png(relief.PNG_SIGNATURE + relief._chunk(b"IEND", b""))

    def test_png_has_no_date_or_other_metadata(self):
        png = relief.encode_png(4, 4, 3, bytes(48))
        self.assertEqual(relief.png_chunks(png), [b"IHDR", b"IDAT", b"IEND"])

    def test_same_pixels_give_the_same_bytes(self):
        pixels = bytes(range(256)) * 3
        self.assertEqual(relief.encode_png(16, 16, 3, pixels), relief.encode_png(16, 16, 3, pixels))

    def test_downsample_averages_blocks_and_repeats_the_odd_edge(self):
        pixels = bytes([0, 4, 8,
                        4, 8, 12,
                        100, 100, 100])
        self.assertEqual(relief.downsample(3, 3, 1, pixels), (2, 2, bytes([4, 10, 100, 100])))

    def test_render_samples_pixel_centres_through_the_inverse_projection(self):
        pixels = bytes(10 * r + c for r in range(10) for c in range(10))
        window = relief.Window(pixels, 10, 10, 1, 0.5, 9.5, 1.0, -1.0)
        # Identity "projection": km are degrees.
        frame = relief.Frame(2.0, 8.0, 4.0, 2.0, lambda x, y: (x, y))
        width, height, out = relief.render(window, frame, 1.0)
        self.assertEqual((width, height), (4, 2))
        self.assertEqual(list(out), [22, 23, 24, 25, 32, 33, 34, 35])


class PyramidTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.out = os.path.join(self.dir.name, "tiles")
        pixels = bytes(v for r in range(40) for c in range(40) for v in (r * 6, c * 6, 128))
        self.window = relief.Window(pixels, 40, 40, 3, 0.5, 39.5, 1.0, -1.0)
        self.frame = relief.Frame(0.0, 40.0, 40.0, 40.0, lambda x, y: (x, y))

    def tearDown(self):
        self.dir.cleanup()

    def build(self):
        source = {"name": "test"}
        return relief.build_pyramid(self.window, self.frame, (4, 8), 4.0, (2.0, 38.0), 16, self.out, source, "m")

    def manifest(self):
        with open(os.path.join(self.out, relief.MANIFEST), encoding="utf-8") as f:
            return json.load(f)

    def test_levels_tiles_and_calibration(self):
        self.assertEqual(self.build(), (34, 0, 0))
        m = self.manifest()
        z0, z1 = m["levels"]
        self.assertEqual((z0["width"], z0["height"], z0["columns"]), (40, 40, 3))
        self.assertEqual((z1["width"], z1["height"], z1["columns"]), (80, 80, 5))
        self.assertEqual((z0["originX"], z0["originY"], z0["hexWidth"]), (2.0, 2.0, 4))
        self.assertEqual((z1["originX"], z1["originY"], z1["hexWidth"]), (4.0, 4.0, 8))
        self.assertEqual(len(m["tiles"]), 9 + 25)

    def test_edge_tiles_are_cropped(self):
        self.build()
        with open(os.path.join(self.out, "0", "2_2.png"), "rb") as f:
            w, h, _, _ = relief.decode_png(f.read())
        self.assertEqual((w, h), (8, 8))

    def test_manifest_hashes_match_the_tiles(self):
        self.build()
        for name, digest in self.manifest()["tiles"].items():
            with open(os.path.join(self.out, name), "rb") as f:
                self.assertEqual(relief.pixel_hash(*relief.decode_png(f.read())), digest)

    def test_regenerating_rewrites_nothing_and_removes_stale_tiles(self):
        self.build()
        stamp = os.stat(os.path.join(self.out, "1", "0_0.png")).st_mtime_ns
        stale = os.path.join(self.out, "1", "9_9.png")
        with open(stale, "wb") as f:
            f.write(b"old")
        self.assertEqual(self.build(), (0, 34, 1))
        self.assertEqual(os.stat(os.path.join(self.out, "1", "0_0.png")).st_mtime_ns, stamp)
        self.assertFalse(os.path.exists(stale))

    def test_dropping_a_level_removes_its_folder_but_keeps_the_output_and_links(self):
        self.build()
        outside = os.path.join(self.dir.name, "outside")
        os.makedirs(os.path.join(outside, "empty"))
        os.symlink(outside, os.path.join(self.out, "link"))
        os.makedirs(os.path.join(self.out, "1", "stray"))
        relief.build_pyramid(self.window, self.frame, (4,), 4.0, (2.0, 38.0), 16, self.out, {}, "m")
        self.assertFalse(os.path.exists(os.path.join(self.out, "1")))
        self.assertTrue(os.path.isdir(os.path.join(self.out, "0")))
        self.assertTrue(os.path.exists(os.path.join(self.out, relief.MANIFEST)))
        self.assertTrue(os.path.islink(os.path.join(self.out, "link")))
        self.assertTrue(os.path.isdir(os.path.join(outside, "empty")))
        self.assertEqual([lv["z"] for lv in self.manifest()["levels"]], [0])

    def test_levels_must_double(self):
        with self.assertRaises(ValueError):
            relief.build_pyramid(self.window, self.frame, (4, 6), 4.0, (2.0, 38.0), 16, self.out, {}, "m")


class RoughnessTest(unittest.TestCase):
    def test_flat_relief_is_smooth_and_a_checkerboard_is_rough(self):
        flat = relief.Window(bytes([100] * 400), 20, 20, 1, 0.5, 19.5, 1.0, -1.0)
        rough = relief.Window(bytes(200 * ((r + c) % 2) for r in range(20) for c in range(20)),
                              20, 20, 1, 0.5, 19.5, 1.0, -1.0)
        args = (lambda x, y: (x, y), (10.5, 9.5), lambda dx, dy: abs(dx) <= 4 and abs(dy) <= 4, 1.0, 4.0)
        self.assertEqual(relief.roughness(flat, *args), 0.0)
        self.assertEqual(relief.roughness(rough, *args), 200.0)


if __name__ == "__main__":
    unittest.main()
