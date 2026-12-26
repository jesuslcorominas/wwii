#!/usr/bin/env python3
"""Builds the font of the newspaper headlines from the original variable font. See README.md.

Usage: headline_font.py <original.ttf> <output.ttf>   (needs hb-subset, of HarfBuzz)
"""

import struct
import subprocess
import sys
import tempfile
from pathlib import Path

WEIGHT = 800
# Spanish, English and the names of European cities: Latin with its marks, and the punctuation of a text.
CHARACTERS = "20-7E,A0-17F,218-21B,2013,2014,2018-201E,2026"
# Spacing of pairs and ligatures; small capitals, old figures and the like are not used.
FEATURES = "kern,liga"
# The license reserves the name of the original, so what is modified carries another one.
FAMILY = "Mesa de Mando Titulares"
POSTSCRIPT = "MesaDeMandoTitulares-ExtraBold"
LICENSE = "This Font Software is licensed under the SIL Open Font License, Version 1.1."
LICENSE_URL = "https://scripts.sil.org/OFL"
COPYRIGHT = "Copyright 2017 The Playfair Display Project Authors (https://github.com/clauseggers/Playfair-Display)"


def name_table() -> bytes:
    """A `name` table with the names of the modified font and the notice of the original authors."""
    names = {
        0: COPYRIGHT,
        1: FAMILY,
        2: "Regular",
        3: POSTSCRIPT,
        4: FAMILY,
        5: "Version 1.000",
        6: POSTSCRIPT,
        13: LICENSE,
        14: LICENSE_URL,
    }
    records, texts = b"", b""
    for name_id, text in sorted(names.items()):
        encoded = text.encode("utf-16-be")
        # Windows, Unicode, English.
        records += struct.pack(">6H", 3, 1, 0x409, name_id, len(encoded), len(texts))
        texts += encoded
    return struct.pack(">3H", 0, len(names), 6 + len(records)) + records + texts


def padded(data: bytes) -> bytes:
    return data + b"\0" * (-len(data) % 4)


def checksum(data: bytes) -> int:
    return sum(struct.unpack(f">{len(padded(data)) // 4}I", padded(data))) & 0xFFFFFFFF


def with_table(font: bytes, tag: bytes, content: bytes) -> bytes:
    """[font] with the table [tag] replaced and its checksums worked out again."""
    count = struct.unpack(">H", font[4:6])[0]
    tables = {}
    for i in range(count):
        name, _, offset, length = struct.unpack(">4s3I", font[12 + 16 * i : 28 + 16 * i])
        tables[name] = font[offset : offset + length]
    tables[tag] = content
    head = tables[b"head"]
    tables[b"head"] = head[:8] + b"\0" * 4 + head[12:]
    power = len(tables).bit_length() - 1
    header = font[:4] + struct.pack(">4H", len(tables), 16 << power, power, 16 * len(tables) - (16 << power))
    offset, directory, body = 12 + 16 * len(tables), b"", b""
    head_at = 0
    for name, data in sorted(tables.items()):
        if name == b"head":
            head_at = offset + len(body)
        directory += struct.pack(">4s3I", name, checksum(data), offset + len(body), len(data))
        body += padded(data)
    result = bytearray(header + directory + body)
    result[head_at + 8 : head_at + 12] = struct.pack(">I", (0xB1B0AFBA - checksum(bytes(result))) & 0xFFFFFFFF)
    return bytes(result)


def main() -> None:
    original, output = map(Path, sys.argv[1:3])
    with tempfile.TemporaryDirectory() as folder:
        subset = Path(folder) / "subset.ttf"
        subprocess.run(
            [
                "hb-subset",
                str(original),
                f"--unicodes={CHARACTERS}",
                f"--variations=wght={WEIGHT}",
                f"--layout-features={FEATURES}",
                "--name-IDs=",
                f"--output-file={subset}",
            ],
            check=True,
        )
        output.write_bytes(with_table(subset.read_bytes(), b"name", name_table()))
    print(f"{output}: {output.stat().st_size} bytes")


if __name__ == "__main__":
    main()
