"""Map retouches: a versioned patch of a generated map, exported by the map editor and applied by the
generator at the end of a run. Knows nothing of a concrete map. Format: tools/mapgen/README.md.

The generator keeps the map as {(q, r): hex} plus a set of river sides, each a sorted pair of
coordinates; a hex is the dict of the map format without q and r. `apply` works on that shape.
"""

import json
import sys

FORMAT_VERSION = 1
SECTIONS = {
    "hexes": ("removed", "added", "changed"),
    "cities": ("removed", "added"),
    "straits": ("removed", "added"),
    "rivers": ("removed", "added"),
}
TERRAINS = ("land", "sea", "lake")
CITY_KINDS = ("city", "territory_capital", "national_capital")
LAND_ONLY = ("territory", "mountain", "city", "airport")
HEX_FIELDS = ("terrain", "territory", "mountain", "airport")
DIRS = [(1, 0), (1, -1), (0, -1), (-1, 0), (-1, 1), (0, 1)]


def empty():
    """Retouches that change nothing."""
    return {section: {key: [] for key in keys} for section, keys in SECTIONS.items()}


def load(path, map_id):
    """Reads the retouches file of the map `map_id`; stops with a clear message if it does not fit."""
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
    except FileNotFoundError:
        sys.exit(f"Missing retouches file {path}")
    except (OSError, ValueError) as e:
        sys.exit(f"Retouches file {path} is not valid JSON: {e}")
    return parse(data, map_id, path)


def parse(data, map_id, source="retouches"):
    if not isinstance(data, dict):
        sys.exit(f"{source}: expected a JSON object")
    if data.get("formatVersion") != FORMAT_VERSION:
        sys.exit(f"{source}: formatVersion {data.get('formatVersion')!r} is not supported "
                 f"(expected {FORMAT_VERSION})")
    if data.get("map") != map_id:
        sys.exit(f"{source}: retouches of map {data.get('map')!r}, not of {map_id!r}")
    unknown = set(data) - set(SECTIONS) - {"formatVersion", "map"}
    if unknown:
        sys.exit(f"{source}: unknown keys {sorted(unknown)}")
    out = empty()
    for section, keys in SECTIONS.items():
        part = data.get(section, {})
        if not isinstance(part, dict) or set(part) - set(keys):
            sys.exit(f"{source}: {section} must be an object with {', '.join(keys)}")
        for key in keys:
            items = part.get(key, [])
            if not isinstance(items, list):
                sys.exit(f"{source}: {section}.{key} must be a list")
            for item in items:
                check_entry(section, key, item, source)
            out[section][key] = items
    return out


# What every entry needs, by section and list: a coordinate pair, a text, or an object with these keys.
ENTRY_KEYS = {
    ("hexes", "added"): ("q", "r", "terrain"),
    ("hexes", "changed"): ("q", "r"),
    ("cities", "added"): ("q", "r", "id", "name"),
    ("straits", "added"): ("q", "r", "shores"),
    ("rivers", "removed"): ("a", "b"),
    ("rivers", "added"): ("a", "b"),
}


def is_coord(value):
    return isinstance(value, list) and len(value) == 2 and all(isinstance(v, int) for v in value)


def check_entry(section, key, item, source):
    where = f"{source}: {section}.{key} entry {json.dumps(item, ensure_ascii=False)}"
    if (section, key) in (("hexes", "removed"), ("straits", "removed")):
        if not is_coord(item):
            sys.exit(f"{where}: expected [q, r]")
        return
    if (section, key) == ("cities", "removed"):
        if not isinstance(item, str) or not item:
            sys.exit(f"{where}: expected a city id")
        return
    if not isinstance(item, dict):
        sys.exit(f"{where}: expected an object")
    missing = [k for k in ENTRY_KEYS[(section, key)] if k not in item]
    if missing:
        sys.exit(f"{where}: missing {', '.join(missing)}")
    if "q" in item and not (isinstance(item["q"], int) and isinstance(item["r"], int)):
        sys.exit(f"{where}: q and r must be integers")
    coords = [item[k] for k in ("a", "b") if k in item] + list(item.get("shores", []))
    if not all(is_coord(c) for c in coords) or ("shores" in item and len(item["shores"]) != 2):
        sys.exit(f"{where}: coordinates must be [q, r] pairs")


def coord(value):
    return (int(value[0]), int(value[1]))


def side(a, b):
    return tuple(sorted((coord(a), coord(b))))


def adjacent(a, b):
    return (b[0] - a[0], b[1] - a[1]) in DIRS


def apply(hexes, rivers, retouches):
    """Applies `retouches` in place to `hexes` and `rivers` and returns the errors found, one per
    retouch that does not fit the map, naming its coordinate or id. Order: remove rivers, cities and
    straits; remove hexes; add hexes; change hexes; add straits and cities; add rivers. Rivers left
    without land on both sides are dropped at the end, as the generator does."""
    errors = []
    r_hexes, r_cities, r_straits, r_rivers = (retouches[s] for s in ("hexes", "cities", "straits", "rivers"))

    for item in r_rivers["removed"]:
        s = side(item["a"], item["b"])
        if s in rivers:
            rivers.discard(s)
        else:
            errors.append(f"retouches: river {s[0]}-{s[1]} to remove is not on the map")
    city_hex = {h["city"]["id"]: c for c, h in hexes.items() if "city" in h}
    for city_id in r_cities["removed"]:
        c = city_hex.pop(city_id, None)
        if c is None:
            errors.append(f"retouches: city {city_id} to remove is not on the map")
        else:
            del hexes[c]["city"]
    for item in r_straits["removed"]:
        c = coord(item)
        if "strait" in hexes.get(c, {}):
            del hexes[c]["strait"]
        else:
            errors.append(f"retouches: strait at {c} to remove is not on the map")

    for item in r_hexes["removed"]:
        c = coord(item)
        if hexes.pop(c, None) is None:
            errors.append(f"retouches: hex {c} to remove is not on the map")
    for item in r_hexes["added"]:
        c = (item["q"], item["r"])
        if c in hexes:
            errors.append(f"retouches: hex {c} to add is already on the map")
            continue
        h = hex_fields(item, c, errors)
        if h is not None:
            hexes[c] = h
    for item in r_hexes["changed"]:
        c = (item["q"], item["r"])
        if c not in hexes:
            errors.append(f"retouches: hex {c} to change is not on the map")
            continue
        h = hex_fields(item, c, errors, dict(hexes[c]))
        if h is not None:
            hexes[c] = h

    for item in r_straits["added"]:
        c = (item["q"], item["r"])
        h = hexes.get(c)
        if h is None or h["terrain"] != "sea":
            errors.append(f"retouches: strait at {c} is not on a sea hex")
            continue
        if "strait" in h:
            errors.append(f"retouches: strait at {c} to add is already on the map")
            continue
        shores = [coord(s) for s in item["shores"]]
        bad = [s for s in shores if hexes.get(s, {}).get("terrain") != "land" or not adjacent(c, s)]
        if len(shores) != 2 or bad:
            errors.append(f"retouches: strait at {c} needs two land shores next to it, got {shores}")
            continue
        h["strait"] = [list(s) for s in shores]
    city_hex = {h["city"]["id"]: c for c, h in hexes.items() if "city" in h}
    for item in r_cities["added"]:
        c = (item["q"], item["r"])
        h = hexes.get(c)
        city_id = item["id"]
        kind = item.get("kind", "city")
        if h is None or h["terrain"] != "land":
            errors.append(f"retouches: city {city_id} at {c} is not on a land hex")
        elif "city" in h:
            errors.append(f"retouches: city {city_id} at {c}: the hex already has city {h['city']['id']}")
        elif city_id in city_hex:
            errors.append(f"retouches: city id {city_id} is already used at {city_hex[city_id]}")
        elif kind not in CITY_KINDS:
            errors.append(f"retouches: city {city_id} has unknown kind {kind!r}")
        else:
            h["city"] = {"id": city_id, "name": item["name"]}
            if kind != "city":
                h["city"]["kind"] = kind
            city_hex[city_id] = c

    for item in r_rivers["added"]:
        a, b = coord(item["a"]), coord(item["b"])
        s = side(a, b)
        if not adjacent(a, b):
            errors.append(f"retouches: river {a}-{b} joins hexes that are not neighbours")
        elif s in rivers:
            errors.append(f"retouches: river {s[0]}-{s[1]} to add is already on the map")
        elif any(hexes.get(x, {}).get("terrain") != "land" for x in s):
            errors.append(f"retouches: river {s[0]}-{s[1]} needs land on both sides")
        else:
            rivers.add(s)
    for s in list(rivers):
        if any(hexes.get(x, {}).get("terrain") != "land" for x in s):
            rivers.discard(s)
    return errors


def hex_fields(item, c, errors, h=None):
    """The hex `h` (a new one when None) with the fields of `item`, or None after an error. Turning a
    hex into water drops what only land has; turning it into land drops its strait."""
    unknown = set(item) - {"q", "r"} - set(HEX_FIELDS)
    if unknown:
        errors.append(f"retouches: hex {c} has unknown fields {sorted(unknown)}")
        return None
    h = h if h is not None else {}
    for k in HEX_FIELDS:
        if k not in item:
            continue
        if item[k] in (None, False):
            h.pop(k, None)
        else:
            h[k] = item[k]
    terrain = h.get("terrain")
    if terrain not in TERRAINS:
        errors.append(f"retouches: hex {c} has unknown terrain {terrain!r}")
        return None
    if terrain == "land":
        h.pop("strait", None)
        if "territory" not in h:
            errors.append(f"retouches: land hex {c} needs a territory")
            return None
    else:
        given = [k for k in LAND_ONLY if item.get(k) not in (None, False)]
        if given:
            errors.append(f"retouches: hex {c} is {terrain} but sets {', '.join(given)}")
            return None
        for k in LAND_ONLY:
            h.pop(k, None)
    return h


def from_document(doc):
    """The hexes and river sides of a map document, in the shape `apply` works on."""
    hexes = {}
    for item in doc["hexes"]:
        h = {k: v for k, v in item.items() if k not in ("q", "r")}
        hexes[(item["q"], item["r"])] = h
    rivers = {side(r["a"], r["b"]) for r in doc["rivers"]}
    return hexes, rivers
