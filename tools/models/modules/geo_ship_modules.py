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
# civil / science line (round sections): kept as the plain hulls next to the angular line
def nose_capsule():
    """A crew capsule nose: a stepped cone with a stripe, four lit windows, a silver blanket band, a hatch with rails,
    and a docking ring at the tip."""
    m = model('nose_capsule')
    b = m.bone('root', pivot=(0, 0, 0))
    ring(b, 0, 3, M + 1)
    taper(b, [(3, 18, M - 1), (18, 30, 34), (30, 40, 28), (40, 48, 22), (48, 54, 16)], 'hull')
    oct_z(b, 9, 15, M - 0.6, 'mli_silver', rear='cap', front='cap')
    oct_z(b, 30, 31.5, 28.6, 'stripe')
    oct_z(b, 54, 60, 10, 'carbon', rear='cap_dark', front='cap_dark')
    oct_z(b, 57, 58, 11, 'hazard', rear='cap_dark', front='cap_dark')
    oct_z(b, 60, 63, 6, 'steel_dark', front='lens_white')
    for side in (-1, 1):
        x0 = side * 34
        b.box([min(x0, x0 + side * 0.6), 6, 20], [max(x0, x0 + side * 0.6), 14, 27], 'steel_dark',
              faces={'east' if side > 0 else 'west': 'window'})
        rail(b, side, 16, 4, 17, a=M - 1)
        conduit(b, side, 3, 17, y=-18, a=M - 1)
    b.box([-10, 33.6, 20], [-2, 34.6, 27], 'steel_dark', faces={'up': 'window'})
    b.box([2, 33.6, 20], [10, 34.6, 27], 'steel_dark', faces={'up': 'window'})
    # hatch with its frame and rails on top, a valve box and two antennas
    b.box([-10, 38.6, 3.5], [10, 39.4, 16.5], 'steel_dark')
    b.box([-9, 39.4, 4.5], [9, 40, 15.5], 'hull2')
    b.box([-7, 40, 7], [7, 41, 8], 'aluminium')
    valve_box(b, 0, 28, 32, w=8, h=4, d=6)
    antenna(b, -6, 22, 42, height=12)
    antenna(b, 6, 16, 48, height=8)
    m.write()


def nose_canopy():
    """A fighter-style cockpit: a sleek tapering hull with a carbon nose, a framed tinted glass bubble on top with the
    pilot's seat and a lit console inside, chin intakes and a stripe."""
    m = model('nose_canopy')
    b = m.bone('root', pivot=(0, 0, 0))
    ring(b, 0, 3, M + 1)
    taper(b, [(3, 22, M - 1), (22, 38, 35), (38, 52, 29), (52, 64, 22)], 'hull')
    taper(b, [(64, 74, 14), (74, 80, 8)], 'carbon', front_cap='cap_dark')
    oct_z(b, 80, 84, 3, 'steel_dark', front='lens_red')
    b.box([-24, -36, 24], [24, -34, 50], 'stripe')
    for side in (-1, 1):
        b.box([side * 30 - 4, -30, 26], [side * 30 + 4, -22, 44], 'carbon', faces={'south': 'vents'})
        rail(b, side, 10, 4, 20, a=M - 1)
        conduit(b, side, 3, 22, y=-16, a=M - 1)
    # the canopy: a frame sill, three tiers of glass, ribs over it
    cp = m.bone('canopy', parent='root', pivot=(0, 30, 30))
    cp.box([-22, 27, 22], [22, 29, 60], 'steel_dark')
    cp.box([-20, 29, 24], [20, 38, 58], 'canopy_glass', skip=('down',))
    cp.box([-16, 38, 28], [16, 44, 56], 'canopy_glass', skip=('down',))
    cp.box([-10, 44, 32], [10, 47, 52], 'canopy_glass', skip=('down',))
    for z in (24, 34, 44, 57):
        cp.box([-20.5, 29, z], [20.5, 38.5, z + 1], 'steel_frame', skip=('down',))
        if 28 <= z <= 55:
            cp.box([-16.5, 38, z], [16.5, 44.5, z + 1], 'steel_frame', skip=('down',))
    cp.box([-1, 29, 23.5], [1, 47.5, 58.5], 'steel_frame', skip=('down',))
    # inside: the seat (back, headrest, cushion) and the console with screens and lenses
    cp.box([-6, 29, 28], [6, 41, 31], 'graphite')
    cp.box([-4, 41, 28.5], [4, 44, 30.5], 'graphite')
    cp.box([-6, 29, 31], [6, 32, 38], 'foam')
    cp.box([-15, 29, 46], [15, 34, 56], 'graphite', faces={'up': 'vents'})
    cp.box([-12, 34, 49], [-2, 36.5, 50], 'lens_cyan')
    cp.box([2, 34, 49], [12, 36.5, 50], 'lens_cyan')
    for i, col in enumerate(('amber', 'red', 'amber')):
        cp.box([-5 + i * 4, 34, 52], [-3 + i * 4, 34.5, 54], 'lens_' + col)
    m.write()


def nose_bridge():
    """An armoured command bridge: a broad slab-sided block in stepped armour tiers, a narrow lit window slit under a
    visor, carbon skirts, a sensor spike, and a roof of antennas and avionics boxes."""
    m = model('nose_bridge')
    b = m.bone('root', pivot=(0, 0, 0))
    ring(b, 0, 3, M + 1)
    b.box([-46, -34, 3], [46, 30, 40], 'armor', skip=('north',))
    b.box([-42, -30, 40], [42, 26, 52], 'armor')
    b.box([-36, -26, 52], [36, 20, 62], 'armor')
    b.box([-30, -20, 62], [30, 12, 68], 'carbon')
    # window slit and visor across the second tier
    b.box([-38, 15, 51.6], [38, 20, 52.6], 'steel_dark', faces={'south': 'window'})
    b.box([-40, 20, 50], [40, 22, 56], 'steel_dark')
    b.box([-32, 9, 61.6], [32, 12, 62.6], 'steel_dark', faces={'south': 'window'})
    for side in (-1, 1):
        x0, x1 = (46, 52) if side > 0 else (-52, -46)
        b.box([x0, -20, 6], [x1, 24, 38], 'carbon')
        b.box([x0 + (0 if side > 0 else 5.4), -20, 6], [x1 - (5.4 if side > 0 else 0), 24, 9], 'stripe')
        conduit(b, side, 6, 38, y=-28, a=46)
    b.box([-46.4, -6, 3], [46.4, -2, 40], 'stripe', skip=('north',))
    b.box([-4, -8, 68], [4, 0, 80], 'aluminium')
    b.box([-1.5, -5.5, 80], [1.5, -2.5, 88], 'steel_dark', faces={'south': 'lens_red'})
    b.box([-12, 30, 12], [12, 35, 30], 'hull2', faces={'up': 'vents'})
    valve_box(b, -24, 30, 8)
    valve_box(b, 24, 30, 8)
    antenna(b, -14, 35, 22, height=14)
    antenna(b, 14, 35, 22, height=9)
    b.box([-3, 35, 14], [3, 38, 20], 'steel_dark', faces={'up': 'lens_white'})
    m.write()


# ---------------------------------------------------------------------------------------------------------- tanks
def tank_cylinder():
    """A cylindrical propellant tank in orange foam insulation between white end rings, with clamp bands, a stripe,
    lagged feed lines and access panels along the flanks."""
    m = model('tank_cylinder')
    b = m.bone('root', pivot=(0, 0, 0))
    nav_light(b)
    oct_z(b, 0, 12, M, 'hull')
    oct_z(b, 68, 80, M, 'hull')
    oct_z(b, 12, 68, M - 0.5, 'foam', rear='cap', front='cap')
    for z in (10, 38, 66):
        oct_z(b, z, z + 3, M + 1.2, 'aluminium', rear='cap_dark', front='cap_dark')
    oct_z(b, 3, 7, M + 0.5, 'stripe', rear='cap', front='cap')
    for side in (-1, 1):
        conduit(b, side, 0, 80, y=-14)
        conduit(b, side, 0, 80, y=-24, mat='aluminium')
        rail(b, side, 14, 2, 78)
        valve_box(b, side * 20, M - 0.5, 70, w=8, h=4, d=7)
    for x in (-10, 6):
        b.box([x, -M - 4, 0], [x + 4, -M, 80], 'foam', faces={'north': 'aluminium', 'south': 'aluminium'})
    m.write()


def tank_sphere():
    """Twin spherical tanks in an open frame: a slim spine, four longerons, a gold and a silver ball with girdle
    bands and struts, a crossfeed line between them."""
    m = model('tank_sphere')
    b = m.bone('root', pivot=(0, 0, 0))
    nav_light(b)
    ring(b, 0, 4, M)
    ring(b, 92, 96, M)
    hazard_band(b, 4, 5.5, a=M - 2)
    hazard_band(b, 90.5, 92, a=M - 2)
    oct_z(b, 4, 92, 10, 'steel_frame')
    for x in (-28, 24):
        for y in (-28, 24):
            b.box([x, y, 4], [x + 4, y + 4, 92], 'carbon')
    for zc, mat, cap in ((27, 'mli_silver', 'cap'), (69, 'foil', 'foil_cap')):
        rings = [(zc - 23, zc - 17, 12), (zc - 17, zc - 11, 18), (zc - 11, zc - 5, 22), (zc - 5, zc + 5, 24),
                 (zc + 5, zc + 11, 22), (zc + 11, zc + 17, 18), (zc + 17, zc + 23, 12)]
        taper(b, rings, mat, cap=cap)
        oct_z(b, zc - 1.5, zc + 1.5, 25, 'aluminium', rear='cap_dark', front='cap_dark')
        for sx in (-1, 1):
            for sy in (-1, 1):
                b.box([min(sx * 17, sx * 26) - 1, sy * 20 - 1, zc - 1], [max(sx * 17, sx * 26) + 1, sy * 20 + 1, zc + 1],
                      'steel_dark')
    b.box([-14, 26, 27], [-11, 29, 69], 'foam', faces={'north': 'aluminium', 'south': 'aluminium'})
    b.box([11, 26, 27], [14, 29, 69], 'aluminium')
    valve_box(b, 0, 10, 44, w=10, h=6, d=8)
    m.write()


def tank_conformal():
    """A conformal tank: a flattened core with two carbon saddle pods along its flanks, a gold-blanketed dorsal
    fairing, vents, rails and lines."""
    m = model('tank_conformal')
    b = m.bone('root', pivot=(0, 0, 0))
    nav_light(b)
    ring(b, 0, 3, M)
    ring(b, 77, 80, M)
    oct_z(b, 3, 77, 34, 'hull')
    for side in (-1, 1):
        taper(b, [(5, 12, 16), (12, 68, 22), (68, 75, 16)], 'hull2', cx=side * 36, cy=-8, cap='cap2')
        b.box([side * 36 - 3, 13, 14], [side * 36 + 3, 15, 66], 'stripe')
        b.box([side * 58 - 1 if side > 0 else side * 58, -10, 20], [side * 58 + 1 if side > 0 else side * 58 + 1, -6, 60], 'aluminium')
        rail(b, side, 4, 14, 66, a=56)
    b.box([-12, 30, 3], [12, 40, 77], 'mli_gold', faces={'north': 'cap', 'south': 'cap'})
    b.box([-14, 40, 30], [14, 42, 50], 'vents')
    antenna(b, 0, 42, 60, height=10)
    valve_box(b, 0, 40, 10, w=10, h=4, d=8)
    m.write()


# ---------------------------------------------------------------------------------------------------------- engines
def mount(b, length=64):
    """The thrust structure every engine hangs from: the mating ring, a hazard band, a carbon frame ring with
    actuators and feed lines down to the engines."""
    ring(b, length - 4, length, M)
    hazard_band(b, length - 6, length - 4, a=M - 2)
    oct_z(b, length - 14, length - 6, 34, 'carbon', rear='cap_dark')
    for sx in (-1, 1):
        for sy in (-1, 1):
            b.box([sx * 22 - 2, sy * 22 - 2, length - 24], [sx * 22 + 2, sy * 22 + 2, length - 14], 'aluminium')
    for side in (-1, 1):
        b.box([side * 28 - 1.5, -1.5, length - 30], [side * 28 + 1.5, 1.5, length - 14], 'foam',
              faces={'north': 'aluminium', 'south': 'aluminium'})


def bell_nozzle(b, cx, cy, z_throat, length, r_throat, r_mouth, body=None):
    """A smooth bell: thin rings from the throat back to the mouth, flaring fast and then slowly (a square-root
    profile), each in its heat temper colour (straw at the throat through purple and blue to steel), a polished lip
    ring at the mouth, the soot-dark inside with an ember core at the throat."""
    n = max(6, int(length / 2))
    step = length / n
    rings = []
    for i in range(n):
        t = (i + 0.5) / n
        rings.append((z_throat - (i + 1) * step, z_throat - i * step, r_throat + (r_mouth - r_throat) * t ** 0.5))
    for i, (z0, z1, a) in enumerate(rings):
        k = min(len(TEMPER) - 1, int(i * len(TEMPER) / n))
        last = i == n - 1
        oct_z(b, z0, z1, a, f'temper{k}', cx, cy, rear='bell_inner' if not last else None, front=None)
    z0, _, a = rings[-1]
    oct_z(b, z0 - 1, z0 + 0.5, a + 0.5, 'lip', cx, cy, rear='bell_inner')
    oct_z(b, z_throat - step * 0.5, z_throat, r_throat * 0.9, 'graphite', cx, cy, rear='bell_core')
    if body:
        zb0, zb1, ab = body
        oct_z(b, zb0, zb1, ab, 'graphite', cx, cy, rear='cap_dark', front='cap_dark')
        oct_z(b, zb0 + 2, zb0 + 4, ab + 0.6, 'aluminium', cx, cy, rear='cap_dark', front='cap_dark')


def engine_single():
    """One big bell: a wide tempered nozzle under a turbopump section, two pumps and lagged lines on its flanks."""
    m = model('engine_single')
    b = m.bone('root', pivot=(0, 0, 0))
    mount(b, 64)
    bell_nozzle(b, 0, 0, 36, 34, 9, 34, body=(36, 50, 16))
    for side in (-1, 1):
        b.box([side * 20 - 5, -6, 38], [side * 20 + 5, 6, 48], 'foam', faces={'north': 'aluminium', 'south': 'aluminium'})
        b.box([side * 16 - 1.5, -1.5, 30], [side * 16 + 1.5, 1.5, 38], 'aluminium')
        valve_box(b, side * 20, 6, 40, w=6, h=3, d=5)
    m.write()


def engine_twin():
    """Two bells side by side on a gimbal block, behind a tiled heat shield."""
    m = model('engine_twin')
    b = m.bone('root', pivot=(0, 0, 0))
    mount(b, 64)
    b.box([-38, -38, 44], [38, 38, 50], 'tiles', faces={'south': 'cap_dark'})
    b.box([-8, -14, 28], [8, 14, 44], 'steel_dark', faces={'north': 'hazard'})
    for x in (-20, 20):
        bell_nozzle(b, x, 0, 30, 28, 6, 19, body=(30, 44, 9))
    m.write()


def engine_quad():
    """A cluster of four small bells round a tiled shield plate."""
    m = model('engine_quad')
    b = m.bone('root', pivot=(0, 0, 0))
    mount(b, 64)
    oct_z(b, 40, 46, 38, 'tiles', rear='tiles_cap', front='cap_dark')
    for x in (-18, 18):
        for y in (-18, 18):
            bell_nozzle(b, x, y, 26, 24, 5, 14, body=(26, 40, 7))
    m.write()


def engine_nuclear():
    """A nuclear thermal engine: a reactor drum ringed in red, a shadow shield, four broad radiator panels along a
    lattice neck, and a long slender nozzle."""
    m = model('engine_nuclear')
    b = m.bone('root', pivot=(0, 0, 0))
    ring(b, 92, 96, M)
    hazard_band(b, 90, 92, a=M - 2)
    oct_z(b, 70, 90, 30, 'reactor', rear='cap_dark')
    oct_z(b, 79, 81, 31, 'lens_red', rear='lens_red', front='lens_red')
    oct_z(b, 66, 70, 26, 'tiles', rear='tiles_cap', front='cap_dark')
    oct_z(b, 44, 66, 6, 'steel_frame')
    for x in (-10, 6):
        for y in (-10, 6):
            b.box([x, y, 44], [x + 4, y + 4, 66], 'carbon')
    # radiator panels on short booms, two pairs at right angles
    b.box([-60, -1, 44], [-12, 1, 88], 'radiator_panel')
    b.box([12, -1, 44], [60, 1, 88], 'radiator_panel')
    b.box([-1, 12, 48], [1, 52, 84], 'radiator_panel')
    b.box([-1, -52, 48], [1, -12, 84], 'radiator_panel')
    for s_ in (-1, 1):
        b.box([min(s_ * 6, s_ * 12), -1.5, 64], [max(s_ * 6, s_ * 12), 1.5, 68], 'aluminium')
        b.box([-1.5, min(s_ * 6, s_ * 12), 64], [1.5, max(s_ * 6, s_ * 12), 68], 'aluminium')
    bell_nozzle(b, 0, 0, 44, 42, 6, 21)
    m.write()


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

    def exhaust_flat_orange(c):
        for y in range(c.h):
            for x in range(c.w):
                c.cv[x, y] = (255, 170, 80)
                c.glow[x, y] = (255, 170, 80)
    m.material('exhaust_flat_orange', exhaust_flat_orange, smooth=60, f0=20)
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


def nose_sensor():
    """An explorer's nose: a long narrowing hull with no canopy (slit windows), a sensor boom out front with a radar
    dome and a dish, a chin camera turret."""
    m = amodel('nose_sensor')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 0, 14)
    end = wedge(b, 14, [(16, 28, 12, 7, 0), (16, 22, 10, 6, 0), (12, 15, 8, 5, 0)])
    oct_z(b, end, end + 22, 3, 'steel_frame', rear='steel_dark', front='steel_dark')
    oct_z(b, end + 8, end + 16, 7, 'hull2', rear='capr2', front='capr2')
    b.box([-1.5, -1.5, end + 22], [1.5, 1.5, end + 26], 'steel_dark', faces={'south': 'lens_red'})
    for side in (-1, 1):
        x0, x1 = sorted((side * 28.2, side * 28.8))
        b.box([x0, 4, 18], [x1, 7, 30], 'steel_dark', faces={'east' if side > 0 else 'west': 'window'})
        rail(b, side, -4, 4, 28, a=30)
    b.box([-10, 12, 12], [10, 15, 30], 'hull2', faces={'up': 'vents'})
    b.box([-6, 15, 18], [6, 18, 26], 'mli_gold')
    # chin camera turret
    b.box([-5, -18, 30], [5, -12, 40], 'armor')
    b.box([-3, -17, 40], [3, -13, 41], 'steel_dark', faces={'south': 'lens_cyan'})
    antenna(b, 8, 15, 8, height=10)
    nav_lights(b, 28, 0, 10)
    m.write()


def nose_command():
    """A heavy hauler's command nose: a blunt armoured block wider than the hull, a raised bridge deck with a lit
    window band, floodlights in the brow, stepped armour, a docking clamp under the chin."""
    m = amodel('nose_command')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 0, 10)
    section(b, 10, 36, 36, 16, 9, 'hull', rear='capr', front=None)
    section(b, 36, 46, 32, 13, 8, 'armor', rear='capr_dark', front='capr_dark')
    b.box([-20, 14, 14], [20, 24, 34], 'hull2', faces={'north': 'capr2'})
    b.box([-21, 17, 33.5], [21, 22, 34.6], 'steel_dark', faces={'south': 'window'})
    for side in (-1, 1):
        b.box([side * 21 - 0.5, 17, 16], [side * 21 + 0.5, 22, 32], 'steel_dark',
              faces={'east' if side > 0 else 'west': 'window'})
        b.box([side * 14 - 3, 8, 45.5], [side * 14 + 3, 11, 46.6], 'steel_dark', faces={'south': 'lens_white'})
        x0, x1 = sorted((side * 36, side * 39))
        b.box([x0, -10, 12], [x1, 10, 34], 'armor')
        b.box([x0 - 0.2, 6, 14], [x1 + 0.2, 8, 32], 'stripe')
    b.box([-36.4, -4, 10], [36.4, -2, 36], 'hazard', faces={'north': 'capr_dark', 'south': 'capr_dark'})
    b.box([-8, -20, 30], [8, -15, 46], 'steel_dark', faces={'south': 'hazard'})
    antenna(b, -12, 24, 20, height=10)
    antenna(b, 14, 24, 26, height=6)
    valve_box(b, 0, 24, 16, w=10, h=3, d=6)
    nav_lights(b, 38, 0, 20)
    m.write()


def body_explorer():
    """An explorer's long body: the standard section with a dorsal radar dome, sensor masts on each flank, a band of
    radiator panels, blanketed instrument bays and a ventral rail."""
    m = amodel('body_explorer')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 0, 80)
    b.box([-10, 14, 30], [10, 18, 50], 'hull2')
    section(b, 32, 48, 8, 4, 3, 'hull', cy=21, rear='capr', front='capr')
    b.box([-1, 25, 38], [1, 32, 42], 'steel_dark', faces={'up': 'lens_red'})
    for side in (-1, 1):
        x0, x1 = sorted((side * 32, side * 33))
        b.box([x0, -6, 8], [x1, 8, 28], 'mli_gold')
        b.box([x0, -6, 54], [x1, 8, 72], 'mli_silver')
        # a sensor mast with a small dish
        mx0, mx1 = sorted((side * 33, side * 46))
        b.box([mx0, 2, 40], [mx1, 4, 42], 'steel_frame')
        dx0, dx1 = sorted((side * 46, side * 47))
        b.box([dx0, -4, 36], [dx1, 10, 46], 'aluminium', faces={'east' if side > 0 else 'west': 'steel_dark'})
        rx0, rx1 = sorted((side * 33, side * 50))
        b.box([rx0, -1, 56], [rx1, 0, 76], 'radiator_panel')
        conduit(b, side, 2, 78, y=-10, a=32)
    b.box([-6, -17, 20], [6, -14, 60], 'steel_dark')
    for z in (22, 38, 54):
        b.box([-8, -18, z], [8, -16, z + 3], 'aluminium')
    m.write()


def body_cargo():
    """A freighter's cargo body: the spine section carries racks of containers on both flanks and on top, in two
    owner colours with stencilled bands, clamp frames and a crane rail."""
    m = amodel('body_cargo')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 0, 64)
    for z0 in (2, 22, 42):
        for side in (-1, 1):
            x0, x1 = sorted((side * 32, side * 50))
            b.box([x0, -14, z0], [x1, 4, z0 + 18], 'hull2', faces={'north': 'capr2', 'south': 'capr2'})
            b.box([x0 - 0.2, -2, z0 + 1], [x1 + 0.2, 0, z0 + 17], 'stripe')
            b.box([min(x0, x1) - 0.4, -15, z0 - 0.5], [max(x0, x1) + 0.4, -14, z0 + 18.5], 'steel_dark')
        b.box([-24, 14, z0], [24, 26, z0 + 18], 'hull', faces={'north': 'capr', 'south': 'capr'})
        b.box([-24.2, 22, z0 + 1], [24.2, 23.5, z0 + 17], 'hazard')
    for side in (-1, 1):
        x0, x1 = sorted((side * 24, side * 26))
        b.box([x0, 26, 0], [x1, 28, 64], 'steel_dark')
    nav_lights(b, 50, 4, 30)
    m.write()


def engine_quad_box():
    """A freighter's quad drive: four rectangular thrusters in a 2 x 2 block of heavy armour, orange chambers."""
    m = amodel('engine_quad_box')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 16, 48, HW + 4, HH + 6, C, mat='armor', rear='exhaust_flat_orange')
    section(b, 44, 48, HW + 4.4, HH + 6.4, C, 'hazard', rear='capr_dark', front='capr_dark')
    for x in (-17, 17):
        for y in (-9.5, 9.5):
            thruster(b, x, y, 12, 7.5, 0, 16, glow='exhaust_orange')
    b.box([-3, -20, 14], [3, 20, 16], 'armor', faces={'north': 'soot'})
    b.box([-36, -2, 14], [36, 2, 16], 'armor', faces={'north': 'soot'})
    for x0, x1 in ((-36, -29), (29, 36)):
        b.box([x0, -20, 14], [x1, 20, 16], 'armor', faces={'north': 'soot'})
    for y0, y1 in ((-20, -17), (17, 20)):
        b.box([-36, y0, 14], [36, y1, 16], 'armor', faces={'north': 'soot'})
    nav_lights(b, 36, 12, 32)
    m.write()


def engine_single_box():
    """An explorer's drive: one wide rectangular thruster with vectoring flaps above and below, in a slim housing."""
    m = amodel('engine_single_box')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 16, 44, mat='armor', rear='exhaust_flat')
    thruster(b, 0, 0, 24, 10, 0, 16)
    for x0, x1 in ((-32, -24), (24, 32)):
        b.box([x0, -12, 14], [x1, 12, 16], 'armor', faces={'north': 'soot'})
    for y0, y1 in ((-14, -10), (10, 14)):
        b.box([-32, y0, 14], [32, y1, 16], 'armor', faces={'north': 'soot'})
    # vectoring flaps
    b.box([-22, 10, -6], [22, 11.5, 2], 'temper6')
    b.box([-22, -11.5, -6], [22, -10, 2], 'temper6')
    nav_lights(b, 30, 8, 30)
    m.write()


def engine_bell_shroud():
    """A bell engine inside an armoured shroud: the tempered bell under a square cowl, for a shuttle."""
    m = amodel('engine_bell_shroud')
    b = m.bone('root', pivot=(0, 0, 0))
    section(b, 30, 48, mat='armor', rear='capr_dark')
    section(b, 14, 30, 26, 14, 7, 'armor', rear='capr_dark')
    bell_nozzle(b, 0, 0, 14, 16, 6, 13)
    for side in (-1, 1):
        x0, x1 = sorted((side * 26, side * 30))
        b.box([x0, -10, 2], [x1, 10, 30], 'armor', faces={'north': 'soot'})
    nav_lights(b, 30, 10, 36)
    m.write()


def wings_forward():
    """Forward-swept wings on hinge knuckles (they can fold up), with root fairings, tip pods and missile-rail
    hardpoints underneath."""
    m = amodel('wings_forward')
    b = m.bone('root', pivot=(0, 0, 0))
    for side in (-1, 1):
        kx0, kx1 = sorted((side * 32, side * 36))
        b.box([kx0, -4, 4], [kx1, 4, 40], 'steel_dark')
        for i in range(6):
            xa, xb = 36 + 7 * i, 43 + 7 * i
            zb, zf = 4 + 4 * i, 30 + 5 * i
            x0, x1 = sorted((side * xa, side * xb))
            b.box([x0, -1.5, zb], [x1, 1.5, zf], 'hull', faces={'down': 'hull2', 'south': 'stripe'})
        tip = side * 78
        x0, x1 = sorted((tip, tip + side * 4))
        b.box([x0, -3, 26], [x1, 3, 58], 'armor', faces={'south': 'lens_red' if side < 0 else 'lens_green'})
        rx0, rx1 = sorted((side * 54, side * 57))
        b.box([rx0, -5, 14], [rx1, -1.5, 40], 'steel_dark')
        b.box([rx0 - 1, -6, 18], [rx1 + 1, -5, 21], 'aluminium')
        b.box([rx0 - 1, -6, 32], [rx1 + 1, -5, 35], 'aluminium')
    m.write()


def rcs_block(b, x, y, z, sx, sy):
    """A four-way RCS thruster block at a hull corner: a housing with three tempered nozzles pointing out."""
    b.box([x - 3, y - 3, z - 3], [x + 3, y + 3, z + 3], 'armor')
    nx = x + sx * 3
    b.box([min(nx, nx + sx * 1.5), y - 1, z - 1], [max(nx, nx + sx * 1.5), y + 1, z + 1], 'temper2', faces={'east' if sx > 0 else 'west': 'bell_core'})
    ny = y + sy * 3
    b.box([x - 1, min(ny, ny + sy * 1.5), z - 1], [x + 1, max(ny, ny + sy * 1.5), z + 1], 'temper2', faces={'up' if sy > 0 else 'down': 'bell_core'})
    b.box([x - 1, y - 1, z - 4.5], [x + 1, y + 1, z - 3], 'temper2', faces={'north': 'bell_core'})


def rcs_quads():
    """RCS thruster blocks on the four long edges, fore and aft (centred on the body)."""
    m = amodel('rcs_quads')
    b = m.bone('root', pivot=(0, 0, 0))
    for sx in (-1, 1):
        for sy in (-1, 1):
            for z in (5, 43):
                rcs_block(b, sx * 31, sy * 13, z, sx, sy)
    m.write()


def rcs_pods():
    """Two streamlined RCS pods on short pylons, one on each flank, with thrusters at both ends."""
    m = amodel('rcs_pods')
    b = m.bone('root', pivot=(0, 0, 0))
    for side in (-1, 1):
        x0, x1 = sorted((side * 32, side * 38))
        b.box([x0, -1.5, 16], [x1, 1.5, 32], 'steel_dark')
        section(b, 6, 42, 5, 4, 2, 'hull2', cx=side * 42, rear='capr2', front='capr2')
        for z, f in ((5, 'north'), (42, 'south')):
            b.box([side * 42 - 2, -1.5, min(z, z + (1 if f == 'south' else -1))],
                  [side * 42 + 2, 1.5, max(z, z + (1 if f == 'south' else -1))], 'temper2', faces={f: 'bell_core'})
        b.box([side * 42 - 1, 4, 20], [side * 42 + 1, 5, 28], 'lens_amber')
    m.write()


def sensor_dish():
    """A dorsal parabolic dish on a turret: a stepped octagonal reflector, a feed horn on struts."""
    m = amodel('sensor_dish')
    b = m.bone('root', pivot=(0, 0, 0))
    b.box([-6, 14, 18], [6, 18, 30], 'armor')
    b.box([-2, 18, 22], [2, 26, 26], 'steel_dark')
    dish = m.bone('dish', parent='root', pivot=(0, 30, 24))
    for i, (r, z0) in enumerate(((14, 20), (11, 22), (7, 24))):
        dish.box([-r, 26 + i * 0.5, z0 - 2], [r, 27 + i * 0.5, z0 + 6 - i], 'aluminium' if i % 2 else 'hull2')
    dish.box([-1, 27, 23], [1, 36, 25], 'steel_frame')
    dish.box([-2, 36, 22], [2, 38, 26], 'steel_dark', faces={'up': 'lens_red'})
    m.write()


def sensor_dome():
    """A radar dome on the back: a stepped white radome on a ringed base, a blinking anticollision light."""
    m = amodel('sensor_dome')
    b = m.bone('root', pivot=(0, 0, 0))
    b.box([-10, 14, 14], [10, 17, 34], 'armor')
    for i, (hw, y0, y1) in enumerate(((10, 17, 21), (8, 21, 24), (5, 24, 26))):
        b.box([-hw, y0, 24 - hw], [hw, y1, 24 + hw], 'hull', faces={'up': 'capr' if i < 2 else 'hull'})
    b.box([-1, 26, 23], [1, 28, 25], 'steel_dark', faces={'up': 'lens_red'})
    m.write()


def sensor_mast():
    """A tall sensor mast: a lattice post with cross-arms, whip antennas and lamps."""
    m = amodel('sensor_mast')
    b = m.bone('root', pivot=(0, 0, 0))
    b.box([-4, 14, 20], [4, 17, 28], 'armor')
    b.box([-1.5, 17, 22.5], [1.5, 44, 25.5], 'steel_frame')
    for y, w in ((28, 10), (36, 7)):
        b.box([-w, y, 23.5], [w, y + 1, 24.5], 'aluminium')
        b.box([-w - 1, y - 1, 23], [-w, y + 2, 25], 'steel_dark', faces={'west': 'lens_red'})
        b.box([w, y - 1, 23], [w + 1, y + 2, 25], 'steel_dark', faces={'east': 'lens_green'})
    b.box([-0.5, 44, 23.5], [0.5, 52, 24.5], 'aluminium')
    b.box([-1, 52, 23], [1, 53.5, 25], 'steel_dark', faces={'up': 'lens_white'})
    m.write()


def legs_hydraulic():
    """Four thick hydraulic landing legs: a strut housing, a chromed piston, a knee, a broad pad (deployed)."""
    m = amodel('legs_hydraulic')
    b = m.bone('root', pivot=(0, 0, 0))
    for sx in (-1, 1):
        for z in (6, 42):
            x = sx * 24
            b.box([x - 4, -20, z - 4], [x + 4, -14, z + 4], 'armor', faces={'down': 'hazard'})
            b.box([x - 2, -32, z - 2], [x + 2, -20, z + 2], 'aluminium')
            b.box([x - 3, -34, z - 3], [x + 3, -32, z + 3], 'steel_dark')
            b.box([x - 2.5, -38, z - 2.5], [x + 2.5, -34, z + 2.5], 'foam', faces={'north': 'aluminium', 'south': 'aluminium'})
            b.box([x - 6, -40, z - 6], [x + 6, -38, z + 6], 'armor', faces={'up': 'hazard'})
            b.box([x - 1, -30, z + 2], [x + 1, -18, z + 4], 'steel_dark')
    m.write()


def legs_skids():
    """Two long landing skids on raked struts."""
    m = amodel('legs_skids')
    b = m.bone('root', pivot=(0, 0, 0))
    for sx in (-1, 1):
        x = sx * 22
        b.box([x - 3, -30, -4], [x + 3, -27, 52], 'steel_dark', faces={'south': 'hazard', 'north': 'hazard'})
        for z in (6, 40):
            b.box([x - 1.5, -27, z - 1.5], [x + 1.5, -14, z + 1.5], 'aluminium')
    m.write()


def hardpoints():
    """Empty weapon / shield hardpoints for later: a dorsal and a ventral mount plate with locking rails and caps."""
    m = amodel('hardpoints')
    b = m.bone('root', pivot=(0, 0, 0))
    for sy in (1, -1):
        y0, y1 = (14, 17) if sy > 0 else (-17, -14)
        b.box([-10, y0, 10], [10, y1, 38], 'armor', faces={'up' if sy > 0 else 'down': 'hazard'})
        yr0, yr1 = (17, 19) if sy > 0 else (-19, -17)
        for x in (-7, 5):
            b.box([x, yr0, 12], [x + 2, yr1, 36], 'steel_dark')
        b.box([-3, yr0, 22], [3, yr1 + sy * 0.5 if sy > 0 else yr1, 26], 'steel_frame', faces={'up' if sy > 0 else 'down': 'lens_amber'})
    m.write()


def adapter(name, round_rear):
    """A collar joining the two lines: a full round ring at one end, the flat chamfered section at the other, a
    stepped transition between them with a hazard band and clamps."""
    m = amodel(name)
    b = m.bone('root', pivot=(0, 0, 0))
    if round_rear:
        oct_z(b, 0, 8, M, 'hull', front='capr')
        oct_z(b, 6, 8, M + 0.6, 'hazard', rear='cap_dark', front='cap_dark')
        oct_z(b, 8, 16, 30, 'hull2', front=None)
        section(b, 12, 24, mat='hull', rear='capr')
    else:
        section(b, 0, 12, mat='hull', front='capr')
        oct_z(b, 8, 16, 30, 'hull2')
        oct_z(b, 16, 24, M, 'hull', rear='capr')
        oct_z(b, 16, 18, M + 0.6, 'hazard', rear='cap_dark', front='cap_dark')
    for side in (-1, 1):
        x0, x1 = sorted((side * 30, side * 34))
        b.box([x0, -3, 6], [x1, 3, 18], 'steel_dark', faces={'up': 'lens_amber'})
    m.write()


def generate():
    for civil in (nose_capsule, nose_canopy, nose_bridge, tank_cylinder, tank_sphere, tank_conformal, engine_single,
                  engine_twin, engine_quad, engine_nuclear):
        civil()
    nose_fighter()
    body_fighter()
    engine_twin_box()
    wings_delta()
    nose_sensor()
    nose_command()
    body_explorer()
    body_cargo()
    engine_quad_box()
    engine_single_box()
    engine_bell_shroud()
    wings_forward()
    rcs_quads()
    rcs_pods()
    sensor_dish()
    sensor_dome()
    sensor_mast()
    legs_hydraulic()
    legs_skids()
    hardpoints()
    adapter('adapter_round_flat', True)
    adapter('adapter_flat_round', False)
