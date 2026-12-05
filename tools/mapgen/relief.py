"""Relief background in tiles: reads a georeferenced raster, reprojects it onto a map frame and cuts
it into a pyramid of PNG tiles with a manifest (format in docs/formato-relieve.md).

Nothing here knows about a particular map. The caller gives the frame (its extent in projected km
and the inverse projection), the hex grid calibration and the levels. Only the Python standard
library is used: the raster is an uncompressed TIFF read straight from its zip, and the tiles are
PNG written with zlib.
"""

import hashlib
import json
import math
import os
import struct
import zipfile
import zlib

# ------------------------------------------------------------------ raster input


class RasterError(Exception):
    pass


_TYPE_SIZES = {1: 1, 2: 1, 3: 2, 4: 4, 5: 8, 12: 8, 16: 8}
_TYPE_CODES = {1: "B", 3: "H", 4: "I", 16: "Q"}


def _read_tiff_layout(f):
    """Size, channels and pixel offsets of a baseline TIFF: 8-bit, uncompressed, chunky, strips."""
    head = f.read(8)
    if head[:2] == b"II":
        bo = "<"
    elif head[:2] == b"MM":
        bo = ">"
    else:
        raise RasterError("not a TIFF file")
    magic, ifd = struct.unpack(bo + "HI", head[2:8])
    if magic != 42:
        raise RasterError("not a classic TIFF file")
    f.seek(ifd)
    (count,) = struct.unpack(bo + "H", f.read(2))
    entries = [struct.unpack(bo + "HHI4s", f.read(12)) for _ in range(count)]
    tags = {}
    for tag, typ, n, raw in entries:
        if typ not in _TYPE_CODES:
            continue
        size = _TYPE_SIZES[typ] * n
        if size <= 4:
            data = raw[:size]
        else:
            (offset,) = struct.unpack(bo + "I", raw)
            f.seek(offset)
            data = f.read(size)
        tags[tag] = struct.unpack(bo + _TYPE_CODES[typ] * n, data)
    missing = [tag for tag in (256, 257, 273) if tag not in tags]
    if missing:
        raise RasterError(f"TIFF without required tags {missing}")
    width, height = tags[256][0], tags[257][0]
    channels = tags.get(277, (1,))[0]
    if tags.get(259, (1,))[0] != 1:
        raise RasterError("compressed TIFF is not supported")
    if any(b != 8 for b in tags.get(258, (1,))):
        raise RasterError("only 8 bits per sample are supported")
    if channels > 1 and tags.get(284, (1,))[0] != 1:
        raise RasterError("only chunky (interleaved) TIFF is supported")
    offsets, rows_per_strip = tags[273], tags.get(278, (height,))[0]
    stride = width * channels
    for k, off in enumerate(offsets):
        if off != offsets[0] + k * rows_per_strip * stride:
            raise RasterError("TIFF strips are not contiguous")
    return width, height, channels, offsets[0]


def _read_world_file(text):
    """Pixel size and centre of the upper-left pixel from a world file (.tfw), without rotation."""
    a, d, b, e, c, f = (float(v) for v in text.split())
    if d != 0 or b != 0:
        raise RasterError("rotated rasters are not supported")
    return a, e, c, f


class Window:
    """A rectangle of a lon/lat raster held in memory, sampled bilinearly."""

    def __init__(self, data, width, height, channels, lon0, lat0, dlon, dlat):
        self.data = data
        self.width = width
        self.height = height
        self.channels = channels
        # lon/lat of the centre of pixel (0, 0) and pixel size; dlat is negative (rows go south).
        self.lon0, self.lat0, self.dlon, self.dlat = lon0, lat0, dlon, dlat

    def sample(self, lon, lat):
        """Bilinear value at a point, one float per channel; edges are clamped."""
        fc = (lon - self.lon0) / self.dlon
        fr = (lat - self.lat0) / self.dlat
        fc = min(max(fc, 0.0), self.width - 1.0)
        fr = min(max(fr, 0.0), self.height - 1.0)
        c, r = int(fc), int(fr)
        c1, r1 = min(c + 1, self.width - 1), min(r + 1, self.height - 1)
        ax, ay = fc - c, fr - r
        ch, d, w = self.channels, self.data, self.width
        i00, i01 = (r * w + c) * ch, (r * w + c1) * ch
        i10, i11 = (r1 * w + c) * ch, (r1 * w + c1) * ch
        return [
            (d[i00 + k] * (1 - ax) + d[i01 + k] * ax) * (1 - ay)
            + (d[i10 + k] * (1 - ax) + d[i11 + k] * ax) * ay
            for k in range(ch)
        ]


def read_raster_window(zip_path, name, lon_range, lat_range, margin=2):
    """Reads the part of raster `name` (`name.tif` and `name.tfw` inside the zip) that covers the
    given lon/lat ranges, plus a margin in pixels. The zip is read as a stream: nothing is
    extracted to disk.

    The longitude range must be continuous and inside the raster: a window that wraps around the
    raster's east-west seam (the antimeridian for a -180..180 raster) is not supported and raises
    RasterError. Reaching the seam exactly, without crossing it, is fine."""
    if not lon_range[0] <= lon_range[1]:
        raise RasterError(f"longitude range {lon_range} is inverted; windows across the antimeridian are not supported")
    with zipfile.ZipFile(zip_path) as z:
        a, e, c, f = _read_world_file(z.read(name + ".tfw").decode("ascii"))
        with z.open(name + ".tif") as tif:
            width, height, channels, first = _read_tiff_layout(tif)
            west, east = c - a / 2, c + (width - 0.5) * a
            slack = 1e-6 * abs(a)
            if lon_range[0] < west - slack or lon_range[1] > east + slack:
                raise RasterError(
                    f"longitude range {lon_range} goes outside the raster ({west}, {east}); "
                    "windows across the antimeridian are not supported"
                )
            col0 = max(0, math.floor((lon_range[0] - c) / a) - margin)
            col1 = min(width, math.ceil((lon_range[1] - c) / a) + 1 + margin)
            row0 = max(0, math.floor((lat_range[1] - f) / e) - margin)
            row1 = min(height, math.ceil((lat_range[0] - f) / e) + 1 + margin)
            stride = width * channels
            tif.seek(first + row0 * stride)
            data = bytearray()
            for _ in range(row0, row1):
                row = tif.read(stride)
                if len(row) != stride:
                    raise RasterError("TIFF ends before its last row")
                data += row[col0 * channels:col1 * channels]
    return Window(bytes(data), col1 - col0, row1 - row0, channels, c + col0 * a, f + row0 * e, a, e)


# ------------------------------------------------------------------ frame and reprojection


class Frame:
    """The map frame in projected km: x grows east, y grows north, (x_min, y_max) is the top-left
    corner. `unproject(x, y)` gives (lon, lat)."""

    def __init__(self, x_min, y_max, width_km, height_km, unproject):
        self.x_min, self.y_max = x_min, y_max
        self.width_km, self.height_km = width_km, height_km
        self.unproject = unproject

    def lonlat_bounds(self, steps=200):
        """lon/lat ranges covered by the frame, from points along its edges.

        Assumes `unproject` gives longitudes in -180..180. A frame that crosses the antimeridian
        (or holds a pole inside) has no continuous longitude range and raises RasterError. A frame
        that only reaches ±180° is fine. A point on a pole has every longitude, so whatever
        longitude `unproject` gives it says nothing: it counts for the latitudes only. A frame with
        the pole on a corner, or on an edge, gets the range of the rest of its edges."""
        x0, x1 = self.x_min, self.x_min + self.width_km
        y0, y1 = self.y_max - self.height_km, self.y_max
        edges = [
            [self.unproject(ax + (bx - ax) * k / steps, ay + (by - ay) * k / steps) for k in range(steps + 1)]
            for (ax, ay), (bx, by) in (((x0, y1), (x1, y1)), ((x0, y0), (x1, y0)), ((x0, y1), (x0, y0)), ((x1, y1), (x1, y0)))
        ]
        lats = [lat for edge in edges for _, lat in edge]
        edges = [[(lon, lat) for lon, lat in edge if not _on_pole(lat)] for edge in edges]
        # An edge lying wholly on the antimeridian takes the side of the rest of the frame.
        off_seam = [lon for edge in edges for lon, _ in edge if not _on_seam(lon)]
        side = off_seam[0] if off_seam else 180.0
        lons = []
        for edge in edges:
            edge_lons = _snap_seam([lon for lon, _ in edge], side)
            if any(abs(b - a) > 180 for a, b in zip(edge_lons, edge_lons[1:])):
                raise RasterError("the frame crosses the antimeridian, which is not supported")
            lons += edge_lons
        return (min(lons), max(lons)), (min(lats), max(lats))

    def size_px(self, km_per_px):
        return math.ceil(self.width_km / km_per_px - 1e-9), math.ceil(self.height_km / km_per_px - 1e-9)

    def to_px(self, x, y, km_per_px):
        return (x - self.x_min) / km_per_px, (self.y_max - y) / km_per_px


def _on_seam(lon):
    return abs(abs(lon) - 180) <= 1e-9


def _on_pole(lat):
    return abs(abs(lat) - 90) <= 1e-9


def _snap_seam(lons, side):
    """-180 and 180 are the same meridian: each longitude on it takes the sign of its nearest
    neighbour off it (or of `side` if there is none), so an edge that only touches the
    antimeridian does not look like a jump."""
    off = [j for j, lon in enumerate(lons) if not _on_seam(lon)]
    out = list(lons)
    for i, lon in enumerate(lons):
        if _on_seam(lon):
            near = min(off, key=lambda j: abs(j - i), default=None)
            out[i] = math.copysign(180.0, lons[near] if near is not None else side)
    return out


def render(window, frame, km_per_px):
    """Image of the frame at `km_per_px`: each pixel samples the raster at its centre. Returns
    (width, height, pixels) with `window.channels` bytes per pixel, rows from the top."""
    width, height = frame.size_px(km_per_px)
    ch = window.channels
    out = bytearray(width * height * ch)
    i = 0
    for py in range(height):
        y = frame.y_max - (py + 0.5) * km_per_px
        for px in range(width):
            lon, lat = frame.unproject(frame.x_min + (px + 0.5) * km_per_px, y)
            for v in window.sample(lon, lat):
                out[i] = int(v + 0.5)
                i += 1
    return width, height, bytes(out)


def downsample(width, height, channels, pixels):
    """Half-size image, each pixel the rounded mean of a 2x2 block; an odd last row or column is
    repeated."""
    w2, h2 = (width + 1) // 2, (height + 1) // 2
    out = bytearray(w2 * h2 * channels)
    stride = width * channels
    i = 0
    for y in range(h2):
        r0 = 2 * y * stride
        r1 = min(2 * y + 1, height - 1) * stride
        for x in range(w2):
            c0 = 2 * x * channels
            c1 = min(2 * x + 1, width - 1) * channels
            for k in range(channels):
                s = pixels[r0 + c0 + k] + pixels[r0 + c1 + k] + pixels[r1 + c0 + k] + pixels[r1 + c1 + k]
                out[i] = (s + 2) // 4
                i += 1
    return w2, h2, bytes(out)


# ------------------------------------------------------------------ PNG

PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
_COLOR_TYPES = {1: 0, 3: 2}  # channels -> PNG colour type (grey, RGB)


def _paeth(a, b, c):
    p = a + b - c
    pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
    if pa <= pb and pa <= pc:
        return a
    return b if pb <= pc else c


def _chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)


def encode_png(width, height, channels, pixels):
    """8-bit grey or RGB PNG with the Paeth filter on every row. Only IHDR, IDAT and IEND: no date
    or other metadata, so the same pixels give the same bytes with the same zlib."""
    stride = width * channels
    raw = bytearray()
    prev = bytes(stride)
    for y in range(height):
        row = pixels[y * stride:(y + 1) * stride]
        raw.append(4)
        for i in range(stride):
            a = row[i - channels] if i >= channels else 0
            c = prev[i - channels] if i >= channels else 0
            raw.append((row[i] - _paeth(a, prev[i], c)) & 0xFF)
        prev = row
    header = struct.pack(">IIBBBBB", width, height, 8, _COLOR_TYPES[channels], 0, 0, 0)
    return (
        PNG_SIGNATURE
        + _chunk(b"IHDR", header)
        + _chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + _chunk(b"IEND", b"")
    )


def png_chunks(data):
    """Chunk types of a PNG, in order."""
    if data[:8] != PNG_SIGNATURE:
        raise ValueError("not a PNG file")
    kinds, pos = [], 8
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        kinds.append(data[pos + 4:pos + 8])
        pos += 12 + length
    return kinds


def decode_png(data):
    """(width, height, channels, pixels) of an 8-bit, non-interlaced grey or RGB PNG."""
    if data[:8] != PNG_SIGNATURE:
        raise ValueError("not a PNG file")
    pos, idat, header = 8, bytearray(), None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        kind, body = data[pos + 4:pos + 8], data[pos + 8:pos + 8 + length]
        if kind == b"IHDR":
            header = struct.unpack(">IIBBBBB", body)
        elif kind == b"IDAT":
            idat += body
        pos += 12 + length
    if header is None:
        raise ValueError("PNG has no IHDR chunk")
    width, height, depth, color, _, _, interlace = header
    channels = {0: 1, 2: 3}.get(color)
    if depth != 8 or channels is None or interlace:
        raise ValueError("only 8-bit, non-interlaced grey or RGB PNG is supported")
    raw = zlib.decompress(bytes(idat))
    stride = width * channels
    out = bytearray(stride * height)
    prev = bytearray(stride)
    pos = 0
    for y in range(height):
        kind = raw[pos]
        row = bytearray(raw[pos + 1:pos + 1 + stride])
        pos += 1 + stride
        for i in range(stride):
            a = row[i - channels] if i >= channels else 0
            if kind == 1:
                row[i] = (row[i] + a) & 0xFF
            elif kind == 2:
                row[i] = (row[i] + prev[i]) & 0xFF
            elif kind == 3:
                row[i] = (row[i] + (a + prev[i]) // 2) & 0xFF
            elif kind == 4:
                c = prev[i - channels] if i >= channels else 0
                row[i] = (row[i] + _paeth(a, prev[i], c)) & 0xFF
            elif kind != 0:
                raise ValueError(f"unknown PNG filter {kind}")
        out[y * stride:(y + 1) * stride] = row
        prev = row
    return width, height, channels, bytes(out)


def pixel_hash(width, height, channels, pixels):
    """SHA-256 of the image size, channels and pixels: what a tile shows, whatever its bytes."""
    digest = hashlib.sha256(struct.pack(">III", width, height, channels))
    digest.update(pixels)
    return digest.hexdigest()


# ------------------------------------------------------------------ tiles

MANIFEST = "manifest.json"
FORMAT_VERSION = 1


def crop(width, channels, pixels, x0, y0, w, h):
    stride = width * channels
    return b"".join(pixels[(y0 + y) * stride + x0 * channels:(y0 + y) * stride + (x0 + w) * channels] for y in range(h))


def tile_name(z, x, y):
    return f"{z}/{x}_{y}.png"


def cut_tiles(z, width, height, channels, pixels, tile_size):
    """{name: (w, h, pixels)} for one level; the tiles of the last column and row are cropped."""
    out = {}
    for ty in range(math.ceil(height / tile_size)):
        for tx in range(math.ceil(width / tile_size)):
            x0, y0 = tx * tile_size, ty * tile_size
            w, h = min(tile_size, width - x0), min(tile_size, height - y0)
            out[tile_name(z, tx, ty)] = (w, h, crop(width, channels, pixels, x0, y0, w, h))
    return out


def write_tile(path, w, h, channels, pixels):
    """Writes the tile unless the file already holds the same pixels. Returns whether it wrote."""
    if os.path.exists(path):
        with open(path, "rb") as f:
            try:
                if pixel_hash(*decode_png(f.read())) == pixel_hash(w, h, channels, pixels):
                    return False
            except (ValueError, zlib.error):
                pass
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(encode_png(w, h, channels, pixels))
    return True


def build_pyramid(window, frame, levels, hex_width_km, origin_km, tile_size, out_dir, source, map_id):
    """Renders the frame at the finest level, halves it for the coarser ones and writes the tiles
    and the manifest. `levels` are hex widths in pixels, each double the previous one; `origin_km`
    is the centre of hex (0, 0) in projected km. Returns (written, unchanged, removed) counts."""
    levels = list(levels)
    for a, b in zip(levels, levels[1:]):
        if b != 2 * a:
            raise ValueError("each level must double the hex width of the previous one")
    finest = len(levels) - 1
    images = {finest: render(window, frame, hex_width_km / levels[-1])}
    for z in range(finest - 1, -1, -1):
        images[z] = downsample(*images[z + 1][:2], window.channels, images[z + 1][2])
    ch = window.channels
    manifest_levels, tiles, written, unchanged = [], {}, 0, 0
    for z, hex_px in enumerate(levels):
        width, height, pixels = images[z]
        km_per_px = hex_width_km / hex_px
        ox, oy = frame.to_px(*origin_km, km_per_px)
        manifest_levels.append({
            "z": z,
            "hexWidth": hex_px,
            "hexHeight": round(2 * hex_px / math.sqrt(3), 4),
            "originX": round(ox, 4),
            "originY": round(oy, 4),
            "kmPerPixel": km_per_px,
            "width": width,
            "height": height,
            "columns": math.ceil(width / tile_size),
            "rows": math.ceil(height / tile_size),
        })
        for name, (w, h, tile) in cut_tiles(z, width, height, ch, pixels, tile_size).items():
            tiles[name] = pixel_hash(w, h, ch, tile)
            if write_tile(os.path.join(out_dir, name), w, h, ch, tile):
                written += 1
            else:
                unchanged += 1
    removed = 0
    for root, _, files in os.walk(out_dir):
        for fname in files:
            rel = os.path.relpath(os.path.join(root, fname), out_dir).replace(os.sep, "/")
            if rel.endswith(".png") and rel not in tiles:
                os.remove(os.path.join(root, fname))
                removed += 1
    # Level folders left empty (a level was dropped) go too. Bottom-up, inside out_dir only:
    # os.walk does not follow symbolic links, and a link is never removed.
    for root, _, _ in os.walk(out_dir, topdown=False):
        if os.path.samefile(root, out_dir) or os.path.islink(root):
            continue
        if not os.listdir(root):
            os.rmdir(root)
    manifest = {
        "formatVersion": FORMAT_VERSION,
        "map": map_id,
        "source": source,
        "tileSize": tile_size,
        "tileFormat": "png",
        "tilePath": "{z}/{x}_{y}.png",
        "frameKm": {
            "xMin": frame.x_min,
            "yMax": frame.y_max,
            "width": round(frame.width_km, 4),
            "height": round(frame.height_km, 4),
        },
        "levels": manifest_levels,
        "tiles": dict(sorted(tiles.items(), key=lambda kv: _tile_order(kv[0]))),
    }
    with open(os.path.join(out_dir, MANIFEST), "w", encoding="utf-8") as f:
        f.write(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n")
    return written, unchanged, removed


def _tile_order(name):
    z, rest = name.split("/")
    x, y = rest[: -len(".png")].split("_")
    return int(z), int(y), int(x)


# ------------------------------------------------------------------ terrain from the relief


def roughness(window, frame_unproject, center, inside, step_km, radius_km):
    """Mean absolute difference between neighbouring samples of a grey raster on a square grid of
    `step_km` around `center` (projected km), over the samples for which `inside(dx, dy)` holds.
    A measure of how broken the shaded relief is: high in mountains, low on plains and plateaus
    with smooth shading."""
    cx, cy = center
    n = math.ceil(radius_km / step_km)
    grid = {}
    for b in range(-n, n + 1):
        for a in range(-n, n + 1):
            dx, dy = a * step_km, b * step_km
            if inside(dx, dy):
                grid[(a, b)] = window.sample(*frame_unproject(cx + dx, cy + dy))[0]
    total, count = 0.0, 0
    for (a, b), v in grid.items():
        for n2 in ((a + 1, b), (a, b + 1)):
            if n2 in grid:
                total += abs(grid[n2] - v)
                count += 1
    return total / count if count else 0.0
