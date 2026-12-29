"""Builds Harness launcher and brand assets (stdlib only).

The adaptive launcher icon uses res/drawable/launcher_prompt.xml directly.
This script also renders matching PNGs for older launchers, notification
fallbacks and README usage:

  - mipmap-*/ic_launcher_foreground.png: the mark on the 108dp adaptive canvas
  - mipmap-*/ic_launcher_monochrome.png: white silhouette for themed icons
  - res/drawable-nodpi/brand_mark.png: transparent mark at 320px
  - tools/brand/logo-mark.png: transparent mark at 512px
  - tools/brand/logo-source.png: app icon with dark background at 512px

    python3 tools/make-icons.py
"""
import math
import os
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
ICON_BG = (11, 11, 13, 255)
GRAD_A = (165, 243, 252)
GRAD_B = (8, 145, 178)

# Geometry in the 108x108 adaptive-icon viewport.
PILLARS = [(33.0, 29.0, 10.0, 50.0, 4.0), (65.0, 29.0, 10.0, 50.0, 4.0)]
ARROW = [(43.0, 44.5), (66.0, 54.0), (43.0, 63.5), (43.0, 56.5), (51.5, 54.0), (43.0, 51.5)]
BBOX = (33.0, 29.0, 75.0, 79.0)


def png(path, w, h, rows):
    raw = b"".join(b"\x00" + bytes(row) for row in rows)
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)))
        f.write(chunk(b"IDAT", zlib.compress(raw, 9)))
        f.write(chunk(b"IEND", b""))


def rounded_rect_hit(x, y, rx, ry, rw, rh, r):
    if x < rx or x > rx + rw or y < ry or y > ry + rh:
        return False
    cx = min(max(x, rx + r), rx + rw - r)
    cy = min(max(y, ry + r), ry + rh - r)
    dx, dy = x - cx, y - cy
    return dx * dx + dy * dy <= r * r


def poly_hit(x, y, pts):
    inside = False
    j = len(pts) - 1
    for i in range(len(pts)):
        xi, yi = pts[i]
        xj, yj = pts[j]
        if ((yi > y) != (yj > y)) and (x < (xj - xi) * (y - yi) / (yj - yi) + xi):
            inside = not inside
        j = i
    return inside


def mark_hit(x, y):
    for rx, ry, rw, rh, r in PILLARS:
        if rounded_rect_hit(x, y, rx, ry, rw, rh, r):
            return True
    return poly_hit(x, y, ARROW)


def render(size, box, mono=False, bg=None, ss=4):
    # box maps the 108 viewport into the output; (scale, offx, offy, span)
    scale, offx, offy = box
    out = bytearray()
    rows = []
    for py in range(size):
        row = bytearray()
        for px in range(size):
            hits = 0
            grad_sum = 0.0
            for sy in range(ss):
                for sx in range(ss):
                    gx = (px + (sx + 0.5) / ss - offx) / scale
                    gy = (py + (sy + 0.5) / ss - offy) / scale
                    if mark_hit(gx, gy):
                        hits += 1
                        grad_sum += max(0.0, min(1.0, ((gx - 32) + (gy - 28)) / 96.0))
            a = hits / (ss * ss)
            if bg is not None:
                br, bgc, bb, ba = bg
                if mono:
                    mr, mg, mb = 255, 255, 255
                else:
                    t = grad_sum / hits if hits else 0.0
                    mr = round(GRAD_A[0] + (GRAD_B[0] - GRAD_A[0]) * t)
                    mg = round(GRAD_A[1] + (GRAD_B[1] - GRAD_A[1]) * t)
                    mb = round(GRAD_A[2] + (GRAD_B[2] - GRAD_A[2]) * t)
                row += bytes((round(br * (1 - a) + mr * a), round(bgc * (1 - a) + mg * a), round(bb * (1 - a) + mb * a), 255))
            else:
                if hits == 0:
                    row += b"\x00\x00\x00\x00"
                elif mono:
                    row += bytes((255, 255, 255, round(255 * a)))
                else:
                    t = grad_sum / hits
                    mr = round(GRAD_A[0] + (GRAD_B[0] - GRAD_A[0]) * t)
                    mg = round(GRAD_A[1] + (GRAD_B[1] - GRAD_A[1]) * t)
                    mb = round(GRAD_A[2] + (GRAD_B[2] - GRAD_A[2]) * t)
                    row += bytes((mr, mg, mb, round(255 * a)))
        rows.append(row)
    return rows


def canvas_box(size, mark_span):
    # BBOX is 42x50 units centred on (54, 54) in the 108 viewport.
    scale = mark_span / 50.0
    off = size / 2 - 54.0 * scale
    return (scale, off, off)


def main():
    os.makedirs(os.path.join(RES, "drawable-nodpi"), exist_ok=True)
    os.makedirs(os.path.join(ROOT, "tools", "brand"), exist_ok=True)
    png(os.path.join(RES, "drawable-nodpi", "brand_mark.png"), 320, 320,
        render(320, canvas_box(320, 290)))
    png(os.path.join(ROOT, "tools", "brand", "logo-mark.png"), 512, 512,
        render(512, canvas_box(512, 470)))
    png(os.path.join(ROOT, "tools", "brand", "logo-source.png"), 512, 512,
        render(512, canvas_box(512, 300), bg=ICON_BG))
    for density, factor in DENSITIES.items():
        folder = os.path.join(RES, f"mipmap-{density}")
        os.makedirs(folder, exist_ok=True)
        size = round(108 * factor)
        span = 44.0 * factor
        box = canvas_box(size, span)
        png(os.path.join(folder, "ic_launcher_foreground.png"), size, size, render(size, box))
        png(os.path.join(folder, "ic_launcher_monochrome.png"), size, size, render(size, box, mono=True))
        print(f"  mipmap-{density}: {size}px")


if __name__ == "__main__":
    main()
