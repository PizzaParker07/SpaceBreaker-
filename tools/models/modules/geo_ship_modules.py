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


# ---------------------------------------------------------------------------------------------------------- noses
def nose_capsule():
    """A crew capsule nose: a stepped cone with a stripe, four lit windows, a hatch, and a docking ring at the tip."""
    m = model('nose_capsule')
    b = m.bone('root', pivot=(0, 0, 0))
    ring(b, 0, 3, M + 1)
    taper(b, [(3, 18, M - 1), (18, 30, 34), (30, 40, 28), (40, 48, 22), (48, 54, 16)], 'hull')
    oct_z(b, 30, 31.5, 28.6, 'stripe')
    oct_z(b, 54, 60, 10, 'aluminium', rear='cap_dark', front='cap_dark')
    oct_z(b, 60, 63, 6, 'steel_dark', front='lens_white')
    # windows on the top and both sides of the second ring
    for side in (-1, 1):
        b.box([side * 34 - (0.6 if side > 0 else -0.6) - 0.6, 6, 20], [side * 34 + 0.6, 14, 27], 'window')
    b.box([-10, 33.6, 20], [-2, 34.6, 27], 'window')
    b.box([2, 33.6, 20], [10, 34.6, 27], 'window')
    # hatch on the top of the body ring, a grab rail and an antenna nub
    b.box([-9, 38.5, 5], [9, 39.6, 15], 'hull2')
    b.box([-7, 39.6, 7], [7, 40.4, 8], 'aluminium')
    b.box([-1, 28, 38], [1, 36, 40], 'steel_dark')
    m.write()


def nose_canopy():
    """A fighter-style cockpit: a sleek tapering hull with a framed glass bubble on top and a lit console inside."""
    m = model('nose_canopy')
    b = m.bone('root', pivot=(0, 0, 0))
    ring(b, 0, 3, M + 1)
    taper(b, [(3, 22, M - 1), (22, 38, 35), (38, 52, 29), (52, 64, 22), (64, 74, 14)], 'hull')
    oct_z(b, 74, 82, 7, 'steel_dark', front='lens_red')
    # chin stripe and intake lips under the nose
    b.box([-24, -36, 24], [24, -34, 50], 'stripe')
    for side in (-1, 1):
        b.box([side * 30 - 4, -30, 26], [side * 30 + 4, -22, 44], 'graphite', faces={'south': 'vents'})
    # canopy: a lower glass band and an upper bubble, framed by ribs
    canopy = m.bone('canopy', parent='root', pivot=(0, 30, 30))
    canopy.box([-20, 28, 26], [20, 40, 58], 'canopy', faces={'down': None})
    canopy.box([-14, 40, 30], [14, 46, 54], 'canopy', faces={'down': None})
    for z in (26, 34, 42, 50, 57):
        canopy.box([-20.6, 28, z], [20.6, 40.4, z + 1.2], 'steel_frame', skip=('down',))
        canopy.box([-14.4, 40, max(z, 30)], [14.4, 46.4, max(z, 30) + 1.2], 'steel_frame', skip=('down',))
    canopy.box([-1, 40, 26], [1, 46.6, 58], 'steel_frame', skip=('down',))
    # inside: pilot seat back and the console with lit lenses
    canopy.box([-6, 28, 30], [6, 40, 34], 'graphite')
    canopy.box([-14, 28, 48], [14, 33, 56], 'graphite', faces={'up': 'vents'})
    for i, col in enumerate(('cyan', 'amber', 'cyan', 'red')):
        canopy.box([-10 + i * 6, 33, 49], [-7 + i * 6, 33.6, 51], 'lens_' + col)
    m.write()


def nose_bridge():
    """An armoured command bridge: a broad slab-sided block, sloped glacis plates, a narrow lit window slit, side
    armour skirts and a sensor spike."""
    m = model('nose_bridge')
    b = m.bone('root', pivot=(0, 0, 0))
    ring(b, 0, 3, M + 1)
    b.box([-46, -34, 3], [46, 30, 40], 'armor', skip=('north',))
    b.box([-38, -28, 40], [38, 22, 62], 'armor')
    # sloped plates over and under the front block
    b.box([-40, 22, 40], [40, 28, 66], 'armor', rotation=[-24, 0, 0], pivot=[0, 28, 40])
    b.box([-36, -34, 40], [36, -28, 62], 'armor', rotation=[18, 0, 0], pivot=[0, -28, 40])
    # window slit and its hood
    b.box([-32, 12, 61.6], [32, 18, 62.8], 'window')
    b.box([-34, 18, 61], [34, 20, 66], 'steel_dark')
    # armour skirts down each side, a stripe band, a sensor spike with a red tip
    for side in (-1, 1):
        x0, x1 = (46, 52) if side > 0 else (-52, -46)
        b.box([x0, -20, 6], [x1, 24, 38], 'armor')
        b.box([x0 + (0 if side > 0 else 5), -20, 6], [x1 - (5 if side > 0 else 0), 24, 8], 'stripe')
    b.box([-46.4, -6, 3], [46.4, -2, 40], 'stripe', skip=('north',))
    b.box([-4, -8, 62], [4, 0, 80], 'aluminium')
    b.box([-1.5, -5.5, 80], [1.5, -2.5, 88], 'steel_dark', faces={'south': 'lens_red'})
    # roof: a sensor housing and two antennas
    b.box([-12, 30, 12], [12, 36, 30], 'hull2')
    b.box([-14, 36, 20], [-12, 48, 22], 'steel_dark')
    b.box([12, 36, 20], [14, 44, 22], 'steel_dark', faces={'up': 'lens_amber'})
    m.write()


# ---------------------------------------------------------------------------------------------------------- tanks
def tank_cylinder():
    """A cylindrical propellant tank: a long ring with three clamp bands, a stripe, feed lines along the belly and
    access panels."""
    m = model('tank_cylinder')
    b = m.bone('root', pivot=(0, 0, 0))
    nav_light(b)
    oct_z(b, 0, 80, M, 'hull')
    for z in (2, 38, 74):
        oct_z(b, z, z + 4, M + 1.5, 'aluminium', rear='cap_dark', front='cap_dark')
    oct_z(b, 18, 26, M + 0.6, 'stripe', rear='cap', front='cap')
    for x in (-10, 6):
        b.box([x, -M - 4, 0], [x + 4, -M, 80], 'foam', faces={'north': 'aluminium', 'south': 'aluminium'})
    for z in (10, 50):
        for side in (-1, 1):
            x = side * M
            b.box([x - 0.7 if side > 0 else x - 0.7 + 0.0, -8, z], [x + 0.7, 8, z + 14], 'hull2')
    m.write()


def tank_sphere():
    """Twin spherical tanks in an open frame: a slim spine, four longerons, two balls with girdle bands, struts."""
    m = model('tank_sphere')
    b = m.bone('root', pivot=(0, 0, 0))
    nav_light(b)
    ring(b, 0, 4, M)
    ring(b, 92, 96, M)
    oct_z(b, 4, 92, 10, 'steel_frame')
    for x in (-28, 24):
        for y in (-28, 24):
            b.box([x, y, 4], [x + 4, y + 4, 92], 'steel_dark')
    for zc, mat in ((27, 'hull'), (69, 'foil')):
        rings = [(zc - 23, zc - 17, 12), (zc - 17, zc - 11, 18), (zc - 11, zc - 5, 22), (zc - 5, zc + 5, 24),
                 (zc + 5, zc + 11, 22), (zc + 11, zc + 17, 18), (zc + 17, zc + 23, 12)]
        taper(b, rings, mat, cap='cap' if mat == 'hull' else 'foil_cap')
        oct_z(b, zc - 1.5, zc + 1.5, 25, 'aluminium', rear='cap_dark', front='cap_dark')
        for sx in (-1, 1):
            for sy in (-1, 1):
                b.box([sx * 17 - 1, sy * 17 - 1, zc - 1], [sx * 17 + 1, sy * 17 + 1, zc + 1], 'steel_dark')
                b.box([min(sx * 17, sx * 26) - 1, sy * 20 - 1, zc - 1], [max(sx * 17, sx * 26) + 1, sy * 20 + 1, zc + 1],
                      'steel_dark')
    m.write()


def tank_conformal():
    """A conformal tank: a flattened core with two saddle pods along its flanks and a dorsal fairing, wide and low."""
    m = model('tank_conformal')
    b = m.bone('root', pivot=(0, 0, 0))
    nav_light(b)
    ring(b, 0, 3, M)
    ring(b, 77, 80, M)
    oct_z(b, 3, 77, 34, 'hull')
    for side in (-1, 1):
        taper(b, [(5, 12, 16), (12, 68, 22), (68, 75, 16)], 'hull2', cx=side * 36, cy=-8, cap='cap2')
        b.box([side * 36 - 3, 13, 14], [side * 36 + 3, 15, 66], 'stripe')
    b.box([-12, 30, 3], [12, 40, 77], 'hull', faces={'north': 'cap', 'south': 'cap'})
    b.box([-14, 40, 30], [14, 42, 50], 'vents')
    m.write()


# ---------------------------------------------------------------------------------------------------------- engines
def mount(b, length=64):
    """The thrust structure every engine hangs from: the mating ring and a dark frame ring with actuators."""
    ring(b, length - 4, length, M)
    oct_z(b, length - 14, length - 4, 34, 'steel_dark', rear='cap_dark')
    for sx in (-1, 1):
        for sy in (-1, 1):
            b.box([sx * 22 - 2, sy * 22 - 2, length - 24], [sx * 22 + 2, sy * 22 + 2, length - 14], 'aluminium')


def nozzle(b, cx, cy, z_throat, rings, body=None):
    """A bell nozzle: ``rings`` [(length, apothem), ...] from the throat back toward z 0; the throat ring is hot,
    the open end shows the soot-dark inside with an ember core."""
    z = z_throat
    out = []
    for i, (ln, a) in enumerate(rings):
        out.append((z - ln, z, a))
        z -= ln
    out.reverse()
    for i, (z0, z1, a) in enumerate(out):
        last = i == len(out) - 1
        oct_z(b, z0, z1, a, 'bell_hot' if last else 'bell', cx, cy,
              rear='bell_core' if i == 0 else 'bell_inner', front=None)
    if body:
        zb0, zb1, ab = body
        oct_z(b, zb0, zb1, ab, 'graphite', cx, cy, rear='cap_dark', front='cap_dark')


def engine_single():
    """One big bell: a wide nozzle under a turbopump section, with two pumps and lagged lines on its flanks."""
    m = model('engine_single')
    b = m.bone('root', pivot=(0, 0, 0))
    mount(b, 64)
    nozzle(b, 0, 0, 36, [(4, 10), (6, 14), (6, 20), (6, 25), (6, 29), (6, 32), (4, 34)], body=(36, 50, 16))
    for side in (-1, 1):
        b.box([side * 20 - 5, -6, 38], [side * 20 + 5, 6, 48], 'foam', faces={'north': 'aluminium', 'south': 'aluminium'})
        b.box([side * 16 - 1.5, -1.5, 30], [side * 16 + 1.5, 1.5, 38], 'aluminium')
    m.write()


def engine_twin():
    """Two bells side by side on a gimbal block, behind a tiled heat shield."""
    m = model('engine_twin')
    b = m.bone('root', pivot=(0, 0, 0))
    mount(b, 64)
    b.box([-38, -38, 44], [38, 38, 50], 'tiles', faces={'south': 'cap_dark'})
    b.box([-8, -14, 28], [8, 14, 44], 'steel_dark', faces={'north': 'hazard'})
    for x in (-20, 20):
        nozzle(b, x, 0, 30, [(4, 7), (6, 10), (6, 13), (6, 16), (6, 18), (2, 19)], body=(30, 44, 9))
    m.write()


def engine_quad():
    """A cluster of four small bells round a tiled shield plate."""
    m = model('engine_quad')
    b = m.bone('root', pivot=(0, 0, 0))
    mount(b, 64)
    oct_z(b, 40, 46, 38, 'tiles', rear='tiles_cap', front='cap_dark')
    for x in (-18, 18):
        for y in (-18, 18):
            nozzle(b, x, y, 26, [(4, 6), (5, 8), (5, 10), (5, 12), (4, 13), (2, 14)], body=(26, 40, 7))
    m.write()


def engine_nuclear():
    """A nuclear thermal engine: a reactor drum ringed in red, a shadow shield, four radiator vanes along a lattice
    neck, and a long slender nozzle."""
    m = model('engine_nuclear')
    b = m.bone('root', pivot=(0, 0, 0))
    ring(b, 92, 96, M)
    oct_z(b, 70, 92, 30, 'reactor', rear='cap_dark')
    oct_z(b, 80, 82, 31, 'lens_red', rear='lens_red', front='lens_red')
    oct_z(b, 66, 70, 26, 'tiles', rear='tiles_cap', front='cap_dark')
    oct_z(b, 44, 66, 6, 'steel_frame')
    for x in (-10, 6):
        for y in (-10, 6):
            b.box([x, y, 44], [x + 4, y + 4, 66], 'steel_dark')
    for ang in (0, 90):
        if ang == 0:
            b.box([-44, -1, 46], [-10, 1, 86], 'radiator')
            b.box([10, -1, 46], [44, 1, 86], 'radiator')
        else:
            b.box([-1, 10, 46], [1, 44, 86], 'radiator')
            b.box([-1, -44, 46], [1, -10, 86], 'radiator')
    nozzle(b, 0, 0, 44, [(8, 8), (8, 10), (8, 13), (8, 16), (8, 19), (4, 21)])
    m.write()


def generate():
    nose_capsule()
    nose_canopy()
    nose_bridge()
    tank_cylinder()
    tank_sphere()
    tank_conformal()
    engine_single()
    engine_twin()
    engine_quad()
    engine_nuclear()
