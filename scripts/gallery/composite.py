#!/usr/bin/env python3
"""Several moments or sizes of the one player in one picture (docs/status/R12-gallery.md, D464): frames taken twice
from the same free camera a few frames apart, once with the player drawn and once without (first person with the
HUD hidden, or `hide on`); nothing else in the frame changes but animated textures and moving mobs. Where a pair
differs is the player and its shadow: that area is laid over the first pair's background, in the order given (the
farthest body first, or the earliest moment first), so a later body covers an earlier one as in one frame.
    composite.py OUT WITH_1 WITHOUT_1 [WITH_2 WITHOUT_2 ...]
Which part of the difference is the player: when the shot has its sidecar (WITH.txt, written by GalleryShots: the
camera and the player at that frame) the area nearest to where the player is in the picture, else the biggest area;
in both cases with the smaller areas within MARGIN pixels of it (the held item, the shadow).
"""
import math
import os
import sys
from collections import deque
from PIL import Image, ImageChops

THRESHOLD = 10   # summed RGB difference that counts as "the body is here"
MARGIN = 40      # pixels around the chosen area in which smaller areas (a held item, the shadow) still count


def components(mask, w, h):
    """Connected areas (8-neighbourhood) of a 0/255 mask: lists of pixel indices."""
    data = mask.load()
    seen = bytearray(w * h)
    out = []
    for y in range(h):
        for x in range(w):
            i = y * w + x
            if seen[i] or not data[x, y]:
                continue
            seen[i] = 1
            area, q = [], deque([(x, y)])
            while q:
                cx, cy = q.popleft()
                area.append(cy * w + cx)
                for dx in (-1, 0, 1):
                    for dy in (-1, 0, 1):
                        nx, ny = cx + dx, cy + dy
                        if 0 <= nx < w and 0 <= ny < h:
                            j = ny * w + nx
                            if not seen[j] and data[nx, ny]:
                                seen[j] = 1
                                q.append((nx, ny))
            out.append(area)
    return out


def where(path, w, h):
    """The player's middle in pixels from the shot's sidecar, or None (Minecraft's camera: yaw 0 looks to +z, pitch
    down is positive, the field of view is vertical)."""
    side = os.path.splitext(path)[0] + '.txt'
    if not os.path.exists(side):
        return None
    cam = player = None
    for line in open(side):
        f = line.split()
        if f and f[0] == 'camera':
            cam = [float(v) for v in f[1:7]]
        if f and f[0] == 'player':
            player = [float(v) for v in f[1:5]]
    if cam is None or player is None:
        return None
    cx, cy, cz, yaw, pitch, fov = cam
    yr, pr = math.radians(yaw), math.radians(pitch)
    fwd = (-math.sin(yr) * math.cos(pr), -math.sin(pr), math.cos(yr) * math.cos(pr))
    right = (-math.cos(yr), 0.0, -math.sin(yr))
    up = (right[1] * fwd[2] - right[2] * fwd[1], right[2] * fwd[0] - right[0] * fwd[2], right[0] * fwd[1] - right[1] * fwd[0])
    d = (player[0] - cx, player[1] + player[3] / 2 - cy, player[2] - cz)
    depth = sum(a * b for a, b in zip(d, fwd))
    if depth <= 0:
        return None
    k = (h / 2) / math.tan(math.radians(fov) / 2) / depth
    return (w / 2 + sum(a * b for a, b in zip(d, right)) * k, h / 2 - sum(a * b for a, b in zip(d, up)) * k)


def box(area, w):
    xs = [i % w for i in area]
    ys = [i // w for i in area]
    return min(xs), max(xs), min(ys), max(ys)


def body_mask(body, empty, hint):
    w, h = body.size
    r, g, b = ImageChops.difference(body, empty).split()
    diff = ImageChops.add(ImageChops.add(r, g), b)
    mask = diff.point(lambda v: 255 if v > THRESHOLD else 0)
    areas = components(mask, w, h)
    if not areas:
        return Image.new('L', (w, h), 0), 0
    boxes = [box(a, w) for a in areas]
    if hint is None:
        best = max(range(len(areas)), key=lambda i: len(areas[i]))
    else:
        def dist(i):
            x0, x1, y0, y1 = boxes[i]
            dx = max(x0 - hint[0], 0, hint[0] - x1)
            dy = max(y0 - hint[1], 0, hint[1] - y1)
            return math.hypot(dx, dy) - min(len(areas[i]), 400) / 100.0
        best = min(range(len(areas)), key=dist)
    x0, x1, y0, y1 = boxes[best]
    x0, x1, y0, y1 = x0 - MARGIN, x1 + MARGIN, y0 - MARGIN, y1 + MARGIN
    keep = Image.new('L', (w, h), 0)
    px = keep.load()
    n = 0
    for i, a in enumerate(areas):
        if i != best:
            ax0, ax1, ay0, ay1 = boxes[i]
            if ax1 < x0 or ax0 > x1 or ay1 < y0 or ay0 > y1:
                continue
        for p in a:
            px[p % w, p // w] = 255
            n += 1
    return keep, n


def main():
    out, pairs = sys.argv[1], sys.argv[2:]
    result = Image.open(pairs[1]).convert('RGB')
    for i in range(0, len(pairs), 2):
        body, empty = Image.open(pairs[i]).convert('RGB'), Image.open(pairs[i + 1]).convert('RGB')
        hint = where(pairs[i], *body.size)
        mask, n = body_mask(body, empty, hint)
        result.paste(body, (0, 0), mask)
        print('%s: %d pixels%s' % (pairs[i], n, '' if hint is None else ' near %d,%d' % hint))
    result.save(out)


if __name__ == '__main__':
    main()
