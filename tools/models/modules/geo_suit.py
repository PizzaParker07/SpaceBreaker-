"""The EVA suits as one GeckoLib armour model built by sbgeo (docs/STYLE.md section 0).

One geometry for every suit; each tier is a skin (the same faces painted in its own materials) plus a few
tier parts that the Java side shows only for that tier (bones ``tier_<id>_*``). Player frame (see sbgeo): x to the
wearer's left, y up from the soles, the face looking along -z.

Bones the Java side drives (client/suit/SuitGeoModel):
  helmet, chest, waist, r_arm/l_arm, r_leg/l_leg, r_boot/l_boot   the parts of each piece (shown by slot)
  glass / visor_down / visor_up     clear visor, or the gold sun visor lowered or raised (stack state; thermal: down)
  pack, antenna                     the life-support backpack and its whip antenna sway with the stride
  mmu                               Manoeuvring Unit frame, shown when one is fitted
  ring_*                            bearing rings, tinted with the suit's dye colour; the heated suit hides the
                                    shoulder, wrist and ankle rings
  tier_<id>_*                       parts of one tier only
Glowing texels (lamps, chest screen, LEDs) are in the _glowmask textures.
"""
import math

from sbgeo import Model, Material
from sbgeo import materials as M
from sbtex.core import fbm

NAME = 'eva_suit'

# -------------------------------------------------------------------------------------------- palette (12 colours)
W = [(176, 182, 190), (206, 211, 217), (226, 229, 233), (244, 246, 248)]   # seam, shade, paint, highlight
D = [(24, 26, 30), (48, 52, 58), (92, 98, 106)]                            # rubber, graphite, steel
GOLD = [(178, 128, 38), (232, 190, 86)]
CYAN = (70, 210, 236)
AMBER = (255, 168, 36)
GLASS = (34, 48, 66, 118)
GLINT = (244, 246, 248, 150)

OFFW = [(170, 166, 156), (202, 198, 188), (222, 218, 207), (238, 235, 226)]  # heated suit's padded cloth
LEAD = [(60, 64, 70), (88, 94, 102), (120, 126, 134)]                       # radiation plates
ALUF = [(128, 134, 142), (168, 174, 182), (206, 212, 218), (236, 240, 244)]  # aluminised cloth (thermal)
ORANGE = [(170, 84, 30), (226, 126, 50)]                                     # magnet coil wrap

# 3 x 5 glyphs for the markings
GLYPHS = {
    'S': ['###', '#..', '###', '..#', '###'],
    'B': ['##.', '#.#', '##.', '#.#', '##.'],
    '0': ['###', '#.#', '#.#', '#.#', '###'],
    '1': ['.#.', '##.', '.#.', '.#.', '###'],
    '-': ['...', '...', '###', '...', '...'],
}


def text(c, s, x0, y0, col, scale=1):
    x = x0
    for ch in s:
        g = GLYPHS[ch]
        for gy, row in enumerate(g):
            for gx, v in enumerate(row):
                if v == '#':
                    for sy in range(scale):
                        for sx in range(scale):
                            px, py = x + gx * scale + sx, y0 + gy * scale + sy
                            if 0 <= px < c.w and 0 <= py < c.h:
                                c.cv[px, py] = col
        x += 4 * scale


def fill(c, col):
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = col


# ------------------------------------------------------------------------------------------------- painters
def shell(ramp=W, bolts=False):
    """Hard painted composite (helmet, upper torso, backpack): a lit top-left lip, dark seams, soft mottling."""
    return M.panel(ramp, bolts=bolts)


def fabric(ramp=W, quilt=2.0):
    """Ortho-fabric: soft white cloth quilted every `quilt` model px: a shaded stitch row with a lit puff over it,
    a faint seam down the middle of the long faces."""
    def paint(c):
        n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(3), 1.0)], grain=0.05)
        step = max(2, c.px(quilt))
        vertical = c.face not in ('up', 'down')
        for y in range(c.h):
            for x in range(c.w):
                col = ramp[1] if n[y][x] > 0.9 else ramp[2]
                k = y if vertical else -1
                if k >= 0 and k % step == step - 1:
                    col = ramp[1]
                elif k >= 0 and k % step == 0:
                    col = ramp[3]
                c.cv[x, y] = col
        if vertical and c.w >= 8:
            for y in range(c.h):
                if y % 2 == 0:
                    c.cv[c.w // 2, y] = ramp[1]
    return paint


def quilted(ramp=OFFW):
    """Thick insulated cloth: diamond quilting."""
    def paint(c):
        step = max(3, c.px(1.5))
        for y in range(c.h):
            for x in range(c.w):
                a, b = (x + y) % (2 * step), (x - y) % (2 * step)
                col = ramp[2]
                if a == 0 or b == 0:
                    col = ramp[0]
                elif a == 1 or b == 1:
                    col = ramp[3]
                c.cv[x, y] = col
    return paint


def ring(c):
    """Bearing ring, painted near-white so the dye colour tints it: lit lip, a dark groove, shaded lower edge."""
    fill(c, W[2])
    if c.face in ('up', 'down'):
        for y in range(c.h):
            for x in range(c.w):
                if x in (0, c.w - 1) or y in (0, c.h - 1):
                    c.cv[x, y] = W[3]
        return
    for x in range(c.w):
        c.cv[x, 0] = W[3]
        if c.h >= 3:
            c.cv[x, c.h // 2] = W[0]
        c.cv[x, c.h - 1] = W[1]
    for x in range(0, c.w, max(2, c.px(2))):   # bolt heads round the ring
        if c.h >= 3:
            c.cv[x, 1] = W[1]


def aluminium(c):
    fill(c, W[1])
    for x in range(c.w):
        c.cv[x, 0] = W[3]
        c.cv[x, c.h - 1] = D[2]
    if c.h > 3:
        for y in range(1, c.h - 1):
            if (y * 7) % 5 == 0:
                for x in range(c.w):
                    c.cv[x, y] = W[2]


def graphite(c):
    fill(c, D[1])
    for x in range(c.w):
        c.cv[x, 0] = D[2]
        c.cv[x, c.h - 1] = D[0]


def rubber(c):
    """Boot sole: dark rubber with tread ribs underneath and a lit welt on the sides."""
    fill(c, D[0])
    if c.face == 'down':
        for y in range(c.h):
            if y % max(2, c.px(1)) == 0:
                for x in range(1, c.w - 1):
                    c.cv[x, y] = D[1]
    else:
        for x in range(c.w):
            c.cv[x, 0] = D[2]
            if c.h > 3:
                c.cv[x, 1] = D[1]


def glove(ramp=W):
    """EVA glove: pale cloth, dark rubber fingertips and knuckle bars, fingers marked on the hanging faces."""
    def paint(c):
        fill(c, ramp[2])
        if c.face == 'down':
            fill(c, D[1])
            return
        if c.face == 'up':
            return
        tips = c.px(0.6)
        for y in range(c.h - tips, c.h):
            for x in range(c.w):
                c.cv[x, y] = D[1]
        finger = max(2, c.px(1.1))
        for y in range(c.h // 3, c.h - tips):
            for x in range(c.w):
                if x % finger == 0:
                    c.cv[x, y] = ramp[0]
        for x in range(c.w):
            c.cv[x, 0] = ramp[3]
            if c.h // 3 < c.h:
                c.cv[x, c.h // 3] = D[2]
    return paint


def cuff(ramp=W):
    def paint(c):
        fill(c, ramp[1])
        for x in range(c.w):
            c.cv[x, 0] = ramp[3]
            c.cv[x, c.h - 1] = ramp[0]
    return paint


def hose(c):
    """Ribbed cooling hose: ribs across the hose every half model px."""
    along_x = c.w >= c.h
    step = max(2, c.px(0.5))
    for y in range(c.h):
        for x in range(c.w):
            k = x if along_x else y
            c.cv[x, y] = W[1] if k % step == 0 else W[3] if k % step == 1 else W[2]


def glass(c):
    """Visor glass: smoked and see-through, one diagonal glint near the top left."""
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = GLASS
            if c.face == 'north' and x - y in (c.w // 6, c.w // 6 + 1) and y < c.h // 2:
                c.cv[x, y] = GLINT


def gold_visor(c):
    """Gold sun visor: a mirror of the sky: bright gold over a darker horizon band, one hard glint."""
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = GOLD[1] if y < c.h * 0.55 else GOLD[0]
            if c.face in ('north',) and abs(y - c.h * 0.55) < 1:
                c.cv[x, y] = GOLD[0]
            if c.face == 'north' and x - y == c.w // 5 and y < c.h // 2:
                c.cv[x, y] = W[3]


def lamp(c):
    """Helmet lamp lens: a warm white emitter in a dark rim."""
    fill(c, D[1])
    for y in range(1, c.h - 1):
        for x in range(1, c.w - 1):
            c.cv[x, y] = W[3]
            c.glow[x, y] = (255, 247, 214)


def screen(c):
    """Chest display: dark glass with cyan readouts (bars of the O2, power and CO2 levels) and an amber cell."""
    fill(c, D[0])
    rows = [0.85, 0.6, 0.35]
    for i, frac in enumerate(rows):
        y = 1 + i * 2
        if y >= c.h - 1:
            break
        for x in range(1, 1 + int((c.w - 4) * frac)):
            c.cv[x, y] = CYAN
            c.glow[x, y] = CYAN
    if c.w >= 6 and c.h >= 3:
        c.cv[c.w - 2, 1] = AMBER
        c.glow[c.w - 2, 1] = AMBER


def led(col):
    def paint(c):
        fill(c, col)
        for y in range(c.h):
            for x in range(c.w):
                c.glow[x, y] = col
    return paint


def vents(c):
    """Louvres: dark slots every model pixel in a graphite face, each with a lit lip over it."""
    fill(c, D[1])
    step = max(2, c.px(0.8))
    for y in range(step, c.h - 1, step):
        for x in range(1, c.w - 1):
            c.cv[x, y] = D[0]
            c.cv[x, y - 1] = D[2]


def dcm_front(c):
    """Control unit face: graphite with a lit bezel line and a row of switch guards."""
    graphite(c)
    if c.h >= 6:
        y = c.h - 3
        for x in range(2, c.w - 2, 3):
            c.cv[x, y] = W[1]
            c.cv[x, y - 1] = D[2]


def name_tag(c):
    """Small chest tag: the unit code SB-01, dark on a white plate with a dark border."""
    fill(c, W[3])
    for x in range(c.w):
        c.cv[x, 0] = D[1]
        c.cv[x, c.h - 1] = D[1]
    for y in range(c.h):
        c.cv[0, y] = D[1]
        c.cv[c.w - 1, y] = D[1]
    tw = 5 * 4 - 1
    text(c, 'SB-01', max(1, (c.w - tw) // 2), max(1, (c.h - 5) // 2), D[1])


def patch(c):
    """SB mission patch: dark round-cornered field, gold border and orbit, white SB."""
    fill(c, D[1])
    for x in range(c.w):
        c.cv[x, 0] = GOLD[1]
        c.cv[x, c.h - 1] = GOLD[1]
    for y in range(c.h):
        c.cv[0, y] = GOLD[1]
        c.cv[c.w - 1, y] = GOLD[1]
    for x, y in ((0, 0), (c.w - 1, 0), (0, c.h - 1), (c.w - 1, c.h - 1)):
        c.cv[x, y] = (0, 0, 0, 0)
    # orbit: a thin ellipse round the letters
    cx, cy, rx, ry = (c.w - 1) / 2, (c.h - 1) / 2, c.w / 2 - 2, c.h / 2 - 3.5
    for t in range(120):
        a = t / 120 * 2 * math.pi
        x, y = int(round(cx + rx * math.cos(a))), int(round(cy + ry * math.sin(a) * 0.55 + 2))
        if 0 < x < c.w - 1 and 0 < y < c.h - 1:
            c.cv[x, y] = GOLD[0]
    scale = 2 if c.w >= 17 and c.h >= 12 else 1
    tw = (2 * 4 - 1) * scale
    text(c, 'SB', (c.w - tw) // 2, (c.h - 5 * scale) // 2, W[3], scale)


def foil(c):
    """Gold foil (thermal radiators and knee pads): crinkle facets in two golds, a few lit creases."""
    n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(1.5), 1.0)], grain=0.05)
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = GOLD[0] if n[y][x] < 0.45 else GOLD[1]
            if (x + 2 * y) % max(5, c.px(2.5)) == 0 and n[y][x] > 0.6:
                c.cv[x, y] = W[3]


def plate(ramp=LEAD, hazard=True):
    """Bolted shield plate (radiation suit): flat lead grey, a lit top edge, bolts, a yellow warning edge."""
    def paint(c):
        fill(c, ramp[1])
        for x in range(c.w):
            c.cv[x, 0] = ramp[2]
            c.cv[x, c.h - 1] = ramp[0]
        if hazard and c.face not in ('up', 'down') and c.h >= 6:
            w = max(2, c.px(0.75))
            for y in range(c.h - 3, c.h - 1):
                for x in range(c.w):
                    c.cv[x, y] = GOLD[1] if ((x + y) // w) % 2 == 0 else D[0]
        if c.w_px >= 3 and c.h_px >= 3:
            i = c.px(0.75)
            for bx, by in ((i, i), (c.w - 1 - i, i)):
                c.cv[bx, by] = ramp[2]
    return paint


def magnet(c):
    """Magnet coil wrap round the boot: orange windings between dark steel bands."""
    for y in range(c.h):
        for x in range(c.w):
            if y in (0, c.h - 1):
                c.cv[x, y] = D[1]
            else:
                c.cv[x, y] = ORANGE[1] if x % 2 == 0 else ORANGE[0]


# --------------------------------------------------------------------------------------------- geometry helpers
def octagon(bone, cx, cz, half, y0, y1, mat, faces=None, skip_down=True, open_front=False):
    """A regular octagonal prism (flat-to-flat 2*half) from four boxes, two of them turned 45 degrees; inner faces
    are left out and the overlapping tops are stepped a hair apart so they do not fight. open_front leaves the
    front flat and the two front diagonals open (the visor opening)."""
    s = half * math.tan(math.radians(22.5))
    common = ('down',) if skip_down else ()
    a = bone.box([cx - half, y0, cz - s], [cx + half, y1, cz + s], mat, faces=faces,
                 skip=('north', 'south') + common)
    b = bone.box([cx - s, y0, cz - half], [cx + s, y1 - 0.01, cz + half], mat, faces=faces,
                 skip=('east', 'west') + common + (('north',) if open_front else ()))
    # diagonals: the +45 box carries the front-left / back-right faces, the -45 box the other two
    piv = [cx, (y0 + y1) / 2, cz]
    c = bone.box([cx - s, y0, cz - half], [cx + s, y1 - 0.02, cz + half], mat, faces=faces,
                 skip=('east', 'west') + common + (('north',) if open_front else ()), rotation=[0, 45, 0], pivot=piv)
    d = bone.box([cx - s, y0, cz - half], [cx + s, y1 - 0.03, cz + half], mat, faces=faces,
                 skip=('east', 'west') + common + (('north',) if open_front else ()), rotation=[0, -45, 0], pivot=piv)
    return a, b, c, d


def front3(bone, x_half, y0, y1, z0, z1, mat, pivot_z=0.0, **kw):
    """A strip on the front flat of an octagon and its copies turned onto the two front diagonals."""
    for r in (0, 45, -45):
        bone.box([-x_half, y0, z0], [x_half, y1, z1], mat,
                 rotation=[0, r, 0] if r else None, pivot=[0, (y0 + y1) / 2, pivot_z] if r else None, **kw)


def ringbox(bone, cx, cz, half, y0, y1, liner=None, under=None):
    """A bearing ring (open top and bottom); liner: half width of a cloth band inside it, so the wearer's arm or leg
    never shows through the ring between two sleeve segments (first person looks straight along the arm); it goes on
    `under` (the sleeve's bone) so the dye colour does not tint it and it stays when a suit drops the ring."""
    bone.box([cx - half, y0, cz - half], [cx + half, y1, cz + half], 'ring', skip=('up', 'down'))
    if liner:
        under.box([cx - liner, y0 - 0.15, cz - liner], [cx + liner, y1 + 0.15, cz + liner], 'fabric', skip=('up', 'down'))


# ---------------------------------------------------------------------------------------------------- the model
def helmet(m):
    m.bone('armorHead', pivot=(0, 24, 0))
    h = m.bone('helmet', parent='armorHead', pivot=(0, 24, 0))
    s = 5.0 * math.tan(math.radians(22.5))
    # neck bearing
    n = m.bone('ring_neck', parent='helmet', pivot=(0, 24, 0))
    octagon(n, 0, 0, 5.25, 23.2, 24.4, 'ring')
    # shell: an octagonal bubble with a visor opening on the front three faces, then two stepped crowns
    octagon(h, 0, 0, 5.0, 24.4, 31.0, 'shell', open_front=True)
    octagon(h, 0, 0, 4.4, 31.0, 32.3, 'shell', skip_down=False)
    octagon(h, 0, 0, 3.3, 32.3, 33.1, 'shell')
    h.box([-1.6, 33.1, -1.6], [1.6, 33.4, 1.6], 'shell', skip=('down',))
    # chin and brow round the opening, then the aluminium visor rim proud of them
    front3(h, s, 24.4, 25.8, -5.0, -4.2, 'shell')
    front3(h, s, 30.4, 31.0, -5.0, -4.2, 'shell')
    front3(h, s + 0.25, 25.5, 25.95, -5.3, -4.6, 'alu')
    front3(h, s + 0.25, 30.25, 30.7, -5.3, -4.6, 'alu')
    # visor glass, the gold visor lowered over it, and the gold visor raised onto the crown
    g = m.bone('glass', parent='helmet', pivot=(0, 28, 0))
    front3(g, s + 0.05, 25.9, 30.3, -5.08, -5.0, 'glass')
    v = m.bone('visor_down', parent='helmet', pivot=(0, 28, 0))
    front3(v, s + 0.1, 25.9, 30.3, -5.22, -5.12, 'gold')
    u = m.bone('visor_up', parent='helmet', pivot=(0, 31.6, 0))
    front3(u, 4.4 * math.tan(math.radians(22.5)) + 0.1, 30.95, 32.2, -4.52, -4.42, 'gold')
    # lamps at the temples, purge valve at the back
    for sx in (-1, 1):
        x0, x1 = (5.0, 5.9) if sx > 0 else (-5.9, -5.0)
        h.box([x0, 29.6, -3.2], [x1, 31.1, -0.6], 'shell', faces={'north': 'lamp'})
    h.box([-0.6, 25.0, 4.9], [0.6, 26.0, 5.6], 'alu')
    # tier parts: thermal sun brim, heated insulated collar, radiation cheek guards
    tb = m.bone('tier_thermal_brim', parent='helmet', pivot=(0, 31, 0))
    front3(tb, s + 0.3, 30.75, 31.2, -6.0, -4.9, 'alu')
    tc = m.bone('tier_heated_collar', parent='helmet', pivot=(0, 24, 0))
    octagon(tc, 0, 0, 5.7, 23.0, 24.2, 'quilt')
    tr = m.bone('tier_radiation_cheeks', parent='helmet', pivot=(0, 27, 0))
    for sx in (-1, 1):
        x0, x1 = (4.95, 5.6) if sx > 0 else (-5.6, -4.95)
        tr.box([x0, 24.8, -3.6], [x1, 28.6, 1.6], 'plate')


def torso(m):
    m.bone('armorBody', pivot=(0, 24, 0))
    c = m.bone('chest', parent='armorBody', pivot=(0, 24, 0))
    # hard upper torso with a proud chest plate, soft lower torso
    c.box([-5.0, 17.4, -2.8], [5.0, 24.4, 2.8], 'shell')
    c.box([-4.2, 18.0, -3.2], [4.2, 24.1, -2.8], 'shell', skip=('south',))
    c.box([-4.4, 24.4, -2.3], [4.4, 24.8, 2.3], 'shell', skip=('down',))
    c.box([-4.6, 12.6, -2.6], [4.6, 17.4, 2.6], 'fabric', skip=('up',))
    # chest control unit: housing, screen, switches, amber LED, side knob
    c.box([-2.6, 15.6, -5.4], [2.6, 19.4, -3.2], 'shell', faces={'north': 'dcm', 'up': 'graphite'})
    c.box([-2.1, 17.7, -5.55], [2.1, 19.05, -5.4], 'screen', skip=('south',))
    for x in (-1.7, -0.4, 0.9):
        c.box([x, 16.2, -5.75], [x + 0.6, 16.8, -5.4], 'alu', skip=('south',))
    c.box([1.85, 16.25, -5.6], [2.3, 16.7, -5.4], 'led_amber', skip=('south',))
    c.box([2.6, 16.6, -4.8], [3.3, 17.6, -3.8], 'alu')
    # cooling and ventilation lines from the unit down to the hips
    for sx in (-1, 1):
        cx, cy = sx * 3.0, 14.2
        c.box([cx - 1.7, cy - 0.3, -3.2], [cx + 1.7, cy + 0.3, -2.6], 'hose', skip=('south',),
              rotation=[0, 0, sx * 55], pivot=[cx, cy, -2.9])
    # small chest tag on the wearer's left
    c.box([1.2, 21.0, -3.3], [3.9, 22.0, -3.22], 'tag', skip=('south', 'up', 'down', 'east', 'west'), density=8)

    p = m.bone('pack', parent='chest', pivot=(0, 24.4, 3.0))
    p.box([-4.8, 13.6, 2.9], [4.8, 24.4, 7.0], 'shell')
    # back: a bolted upper access panel, louvred heat exchanger below, a hose loop across between them
    p.box([-4.2, 18.8, 7.0], [4.2, 23.7, 7.35], 'pack_panel', skip=('north',))
    p.box([-3.8, 14.3, 7.0], [3.8, 17.9, 7.25], 'vents', skip=('north',))
    p.box([-4.4, 18.05, 7.0], [4.4, 18.6, 7.55], 'hose', skip=('north',))
    for sx in (-1, 1):
        p.box([sx * 4.4 - 0.4, 17.9, 6.9], [sx * 4.4 + 0.4, 18.75, 7.65], 'alu')
    p.box([-4.4, 24.4, 3.3], [4.4, 25.1, 6.7], 'shell', skip=('down',))
    p.box([-4.4, 12.2, 3.3], [4.4, 13.6, 6.6], 'graphite', faces={'south': 'shell'})
    for sx in (-1, 1):
        x0, x1 = (4.8, 5.35) if sx > 0 else (-5.35, -4.8)
        p.box([x0, 15.0, 4.3], [x1, 23.2, 4.85], 'hose')
        p.box([x0 - 0.05, 22.6, 4.15], [x1 + 0.05, 23.4, 5.0], 'alu')
        vx = sx * 2.1
        p.box([vx - 0.5, 25.1, 4.6], [vx + 0.5, 25.9, 5.6], 'alu', skip=('down',))
        p.box([vx - 0.9, 25.9, 4.2], [vx + 0.9, 26.2, 6.0], 'graphite')
    # grab handle and status light on the back
    p.box([-2.0, 20.3, 7.35], [2.0, 20.7, 7.9], 'alu', skip=('north',))
    p.box([-3.6, 22.5, 7.35], [-2.8, 23.1, 7.45], 'led_cyan', skip=('north',))
    a = m.bone('antenna', parent='pack', pivot=(3.6, 25.1, 6.0))
    a.box([3.1, 25.1, 5.5], [4.1, 25.7, 6.5], 'graphite', skip=('down',))
    a.box([3.35, 25.7, 5.75], [3.85, 30.2, 6.25], 'alu', skip=('down',))
    a.box([3.3, 30.2, 5.7], [3.9, 30.8, 6.3], 'led_amber')
    # Manoeuvring Unit: two thruster towers, a cross bar, nozzle blocks at the corners
    u = m.bone('mmu', parent='pack', pivot=(0, 24.4, 3.0))
    for sx in (-1, 1):
        x0, x1 = (5.0, 7.0) if sx > 0 else (-7.0, -5.0)
        u.box([x0, 13.0, 3.4], [x1, 23.6, 7.4], 'shell')
        for y in (13.4, 22.4):
            u.box([x0 + 0.5, y, 2.9], [x1 - 0.5, y + 0.8, 3.4], 'graphite', skip=('south',))
            u.box([x0 + 0.5, y, 7.4], [x1 - 0.5, y + 0.8, 7.9], 'graphite', skip=('north',))
    u.box([-7.0, 12.2, 4.0], [7.0, 13.0, 6.8], 'alu')
    # tier parts
    tw = m.bone('tier_thermal_wings', parent='pack', pivot=(0, 20, 7))
    for sx in (-1, 1):
        x0, x1 = (4.8, 9.0) if sx > 0 else (-9.0, -4.8)
        tw.box([x0, 15.0, 7.4], [x1, 23.0, 7.8], 'foil')
    tb = m.bone('tier_heated_battery', parent='chest', pivot=(0, 14, -3))
    tb.box([-2.4, 13.2, -3.7], [2.4, 15.2, -2.6], 'graphite', skip=('south',))
    tb.box([1.4, 14.5, -3.8], [1.9, 14.9, -3.7], 'led_amber', skip=('south',))
    tr = m.bone('tier_radiation_plates', parent='chest', pivot=(0, 14, -3))
    tr.box([-4.4, 12.8, -3.2], [4.4, 15.2, -2.6], 'plate', skip=('south',))
    tr.box([-5.0, 13.0, 7.4], [5.0, 24.6, 8.1], 'plate', skip=('north',))


def arms(m):
    for side, sx in (('r', -1), ('l', 1)):
        name = 'Right' if sx < 0 else 'Left'
        m.bone(f'armor{name}Arm', pivot=(sx * 5, 22, 0))
        b = m.bone(f'{side}_arm', parent=f'armor{name}Arm', pivot=(sx * 5, 22, 0))
        cx = sx * 6
            # shoulder cap, scye bearing, upper sleeve, elbow bearing, lower sleeve, wrist bearing, glove
        b.box([cx - 2.8, 23.0, -2.8], [cx + 2.8, 24.9, 2.8], 'shell')
        rs = m.bone(f'ring_shoulder_{side}', parent=f'{side}_arm', pivot=(cx, 22.6, 0))
        ringbox(rs, cx, 0, 2.95, 22.3, 23.0, liner=2.55, under=b)
        b.box([cx - 2.6, 18.4, -2.6], [cx + 2.6, 22.3, 2.6], 'fabric')
        re = m.bone(f'ring_elbow_{side}', parent=f'{side}_arm', pivot=(cx, 18, 0))
        ringbox(re, cx, 0, 2.85, 17.6, 18.4, liner=2.5, under=b)
        b.box([cx - 2.45, 14.3, -2.45], [cx + 2.45, 17.6, 2.45], 'fabric')
        rw = m.bone(f'ring_wrist_{side}', parent=f'{side}_arm', pivot=(cx, 14, 0))
        ringbox(rw, cx, 0, 2.75, 13.6, 14.3, liner=2.5, under=b)
        b.box([cx - 2.6, 12.8, -2.6], [cx + 2.6, 13.6, 2.6], 'cuff')
        b.box([cx - 2.35, 10.8, -2.35], [cx + 2.35, 12.8, 2.35], 'glove', skip=('up',))
        # SB mission patch on the outer face of the upper arm: a front-facing plate turned a quarter round, so the
        # lettering is laid out like every other front face
        px = cx + sx * 2.64
        faces = {f: None for f in ('north', 'south', 'east', 'west', 'up', 'down')}
        faces['north'] = 'patch'
        b.box([px - 1.3, 19.3, -0.03], [px + 1.3, 21.5, 0.03], 'patch', faces=faces, density=8,
              rotation=[0, -sx * 90, 0], pivot=[px, 20.4, 0])
        tr = m.bone(f'tier_radiation_shoulder_{side}', parent=f'{side}_arm', pivot=(cx, 24, 0))
        tr.box([cx - 3.1, 22.9, -3.1], [cx + 3.1, 25.2, 3.1], 'plate')


def legs(m):
    w = m.bone('waist', parent='armorBody', pivot=(0, 12, 0))
    w.box([-4.5, 11.4, -2.55], [4.5, 12.6, 2.55], 'fabric', skip=('up', 'down'))
    rw = m.bone('ring_waist', parent='waist', pivot=(0, 12.8, 0))
    rw.box([-5.05, 12.4, -3.05], [5.05, 13.2, 3.05], 'ring', skip=('up', 'down'))
    for side, sx in (('r', -1), ('l', 1)):
        name = 'Right' if sx < 0 else 'Left'
        m.bone(f'armor{name}Leg', pivot=(sx * 1.9, 12, 0))
        b = m.bone(f'{side}_leg', parent=f'armor{name}Leg', pivot=(sx * 1.9, 12, 0))
        cx = sx * 1.9
        b.box([cx - 2.5, 6.6, -2.5], [cx + 2.5, 12.4, 2.5], 'fabric', skip=('down',))
        rk = m.bone(f'ring_knee_{side}', parent=f'{side}_leg', pivot=(cx, 6.2, 0))
        ringbox(rk, cx, 0, 2.75, 5.8, 6.6, liner=2.45, under=b)
        b.box([cx - 2.4, 4.4, -2.4], [cx + 2.4, 5.8, 2.4], 'fabric', skip=('up', 'down'))
        tk = m.bone(f'tier_thermal_knee_{side}', parent=f'{side}_leg', pivot=(cx, 7, -2.6))
        tk.box([cx - 1.8, 6.7, -2.9], [cx + 1.8, 8.4, -2.5], 'foil', skip=('south',))


def boots(m):
    for side, sx in (('r', -1), ('l', 1)):
        name = 'Right' if sx < 0 else 'Left'
        m.bone(f'armor{name}Boot', pivot=(sx * 1.9, 12, 0))
        b = m.bone(f'{side}_boot', parent=f'armor{name}Boot', pivot=(sx * 1.9, 12, 0))
        cx = sx * 1.9
        b.box([cx - 2.75, 1.4, -2.75], [cx + 2.75, 4.5, 2.75], 'boot', skip=('down',))
        b.box([cx - 2.6, 1.4, -3.6], [cx + 2.6, 3.0, -2.75], 'boot', skip=('south', 'down'))
        b.box([cx - 2.85, -0.3, -3.85], [cx + 2.85, 1.4, 3.05], 'sole')
        b.box([cx - 2.5, 3.0, -3.0], [cx + 2.5, 3.4, -2.75], 'alu', skip=('south',))
        ra = m.bone(f'ring_ankle_{side}', parent=f'{side}_boot', pivot=(cx, 4.8, 0))
        ringbox(ra, cx, 0, 2.9, 4.4, 5.2, liner=2.7, under=b)
        tm = m.bone(f'tier_magnetic_coil_{side}', parent=f'{side}_boot', pivot=(cx, 2, 0))
        tm.box([cx - 3.0, 1.5, -3.9], [cx + 3.0, 2.5, 3.15], 'magnet', skip=('up', 'down'))
        tr = m.bone(f'tier_radiation_shin_{side}', parent=f'{side}_boot', pivot=(cx, 4, -3))
        tr.box([cx - 2.3, 2.4, -3.4], [cx + 2.3, 5.8, -2.75], 'plate', skip=('south',))


def skin(**mats):
    out = {}
    for name, spec in mats.items():
        if isinstance(spec, tuple):
            out[name] = Material(*spec)
        else:
            out[name] = spec
    return out


SHEET_COLOURS = 12
KEEP = (CYAN, AMBER, GOLD[1], W[3])     # lights and markings are never folded away


def fold_colours(atlas, glow, n=SHEET_COLOURS):
    """Folds the least-used opaque colours of a sheet into their nearest kept colour until n are left
    (docs/STYLE.md: model sheets up to 12). The see-through visor glass does not count."""
    px = atlas.p
    count = {}
    for y in range(atlas.h):
        for x in range(atlas.w):
            c = px[x, y]
            if c[3] == 255:
                count[c[:3]] = count.get(c[:3], 0) + 1
    order = sorted(count, key=lambda c: (c not in KEEP, -count[c]))
    kept, gone = order[:n], order[n:]
    if not gone:
        return
    to = {c: min(kept, key=lambda k: sum((a - b) ** 2 for a, b in zip(c, k))) for c in gone}
    for y in range(atlas.h):
        for x in range(atlas.w):
            c = px[x, y]
            if c[3] == 255 and c[:3] in to:
                px[x, y] = to[c[:3]] + (255,)


TIER_MATERIALS = {'thermal': ('foil',), 'heated': ('quilt',), 'radiation': ('plate',), 'magnetic': ('magnet',)}


def blank_other_tiers(skins):
    """A tier's own parts are hidden on every other suit: there they are painted flat so their colours do not
    use up that sheet's budget."""
    for name, sk in skins.items():
        for tier, mats in TIER_MATERIALS.items():
            if tier != name:
                for mat in mats:
                    sk.setdefault(mat, Material(M.solid(W[2])))
    return skins


def generate():
    m = Model(NAME, density=4, atlas_width=512, kind='armor')
    m.material('shell', shell(), smooth=150, f0=25)
    m.material('pack_panel', shell(bolts=True), smooth=150, f0=25)
    m.material('fabric', fabric(), smooth=60, f0=10, porosity=20)
    m.material('quilt', quilted(), smooth=50, f0=10, porosity=30)
    m.material('ring', ring, smooth=200, f0=231)
    m.material('alu', aluminium, smooth=205, f0=232)
    m.material('graphite', graphite, smooth=170, f0=20)
    m.material('dcm', dcm_front, smooth=170, f0=20)
    m.material('vents', vents, smooth=60, f0=12, porosity=30)
    m.material('sole', rubber, smooth=40, f0=10, porosity=20)
    m.material('boot', shell(), smooth=140, f0=25)
    m.material('glove', glove(), smooth=70, f0=10, porosity=10)
    m.material('cuff', cuff(), smooth=120, f0=20)
    m.material('hose', hose, smooth=120, f0=20)
    m.material('glass', glass, smooth=250, f0=30)
    m.material('gold', gold_visor, smooth=250, f0=231)
    m.material('lamp', lamp, smooth=220, f0=30)
    m.material('screen', screen, smooth=230, f0=30)
    m.material('led_amber', led(AMBER), smooth=220, f0=30)
    m.material('led_cyan', led(CYAN), smooth=220, f0=30)
    m.material('tag', name_tag, smooth=120, f0=20)
    m.material('patch', patch, smooth=60, f0=10, porosity=20)
    m.material('foil', foil, smooth=215, f0=231)
    m.material('plate', plate(), smooth=110, f0=229)
    m.material('magnet', magnet, smooth=120, f0=20)
    helmet(m)
    torso(m)
    arms(m)
    legs(m)
    boots(m)
    m.animation('idle', length=1.0, loop=True, bones={})
    m.write(post=fold_colours, skins=blank_other_tiers({
        'eva': {},
        # Mk2 thermal: aluminised cloth over the joints and limbs, gold-anodised rings (dye default)
        'thermal': skin(fabric=(fabric(ALUF), 200, 231), glove=(glove(ALUF), 180, 231), cuff=(cuff(ALUF), 180, 231)),
        # Mk2 heated: thick padded off-white cloth everywhere, the hard parts in the same off-white
        'heated': skin(fabric=(quilted(OFFW), 50, 10, 30), shell=(shell(OFFW), 140, 25),
                       pack_panel=(shell(OFFW, bolts=True), 140, 25), boot=(shell(OFFW), 140, 25),
                       glove=(glove(OFFW), 70, 10, 10), cuff=(cuff(OFFW), 120, 20)),
        # Mk3 radiation: lead-grey hard parts, the cloth stays white
        'radiation': skin(shell=(shell(LEAD + [LEAD[2]]), 110, 229), pack_panel=(plate(), 110, 229),
                          boot=(shell(LEAD + [LEAD[2]]), 110, 229)),
        # magnetic boots: dark steel uppers under the coil wrap
        'magnetic': skin(boot=(shell([D[0], D[1], D[2], W[0]]), 180, 230)),
    }))
