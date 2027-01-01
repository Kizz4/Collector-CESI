"""Dessine une photo d'essai (PNG) : un fond uni et un carré, sans image protégée.

Usage : draw_photo.py <fichier> <teinte 0-255>
"""

import struct
import sys
import zlib

SIZE = 640


def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))


def main(path, shade):
    background = bytes((shade, 120, 255 - shade))
    square = bytes((255, 220, 90))
    rows = []
    for y in range(SIZE):
        inside = SIZE // 4 <= y < 3 * SIZE // 4
        middle = square * (SIZE // 2) if inside else background * (SIZE // 2)
        # Chaque ligne PNG commence par son filtre (0 : aucun).
        rows.append(b"\x00" + background * (SIZE // 4) + middle + background * (SIZE // 4))
    header = struct.pack(">IIBBBBB", SIZE, SIZE, 8, 2, 0, 0, 0)
    with open(path, "wb") as file:
        file.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                   + chunk(b"IDAT", zlib.compress(b"".join(rows))) + chunk(b"IEND", b""))


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]))
