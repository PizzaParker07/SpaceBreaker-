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
                     ('icon_planets', icon_planets)):
        save(fn(), 'gui/sprites/tablet', name)
