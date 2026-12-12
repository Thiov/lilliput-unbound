#!/usr/bin/env python3
"""Logo ideas for Gulliver Unbound and Lilliput Unbound: two matched pairs (A: round badge scene, B: isometric cube)."""
import math, os, sys

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)

BG = '#161d2b'
BG2 = '#212b40'
GOLD = '#f4b63f'
GOLD_D = '#a8721c'
GREEN = '#8ad24f'
GREEN_D = '#4f8a25'
WHITE = '#f3f1ea'
SHADOW = '#0b0f17'

# ---------- 5x7 pixel font ----------
FONT = {
    'G': [".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".###."],
    'U': ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    'L': ["#....", "#....", "#....", "#....", "#....", "#....", "#####"],
    'I': ["###", ".#.", ".#.", ".#.", ".#.", ".#.", "###"],
    'V': ["#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."],
    'E': ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
    'R': ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
    'N': ["#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"],
    'P': ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."],
    'T': ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
    'B': ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
    'O': [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    'D': ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."],
}


def text_width(s):
    return sum(len(FONT[c][0]) for c in s) + (len(s) - 1)


def pixel_text(s, cx, y, px, fill, shade, shadow=True):
    """Pixel letters centred on cx, top at y; a lighter top row band and a drop shadow."""
    w = text_width(s) * px
    x = cx - w / 2
    rects_sh, rects, rects_hi = [], [], []
    for c in s:
        g = FONT[c]
        for r, row in enumerate(g):
            for k, ch in enumerate(row):
                if ch == '#':
                    X, Y = x + k * px, y + r * px
                    rects_sh.append(f'<rect x="{X + px * 0.45:.2f}" y="{Y + px * 0.45:.2f}" width="{px + 0.3:.2f}" height="{px + 0.3:.2f}"/>')
                    col = shade if r >= 5 else fill
                    rects.append(f'<rect x="{X:.2f}" y="{Y:.2f}" width="{px + 0.3:.2f}" height="{px + 0.3:.2f}" fill="{col}"/>')
        x += (len(g[0]) + 1) * px
    out = ''
    if shadow:
        out += f'<g fill="{SHADOW}">' + ''.join(rects_sh) + '</g>'
    out += '<g>' + ''.join(rects) + '</g>'
    return out


def wordmark(name, accent, accent_d, y=284, px=7.6):
    s = pixel_text(name, 200, y, px, accent, accent_d)
    s += pixel_text('UNBOUND', 200, y + 7 * px + 16, 4.2, WHITE, '#b9b6ad')
    return s


def frame(inner, defs=''):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="400" height="400" viewBox="0 0 400 400">'
            f'<defs>{defs}<linearGradient id="bgg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{BG2}"/>'
            f'<stop offset="1" stop-color="{BG}"/></linearGradient></defs>'
            f'<rect x="0" y="0" width="400" height="400" rx="56" fill="url(#bgg)"/>' + inner + '</svg>')


# ---------- flat (front view) pieces for idea A ----------
def person_front(x, ground, h, shirt, look=0):
    """A generic blocky person, front view, feet at (x centre, ground), height h. look: -1 left, 0 front, 1 right."""
    u = h / 32.0  # 32 units tall: head 8, body 12, legs 12
    s = []
    def R(ux, uy, uw, uh, col):
        s.append(f'<rect x="{x + ux * u:.2f}" y="{ground - (32 - uy) * u:.2f}" width="{uw * u + 0.25:.2f}" height="{uh * u + 0.25:.2f}" fill="{col}"/>')
    skin, skin_d, hair, pants, pants_d, shoe = '#efc08d', '#d49d6a', '#9a4a22', '#33477a', '#273863', '#3a2a22'
    # legs
    R(-4, 20, 4, 12, pants); R(0, 20, 4, 12, pants_d)
    R(-4, 30, 4, 2, shoe); R(0, 30, 4, 2, shoe)
    # body and arms
    R(-4, 8, 8, 12, shirt)
    R(-8, 8, 4, 12, shirt); R(4, 8, 4, 12, shirt)
    R(-8, 18, 4, 2, skin); R(4, 18, 4, 2, skin)
    R(-4, 18, 8, 2, '#00000022')
    # head
    R(-4, 0, 8, 8, skin)
    R(-4, 0, 8, 2, hair); R(-4, 2, 1, 2, hair); R(3, 2, 1, 2, hair)
    ex = look
    R(-3 + ex, 4, 2, 1, '#ffffff'); R(1 + ex, 4, 2, 1, '#ffffff')
    R(-2 + ex if look >= 0 else -3, 4, 1, 1, '#2b2b3a'); R(2 + ex if look >= 0 else 1, 4, 1, 1, '#2b2b3a')
    R(-2, 6, 4, 1, skin_d)
    return ''.join(s)


def grass_front(x, y, size, px_tex=True):
    """A grass block, front face only (square), top-left at x, y."""
    s = [f'<rect x="{x:.2f}" y="{y:.2f}" width="{size:.2f}" height="{size:.2f}" fill="#8a5a34"/>']
    p = size / 8.0
    # dirt texture
    if px_tex:
        for (i, j, c) in [(1, 4, '#734726'), (5, 5, '#734726'), (3, 6, '#9b6a40'), (6, 3, '#9b6a40'), (2, 7, '#734726'), (6, 7, '#9b6a40')]:
            s.append(f'<rect x="{x + i * p:.2f}" y="{y + j * p:.2f}" width="{p + 0.2:.2f}" height="{p + 0.2:.2f}" fill="{c}"/>')
    s.append(f'<rect x="{x:.2f}" y="{y:.2f}" width="{size:.2f}" height="{p * 2:.2f}" fill="#6fae38"/>')
    for i in range(8):
        if i % 3 != 1:
            s.append(f'<rect x="{x + i * p:.2f}" y="{y + p * 2:.2f}" width="{p + 0.2:.2f}" height="{p + 0.2:.2f}" fill="#6fae38"/>')
    s.append(f'<rect x="{x:.2f}" y="{y:.2f}" width="{size:.2f}" height="{p * 0.8:.2f}" fill="#8fd14f"/>')
    return ''.join(s)


def badge(scene, ring, ring_d):
    defs = (f'<clipPath id="cc"><circle cx="200" cy="148" r="122"/></clipPath>'
            f'<linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#5aa7f0"/>'
            f'<stop offset="1" stop-color="#bfe3ff"/></linearGradient>')
    inner = (f'<circle cx="200" cy="152" r="132" fill="{SHADOW}"/>'
             f'<g clip-path="url(#cc)"><rect x="60" y="20" width="280" height="260" fill="url(#sky)"/>'
             f'<circle cx="290" cy="74" r="14" fill="#fff3b0" opacity="0.9"/>' + scene + '</g>'
             f'<circle cx="200" cy="148" r="122" fill="none" stroke="{ring}" stroke-width="12"/>'
             f'<circle cx="200" cy="148" r="128" fill="none" stroke="{ring_d}" stroke-width="2"/>')
    return inner, defs


def ground_row(y, size):
    return ''.join(grass_front(x, y, size) for x in range(60, 340, int(size)))


def idea_a_gulliver():
    size = 40
    gy = 222
    scene = ground_row(gy, size)
    scene += person_front(160, gy, 168, '#d98a2b', look=1)          # the giant
    scene += person_front(252, gy, 26, '#3f9ad6', look=-1)           # a normal-sized friend looking up
    # a size arrow between them
    scene += ('<g stroke="#ffffff" stroke-width="4" fill="#ffffff" stroke-linecap="square">'
              '<line x1="222" y1="70" x2="222" y2="182"/>'
              '<polygon points="222,58 213,72 231,72" stroke="none"/><polygon points="222,194 213,180 231,180" stroke="none"/></g>')
    inner, defs = badge(scene, GOLD, GOLD_D)
    return frame(inner + wordmark('GULLIVER', GOLD, GOLD_D), defs)


def idea_a_lilliput():
    gy = 222
    scene = ground_row(gy, 40)
    scene += grass_front(92, gy - 120, 120)                            # a normal block, giant to a tiny
    t = 15.0                                                          # 1/8 blocks
    for i, n in enumerate([3, 2, 1]):                                 # a tiny staircase
        for k in range(n):
            scene += grass_front(232 + i * t, gy - (k + 1) * t, t, px_tex=False)
    scene += person_front(290, gy, 30, '#3f9ad6', look=-1)            # the tiny player
    inner, defs = badge(scene, GREEN, GREEN_D)
    return frame(inner + wordmark('LILLIPUT', GREEN, GREEN_D), defs)


# ---------- isometric pieces for idea B ----------
C = math.cos(math.radians(30))


class Iso:
    def __init__(self, cx, cy, u):
        self.cx, self.cy, self.u = cx, cy, u

    def p(self, x, y, z):
        return (self.cx + (x - z) * C * self.u, self.cy + ((x + z) * 0.5 - y) * self.u)

    def poly(self, pts, fill, stroke=None, sw=0, seam=False):
        s = ' '.join(f'{a:.2f},{b:.2f}' for a, b in (self.p(*q) for q in pts))
        st = f' stroke="{stroke}" stroke-width="{sw}" stroke-linejoin="round"' if stroke else ''
        if seam and not stroke:
            st = f' stroke="{fill}" stroke-width="0.9" stroke-linejoin="round"'
        return f'<polygon points="{s}" fill="{fill}"{st}/>'

    def face_px(self, face, x0, y0, z0, sx, sy, sz, i, j, n, fill):
        """Pixel (i, j) of an n x n grid on a face; j counts down from the top."""
        if face == 'top':
            a, b = x0 + sx * i / n, z0 + sz * j / n
            return self.poly([(a, y0 + sy, b), (a + sx / n, y0 + sy, b), (a + sx / n, y0 + sy, b + sz / n), (a, y0 + sy, b + sz / n)], fill, seam=True)
        if face == 'z':  # left face, z = z0 + sz, i along x
            a, t = x0 + sx * i / n, y0 + sy - sy * j / n
            return self.poly([(a, t, z0 + sz), (a + sx / n, t, z0 + sz), (a + sx / n, t - sy / n, z0 + sz), (a, t - sy / n, z0 + sz)], fill, seam=True)
        # right face, x = x0 + sx, i along -z (from the front corner back)
        a, t = z0 + sz - sz * i / n, y0 + sy - sy * j / n
        return self.poly([(x0 + sx, t, a), (x0 + sx, t, a - sz / n), (x0 + sx, t - sy / n, a - sz / n), (x0 + sx, t - sy / n, a)], fill, seam=True)

    def box(self, x0, y0, z0, sx, sy, sz, top, left, right, outline=None):
        x1, y1, z1 = x0 + sx, y0 + sy, z0 + sz
        s = self.poly([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], top)
        s += self.poly([(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)], left)
        s += self.poly([(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)], right)
        if outline:
            s += self.poly([(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (x0, y1, z1)], 'none', outline, 2.2)
        return s


def grass_iso(iso, x0, y0, z0, s, tex=True, outline=SHADOW):
    out = iso.box(x0, y0, z0, s, s, s, '#86c94a', '#8a5a34', '#6c4426')
    n = 8
    # grass: top fully, sides top two rows and a ragged third
    for face, base, dark in (('z', '#73b23c', '#5f9a2e'), ('x', '#5f9a2e', '#4d8126')):
        for i in range(n):
            for j in range(3 if i % 3 != 1 else 2):
                out += iso.face_px(face, x0, y0, z0, s, s, s, i, j, n, base if j < 2 else dark)
    if tex:
        for (i, j) in [(1, 1), (5, 2), (3, 5), (6, 6), (2, 3)]:
            out += iso.face_px('top', x0, y0, z0, s, s, s, i, j, n, '#9bd85c')
        for (i, j) in [(2, 5), (5, 6), (6, 4)]:
            out += iso.face_px('z', x0, y0, z0, s, s, s, i, j, n, '#764a29')
        for (i, j) in [(1, 6), (4, 4), (6, 7)]:
            out += iso.face_px('x', x0, y0, z0, s, s, s, i, j, n, '#5a381f')
    if outline:
        x1, y1, z1 = x0 + s, y0 + s, z0 + s
        out += iso.poly([(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (x0, y1, z1)], 'none', outline, 2.4)
    return out


def head_iso(iso, x0, y0, z0, s, shirt):
    """A generic blocky head (hair on top), its face on the left (z) face."""
    skin, skin_r, hair, hair_r = '#efc08d', '#d6a272', '#a4522a', '#82401f'
    out = iso.box(x0, y0, z0, s, s, s, hair, skin, skin_r)
    n = 8
    for i in range(n):  # hair band on both sides
        for j in range(2):
            out += iso.face_px('z', x0, y0, z0, s, s, s, i, j, n, hair)
            out += iso.face_px('x', x0, y0, z0, s, s, s, i, j, n, hair_r)
    for j in (2, 3):
        out += iso.face_px('z', x0, y0, z0, s, s, s, 0, j, n, hair)
        out += iso.face_px('z', x0, y0, z0, s, s, s, 7, j, n, hair)
        for i in range(4, 8):
            out += iso.face_px('x', x0, y0, z0, s, s, s, i, j, n, hair_r)
    # face: eyes, nose, mouth
    for i, c in ((1, '#ffffff'), (2, '#2b2b3a'), (5, '#2b2b3a'), (6, '#ffffff')):
        out += iso.face_px('z', x0, y0, z0, s, s, s, i, 4, n, c)
    out += iso.face_px('z', x0, y0, z0, s, s, s, 3, 5, n, '#c98f5e')
    out += iso.face_px('z', x0, y0, z0, s, s, s, 4, 5, n, '#c98f5e')
    for i in (2, 3, 4, 5):
        out += iso.face_px('z', x0, y0, z0, s, s, s, i, 6, n, '#b0714a')
    out += iso.face_px('x', x0, y0, z0, s, s, s, 2, 4, n, '#c48b5b')  # ear
    x1, y1, z1 = x0 + s, y0 + s, z0 + s
    out += iso.poly([(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (x0, y1, z1)], 'none', SHADOW, 2.4)
    return out


def shadow_ellipse(iso, x, z, r, opacity=0.35):
    cx, cy = iso.p(x, 0, z)
    return f'<ellipse cx="{cx:.2f}" cy="{cy:.2f}" rx="{r * iso.u * 1.25:.2f}" ry="{r * iso.u * 0.62:.2f}" fill="#000" opacity="{opacity}"/>'


def mark_gulliver():
    iso = Iso(184, 150, 92)
    s = shadow_ellipse(iso, 0.5, 0.5, 0.95)
    s += shadow_ellipse(iso, 1.45, 0.4, 0.26, 0.45)
    s += head_iso(iso, 0, 0, 0, 1.0, GOLD)
    s += head_iso(iso, 1.28, 0, 0.22, 0.34, GOLD)        # the same head, small, beside it
    return s


def mark_lilliput():
    iso = Iso(184, 150, 92)
    s = shadow_ellipse(iso, 0.5, 0.5, 0.95)
    s += shadow_ellipse(iso, 1.45, 0.4, 0.26, 0.45)
    s += grass_iso(iso, 0, 0, 0, 1.0)
    s += grass_iso(iso, 1.28, 0, 0.22, 0.34, tex=False)  # the same block, small, beside it
    return s


def idea_b_gulliver():
    return frame(mark_gulliver() + wordmark('GULLIVER', GOLD, GOLD_D))


def idea_b_lilliput():
    return frame(mark_lilliput() + wordmark('LILLIPUT', GREEN, GREEN_D))


def icon(mark):
    """The in-game icon: the mark alone, centred and larger (the mod list shows the name)."""
    return frame(f'<g transform="translate(200 202) scale(1.36) translate(-200 -150)">' + mark + '</g>')


for name, fn in [('A-badge-gulliver', idea_a_gulliver), ('A-badge-lilliput', idea_a_lilliput),
                 ('B-cube-gulliver', idea_b_gulliver), ('B-cube-lilliput', idea_b_lilliput),
                 ('icon-gulliver', lambda: icon(mark_gulliver())), ('icon-lilliput', lambda: icon(mark_lilliput()))]:
    with open(os.path.join(OUT, name + '.svg'), 'w') as f:
        f.write(fn())
print('ok')
