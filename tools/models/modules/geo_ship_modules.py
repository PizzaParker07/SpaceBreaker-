"""Spacecraft modules for the shipyard garage, as GeckoLib models built by sbgeo (docs/FLAGSHIP_STYLE.md).

Every module is drawn in the ship frame (``Model(kind='ship')``): x and y centred on the craft's long axis, z from
the module's rear ring forward, in model pixels (16 a block). Hull sections are octagonal prisms along z; a module
that mates with the next one ends in a full ring of the standard hull size (apothem ``M``), so any two modules of the
same ring size join without a gap. Paint: faces of the materials ``hull`` (main colour), ``hull2`` (trim) and
``stripe`` take the owner's colours at run time through ``<name>_paint.png`` (see ``Model.paint_mask``).

Modules here: three noses, three tanks and four engines. The silhouette tells them apart, not the colour."""
from sbgeo import Model
from sbgeo import materials as mt
from sbtex.core import fbm

# hull ring apothems, model px: the standard ring is 5 blocks across
M = 40

HULL = [(150, 156, 164), (190, 195, 202), (214, 218, 223), (236, 238, 241)]     # seam, shade, paint, highlight
HULL2 = [(96, 102, 110), (124, 130, 138), (146, 152, 160), (172, 178, 186)]
ARMOR = [(52, 56, 62), (70, 75, 82), (86, 92, 100), (112, 118, 126)]
GRIME = (120, 116, 108)
RIVET = (110, 116, 124)
BELL = [(22, 22, 26), (40, 38, 40), (64, 58, 56), (96, 84, 74)]
HEAT = [(120, 70, 40), (168, 92, 46), (214, 132, 60), (250, 196, 120)]
INNER = [(8, 8, 10), (18, 18, 22), (30, 28, 30)]
WINDOW = [(20, 28, 38), (255, 214, 140), (255, 240, 200)]
RADIATOR = [(40, 46, 54), (60, 68, 78), (88, 98, 110), (130, 140, 152)]


def hull_paint(ramp, plate=16, rivets=True, grime=True):
    """A painted hull skin: plates a block across with dark seams and rivet rows, a few plates a shade off (refits),
    a lit top lip, and faint grime streaks running back from the plate edges."""
    def paint(c):
        n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(6), 1.0), (c.px(2), 0.35)], grain=0.03)
        p = max(4, c.px(plate))
        ox, oy = c.rng.randint(0, p - 1), c.rng.randint(0, p - 1)
        odd = {}
        for y in range(c.h):
            for x in range(c.w):
                key = ((x + ox) // p, (y + oy) // p)
                if key not in odd:
                    odd[key] = c.rng.random()
                col = ramp[1] if odd[key] < 0.18 else ramp[2]
                if grime and n[y][x] > 0.86:
                    col = tuple((a * 3 + b) // 4 for a, b in zip(col, GRIME))
                c.cv[x, y] = col
        for y in range(c.h):
            for x in range(c.w):
                sx, sy = (x + ox) % p, (y + oy) % p
                if sx == 0 or sy == 0:
                    c.cv[x, y] = ramp[0]
                elif sy == 1 or sx == 1:
                    c.cv[x, y] = ramp[3]
                elif rivets and (sx == 2 or sy == 2) and (x + y) % 4 == 0 and c.w > 6 and c.h > 6:
                    c.cv[x, y] = ramp[1]
        if c.h >= 3:
            for x in range(c.w):
                c.cv[x, 0] = ramp[3]
    return paint


def _centre(c):
    """The axis an octagon slab is built round (the pivot of a turned slab, else the middle of the cube)."""
    if c.cube.rotation:
        return c.cube.pivot[0], c.cube.pivot[1]
    return (c.cube.fr[0] + c.cube.to[0]) / 2, (c.cube.fr[1] + c.cube.to[1]) / 2


def _polar(c, tx, ty):
    """Octagonal radius and angle (0..1 round) of a cap texel about its axis; the same for every slab of the cap."""
    import math
    x, y, _ = c.point(tx, ty)
    cx, cy = _centre(c)
    dx, dy = abs(x - cx), abs(y - cy)
    r = max(dx, dy, (dx + dy) * 0.70711)
    return r, (math.atan2(y - cy, x - cx) / (2 * math.pi)) % 1.0


def cap_paint(ramp, ring=6.0):
    """An octagon's end face, painted by where each texel is (the four slabs that make the face overlap and must
    agree): concentric plate rings with seams and rivets, and a seam out to each of the eight corners."""
    def paint(c):
        for ty in range(c.h):
            for tx in range(c.w):
                r, ang = _polar(c, tx, ty)
                k = r / ring
                frac = k - int(k)
                sector = (ang * 8 + 0.5) % 1.0
                col = ramp[2] if int(k) % 2 else ramp[1]
                if frac < 0.12 or sector < 0.03 or sector > 0.97:
                    col = ramp[0]
                elif frac < 0.24:
                    col = ramp[3]
                elif 0.45 < frac < 0.6 and int(ang * 64) % 2 == 0:
                    col = ramp[0] if ramp is HULL else ramp[3]
                c.cv[tx, ty] = col
    return paint


def tiles_cap(c):
    """Heat tiles on an octagon's end face, in rings and sectors (painted by position, like cap_paint)."""
    for ty in range(c.h):
        for tx in range(c.w):
            r, ang = _polar(c, tx, ty)
            ri, si = int(r / 4), int(ang * 48)
            edge = (r / 4) % 1 < 0.2 or (ang * 48) % 1 < 0.12
            c.cv[tx, ty] = mt.TILE[0] if edge else mt.TILE[1] if (ri * 7 + si * 3) % 3 else mt.TILE[2]


def flat(col):
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                c.cv[x, y] = col
    return paint


def stripe(c):
    """The owner's stripe colour (red here, recoloured at run time), with a pale edge line each side."""
    for y in range(c.h):
        for x in range(c.w):
            edge = y in (0, c.h - 1) if c.w >= c.h else x in (0, c.w - 1)
            c.cv[x, y] = (236, 232, 226) if edge and min(c.w, c.h) > 3 else (184, 52, 44)


def armor(c):
    """Heavy armour plate: big dark plates, a heavy bolt at each corner, scuffs."""
    hull_paint(ARMOR, plate=24, rivets=False)(c)
    i = c.px(2)
    for bx, by in ((i, i), (c.w - i - 2, i), (i, c.h - i - 2), (c.w - i - 2, c.h - i - 2)):
        if 0 <= bx < c.w - 1 and 0 <= by < c.h - 1:
            c.cv[bx, by] = ARMOR[3]
            c.cv[bx + 1, by] = ARMOR[0]
            c.cv[bx, by + 1] = ARMOR[0]
            c.cv[bx + 1, by + 1] = ARMOR[0]


def bell(hot):
    """A nozzle's outer skin: dark refractory metal in rings with a bluish-bronze heat tint; ``hot`` near the
    throat, where the tint is strongest."""
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                band_ = (x if c.w > c.h else y) % 4
                col = BELL[1] if band_ else BELL[0]
                if hot:
                    col = HEAT[0] if band_ else BELL[2]
                c.cv[x, y] = col
        for x in range(c.w):
            c.cv[x, 0] = BELL[3] if not hot else HEAT[1]
    return paint


def bell_inner(glow_core):
    """The inside of a nozzle seen from behind: soot black, darker toward the middle, and (at the throat) a faint
    ember ring that glows."""
    def paint(c):
        cx, cy = _centre(c)
        half = max(c.cube.to[0] - c.cube.fr[0], c.cube.to[1] - c.cube.fr[1]) / 2
        for y in range(c.h):
            for x in range(c.w):
                d = _polar(c, x, y)[0] / max(0.5, half)
                c.cv[x, y] = INNER[2] if d > 0.85 else INNER[1] if d > 0.5 else INNER[0]
                if glow_core and d < 0.45:
                    col = HEAT[2] if d < 0.25 else HEAT[1]
                    c.cv[x, y] = col
                    c.glow[x, y] = col
    return paint


def window(c):
    """A lit cabin window: dark frame, warm light inside with a pane bar; the light glows."""
    for y in range(c.h):
        for x in range(c.w):
            frame = x == 0 or y == 0 or x == c.w - 1 or y == c.h - 1
            bar = c.w > 5 and x == c.w // 2
            if frame or bar:
                c.cv[x, y] = WINDOW[0]
            else:
                col = WINDOW[2] if y == 1 else WINDOW[1]
                c.cv[x, y] = col
                c.glow[x, y] = col


def canopy(c):
    """A cockpit canopy pane: clear (cut out) with a faint tint every few texels and a lit rim."""
    for y in range(c.h):
        for x in range(c.w):
            if x == 0 or y == 0 or x == c.w - 1 or y == c.h - 1:
                c.cv[x, y] = (70, 82, 96)
            elif (x + y) % 7 == 0:
                c.cv[x, y] = (150, 200, 230, 120)


def radiator(c):
    """A radiator panel: dark ribs every two texels along its length and a lit leading edge."""
    along_x = c.w >= c.h
    for y in range(c.h):
        for x in range(c.w):
            k = y if along_x else x
            c.cv[x, y] = RADIATOR[1] if k % 2 else RADIATOR[2]
    for i in range(c.w if along_x else c.h):
        if along_x:
            c.cv[i, 0] = RADIATOR[3]
        else:
            c.cv[0, i] = RADIATOR[3]


def reactor(c):
    """The reactor drum: graphite panels with yellow-black warning chevrons on the rims."""
    hull_paint(HULL2, plate=20)(c)
    if c.w > c.h:
        for x in range(c.w):
            for y in (0, 1, c.h - 2, c.h - 1):
                c.cv[x, y] = mt.HAZ[0] if (x // 3) % 2 == 0 else mt.HAZ[1]


# heat temper colours of a nozzle skin from the throat (straw and bronze) through purple and blue to bare steel at
# the mouth, as thin metal comes out of a hot firing
TEMPER = [(204, 150, 84), (178, 116, 70), (150, 92, 104), (112, 84, 140), (76, 98, 160), (92, 120, 168),
          (120, 132, 150), (144, 150, 160)]


def temper(col):
    """A nozzle ring: its temper colour with thin dark weld rings and a lit upper edge."""
    dark = tuple(int(v * 0.62) for v in col)
    lit = tuple(min(255, int(v * 1.25)) for v in col)

    def paint(c):
        along = c.w > c.h
        for y in range(c.h):
            for x in range(c.w):
                k = x if along else y
                c.cv[x, y] = dark if k % 6 == 0 else col
        for x in range(c.w):
            c.cv[x, 0] = lit
    return paint


def lip(c):
    """The polished mouth ring of a nozzle."""
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = (226, 230, 236) if y < c.h / 2 else (176, 182, 190)


SILVER = [(132, 138, 148), (170, 176, 186), (202, 208, 216), (236, 240, 246)]


def mli(ramp):
    """Multi-layer insulation blanket: crinkled facets, stitched quilting lines every few model px."""
    def paint(c):
        n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(3), 1.0), (c.px(1), 0.5)], grain=0.06)
        q = max(4, c.px(8))
        for y in range(c.h):
            for x in range(c.w):
                v = n[y][x]
                col = ramp[0] if v < 0.12 else ramp[1] if v < 0.45 else ramp[2] if v < 0.85 else ramp[3]
                if x % q == 0 or y % q == 0:
                    col = ramp[0] if (x + y) % 2 else ramp[1]
                c.cv[x, y] = col
    return paint


def carbon(c):
    """Dark carbon-composite panels: a fine twill, panel seams every block, a satin lit edge."""
    p = max(4, c.px(16))
    for y in range(c.h):
        for x in range(c.w):
            twill = ((x + y) // 2) % 2
            col = (34, 37, 42) if twill else (44, 47, 53)
            if x % p == 0 or y % p == 0:
                col = (20, 22, 26)
            c.cv[x, y] = col
    for x in range(c.w):
        c.cv[x, 0] = (70, 74, 82)


def canopy_glass(c):
    """Cockpit glass: a pale blue-green tint you can see through, two bright reflection streaks, a dark seal edge."""
    for y in range(c.h):
        for x in range(c.w):
            if x == 0 or y == 0 or x == c.w - 1 or y == c.h - 1:
                c.cv[x, y] = (40, 48, 58)
                continue
            col = (120, 196, 206, 96)
            d = (x - y) % max(8, c.w // 2)
            if d in (0, 1):
                col = (220, 246, 250, 170)
            elif d == 3:
                col = (180, 230, 238, 130)
            c.cv[x, y] = col


def radiator_panel(c):
    """A heat-rejection panel: white-grey cells between black spars, a bright frame."""
    cell = max(4, c.px(8))
    for y in range(c.h):
        for x in range(c.w):
            cx, cy = x % cell, y % cell
            if cx == 0 or cy == 0:
                col = (24, 26, 30)
            elif cy == 1:
                col = (230, 232, 236)
            else:
                col = (196, 200, 206) if ((x // cell) + (y // cell)) % 2 else (176, 180, 188)
            c.cv[x, y] = col
    for x in range(c.w):
        c.cv[x, 0] = c.cv[x, c.h - 1] = (140, 146, 156)
    for y in range(c.h):
        c.cv[0, y] = c.cv[c.w - 1, y] = (140, 146, 156)


def ship_materials(m):
    mt.standard(m)
    m.material('hull', hull_paint(HULL), smooth=160, f0=25)
    m.material('hull2', hull_paint(HULL2), smooth=150, f0=25)
    m.material('cap', cap_paint(HULL), smooth=150, f0=25)
    m.material('cap2', cap_paint(HULL2), smooth=150, f0=25)
    m.material('foil_cap', cap_paint(mt.FOIL), smooth=215, f0=231)
    m.material('tiles_cap', tiles_cap, smooth=55, f0=12, porosity=40)
    m.material('cap_dark', flat(INNER[2]), smooth=60, f0=20)
    m.material('stripe', stripe, smooth=160, f0=25)
    m.material('armor', armor, smooth=120, f0=230)
    m.material('bell', bell(False), smooth=110, f0=230)
    m.material('bell_hot', bell(True), smooth=120, f0=230)
    m.material('bell_inner', bell_inner(False), smooth=40, f0=20)
    m.material('bell_core', bell_inner(True), smooth=40, f0=20)
    m.material('window', window, smooth=230, f0=30)
    m.material('canopy', canopy, smooth=250, f0=30)
    m.material('radiator', radiator, smooth=170, f0=230)
    m.material('reactor', reactor, smooth=150, f0=25)
    for i, col in enumerate(TEMPER):
        m.material(f'temper{i}', temper(col), smooth=170, f0=230)
    m.material('lip', lip, smooth=230, f0=232)
    m.material('mli_gold', mli(mt.FOIL), smooth=215, f0=231)
    m.material('mli_silver', mli(SILVER), smooth=220, f0=232)
    m.material('carbon', carbon, smooth=150, f0=20)
    m.material('canopy_glass', canopy_glass, smooth=250, f0=30)
    m.material('radiator_panel', radiator_panel, smooth=170, f0=25)
    m.paint_mask({'hull': 1, 'cap': 1, 'hull2': 2, 'cap2': 2, 'stripe': 3})


def model(name):
    m = Model('ship_' + name, density=1, atlas_width=1024, kind='ship')
    ship_materials(m)
    return m


# ---------------------------------------------------------------------------------------------------------- shapes
def oct_z(bone, z0, z1, a, mat, cx=0.0, cy=0.0, rear=None, front=None):
    """A regular octagonal prism along z (apothem ``a`` round (cx, cy)), as the union of four slabs: their long
    faces are the octagon's eight sides. ``rear`` / ``front``: material of the end caps (None = left open, for an
    end that meets the next section)."""
    h = a * 0.41421
    caps = {'north': rear, 'south': front}
    bone.box([cx - a, cy - h, z0], [cx + a, cy + h, z1], mat, faces=caps, skip=('up', 'down'))
    bone.box([cx - h, cy - a, z0], [cx + h, cy + a, z1], mat, faces=caps, skip=('east', 'west'))
    for ang in (45, -45):
        bone.box([cx - a, cy - h, z0], [cx + a, cy + h, z1], mat, faces=caps, skip=('up', 'down'),
                 rotation=[0, 0, ang], pivot=[cx, cy, z0])


def taper(bone, rings, mat, cx=0.0, cy=0.0, cap='cap', rear_open=False, front_cap=None):
    """Stepped octagonal rings [(z0, z1, apothem), ...] from the rear forward: each step's exposed shoulder gets a
    cap face. ``rear_open``: the first ring's rear is left open (it meets the next module)."""
    for i, (z0, z1, a) in enumerate(rings):
        prev = rings[i - 1][2] if i else None
        nxt = rings[i + 1][2] if i + 1 < len(rings) else None
        rear = None if (i == 0 and rear_open) else (cap if prev is None or prev < a else None)
        front = (front_cap or cap) if nxt is None else (cap if nxt < a else None)
        oct_z(bone, z0, z1, a, mat if isinstance(mat, str) else mat(i), cx, cy, rear, front)


def nav_light(bone, z=1.0):
    """A small cyan status light on top of the rear ring."""
    bone.box([-1.5, M + 1, z], [1.5, M + 2.2, z + 2], 'steel_dark', faces={'up': 'lens_cyan'})


def ring(bone, z0, z1, a, mat='aluminium'):
    """A mating ring (full standard size)."""
    oct_z(bone, z0, z1, a, mat, rear='cap_dark', front='cap_dark')


def rail(bone, side, y, z0, z1, a=M):
    """A grab rail along a flank: an aluminium bar on stand-offs every block."""
    x = side * (a + 2)
    bone.box([min(x, x - side), y, z0], [max(x, x - side), y + 1, z1], 'aluminium')
    for z in range(int(z0) + 2, int(z1) - 1, 16):
        bone.box([min(side * a, x), y, z], [max(side * a, x), y + 1, z + 1], 'steel_dark')


def conduit(bone, side, z0, z1, y=-12, a=M, mat='foam'):
    """A lagged line along a flank, clamped every block and a half."""
    x = side * (a + 1.5)
    bone.box([x - 1.5, y - 1.5, z0], [x + 1.5, y + 1.5, z1], mat, faces={'north': 'aluminium', 'south': 'aluminium'})
    for z in range(int(z0) + 4, int(z1) - 2, 24):
        bone.box([x - 2, y - 2, z], [x + 2, y + 2, z + 1.5], 'aluminium')


def valve_box(bone, x, y, z, w=6, h=5, d=6, face='up'):
    """A small valve or avionics box with a lit status lens."""
    bone.box([x - w / 2, y, z], [x + w / 2, y + h, z + d], 'hull2', faces={face: 'vents'})
    bone.box([x - 1, y + h, z + 1], [x + 1, y + h + 0.6, z + 2.5], 'lens_amber')


def antenna(bone, x, y, z, height=10):
    bone.box([x - 0.5, y, z - 0.5], [x + 0.5, y + height, z + 0.5], 'aluminium')
    bone.box([x - 1, y + height, z - 1], [x + 1, y + height + 1.2, z + 1], 'steel_dark', faces={'up': 'lens_red'})


def hazard_band(bone, z0, z1, a=M):
    oct_z(bone, z0, z1, a + 0.4, 'hazard', rear='cap_dark', front='cap_dark')


# ---------------------------------------------------------------------------------------------------------- the
# angular line: flat, wide hull sections with chamfered edges (a chamfered rectangle wider than it is tall), wedge
# noses, armoured engine housings with rectangular exhausts, angled wings. Spine modules meet at the standard section
# (half width HW, half height HH, chamfer C).
HW, HH, C = 32, 14, 8
R2 = 1.41421


def cap_rect(ramp):
    """A section's end face, painted by position (the slabs that make it overlap): plates a block across with seams."""
    def paint(c):
        for ty in range(c.h):
            for tx in range(c.w):
                x, y, _ = c.point(tx, ty)
                gx, gy = (x + 64) % 12, (y + 64) % 12
                col = ramp[2] if (int((x + 64) // 12) + int((y + 64) // 12)) % 2 else ramp[1]
                if gx < 0.8 or gy < 0.8:
                    col = ramp[0]
                c.cv[tx, ty] = col
    return paint


def exhaust(core, rim):
    """The glowing inside of a thruster: a hot core fading to its rim colour toward the edges; all of it glows."""
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                d = max(abs(x - (c.w - 1) / 2) / max(1, c.w / 2), abs(y - (c.h - 1) / 2) / max(1, c.h / 2))
                col = core if d < 0.45 else tuple((a + b) // 2 for a, b in zip(core, rim)) if d < 0.75 else rim
                c.cv[x, y] = col
                c.glow[x, y] = col
    return paint


def chipped(ramp):
    """Battered paint: the hull skin with chips worn through to bare metal along every edge and a few scuffs."""
    base = hull_paint(ramp)

    def paint(c):
        base(c)
        for y in range(c.h):
            for x in range(c.w):
                edge = min(x, y, c.w - 1 - x, c.h - 1 - y)
                if edge <= 1 and c.rng.random() < 0.28:
                    c.cv[x, y] = mt.ALU[2] if c.rng.random() < 0.7 else mt.ALU[1]
                elif c.rng.random() < 0.004:
                    c.cv[x, y] = mt.ALU[1]
    return paint


def soot(c):
    """Exhaust soot on armour round the thrusters: black streaks over dark plate."""
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = (22, 22, 24) if (x * 7 + y * 3) % 5 else (40, 38, 38)


def angular_materials(m):
    m.material('hull', chipped(HULL), smooth=160, f0=25)
    m.material('hull2', chipped(HULL2), smooth=150, f0=25)
    m.material('capr', cap_rect(HULL), smooth=150, f0=25)
    m.material('capr2', cap_rect(HULL2), smooth=150, f0=25)
    m.material('capr_dark', cap_rect(ARMOR), smooth=120, f0=25)
    m.material('exhaust_blue', exhaust((236, 248, 255), (90, 160, 255)), smooth=60, f0=20)
    m.material('exhaust_orange', exhaust((255, 240, 190), (255, 130, 40)), smooth=60, f0=20)
    m.material('soot', soot, smooth=40, f0=20)

    def exhaust_flat(c):
        for y in range(c.h):
            for x in range(c.w):
                c.cv[x, y] = (150, 200, 255)
                c.glow[x, y] = (150, 200, 255)
    m.material('exhaust_flat', exhaust_flat, smooth=60, f0=20)
    m.material('intake', mt.vents, smooth=60, f0=12)
    m.material('lens_green', mt.lens('cyan'), smooth=220, f0=30)
    m.paint_mask({'hull': 1, 'capr': 1, 'hull2': 2, 'capr2': 2, 'stripe': 3})


def amodel(name):
    m = model(name)
    angular_materials(m)
    return m


def section(b, z0, z1, hw=HW, hh=HH, c=C, mat='hull', cx=0.0, cy=0.0, rear=None, front=None, edge=None):
    """A chamfered-rectangle hull section along z: a wide middle slab, a tall middle slab and a 45-degree bar along
    each long edge (``edge``: the bars' material, default ``mat``). ``rear`` / ``front``: end caps (None = open)."""
    caps = {'north': rear, 'south': front}
    b.box([cx - hw, cy - hh + c, z0], [cx + hw, cy + hh - c, z1], mat, faces=caps, skip=('up', 'down'))
    b.box([cx - hw + c, cy - hh, z0], [cx + hw - c, cy + hh, z1], mat, faces=caps, skip=('east', 'west'))
    L = c * R2
    for sx in (-1, 1):
        for sy in (-1, 1):
            mx, my = cx + sx * (hw - c / 2), cy + sy * (hh - c / 2)
            px, py = mx - sx * L / (4 * R2), my - sy * L / (4 * R2)
            # (the turned bars never carry the end caps: the two middle slabs close the ends but for small
            # triangles at the corners)
            b.box([px - L / 2, py - L / 4, z0], [px + L / 2, py + L / 4, z1], edge or mat,
                  skip=('east', 'west', 'north', 'south'), rotation=[0, 0, 45 * sx * sy], pivot=[px, py, z0])


def wedge(b, z0, tiers, mat='hull', tip=None):
    """A nose that narrows and drops toward its tip: ``tiers`` [(length, hw, hh, c, cy), ...] from the rear."""
    z = z0
    for i, (ln, hw, hh, c, cy) in enumerate(tiers):
        last = i == len(tiers) - 1
        section(b, z, z + ln, hw, hh, c, tip if last and tip else mat, cy=cy, rear='capr' if i else None,
                front='capr_dark' if last else 'capr')
        z += ln
    return z


def nav_lights(b, x, y, z):
    b.box([-x - 1.5, y, z], [-x + 0.5, y + 1.5, z + 2], 'steel_dark', faces={'west': 'lens_red', 'up': 'lens_red'})
    b.box([x - 0.5, y, z], [x + 1.5, y + 1.5, z + 2], 'steel_dark', faces={'east': 'lens_green', 'up': 'lens_green'})


# ---------------------------------------------------------------------------------------------------------- noses
def nose_fighter():
    """A fighter's wedge nose: the section narrows and drops in five faceted tiers to a carbon sensor tip, under a
    multi-pane framed canopy; armour cheeks with chevrons, a chin sensor, nav lights."""
    m = amodel('nose_fighter')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 0, 16)
    end = wedge(b, 16, [(18, 30, 13, 8, -1), (16, 26, 11, 7, -2.5), (14, 20, 9, 6, -4), (10, 13, 7, 5, -5.5),
                        (6, 7, 5, 3, -6.5)], tip='carbon')
    b.box([-1.5, -8, end], [1.5, -5, end + 4], 'steel_dark', faces={'south': 'lens_red'})
    # canopy: a steel sill, two tiers of faceted glass, frame bars over the panes
    b.box([-12, 12, 10], [12, 14, 44], 'steel_dark')
    section(b, 12, 36, 10, 5, 4, 'canopy_glass', cy=18, rear='steel_dark', front='canopy_glass')
    section(b, 36, 44, 8, 3.5, 3, 'canopy_glass', cy=16, rear=None, front='canopy_glass')
    for z in (12, 20, 28, 35.5):
        section(b, z, z + 0.8, 10.4, 5.4, 4.2, 'steel_frame', cy=18, rear='steel_frame', front='steel_frame')
    b.box([-0.6, 22.6, 12], [0.6, 23.6, 36], 'steel_frame')
    # cheeks, chevrons, chin sensor, intakes of the cooling system
    for side in (-1, 1):
        x0, x1 = sorted((side * 32, side * 35))
        b.box([x0, -6, 2], [x1, 8, 30], 'armor')
        b.box([x0 - 0.2, 4, 4], [x1 + 0.2, 6, 28], 'stripe')
    b.box([-6, -16, 40], [6, -12, 56], 'carbon', faces={'south': 'lens_cyan'})
    nav_lights(b, 30, 2, 20)
    m.write()


# ---------------------------------------------------------------------------------------------------------- bodies
def body_fighter():
    """A fighter's centre body: the standard section with a dorsal spine, two armoured air-scoop intakes on its
    flanks, a ventral hardpoint rail, hazard edges."""
    m = amodel('body_fighter')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 0, 56)
    b.box([-8, 14, 4], [8, 20, 52], 'hull2', faces={'up': 'vents'})
    b.box([-2, 20, 8], [2, 21, 48], 'stripe')
    for side in (-1, 1):
        x0, x1 = sorted((side * 32, side * 42))
        b.box([x0, -12, 22], [x1, 6, 54], 'armor', faces={'south': 'intake'})
        b.box([x0 - 0.2, 4, 24], [x1 + 0.2, 6, 52], 'hazard')
        b.box([min(side * 42, side * 43), -10, 24], [max(side * 42, side * 43), 4, 50], 'soot')
    # ventral hardpoint rail with clamps (fitted, empty)
    b.box([-6, -17, 10], [6, -14, 46], 'steel_dark')
    for z in (12, 26, 40):
        b.box([-8, -18, z], [8, -16, z + 3], 'aluminium')
    valve_box(b, -18, 14, 6)
    antenna(b, 14, 14, 10, height=8)
    m.write()


# ---------------------------------------------------------------------------------------------------------- engines
def thruster(b, x, y, hw, hh, z0, z1, glow='exhaust_blue'):
    """A rectangular thruster mouth: four tempered walls, a polished lip, the glowing chamber inside."""
    t = 2
    n = 3
    step = (z1 - z0) / n
    for i in range(n):
        za, zb = z0 + i * step, z0 + (i + 1) * step
        mat = f'temper{min(7, 6 - i * 2)}'
        b.box([x - hw, y + hh - t, za], [x + hw, y + hh, zb], mat)
        b.box([x - hw, y - hh, za], [x + hw, y - hh + t, zb], mat)
        b.box([x - hw, y - hh + t, za], [x - hw + t, y + hh - t, zb], mat)
        b.box([x + hw - t, y - hh + t, za], [x + hw, y + hh - t, zb], mat)
    # the chamber's glowing back wall, hottest in the middle
    b.box([x - hw + t, y - hh + t, z1 - 1], [x + hw - t, y + hh - t, z1 - 0.5], 'graphite', faces={'north': glow})
    # a polished lip round the mouth: four bars
    b.box([x - hw - 0.6, y + hh, z0], [x + hw + 0.6, y + hh + 0.6, z0 + 1.2], 'lip')
    b.box([x - hw - 0.6, y - hh - 0.6, z0], [x + hw + 0.6, y - hh, z0 + 1.2], 'lip')
    b.box([x - hw - 0.6, y - hh, z0], [x - hw, y + hh, z0 + 1.2], 'lip')
    b.box([x + hw, y - hh, z0], [x + hw + 0.6, y + hh, z0 + 1.2], 'lip')



def engine_twin_box():
    """Twin rectangular thrusters set into an armoured housing with soot round their mouths."""
    m = amodel('engine_twin_box')
    b = m.bone('root', pivot=(0, 0, 0))
    # the housing's rear face glows (the thrust chambers); a sooty frame covers it round the two mouths
    section(b, 16, 44, mat='armor', rear='exhaust_flat')
    b.box([-3, -9, 14], [3, 9, 16], 'armor', faces={'north': 'soot'})
    for y0, y1 in ((-14, -9), (9, 14)):
        b.box([-32, y0, 14], [32, y1, 16], 'armor', faces={'north': 'soot'})
    for x0, x1 in ((-32, -27), (27, 32)):
        b.box([x0, -9, 14], [x1, 9, 16], 'armor', faces={'north': 'soot'})
    section(b, 40, 44, HW + 0.4, HH + 0.4, C, 'hazard', rear='capr_dark', front='capr_dark')
    for x in (-15, 15):
        thruster(b, x, 0, 12, 9, 0, 14)
    for side in (-1, 1):
        b.box([side * 32 - (2 if side > 0 else 0), -4, 18], [side * 32 + (0 if side > 0 else 2), 4, 40], 'carbon')
    nav_lights(b, 30, 10, 30)
    m.write()


# ---------------------------------------------------------------------------------------------------------- wings
def wings_delta():
    """Angled delta wings on both flanks: stepped swept leading edges, a stripe along them, canted fins and lights at
    the tips, an empty hardpoint rail under each wing."""
    m = amodel('wings_delta')
    b = m.bone('root', pivot=(0, 0, 0))
    for side in (-1, 1):
        for i in range(7):
            xa, xb = 32 + 8 * i, 40 + 8 * i
            zf = 44 - 5.5 * i
            x0, x1 = sorted((side * xa, side * xb))
            b.box([x0, -2, 2 + i * 1.5], [x1, 1.5, zf], 'hull', faces={'down': 'hull2', 'south': 'stripe'})
            b.box([x0, 1.5, zf - 4], [x1, 2, zf], 'stripe')
        tip = side * 88
        x0, x1 = sorted((tip, tip - side * 3))
        b.box([x0, -3, 10], [x1, 14, 22], 'armor', faces={'up': 'lens_red' if side < 0 else 'lens_green'})
        rx0, rx1 = sorted((side * 52, side * 56))
        b.box([rx0, -5, 8], [rx1, -2, 32], 'steel_dark')
        b.box([rx0 - 1, -6, 10], [rx1 + 1, -5, 13], 'aluminium')
        b.box([rx0 - 1, -6, 26], [rx1 + 1, -5, 29], 'aluminium')
    m.write()


def generate():
    nose_fighter()
    body_fighter()
    engine_twin_box()
    wings_delta()
