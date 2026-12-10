"""Cockpit display mockups for the fighter (design only; nothing here runs in the game).

    python3 tools/ui/cockpit_mockup.py

Draws, pixel by pixel over a first-person frame of the fighter, the planned cockpit interface:
  * three multi-function displays: THRUST/FUEL, FLIGHT, NAV
  * head-up symbology on the combiner glass: flight path marker, pitch ladder, heading tape, target bracket
  * a warning panel with icon lamps (low fuel, landing gear, support legs, emergency return)
in two colour lines: military (amber + cyan) and civil (white + blue). Also three frames of the 1 s power-on and a
sheet with the warning lamps in their states. All text is Turkish, numbers in Turkish format; the lettering is the
code-drawn flight font (sbfont.py). Output: docs/screenshots/ui/cockpit_mockup_*.png
"""
import math
import os
import sys

from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from sbfont import Font, tr_num  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
OUT = os.path.join(ROOT, 'docs', 'screenshots', 'ui')
BG = os.path.join(ROOT, 'docs', 'screenshots', 'rocketry', 'cockpit', 'fighter_pocket.jpg')
W, H = 1920, 1080
S = 2  # supersampling of every layer
FONT = Font(weight=1.6)

PALETTES = {
    'military': dict(main=(92, 232, 246), accent=(255, 182, 64), dim=(38, 118, 132), text=(222, 240, 246),
                     faint=(70, 104, 120), warn=(255, 182, 64), alarm=(255, 86, 66), good=(96, 222, 140),
                     glass_top=(7, 18, 28), glass_bot=(3, 8, 14), sky=(22, 70, 92), ground=(92, 60, 22)),
    'civil': dict(main=(238, 244, 252), accent=(96, 170, 255), dim=(84, 104, 134), text=(236, 242, 250),
                  faint=(92, 110, 138), warn=(255, 186, 72), alarm=(255, 90, 72), good=(110, 220, 150),
                  glass_top=(10, 16, 30), glass_bot=(4, 7, 16), sky=(30, 74, 140), ground=(84, 66, 46)),
}


# ------------------------------------------------------------------------------------------------ drawing layers

class Layer:
    """An RGBA layer at S x resolution with drawing helpers in 1920x1080 coordinates. Every shape is drawn on a small
    scratch image and alpha-composited, so translucent shapes blend with what is under them."""

    def __init__(self, size=(W, H)):
        self.size = size
        self.img = Image.new('RGBA', (size[0] * S, size[1] * S), (0, 0, 0, 0))

    @staticmethod
    def c(col, a=255):
        return tuple(col[:3]) + (a,)

    def _shape(self, box, fn, pad=0):
        """Runs fn(draw, ox, oy) on a scratch image covering box (in S-pixels) and composites it."""
        x0, y0, x1, y1 = box
        x0, y0 = int(max(0, x0 - pad - 2)), int(max(0, y0 - pad - 2))
        x1 = int(min(self.img.width, x1 + pad + 3))
        y1 = int(min(self.img.height, y1 + pad + 3))
        if x1 <= x0 or y1 <= y0:
            return
        tmp = Image.new('RGBA', (x1 - x0, y1 - y0), (0, 0, 0, 0))
        fn(ImageDraw.Draw(tmp), x0, y0)
        self.img.alpha_composite(tmp, (x0, y0))

    @staticmethod
    def _bbox(pts):
        xs, ys = [p[0] for p in pts], [p[1] for p in pts]
        return min(xs), min(ys), max(xs), max(ys)

    def line(self, pts, col, w=1.5, a=255, closed=False):
        p = [(x * S, y * S) for x, y in pts]
        if closed:
            p = p + [p[0]]
        width = max(1, round(w * S))
        self._shape(self._bbox(p), lambda d, ox, oy: d.line([(x - ox, y - oy) for x, y in p], fill=self.c(col, a),
                                                          width=width, joint='curve'), pad=width)

    def rect(self, x0, y0, x1, y1, fill=None, outline=None, w=1.5, a=255, r=0, fa=255):
        box = (x0 * S, y0 * S, x1 * S, y1 * S)
        width = max(1, round(w * S))
        self._shape(box, lambda d, ox, oy: d.rounded_rectangle((box[0] - ox, box[1] - oy, box[2] - ox, box[3] - oy), r * S,
                                                               fill=self.c(fill, fa) if fill else None,
                                                               outline=self.c(outline, a) if outline else None, width=width))

    def circle(self, cx, cy, r, fill=None, outline=None, w=1.5, a=255, fa=255):
        box = ((cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S)
        width = max(1, round(w * S))
        self._shape(box, lambda d, ox, oy: d.ellipse((box[0] - ox, box[1] - oy, box[2] - ox, box[3] - oy),
                                                     fill=self.c(fill, fa) if fill else None,
                                                     outline=self.c(outline, a) if outline else None, width=width))

    def arc(self, cx, cy, r, a0, a1, col, w=1.5, a=255):
        box = ((cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S)
        width = max(1, round(w * S))
        self._shape(box, lambda d, ox, oy: d.arc((box[0] - ox, box[1] - oy, box[2] - ox, box[3] - oy), a0, a1,
                                                 fill=self.c(col, a), width=width))

    def poly(self, pts, fill, a=255):
        p = [(x * S, y * S) for x, y in pts]
        self._shape(self._bbox(p), lambda d, ox, oy: d.polygon([(x - ox, y - oy) for x, y in p], fill=self.c(fill, a)))

    def text(self, x, y, s, size, col, anchor='ls', a=255, weight=None):
        return FONT.draw(self.img, (x * S, y * S), s, size * S, self.c(col, a), weight=weight, anchor=anchor) / S

    def grad(self, x0, y0, x1, y1, top, bot, a=255):
        g = Image.new('RGBA', (1, 256))
        for i in range(256):
            t = i / 255
            g.putpixel((0, i), tuple(round(top[k] + (bot[k] - top[k]) * t) for k in range(3)) + (a,))
        g = g.resize((round((x1 - x0) * S), round((y1 - y0) * S)))
        self.img.alpha_composite(g, (round(x0 * S), round(y0 * S)))

    def scanlines(self, x0, y0, x1, y1, col, a=10, step=3):
        tmp = Image.new('RGBA', (round((x1 - x0) * S), round((y1 - y0) * S)), (0, 0, 0, 0))
        d = ImageDraw.Draw(tmp)
        for y in range(0, round(y1 - y0), step):
            d.rectangle((0, y * S, tmp.width, y * S + S - 1), fill=self.c(col, a))
        self.img.alpha_composite(tmp, (round(x0 * S), round(y0 * S)))

    def final(self):
        return self.img.resize(self.size, Image.LANCZOS)


def glow(light: Image.Image, radius=5, strength=0.7, shadow=0.55):
    """Light layer + a soft halo under it, and under that a faint dark edge so thin lines stay readable over a bright
    background (the station behind the HUD)."""
    alpha = light.getchannel('A')
    dark = Image.new('RGBA', light.size, (0, 4, 8, 0))
    dark.putalpha(alpha.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(2)).point(lambda v: int(v * shadow)))
    halo = light.filter(ImageFilter.GaussianBlur(radius))
    a = halo.getchannel('A').point(lambda v: int(v * strength))
    halo.putalpha(a)
    out = Image.new('RGBA', light.size, (0, 0, 0, 0))
    out.alpha_composite(dark)
    out.alpha_composite(halo)
    out.alpha_composite(light)
    return out


# ------------------------------------------------------------------------------------------------ the frame

MFD_Y, MFD_H, MFD_W = 704, 300, 384
MFD_X = (352, 768, 1184)
GLASS = 18  # bezel thickness


def background():
    bg = Image.open(BG).convert('RGBA').resize((W, H), Image.NEAREST)
    return bg


def panel(base: Layer, p):
    """The instrument panel face under the glare shield: dark painted metal with three display bezels."""
    base.rect(318, 676, 1602, 1080, fill=(24, 27, 33), r=6)
    base.rect(318, 676, 1602, 684, fill=(40, 44, 52))
    for x in MFD_X:
        bezel(base, x, MFD_Y, MFD_W, MFD_H)
    # small panel screws
    for x, y in ((330, 694), (1590, 694), (330, 1066), (1590, 1066)):
        base.circle(x, y, 3.5, fill=(58, 62, 70))
        base.line([(x - 2, y), (x + 2, y)], (20, 22, 26), 1)


def bezel(base: Layer, x, y, w, h):
    base.rect(x - 4, y - 4, x + w + 4, y + h + 4, fill=(12, 13, 16), r=10)
    base.rect(x, y, x + w, y + h, fill=(34, 38, 45), r=8)
    base.rect(x + 2, y + 2, x + w - 2, y + 4, fill=(54, 59, 68))
    # soft keys under the glass
    kw = (w - 2 * GLASS - 4 * 10) / 5
    for i in range(5):
        kx = x + GLASS + i * (kw + 10)
        base.rect(kx, y + h - 13, kx + kw, y + h - 5, fill=(52, 56, 64), r=2)
    for sx in (x + 7, x + w - 7):
        for sy in (y + 7, y + h - 7):
            base.circle(sx, sy, 2.2, fill=(70, 74, 82))


def glass(base: Layer, x, y, w, h, p):
    gx0, gy0, gx1, gy1 = x + GLASS, y + GLASS, x + w - GLASS, y + h - GLASS - 12
    base.rect(gx0 - 2, gy0 - 2, gx1 + 2, gy1 + 2, fill=(4, 6, 9), r=4)
    base.grad(gx0, gy0, gx1, gy1, p['glass_top'], p['glass_bot'])
    base.scanlines(gx0, gy0, gx1, gy1, p['main'], a=7)
    # a faint reflection across the glass corner
    base.poly([(gx0, gy0), (gx0 + 120, gy0), (gx0, gy0 + 70)], (255, 255, 255), a=6)
    return gx0, gy0, gx1, gy1


def page_header(L: Layer, g, title, p, keys):
    gx0, gy0, gx1, gy1 = g
    L.text(gx0 + 10, gy0 + 16, title, 12, p['main'])
    L.line([(gx0 + 8, gy0 + 23), (gx1 - 8, gy0 + 23)], p['dim'], 1)
    # soft key labels along the bottom edge of the glass
    kw = (gx1 - gx0) / 5
    for i, k in enumerate(keys):
        if not k:
            continue
        cx = gx0 + kw * (i + 0.5)
        sel = k.startswith('*')
        k = k.lstrip('*')
        L.text(cx, gy1 - 6, k, 8.5, p['main'] if sel else p['faint'], anchor='ms')
        if sel:
            L.line([(cx - 16, gy1 - 2), (cx + 16, gy1 - 2)], p['main'], 1.5)


# ------------------------------------------------------------------------------------------------ the three pages

def page_thrust(L: Layer, g, p, s):
    gx0, gy0, gx1, gy1 = g
    page_header(L, g, 'İTKİ / YAKIT', p, ['*YAKIT', 'MOTOR', 'AYIR', '', 'MENÜ'])
    # segmented fuel column
    fx, fy0, fy1 = gx0 + 18, gy0 + 42, gy1 - 30
    segs = 20
    sh = (fy1 - fy0 - (segs - 1) * 3) / segs
    lit = round(segs * s['fuel'])
    low = s['fuel'] < 0.25
    for i in range(segs):
        y1 = fy1 - i * (sh + 3)
        on = i < lit
        col = (p['warn'] if low else p['main']) if on else p['dim']
        L.rect(fx, y1 - sh, fx + 30, y1, fill=col, fa=235 if on else 60, r=1)
    L.text(fx + 15, fy0 - 6, 'YAKIT', 9, p['faint'], anchor='ms')
    # percentage and delta-v
    tx = fx + 52
    L.text(tx, gy0 + 50, 'KALAN', 9, p['faint'])
    L.text(tx, gy0 + 82, '%' + tr_num(s['fuel'] * 100), 26, p['warn'] if low else p['text'])
    L.text(tx, gy0 + 110, 'Δv', 9, p['faint'])
    w = L.text(tx, gy0 + 138, tr_num(s['dv']), 22, p['main'])
    L.text(tx + w + 6, gy0 + 138, 'm/s', 10, p['faint'])
    # throttle dial
    cx, cy, r = gx1 - 70, gy0 + 92, 48
    L.arc(cx, cy, r, 150, 390, p['dim'], 3)
    a1 = 150 + 240 * s['throttle']
    L.arc(cx, cy, r, 150, a1, p['main'], 4)
    for k in range(0, 11):
        a = math.radians(150 + 24 * k)
        r0 = r + 5 if k % 5 == 0 else r + 3
        L.line([(cx + (r + 1) * math.cos(a), cy + (r + 1) * math.sin(a)), (cx + (r0 + 4) * math.cos(a), cy + (r0 + 4) * math.sin(a))],
               p['faint'], 1.2)
    a = math.radians(a1)
    L.line([(cx, cy), (cx + (r - 8) * math.cos(a), cy + (r - 8) * math.sin(a))], p['accent'], 2.5)
    L.circle(cx, cy, 4, fill=p['accent'])
    L.text(cx, cy + 26, '%' + tr_num(s['throttle'] * 100), 16, p['text'], anchor='ms')
    L.text(cx, cy + 40, 'GAZ', 9, p['faint'], anchor='ms')
    # engine temperature and health
    by = gy1 - 64
    for label, frac, value, col in (('MOTOR ISISI', s['temp'] / 1000, tr_num(s['temp']) + ' °C', p['main']),
                                    ('SAĞLIK', s['health'], '%' + tr_num(s['health'] * 100), p['good'])):
        L.text(tx, by, label, 9, p['faint'])
        L.text(gx1 - 12, by, value, 10, p['text'], anchor='rs')
        L.rect(tx, by + 5, gx1 - 12, by + 10, fill=p['dim'], fa=70, r=1)
        L.rect(tx, by + 5, tx + (gx1 - 12 - tx) * frac, by + 10, fill=col, r=1)
        by += 26


def page_flight(L: Layer, base: Layer, g, p, s):
    gx0, gy0, gx1, gy1 = g
    page_header(L, g, 'UÇUŞ', p, ['*UÇUŞ', 'HUD', '', '', 'MENÜ'])
    top, bot = gy0 + 42, gy1 - 34
    cx, cy = (gx0 + gx1) / 2, (top + bot) / 2
    R = min((bot - top) / 2 - 4, 86)
    # attitude ball, drawn on its own layer and clipped to a circle
    ball = Layer()
    roll = math.radians(s['roll'])
    ppd = R / 30  # px per degree of pitch
    hy = cy + s['pitch'] * ppd
    big = 400

    def rot(x, y):
        dx, dy = x - cx, y - cy
        return (cx + dx * math.cos(roll) - dy * math.sin(roll), cy + dx * math.sin(roll) + dy * math.cos(roll))
    ball.poly([rot(cx - big, hy - big), rot(cx + big, hy - big), rot(cx + big, hy), rot(cx - big, hy)], p['sky'])
    ball.poly([rot(cx - big, hy), rot(cx + big, hy), rot(cx + big, hy + big), rot(cx - big, hy + big)], p['ground'])
    ball.line([rot(cx - big, hy), rot(cx + big, hy)], p['text'], 1.5)
    for deg in (-20, -10, 10, 20):
        y = hy - deg * ppd
        half = 22 if abs(deg) == 10 else 32
        ball.line([rot(cx - half, y), rot(cx + half, y)], p['text'], 1.2, a=210)
    mask = Image.new('L', (W * S, H * S), 0)
    ImageDraw.Draw(mask).ellipse(((cx - R) * S, (cy - R) * S, (cx + R) * S, (cy + R) * S), fill=255)
    clipped = Image.new('RGBA', (W * S, H * S), (0, 0, 0, 0))
    clipped.paste(ball.img, (0, 0), mask)
    base.img.alpha_composite(clipped)
    L.circle(cx, cy, R, outline=p['dim'], w=1.5)
    # roll scale
    for deg in (-60, -45, -30, -20, -10, 0, 10, 20, 30, 45, 60):
        a = math.radians(-90 + deg)
        r1 = R + (8 if deg % 30 == 0 else 5)
        L.line([(cx + R * math.cos(a), cy + R * math.sin(a)), (cx + r1 * math.cos(a), cy + r1 * math.sin(a))], p['text'], 1.3)
    a = math.radians(-90 + s['roll'])
    tip = (cx + (R - 2) * math.cos(a), cy + (R - 2) * math.sin(a))
    L.poly([tip, (tip[0] - 5 * math.cos(a) - 4 * math.sin(a), tip[1] - 5 * math.sin(a) + 4 * math.cos(a)),
            (tip[0] - 5 * math.cos(a) + 4 * math.sin(a), tip[1] - 5 * math.sin(a) - 4 * math.cos(a))], p['accent'])
    # fixed aircraft symbol
    L.line([(cx - 38, cy), (cx - 14, cy), (cx - 8, cy + 6)], p['accent'], 3)
    L.line([(cx + 38, cy), (cx + 14, cy), (cx + 8, cy + 6)], p['accent'], 3)
    L.circle(cx, cy, 2.5, fill=p['accent'])
    # speed tape (left) and altitude tape (right)
    tape(L, gx0 + 8, top, 58, bot - top, s['speed'], 50, 'HIZ', 'm/s', p, left=True)
    tape(L, gx1 - 66, top, 58, bot - top, s['alt'], 500, 'İRTİFA', 'm', p, left=False)
    # vertical speed, a short scale between the ball and the altitude tape
    vx = gx1 - 82
    L.line([(vx, cy - 50), (vx, cy + 50)], p['dim'], 1)
    for k in (-2, -1, 0, 1, 2):
        L.line([(vx - 3, cy - k * 25), (vx, cy - k * 25)], p['faint'], 1)
    vy = cy - max(-50, min(50, s['vs'] * 2))
    L.poly([(vx + 1, vy), (vx - 6, vy - 4), (vx - 6, vy + 4)], p['accent'])
    L.text(cx, bot + 2, 'DİKEY ' + ('+' if s['vs'] > 0 else '') + tr_num(s['vs'], 1) + ' m/s', 9.5, p['text'], anchor='ms')


def tape(L: Layer, x, y, w, h, value, step, label, unit, p, left):
    L.rect(x, y, x + w, y + h, fill=(0, 0, 0), fa=90, outline=p['dim'], w=1, a=160)
    cy = y + h / 2
    ppu = 26 / step
    first = int((value - h / 2 / ppu) // step) * step
    v = first
    while v <= value + h / 2 / ppu + step:
        ty = cy - (v - value) * ppu
        if y + 6 < ty < y + h - 6:
            tx0, tx1 = (x + w - 8, x + w) if left else (x, x + 8)
            L.line([(tx0, ty), (tx1, ty)], p['faint'], 1.2)
            if v >= 0:
                L.text(x + w - 11 if left else x + 12, ty + 4, tr_num(v), 9, p['faint'], anchor='rs' if left else 'ls')
        v += step
    # the current value in a pointer box
    bx0, bx1 = x - 2, x + w + 2
    if left:
        pts = [(bx0, cy - 11), (bx1 - 6, cy - 11), (bx1 + 4, cy), (bx1 - 6, cy + 11), (bx0, cy + 11)]
    else:
        pts = [(bx0 + 6, cy - 11), (bx1, cy - 11), (bx1, cy + 11), (bx0 + 6, cy + 11), (bx0 - 4, cy)]
    L.poly(pts, (0, 0, 0), a=235)
    L.line(pts, p['main'], 1.5, closed=True)
    L.text((bx0 + bx1) / 2 + (-2 if left else 2), cy + 6, tr_num(value), 13, p['text'], anchor='ms')
    L.text(x + w / 2, y - 4, label, 8.5, p['faint'], anchor='ms')
    L.text(x + w / 2, y + h + 10, unit, 8.5, p['faint'], anchor='ms')


def page_nav(L: Layer, g, p, s):
    gx0, gy0, gx1, gy1 = g
    page_header(L, g, 'NAV', p, ['*HEDEF', 'ROTA', 'MENZİL', '', 'MENÜ'])
    rows = s['targets']
    y = gy0 + 36
    L.text(gx0 + 30, y, 'HEDEF', 8, p['faint'])
    L.text(gx1 - 104, y, 'MESAFE', 8, p['faint'], anchor='rs')
    L.text(gx1 - 10, y, 'VARIŞ', 8, p['faint'], anchor='rs')
    y += 6
    for i, (name, dist, eta, sel) in enumerate(rows):
        ry = y + i * 24
        if sel:
            L.rect(gx0 + 6, ry, gx1 - 6, ry + 20, fill=p['main'], fa=34, outline=p['main'], w=1, a=200, r=2)
            L.poly([(gx0 + 12, ry + 5), (gx0 + 20, ry + 10), (gx0 + 12, ry + 15)], p['accent'])
        L.text(gx0 + 30, ry + 15, name, 11, p['text'] if sel else p['main'])
        L.text(gx1 - 104, ry + 15, dist, 11, p['text'] if sel else p['faint'], anchor='rs')
        L.text(gx1 - 10, ry + 15, eta, 11, p['accent'] if sel else p['faint'], anchor='rs')
    # plan view: range rings, own ship in the centre, contacts
    top = y + len(rows) * 24 + 8
    cx, cy = gx0 + 92, (top + gy1 - 20) / 2 + 2
    R = min(70, (gy1 - 20 - top) / 2 - 2)
    for k in (1, 2, 3):
        L.circle(cx, cy, R * k / 3, outline=p['dim'], w=1, a=200 if k == 3 else 120)
    L.line([(cx - R, cy), (cx + R, cy)], p['dim'], 1, a=90)
    L.line([(cx, cy - R), (cx, cy + R)], p['dim'], 1, a=90)
    # a sweep
    for k in range(18):
        a = math.radians(-60 - k * 2.2)
        L.line([(cx, cy), (cx + R * math.cos(a), cy + R * math.sin(a))], p['main'], 1, a=max(0, 70 - k * 4))
    L.poly([(cx, cy - 7), (cx - 5, cy + 5), (cx, cy + 2), (cx + 5, cy + 5)], p['accent'])
    for bx, by, label, col in s['contacts']:
        px, py = cx + bx * R, cy + by * R
        L.rect(px - 3.5, py - 3.5, px + 3.5, py + 3.5, outline=p[col], w=1.5)
        L.text(px + 7, py + 4, label, 8, p[col])
    L.text(cx + R * 0.72 + 4, cy + R * 0.72 + 6, tr_num(s['range']) + ' km', 8, p['faint'])
    # route summary to the right of the plan view
    rx = gx0 + 182
    info = s['route']
    ry = top + 10
    for k, v in info:
        L.text(rx, ry, k, 8, p['faint'])
        L.text(rx, ry + 18, v, 13, p['text'])
        ry += 36


# ------------------------------------------------------------------------------------------------ HUD

HUD = (744, 200, 1176, 612)   # combiner glass on the glare shield


def hud_glass(base: Layer, p):
    x0, y0, x1, y1 = HUD
    base.rect(x0, y0, x1, y1, fill=(4, 14, 22), fa=96, outline=(60, 66, 76), w=3, r=6)
    base.rect(x0 + 3, y0 + 3, x1 - 3, y0 + 7, fill=(255, 255, 255), fa=14)
    # the two posts holding the glass
    for x in (x0 + 20, x1 - 28):
        base.rect(x, y1, x + 8, 640, fill=(40, 44, 52))


def hud(L: Layer, p, s):
    x0, y0, x1, y1 = HUD
    col = p['main']
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2 + 10
    # heading tape along the top
    hy = y0 + 34
    hdg = s['heading']
    ppd = 9
    for d in range(int(hdg) - 22, int(hdg) + 23):
        x = cx + (d - hdg) * ppd
        if d % 5:
            continue
        big = d % 10 == 0
        L.line([(x, hy), (x, hy - (9 if big else 5))], col, 1.4)
        if big:
            L.text(x, hy - 14, f'{d % 360:03d}', 10, col, anchor='ms')
    L.line([(cx - 200, hy + 1), (cx + 200, hy + 1)], col, 1, a=120)
    L.poly([(cx, hy + 3), (cx - 6, hy + 11), (cx + 6, hy + 11)], col)
    L.rect(cx - 24, hy + 13, cx + 24, hy + 31, fill=(0, 0, 0), fa=110, outline=col, w=1.3)
    L.text(cx, hy + 27, f'{round(hdg) % 360:03d}', 12, col, anchor='ms')
    # pitch ladder, rolled
    roll = math.radians(s['roll'])
    ppd_p = 13

    def rot(x, y):
        dx, dy = x - cx, y - cy
        return (cx + dx * math.cos(roll) - dy * math.sin(roll), cy + dx * math.sin(roll) + dy * math.cos(roll))
    for deg in range(-10, 15, 5):
        y = cy - (deg - s['pitch']) * ppd_p
        if not (y0 + 80 < y < y1 - 40):
            continue
        if deg == 0:
            L.line([rot(cx - 190, y), rot(cx - 40, y)], col, 1.6)
            L.line([rot(cx + 40, y), rot(cx + 190, y)], col, 1.6)
            continue
        gap, ln = 34, 46
        tick = 7 if deg > 0 else -7
        for sgn in (-1, 1):
            a, b = cx + sgn * gap, cx + sgn * (gap + ln)
            if deg > 0:
                L.line([rot(a, y), rot(b, y), rot(b, y + tick)], col, 1.4)
            else:
                for k in range(4):  # dashed below the horizon
                    t0, t1 = a + sgn * k * 12, a + sgn * (k * 12 + 7)
                    L.line([rot(t0, y), rot(t1, y)], col, 1.4)
                L.line([rot(b, y), rot(b, y + tick)], col, 1.4)
            tx, ty = rot(cx + sgn * (gap + ln + 16), y + 4)
            L.text(tx, ty, str(abs(deg)), 9, col, anchor='ms')
    # flight path marker (where the ship is actually going)
    fx, fy = cx + s['fpm'][0], cy + s['fpm'][1]
    L.circle(fx, fy, 8, outline=col, w=1.8)
    L.line([(fx - 22, fy), (fx - 8, fy)], col, 1.8)
    L.line([(fx + 8, fy), (fx + 22, fy)], col, 1.8)
    L.line([(fx, fy - 8), (fx, fy - 16)], col, 1.8)
    # boresight cross (where the nose points)
    L.line([(cx - 8, cy), (cx - 3, cy)], col, 1.4)
    L.line([(cx + 3, cy), (cx + 8, cy)], col, 1.4)
    L.line([(cx, cy - 3), (cx, cy - 8)], col, 1.4)
    # side readouts
    L.text(x0 + 18, cy - 50, 'HIZ', 9, col)
    L.rect(x0 + 16, cy - 44, x0 + 92, cy - 22, outline=col, w=1.3, fill=(0, 0, 0), fa=90)
    L.text(x0 + 88, cy - 27, tr_num(s['speed']), 13, col, anchor='rs')
    L.text(x1 - 18, cy - 50, 'İRTİFA', 9, col, anchor='rs')
    L.rect(x1 - 104, cy - 44, x1 - 16, cy - 22, outline=col, w=1.3, fill=(0, 0, 0), fa=90)
    L.text(x1 - 20, cy - 27, tr_num(s['alt']), 13, col, anchor='rs')
    L.text(x0 + 18, cy - 4, 'GAZ %' + tr_num(s['throttle'] * 100), 9, col)
    L.text(x1 - 18, cy - 4, ('+' if s['vs'] > 0 else '') + tr_num(s['vs'], 1) + ' m/s', 9, col, anchor='rs')
    # target bracket on the station, with its name and range
    bx0, by0, bx1, by1 = s['target_box']
    tcol = p['accent']
    for (x, y, dx, dy) in ((bx0, by0, 1, 1), (bx1, by0, -1, 1), (bx0, by1, 1, -1), (bx1, by1, -1, -1)):
        L.line([(x + dx * 18, y), (x, y), (x, y + dy * 18)], tcol, 2)
    L.text(bx0 + 6, by0 + 18, s['target_name'], 10, tcol)
    L.text(bx1 - 6, by0 + 18, s['target_range'], 10, tcol, anchor='rs')
    L.text((bx0 + bx1) / 2, by1 + 16, s['target_closing'], 9, tcol, anchor='ms')


# ------------------------------------------------------------------------------------------------ warning panel

LAMPS = [('DÜŞÜK YAKIT', 'fuel', 'warn'), ('İNİŞ TAKIMI', 'gear', 'good'), ('DESTEK', 'legs', 'warn'),
         ('ACİL DÖNÜŞ', 'return', 'alarm')]
WARN = (656, 618, 1264, 670)


def lamp_icon(L: Layer, kind, cx, cy, col, a=255):
    if kind == 'fuel':   # a drop
        pts = [(cx, cy - 9)]
        for k in range(0, 181, 15):
            t = math.radians(k)
            pts.append((cx + 6 * math.cos(t - math.pi), cy + 2 + 6 * math.sin(t)))
        pts.append((cx, cy - 9))
        L.line(pts, col, 1.6, a=a)
        L.line([(cx - 2.5, cy + 3), (cx - 1, cy + 5)], col, 1.2, a=a)
    elif kind == 'gear':  # a wheel on a strut
        L.line([(cx - 6, cy - 9), (cx, cy - 2)], col, 1.6, a=a)
        L.circle(cx, cy + 3, 5.5, outline=col, w=1.6, a=a)
        L.circle(cx, cy + 3, 1.5, fill=col, fa=a)
    elif kind == 'legs':  # two splayed legs with feet
        L.line([(cx - 7, cy - 6), (cx + 7, cy - 6)], col, 1.6, a=a)
        L.line([(cx - 4, cy - 6), (cx - 8, cy + 6), (cx - 11, cy + 6)], col, 1.6, a=a)
        L.line([(cx + 4, cy - 6), (cx + 8, cy + 6), (cx + 11, cy + 6)], col, 1.6, a=a)
    elif kind == 'return':  # a U-turn arrow
        L.line([(cx + 6, cy + 7), (cx + 6, cy - 2)], col, 1.8, a=a)
        L.arc(cx, cy - 2, 6, 180, 360, col, 1.8, a=a)
        L.line([(cx - 6, cy - 2), (cx - 6, cy + 4)], col, 1.8, a=a)
        L.line([(cx - 10, cy + 1), (cx - 6, cy + 6), (cx - 2, cy + 1)], col, 1.8, a=a)


def lamp(base: Layer, L: Layer, x, y, w, h, label, kind, col, state, p):
    """state: 'off', 'on', 'blink_on' (lit phase of a blinking lamp), 'blink_off' (dark phase)."""
    base.rect(x, y, x + w, y + h, fill=(8, 9, 12), r=3)
    base.rect(x + 2, y + 2, x + w - 2, y + h - 2, fill=(18, 20, 24), r=2)
    if state in ('on', 'blink_on'):
        base.rect(x + 2, y + 2, x + w - 2, y + h - 2, fill=(6, 7, 9), r=2)
        base.rect(x + 2, y + 2, x + w - 2, y + h - 2, fill=col, fa=60, r=2)
        L.rect(x + 6, y + 6, x + w - 6, y + h - 6, fill=col, fa=40, r=2)
        L.rect(x + 2, y + 2, x + w - 2, y + h - 2, outline=col, w=1.5, r=2)
        lamp_icon(L, kind, x + 18, y + h / 2, col)
        L.text(x + 34, y + h / 2 + 4.5, label, 10, col)
    else:
        a = 190 if state == 'blink_off' else 170
        lamp_icon(L, kind, x + 18, y + h / 2, p['faint'], a=a)
        L.text(x + 34, y + h / 2 + 4.5, label, 10, p['faint'], a=a)
    if state.startswith('blink'):
        # the blink marker: two small ticks in the corner
        for k in range(2):
            L.rect(x + w - 10 + k * 4, y + 4, x + w - 8 + k * 4, y + 7, fill=col if state == 'blink_on' else p['faint'])


def warning_panel(base: Layer, L: Layer, p, states):
    x0, y0, x1, y1 = WARN
    base.rect(x0 - 10, y0 - 8, x1 + 10, y1 + 8, fill=(10, 11, 14), r=6)
    base.rect(x0 - 8, y0 - 6, x1 + 8, y1 + 6, fill=(20, 22, 27), r=5)
    lw = (x1 - x0 - 3 * 8) / 4
    for i, (label, kind, colkey) in enumerate(LAMPS):
        lamp(base, L, x0 + i * (lw + 8), y0, lw, y1 - y0, label, kind, p[colkey], states[i], p)


# ------------------------------------------------------------------------------------------------ scenes

STATE = {
    'military': dict(fuel=0.22, dv=476, throttle=0.64, temp=702, health=0.94, pitch=4, roll=-6, speed=186, alt=212,
                     vs=-3.2, heading=4, fpm=(6, 22),
                     targets=[('İSTASYON', '1,2 km', '00:42', True), ('AY', '384.400 km', '3 sa 12 dk', False),
                              ('DÜNYA', '412 km', '18 dk', False)],
                     contacts=[(0.05, -0.62, 'İST', 'accent'), (-0.55, 0.42, 'ENK', 'faint'), (0.7, 0.2, 'MKŞ', 'faint')],
                     range=2, route=[('YAKLAŞMA', '28 m/s'), ('KALAN Δv', '476 m/s')],
                     lamps=['blink_on', 'off', 'on', 'off'],
                     target_box=(800, 268, 1060, 590), target_name='İSTASYON', target_range='1,2 km',
                     target_closing='YAKLAŞMA 28 m/s'),
    'civil': dict(fuel=0.62, dv=2054, throttle=0.38, temp=540, health=1.0, pitch=2, roll=3, speed=124, alt=212,
                  vs=1.4, heading=358, fpm=(-4, 10),
                  targets=[('İSTASYON', '1,2 km', '00:42', True), ('AY', '384.400 km', '3 sa 12 dk', False),
                           ('DÜNYA', '412 km', '18 dk', False)],
                  contacts=[(0.05, -0.62, 'İST', 'accent'), (-0.55, 0.42, 'ENK', 'faint')],
                  range=2, route=[('YAKLAŞMA', '12 m/s'), ('KALAN Δv', '2.054 m/s')],
                  lamps=['off', 'on', 'off', 'off'],
                  target_box=(800, 268, 1060, 590), target_name='İSTASYON', target_range='1,2 km',
                  target_closing='YAKLAŞMA 12 m/s'),
}


def scene(line, boot=None):
    p = PALETTES[line]
    s = STATE[line]
    img = background()
    base, light, over = Layer(), Layer(), Layer()
    panel(base, p)
    hud_glass(base, p)
    glasses = [glass(base, x, MFD_Y, MFD_W, MFD_H, p) for x in MFD_X]
    if boot is None:
        page_thrust(light, glasses[0], p, s)
        page_flight(light, base, glasses[1], p, s)
        page_nav(light, glasses[2], p, s)
        hud(light, p, s)
        warning_panel(base, light, p, s['lamps'])
    else:
        boot_frame(base, light, glasses, p, s, boot, over)
    img.alpha_composite(base.final())
    img.alpha_composite(glow(light.final(), 4, 0.75))
    img.alpha_composite(over.final())
    return img


def boot_frame(base, L, glasses, p, s, t, over):
    """Power-on, 1 s: (0.15) lamp test and a line of light on each glass; (0.45) self test with the mark and bars;
    (0.80) the pages draw in, numbers still settling."""
    if t < 0.3:
        warning_panel(base, L, p, ['on', 'on', 'on', 'on'])   # lamp test: everything lit
        for gx0, gy0, gx1, gy1 in glasses:
            base.rect(gx0, gy0, gx1, gy1, fill=(0, 0, 0), fa=255)
            my = (gy0 + gy1) / 2
            L.line([(gx0 + 40, my), (gx1 - 40, my)], p['main'], 2)
    elif t < 0.6:
        warning_panel(base, L, p, ['off', 'off', 'off', 'off'])
        names = ['İTKİ', 'UÇUŞ', 'NAV']
        for i, (gx0, gy0, gx1, gy1) in enumerate(glasses):
            cx, cy = (gx0 + gx1) / 2, (gy0 + gy1) / 2 - 18
            L.circle(cx, cy - 12, 22, outline=p['main'], w=2)
            L.arc(cx, cy - 12, 30, 200, 340, p['accent'], 2)
            L.text(cx, cy - 7, 'SB', 13, p['main'], anchor='ms')
            L.text(cx, cy + 34, 'SİSTEM TESTİ · ' + names[i], 10, p['text'], anchor='ms')
            L.rect(cx - 70, cy + 44, cx + 70, cy + 48, fill=p['dim'], fa=90)
            L.rect(cx - 70, cy + 44, cx - 70 + 140 * (0.45 + 0.15 * i), cy + 48, fill=p['main'])
            for k, line in enumerate(['GÜÇ ........ TAMAM', 'VERİ YOLU ... TAMAM', 'ALGILAYICI .. ' + ('TAMAM' if i < 2 else '...')]):
                L.text(gx0 + 12, gy1 - 46 + k * 13, line, 8, p['faint'] if k < 2 else p['main'])
        hud_x0, hud_y0, hud_x1, hud_y1 = HUD
        L.text((hud_x0 + hud_x1) / 2, (hud_y0 + hud_y1) / 2, 'HUD HİZALAMA', 11, p['main'], anchor='ms', a=150)
        L.line([((hud_x0 + hud_x1) / 2 - 30, (hud_y0 + hud_y1) / 2 + 14), ((hud_x0 + hud_x1) / 2 + 30, (hud_y0 + hud_y1) / 2 + 14)], p['main'], 1.5, a=150)
    else:
        warning_panel(base, L, p, s['lamps'][:1] + ['off', 'off', 'off'])
        blank = dict(s, speed=0, alt=0, vs=0.0, dv=0, fuel=s['fuel'] * 0.7, throttle=0, temp=0, health=0)
        page_thrust(L, glasses[0], p, blank)
        page_flight(L, base, glasses[1], p, dict(blank, pitch=0, roll=0))
        page_nav(L, glasses[2], p, blank)
        for gx0, gy0, gx1, gy1 in glasses:   # the lower part still clearing: a dark band with a bright edge
            y = gy0 + (gy1 - gy0) * 0.62
            over.grad(gx0, y, gx1, gy1, (3, 7, 12), (2, 4, 8), a=235)
            over.line([(gx0, y), (gx1, y)], p['main'], 1.5, a=230)
        hud_x0, hud_y0, hud_x1, hud_y1 = HUD
        hud(L, p, dict(s, pitch=0, roll=0, fpm=(0, 0)))


BOOT_TIMES = (0.15, 0.45, 0.80)
BOOT_LABELS = [('0,15 sn', 'Lamba testi: bütün uyarı lambaları yanar,', 'her camda bir ışık çizgisi açılır.'),
               ('0,45 sn', 'Sistem testi: işaret, ilerleme çubuğu ve', 'test satırları; HUD hizalanır.'),
               ('0,80 sn', 'Sayfalar gelir: çerçeveler ve etiketler hazır,', 'alt kısım hâlâ temizleniyor.')]


def boot_frames(line):
    return [scene(line, t) for t in BOOT_TIMES]


def boot_strip(line, frames):
    """The three power-on frames stacked: the glare shield and the displays of each, with a note on the left."""
    p = PALETTES[line]
    out = Image.new('RGBA', (W, H), (8, 10, 14, 255))
    crop = (330, 600, 1590, 1012)
    rh = H // 3 - 12
    rw = round((crop[2] - crop[0]) * rh / (crop[3] - crop[1]))
    lay = Layer()
    for i, f in enumerate(frames):
        y = 6 + i * (rh + 12)
        out.alpha_composite(f.crop(crop).resize((rw, rh), Image.LANCZOS), (W - rw - 10, y))
        t, l1, l2 = BOOT_LABELS[i]
        lay.text(40, y + 90, t, 30, p['main'])
        lay.text(40, y + 134, l1, 15, (200, 214, 224))
        lay.text(40, y + 158, l2, 15, (200, 214, 224))
    lay.text(40, H - 30, 'AÇILIŞ · 1 SANİYE · ' + ('ASKERİ HAT' if line == 'military' else 'SİVİL HAT'), 16, (150, 166, 180))
    out.alpha_composite(lay.final())
    return out


def annunciator_sheet():
    out = Image.new('RGBA', (W, 620), (10, 12, 16, 255))
    lay, base = Layer((W, 620)), Layer((W, 620))
    lay.text(40, 60, 'UYARI LAMBALARI · DURUMLAR', 24, (232, 240, 246))
    cols = ['KAPALI', 'YANIK', 'YANIP SÖNÜYOR (açık evre)', 'YANIP SÖNÜYOR (kapalı evre)']
    for line_i, line in enumerate(('military', 'civil')):
        p = PALETTES[line]
        y0 = 130 + line_i * 240
        lay.text(40, y0 - 14, 'ASKERİ HAT' if line == 'military' else 'SİVİL HAT', 16, p['main'])
        for j, c in enumerate(cols):
            lay.text(300 + j * 400, y0 - 14, c, 12, (150, 166, 180))
        for i, (label, kind, colkey) in enumerate(LAMPS):
            for j, st in enumerate(('off', 'on', 'blink_on', 'blink_off')):
                if st.startswith('blink') and kind in ('gear', 'legs'):
                    lay.text(450 + j * 400, y0 + i * 50 + 26, '—', 14, (90, 100, 112), anchor='ms')
                    continue
                lamp(base, lay, 300 + j * 400, y0 + i * 50, 300, 40, label, kind, p[colkey], st, p)
            lay.text(40, y0 + i * 50 + 26, {'fuel': 'yakıt < %25', 'gear': 'takım açık', 'legs': 'destek açık',
                                             'return': 'acil dönüş'}[kind], 12, (150, 166, 180))
    note = 'Yanıp sönme: 2 Hz, açık evre 300 ms. DÜŞÜK YAKIT ve ACİL DÖNÜŞ uyarıdır, yanıp söner; İNİŞ TAKIMI ve DESTEK durum lambasıdır, sabit yanar.'
    lay.text(40, 600, note, 13, (150, 166, 180))
    out.alpha_composite(base.final())
    out.alpha_composite(glow(lay.final(), 3, 0.6))
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    for line in ('military', 'civil'):
        scene(line).convert('RGB').save(os.path.join(OUT, f'cockpit_mockup_{line}.png'))
        frames = boot_frames(line)
        for i, f in enumerate(frames):
            f.convert('RGB').save(os.path.join(OUT, f'cockpit_mockup_{line}_boot_{i + 1}.png'))
        boot_strip(line, frames).convert('RGB').save(os.path.join(OUT, f'cockpit_mockup_{line}_boot.png'))
    annunciator_sheet().convert('RGB').save(os.path.join(OUT, 'cockpit_mockup_lamps.png'))
    print('mockups written to', OUT)


if __name__ == '__main__':
    main()
