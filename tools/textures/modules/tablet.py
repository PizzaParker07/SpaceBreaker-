"""Mission tablet: the hand-held field guide and research terminal (item model faces and GUI art).

Look: real space-agency hardware, alive. White anodised aluminium shell, orange protective foam on the corners,
gold foil on the back, amber and cyan indicator lights, a deep blue glass screen. Everything is drawn here."""
import math
import random

from PIL import Image

from sbtex.core import Canvas, ramp, mix

# ----------------------------------------------------------------------------- materials
ALU = ramp('#8e979f', '#b4bcc3', '#d3d9de', '#e9edf0', '#fbfcfd')
SEAM = ramp('#5d656c', '#737c84')
FOAM = ramp('#9c3a0c', '#c24f12', '#e2681c', '#f3873a', '#ffab66')
GOLD = ramp('#6e4a10', '#9c6d16', '#c9971f', '#e8c04a', '#fde58a')
GLASS = ramp('#02060f', '#061226', '#0b1d3a', '#14305a', '#244b82')
CYAN = ramp('#0f5d6c', '#1a9db0', '#3fd6e6', '#9af4fb', '#e8feff')
AMBER = ramp('#7a3c06', '#c2690c', '#f19a1c', '#ffc457', '#fff0c2')


def shell() -> Canvas:
    """White aluminium with a faint brushed grain, a panel seam and four screws."""
    rng = random.Random(11)
    cv = Canvas()
    for y in range(16):
        grain = rng.random() * 0.25
        for x in range(16):
            v = 0.62 + grain + (rng.random() - 0.5) * 0.12 - 0.06 * (y / 15)
            cv[x, y] = ALU[max(1, min(4, int(v * 4.6)))]
    for x in range(16):
        cv[x, 0] = ALU[1]
        cv[x, 15] = ALU[0]
    for y in range(16):
        cv[0, y] = ALU[2]
        cv[15, y] = ALU[0]
    for x in range(2, 14):
        cv[x, 12] = SEAM[1]
    for sx, sy in ((2, 2), (13, 2), (2, 13), (13, 13)):
        cv[sx, sy] = SEAM[0]
    return cv


def screen(on: bool) -> Canvas:
    """The screen glass. Off: deep blue with a reflection streak. On: a tiny mission-control layout."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            v = 1 + (y / 15) * 1.2
            cv[x, y] = GLASS[int(v)]
    if not on:
        for i in range(16):
            x, y = i, 15 - i - 3
            if 0 <= y < 16:
                cv[x, y] = GLASS[3]
            if 0 <= y + 1 < 16:
                cv[x, y + 1] = GLASS[2]
        return cv
    # header bar
    for x in range(1, 15):
        cv[x, 1] = CYAN[1]
    cv[1, 1] = AMBER[3]
    cv[2, 1] = AMBER[2]
    # tab column
    for y in (4, 7, 10, 13):
        cv[1, y] = CYAN[3] if y == 4 else CYAN[1]
        cv[2, y] = CYAN[2] if y == 4 else CYAN[0]
    # ringed planet
    for x in range(16):
        for y in range(16):
            dx, dy = x - 9.5, y - 7.5
            if dx * dx + dy * dy <= 7.5:
                shade = 0.5 + 0.5 * (-dx - dy) / 4
                cv[x, y] = mix(CYAN[1], CYAN[3], max(0, min(1, shade)))
    for x in range(5, 15):
        y = 8 + (x - 9.5) * -0.25
        yy = int(round(y))
        if not (7 <= x <= 12 and 6 <= yy <= 9):
            cv[x, yy] = AMBER[3]
    # data bars
    for i, w in enumerate((5, 3, 6)):
        for x in range(5, 5 + w):
            cv[x, 12 + i] = CYAN[2] if i != 1 else AMBER[2]
    return cv


def foam() -> Canvas:
    rng = random.Random(5)
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            v = 2 + (rng.random() - 0.5) * 1.6
            cv[x, y] = FOAM[max(0, min(4, int(round(v))))]
    for _ in range(14):
        cv[rng.randrange(16), rng.randrange(16)] = FOAM[0]
    return cv


def gold() -> Canvas:
    """Crinkled gold foil for the back."""
    rng = random.Random(23)
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            v = 2.2 + math.sin(x * 1.3 + y * 0.7) * 0.9 + math.sin(y * 2.1 - x * 0.4) * 0.6 + (rng.random() - 0.5) * 0.8
            cv[x, y] = GOLD[max(0, min(4, int(round(v))))]
    return cv


def keys() -> Canvas:
    """Bezel keys: amber, cyan and white caps on a dark recess."""
    cv = Canvas(fill=(40, 44, 50, 255))
    for x0, r in ((0, AMBER), (5, CYAN), (10, ALU)):
        for y in range(16):
            for x in range(x0, x0 + 5):
                cv[x, y] = r[2] if (x - x0) in (1, 2, 3) and 1 <= y <= 14 else r[1]
        cv[x0 + 1, 1] = r[4]
    return cv


# ----------------------------------------------------------------------------- GUI

def _img(w, h):
    return Image.new('RGBA', (w, h), (0, 0, 0, 0))


def bezel() -> Image.Image:
    """Nine-slice tablet frame (64x64, border 16): aluminium shell, orange foam corner bumpers, a black rim and a
    thin cyan bevel round the glass. The centre is transparent (the screen is drawn by the GUI)."""
    W = 64
    img = _img(W, W)
    p = img.load()
    rng = random.Random(3)
    for y in range(W):
        for x in range(W):
            edge = min(x, y, W - 1 - x, W - 1 - y)
            if edge >= 16:
                continue
            if edge == 0:
                c = SEAM[0]
            elif edge == 1:
                c = ALU[4] if (x < W // 2 or y < W // 2) else ALU[1]
            elif edge < 12:
                v = 0.7 + (rng.random() - 0.5) * 0.12 - 0.12 * (y / W)
                c = ALU[max(1, min(4, int(v * 4.6)))]
                if edge == 10:
                    c = ALU[0]
            elif edge < 15:
                c = (8, 10, 14)
            else:
                c = CYAN[1]
            p[x, y] = c + (255,)
    # rounded outer corners
    for cx, cy in ((0, 0), (W - 1, 0), (0, W - 1), (W - 1, W - 1)):
        for dx in range(3):
            for dy in range(3 - dx):
                p[abs(cx - dx), abs(cy - dy)] = (0, 0, 0, 0)
    # orange foam bumpers on the corners
    for cx, cy in ((0, 0), (W - 10, 0), (0, W - 10), (W - 10, W - 10)):
        for dy in range(10):
            for dx in range(10):
                x, y = cx + dx, cy + dy
                if p[x, y][3] == 0:
                    continue
                inner = (dx in (0, 9) or dy in (0, 9))
                v = 2 + (rng.random() - 0.5) * 1.4 - (1 if inner else 0)
                p[x, y] = FOAM[max(0, min(4, int(round(v))))] + (255,)
    # screws in the middle of each side
    for x, y in ((W // 2, 5), (W // 2, W - 6), (5, W // 2), (W - 6, W // 2)):
        p[x, y] = SEAM[0] + (255,)
        p[x + 1, y] = ALU[1] + (255,)
    return img


def _icon(rows, legend):
    cv = Canvas()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in legend:
                cv[x, y] = legend[ch]
    return cv


L = {'c': CYAN[3], 'C': CYAN[4], 'd': CYAN[1], 'a': AMBER[3], 'A': AMBER[4], 'w': ALU[4], 'g': ALU[1]}


def icon_guide() -> Canvas:
    return _icon([
        "................",
        "...cccccccc.....",
        "...cwwwwwwcC....",
        "...cw....wccC...",
        "...cwaaaa.wwc...",
        "...cw.......c...",
        "...cwcccccc.c...",
        "...cw.......c...",
        "...cwcccc...c...",
        "...cw.......c...",
        "...cwcccccc.c...",
        "...cw.......c...",
        "...cwccc....c...",
        "...cw.......c...",
        "...ccccccccccc..",
        "................",
    ], L)


def icon_tech() -> Canvas:
    return _icon([
        "................",
        "..aaa...........",
        "..aAa...........",
        "..aaa...........",
        "...c............",
        "...cccccc..ccc..",
        "...c....cccCcc..",
        "...c.......ccc..",
        "..ccc...........",
        "..cCc.......ddd.",
        "..ccccccccccdwd.",
        "............ddd.",
        "................",
        "................",
        "................",
        "................",
    ], L)


def icon_missions() -> Canvas:
    return _icon([
        "................",
        "......cccc......",
        "....cc....cc....",
        "...c...aa...c...",
        "..c...aAAa...c..",
        "..c..aA..Aa..c..",
        ".c..aA....Aa..c.",
        ".c..aA....Aa..c.",
        ".c...aA..Aa...c.",
        "..c...aAAa...c..",
        "..c....aa....c..",
        "...c........c...",
        "....cc....cc....",
        "......cccc......",
        "................",
        "................",
    ], L)


def icon_planets() -> Canvas:
    return _icon([
        "................",
        "................",
        "......cccc......",
        "....ccCCccc.....",
        "...cCCccccdd....",
        "aaacCccccddd.aa.",
        "..aaaaacddddaa..",
        "...cccdaaaaa....",
        "...ccdddddd.....",
        "....cddddd......",
        "......dddd......",
        "................",
        "................",
        "................",
        "................",
        "................",
    ], L)


def icon_map() -> Canvas:
    return _icon([
        "................",
        "................",
        "....dddddddd....",
        "..dd........dd..",
        ".d...cccccc...d.",
        "d...c......c..ad",
        "d..c...aa...c..d",
        "d..c...aa...c..d",
        "d...c......C...d",
        ".d...cccccc...d.",
        "..dd........dd..",
        "....dddddddd....",
        "................",
        "................",
        "................",
        "................",
    ], L)


def icon_home() -> Canvas:
    return _icon([
        "................",
        "................",
        "..ccc.ccc.ccc...",
        "..cCc.cCc.cCc...",
        "..ccc.ccc.ccc...",
        "................",
        "..ccc.aaa.ccc...",
        "..cCc.aAa.cCc...",
        "..ccc.aaa.ccc...",
        "................",
        "..ccc.ccc.ccc...",
        "..cCc.cCc.cCc...",
        "..ccc.ccc.ccc...",
        "................",
        "................",
        "................",
    ], L)


# ----------------------------------------------------------------------------- high-resolution app icons
# The home screen shows its apps as 32x32 GUI tiles; they are drawn here at 64x64 (supersampled from 256x256) so
# they stay crisp at GUI scale 2 and above. One look for all: a dark glass tile with a cyan rim and a top gloss,
# the app's glyph in cyan line art with one amber accent.

from PIL import ImageDraw  # noqa: E402

S = 256  # drawing size, scaled down to 64


def _rgba(c, a=255):
    return tuple(c[:3]) + (a,)


def _tile() -> Image.Image:
    img = _img(S, S)
    d = ImageDraw.Draw(img)
    # drop shadow, rim, glass
    d.rounded_rectangle((10, 16, S - 6, S - 2), 44, fill=(0, 0, 0, 120))
    d.rounded_rectangle((6, 6, S - 10, S - 14), 44, fill=_rgba(CYAN[1]))
    d.rounded_rectangle((14, 14, S - 18, S - 22), 38, fill=_rgba(GLASS[1]))
    # glass gradient
    grad = _img(S, S)
    gp = grad.load()
    for y in range(S):
        t = y / S
        c = mix(GLASS[3], GLASS[0], t)
        for x in range(S):
            gp[x, y] = _rgba(c)
    mask = _img(S, S)
    ImageDraw.Draw(mask).rounded_rectangle((18, 18, S - 22, S - 26), 34, fill=(255, 255, 255, 255))
    img.paste(grad, (0, 0), mask)
    # faint scan lines on the glass
    over = _img(S, S)
    od = ImageDraw.Draw(over)
    for y in range(22, S - 28, 8):
        od.line((22, y, S - 26, y), fill=_rgba(CYAN[2], 14), width=2)
    # top gloss
    od.rounded_rectangle((26, 22, S - 30, 70), 26, fill=(255, 255, 255, 22))
    img.alpha_composite(over)
    return img


def _finish(img: Image.Image) -> Image.Image:
    return img.resize((64, 64), Image.LANCZOS)


def _glow(img: Image.Image, draw_fn, colour, width):
    """Draws a stroke twice: a wide faint halo, then the line itself."""
    halo = _img(S, S)
    draw_fn(ImageDraw.Draw(halo), _rgba(colour, 60), width + 14)
    img.alpha_composite(halo)
    line = _img(S, S)
    draw_fn(ImageDraw.Draw(line), _rgba(colour), width)
    img.alpha_composite(line)


def app_guide() -> Image.Image:
    img = _tile()
    c = CYAN[3]

    def book(d, col, w):
        d.line((128, 78, 128, 190), fill=col, width=w)
        d.polygon((128, 78, 60, 66, 60, 178, 128, 190), outline=col, width=w)
        d.polygon((128, 78, 196, 66, 196, 178, 128, 190), outline=col, width=w)
    _glow(img, book, c, 8)
    d = ImageDraw.Draw(img)
    for i, y in enumerate((96, 116, 136, 156)):
        d.line((76, y - 2, 114, y + 3), fill=_rgba(CYAN[2]), width=6)
        if i < 3:
            d.line((142, y + 3, 180, y - 2), fill=_rgba(CYAN[2]), width=6)
    # amber bookmark
    d.polygon((166, 60, 184, 60, 184, 108, 175, 98, 166, 108), fill=_rgba(AMBER[3]))
    return _finish(img)


def app_tech() -> Image.Image:
    img = _tile()
    nodes = [(76, 80), (76, 176), (128, 128), (184, 84), (184, 172)]

    def tree(d, col, w):
        d.line((76, 80, 128, 128), fill=col, width=w)
        d.line((76, 176, 128, 128), fill=col, width=w)
        d.line((128, 128, 184, 84), fill=col, width=w)
        d.line((128, 128, 184, 172), fill=col, width=w)
    _glow(img, tree, CYAN[2], 7)
    d = ImageDraw.Draw(img)
    for i, (x, y) in enumerate(nodes):
        r = 20 if i == 2 else 16
        fill = AMBER[3] if i == 2 else GLASS[2]
        d.ellipse((x - r, y - r, x + r, y + r), fill=_rgba(fill), outline=_rgba(CYAN[3] if i != 2 else AMBER[4]), width=7)
    d.ellipse((120, 120, 136, 136), fill=_rgba(AMBER[4]))
    return _finish(img)


def app_missions() -> Image.Image:
    img = _tile()

    def rings(d, col, w):
        d.ellipse((58, 60, 198, 200), outline=col, width=w)
        d.ellipse((90, 92, 166, 168), outline=col, width=w)
    _glow(img, rings, CYAN[3], 7)
    d = ImageDraw.Draw(img)
    for a in range(0, 360, 90):
        x = 128 + 82 * math.cos(math.radians(a))
        y = 130 + 82 * math.sin(math.radians(a))
        x2 = 128 + 60 * math.cos(math.radians(a))
        y2 = 130 + 60 * math.sin(math.radians(a))
        d.line((x, y, x2, y2), fill=_rgba(CYAN[3]), width=7)
    d.ellipse((112, 114, 144, 146), fill=_rgba(AMBER[3]))
    d.ellipse((120, 122, 136, 138), fill=_rgba(AMBER[4]))
    # a check flag in the corner: the goal
    d.line((182, 60, 182, 104), fill=_rgba(ALU[4]), width=6)
    d.polygon((184, 60, 214, 70, 184, 82), fill=_rgba(AMBER[3]))
    return _finish(img)


def app_planets() -> Image.Image:
    img = _tile()
    d = ImageDraw.Draw(img)
    # the ring behind
    d.arc((40, 104, 216, 168), 180, 360, fill=_rgba(AMBER[2]), width=8)
    # the ball, lit from the top left
    ball = _img(S, S)
    bp = ball.load()
    for y in range(68, 190):
        for x in range(68, 190):
            dx, dy = (x - 128) / 60, (y - 128) / 60
            r2 = dx * dx + dy * dy
            if r2 <= 1:
                z = math.sqrt(1 - r2)
                light = max(0, (-dx * 0.55 - dy * 0.6 + z * 0.6))
                band = 0.08 * math.sin(dy * 9)
                c = mix(CYAN[0], CYAN[3], max(0, min(1, light * 0.95 + band)))
                bp[x, y] = _rgba(c)
    img.alpha_composite(ball)
    d = ImageDraw.Draw(img)
    d.ellipse((68, 68, 188, 188), outline=_rgba(CYAN[4], 160), width=4)
    # the ring in front
    d.arc((40, 104, 216, 168), 0, 180, fill=_rgba(AMBER[3]), width=8)
    return _finish(img)


def app_map() -> Image.Image:
    img = _tile()
    d = ImageDraw.Draw(img)
    for i, r in enumerate((36, 62, 90)):
        d.ellipse((128 - r, 132 - r * 0.62, 128 + r, 132 + r * 0.62), outline=_rgba(CYAN[2 if i < 2 else 1]), width=5)
    d.ellipse((116, 120, 140, 144), fill=_rgba(AMBER[3]))
    d.ellipse((121, 125, 135, 139), fill=_rgba(AMBER[4]))
    # planets on their orbits
    for r, a, col in ((36, 210, CYAN[3]), (62, 330, CYAN[4]), (90, 70, CYAN[3])):
        x = 128 + r * math.cos(math.radians(a))
        y = 132 + r * 0.62 * math.sin(math.radians(a))
        d.ellipse((x - 9, y - 9, x + 9, y + 9), fill=_rgba(col))
    # a dashed transfer arc from the second orbit to the third
    pts = []
    for k in range(0, 21):
        t = math.radians(330 + k * 5)
        rr = 62 + (90 - 62) * (k / 20)
        pts.append((128 + rr * math.cos(t), 132 + rr * 0.62 * math.sin(t)))
    for k in range(0, len(pts) - 1, 2):
        d.line((pts[k], pts[k + 1]), fill=_rgba(AMBER[3]), width=5)
    return _finish(img)


def app_home() -> Image.Image:
    """The tablet's own mark for the home screen header: a tiny mission patch (orbit round a dot)."""
    img = _img(S, S)
    d = ImageDraw.Draw(img)
    d.ellipse((24, 24, S - 24, S - 24), outline=_rgba(CYAN[3]), width=14)
    d.ellipse((96, 96, S - 96, S - 96), fill=_rgba(AMBER[3]))
    pts = []
    for k in range(73):
        a = math.radians(k * 5)
        x, y = 100 * math.cos(a), 34 * math.sin(a)
        r = math.radians(-28)
        pts.append((128 + x * math.cos(r) - y * math.sin(r), 128 + x * math.sin(r) + y * math.cos(r)))
    d.line(pts, fill=_rgba(AMBER[4]), width=12)
    return _finish(img)


def export(save):
    save(shell(), 'item', 'tablet_shell')
    save(screen(False), 'item', 'tablet_screen_off')
    save(screen(True), 'item', 'tablet_screen_on')
    save(foam(), 'item', 'tablet_foam')
    save(gold(), 'item', 'tablet_gold')
    save(keys(), 'item', 'tablet_keys')

    import os
    here = os.path.dirname(os.path.abspath(__file__))
    root = os.path.abspath(os.path.join(here, '..', '..', '..'))
    sprites = os.path.join(root, 'src', 'main', 'resources', 'assets', 'spacebreaker', 'textures', 'gui', 'sprites', 'tablet')
    os.makedirs(sprites, exist_ok=True)
    bezel().save(os.path.join(sprites, 'bezel.png'))
    with open(os.path.join(sprites, 'bezel.png.mcmeta'), 'w') as f:
        f.write('{"gui": {"scaling": {"type": "nine_slice", "width": 64, "height": 64, "border": 16}}}\n')
    for name, fn in (('icon_guide', icon_guide), ('icon_tech', icon_tech), ('icon_missions', icon_missions),
                     ('icon_planets', icon_planets), ('icon_map', icon_map), ('icon_home', icon_home)):
        save(fn(), 'gui/sprites/tablet', name)
    for name, fn in (('app_guide', app_guide), ('app_tech', app_tech), ('app_missions', app_missions),
                     ('app_planets', app_planets), ('app_map', app_map), ('app_mark', app_home)):
        fn().save(os.path.join(sprites, name + '.png'))
