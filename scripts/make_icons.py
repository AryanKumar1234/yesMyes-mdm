#!/usr/bin/env python3
"""Original Find Hub launcher icon. Not a copy of any existing brand mark."""
import struct
import zlib
from pathlib import Path


def in_round_rect(x, y, size, radius):
    r = radius
    cx = min(max(x, r), size - 1 - r)
    cy = min(max(y, r), size - 1 - r)
    return (x - cx) ** 2 + (y - cy) ** 2 <= r * r


def pin_part(x, y, size):
    cx = (size - 1) / 2
    head_cy = size * 0.40
    head_r = size * 0.155
    dx = x - cx
    dy = y - head_cy
    if dx * dx + dy * dy <= (head_r * 0.42) ** 2:
        return "dot"
    if dx * dx + dy * dy <= head_r * head_r:
        return "head"
    tip_y = size * 0.80
    if head_cy <= y <= tip_y:
        t = (y - head_cy) / (tip_y - head_cy)
        half = head_r * (1 - t) * 0.92
        if abs(dx) <= half:
            return "body"
    return None


def hub_ring(x, y, size):
    cx = (size - 1) / 2
    cy = size * 0.50
    dx = x - cx
    dy = y - cy
    d = (dx * dx + dy * dy) ** 0.5
    return size * 0.285 <= d <= size * 0.34


def pixel(x, y, size, circular):
    navy = (11, 42, 74, 255)
    teal = (32, 186, 176, 255)
    white = (255, 255, 255, 255)
    clear = (0, 0, 0, 0)
    cx = (size - 1) / 2
    if circular:
        if (x - cx) ** 2 + (y - cx) ** 2 > (size * 0.5) ** 2:
            return clear
    elif not in_round_rect(x, y, size, size * 0.22):
        return clear
    part = pin_part(x, y, size)
    if part == "dot":
        return teal
    if part in ("head", "body"):
        return white
    if hub_ring(x, y, size):
        return teal
    return navy


def write_png(path, size, circular):
    raw = bytearray()
    for y in range(size):
        raw.append(0)
        for x in range(size):
            raw.extend(pixel(x, y, size, circular))

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


def main():
    root = Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "res"
    sizes = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for folder, size in sizes.items():
        write_png(root / folder / "ic_launcher.png", size, False)
        write_png(root / folder / "ic_launcher_round.png", size, True)
    print("icons ok")


if __name__ == "__main__":
    main()
