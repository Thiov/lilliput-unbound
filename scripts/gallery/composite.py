#!/usr/bin/env python3
"""Every size in one picture (docs/status/R12-gallery.md, D464): frames of the player at several sizes, each taken
twice from the same free camera a few frames apart with the game frozen (tick freeze), once in third person (the
player drawn) and once in first person (the player not drawn; nothing else changes). Where a pair differs is the
player and its shadow: the connected areas of that difference around the biggest one are laid over the first
background, the farthest body first, so a nearer body covers a farther one as it would in one frame.
    composite.py OUT WITH_1 WITHOUT_1 [WITH_2 WITHOUT_2 ...]     (pairs from the farthest body to the nearest)
"""
import sys
from collections import deque
from PIL import Image, ImageChops, ImageFilter

THRESHOLD = 10   # summed RGB difference that counts as "the body is here"
MARGIN = 40      # pixels around the biggest area in which smaller areas (a held item, the shadow) still count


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


def body_mask(body, empty):
    w, h = body.size
    r, g, b = ImageChops.difference(body, empty).split()
    diff = ImageChops.add(ImageChops.add(r, g), b)
    mask = diff.point(lambda v: 255 if v > THRESHOLD else 0)
    areas = components(mask, w, h)
    if not areas:
        return Image.new('L', (w, h), 0), 0
    big = max(areas, key=len)
    xs = [i % w for i in big]
    ys = [i // w for i in big]
    x0, x1, y0, y1 = min(xs) - MARGIN, max(xs) + MARGIN, min(ys) - MARGIN, max(ys) + MARGIN
    keep = Image.new('L', (w, h), 0)
    px = keep.load()
    n = 0
    for a in areas:
        if a is not big:
            ax = [i % w for i in a]
            ay = [i // w for i in a]
            if max(ax) < x0 or min(ax) > x1 or max(ay) < y0 or min(ay) > y1:
                continue
        for i in a:
            px[i % w, i // w] = 255
            n += 1
    # one pixel more all round: the body's rim blends into the background
    return keep, n


def main():
    out, pairs = sys.argv[1], sys.argv[2:]
    result = Image.open(pairs[1]).convert('RGB')
    for i in range(0, len(pairs), 2):
        body, empty = Image.open(pairs[i]).convert('RGB'), Image.open(pairs[i + 1]).convert('RGB')
        mask, n = body_mask(body, empty)
        result.paste(body, (0, 0), mask)
        print('%s: %d pixels' % (pairs[i], n))
    result.save(out)


if __name__ == '__main__':
    main()
