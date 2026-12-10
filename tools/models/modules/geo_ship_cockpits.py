"""First-person cockpits of the shipyard noses: what the crew sees from their seats.

    python3 tools/models/gen_assets.py

Each nose gets an interior model in the nose's own frame (``ship_cockpit_<nose>``, x and y round the craft's long axis,
z from the nose's rear ring forward). It is drawn in place of the nose for a crew member looking out in first person: a
tub with the seats, consoles, a dash with screens, the window frames, and the outside of the nose ahead of the
windows (so the view forward still shows the craft). The walls carry the hull paint mask, so a painted craft's
cockpit wears its paint.

Beside each model goes ``assets/spacebreaker/cockpit/<nose>.json``: the seats (where the crew sit, blocks, nose
frame; a seated crew member's eyes are 1.02 blocks above) and the screens (centre, size, which way they face, what they
show), read by the game on both sides.
"""
import json
import os

from sbgeo import materials as mt

from modules.geo_ship_modules import HULL2, amodel

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))),
                    'src', 'main', 'resources', 'assets', 'spacebreaker')
# a seated crew member's eyes above the seat point (the player's vehicle attachment 0.6 under a 1.62 eye height), px
EYE_ABOVE_SEAT = 1.02 * 16


def _noise(x, y):
    """A steady hash of a texel, -1..1."""
    h = (x * 374761393 + y * 668265263) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h >> 8) & 0xFF) / 127.5 - 1


def _clamp(col):
    return tuple(max(0, min(255, int(round(v)))) for v in col)


def _add(col, k):
    return [v + k for v in col]


# Light thrown on the interior by its own lamps and screens, baked into the paint (the game draws no light of its own
# inside the cockpit): (centre px, colour, reach px, strength). Set by each cockpit before its materials are painted.
SPILL = []


def _spill(c, x, y, col):
    """``col`` brightened by the lamps and screens near this texel."""
    if not SPILL:
        return col
    px, py, pz = c.point(x, y)
    out = list(col)
    for (sx, sy, sz), light, reach, strength in SPILL:
        d = ((px - sx) ** 2 + (py - sy) ** 2 + (pz - sz) ** 2) ** 0.5
        if d < reach:
            f = strength * (1 - d / reach) ** 2
            out = [o + l * f for o, l in zip(out, light)]
    return out


def _lit(painter):
    """A painter whose result catches the cockpit's lamp and screen light."""
    def paint(c):
        painter(c)
        for y in range(c.h):
            for x in range(c.w):
                c.cv[x, y] = _clamp(_spill(c, x, y, c.cv[x, y][:3]))
    return paint


def _screw(c, x, y, base):
    """A 2x2 screw head: a lit upper-left, a dark slot across, a shaded lower-right."""
    if 0 <= x < c.w - 1 and 0 <= y < c.h - 1:
        c.cv[x, y] = _clamp(_add(base, 34))
        c.cv[x + 1, y] = _clamp(_add(base, 12))
        c.cv[x, y + 1] = _clamp(_add(base, 4))
        c.cv[x + 1, y + 1] = _clamp(_add(base, -26))


def _plate(base, seam=8, screws=True, wear=True):
    """Matte painted panels: a seam every ``seam`` texels on wide faces, screw heads in from each face's corners and
    along long seams, the paint worn through to bare metal here and there along the face's edges, a faint grain."""
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                col = _add(base, round(_noise(x + c.w * 7, y) * 2))
                if c.w > seam * 2 and x % seam == 0 and 0 < x < c.w - 1:
                    col = _add(base, -14)
                elif c.h > seam * 2 and y % seam == 0 and 0 < y < c.h - 1:
                    col = _add(base, -14)
                edge = x in (0, c.w - 1) or y in (0, c.h - 1)
                if wear and edge and c.w > 2 and c.h > 2:
                    n = _noise(x * 3 + 11, y * 5 + c.w)
                    if n > 0.15:
                        col = [v * 0.55 + m * 0.45 for v, m in zip(base, (150, 154, 158))]    # bare metal through the paint
                    elif n > -0.4:
                        col = _add(base, 10)    # the lit edge
                c.cv[x, y] = _clamp(col)
        if screws and c.w >= 7 and c.h >= 7:
            for x in (1, c.w - 3):
                for y in (1, c.h - 3):
                    _screw(c, x, y, base)
            if c.w > seam * 2:
                for x in range(seam, c.w - 3, seam * 2):
                    _screw(c, x + 1, 1, base)
                    _screw(c, x + 1, c.h - 3, base)
    return paint


def _rubber(base):
    """Matte rubber: a fine dimpled grain, no paint wear."""
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                c.cv[x, y] = _clamp(_add(base, round(_noise(x * 2 + 5, y * 2 + 3) * 3)))
    return paint


def _brushed(base, step=6):
    """Bare brushed metal: streaks along the face's long side, a lit and a dark rim."""
    def paint(c):
        along_x = c.w >= c.h
        for y in range(c.h):
            for x in range(c.w):
                k = y if along_x else x
                n = c.h if along_x else c.w
                col = _add(base, round(_noise(k * 13 + 1, (x if along_x else y) // 5) * step))
                if n > 2 and k == 0:
                    col = _add(base, 26)
                elif n > 2 and k == n - 1:
                    col = _add(base, -30)
                c.cv[x, y] = _clamp(col)
    return paint


def _mat(base):
    """A ribbed rubber floor mat: ribs across the face every three texels, a lit top on each rib, a worn, lighter
    patch where the heels rest."""
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                k = y % 3
                col = _add(base, 8 if k == 0 else -10 if k == 2 else 0)
                col = _add(col, round(_noise(x * 3 + 1, y * 5) * 2))
                px, py, pz = c.point(x, y)
                if 18 < pz < 26 and abs(px) < 7:
                    col = _add(col, 6)
                c.cv[x, y] = _clamp(col)
    return paint


def _pad(base, piping=None, rows=3):
    """A padded cushion: quilted rows with dark stitching, the fabric's grain, a coloured piping on its rim."""
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                col = _add(base, round(_noise(x * 3, y * 7) * 3))
                if rows and c.h > 6 and y % rows == 0:
                    col = _add(base, -16)
                elif rows and c.h > 6 and y % rows == 1:
                    col = _add(base, 7)
                if piping and c.w > 4 and c.h > 4 and (x in (0, c.w - 1) or y in (0, c.h - 1)):
                    col = piping
                c.cv[x, y] = _clamp(col)
    return paint


def _strap(base):
    """Webbing: a weave along the strap, two rows of stitches."""
    def paint(c):
        along_x = c.w >= c.h
        for y in range(c.h):
            for x in range(c.w):
                a, k = (x, y) if along_x else (y, x)
                n = c.h if along_x else c.w
                col = _add(base, 6 if (a + k) % 2 else -4)
                if n > 3 and k in (1, n - 2) and a % 2 == 0:
                    col = _add(base, 22)
                c.cv[x, y] = _clamp(col)
    return paint


def _gauge(c):
    """A small round dial behind glass: dark face, a ring of ticks, a lit cyan arc and an amber needle."""
    cx, cy = (c.w - 1) / 2, (c.h - 1) / 2
    r = min(c.w, c.h) / 2
    for y in range(c.h):
        for x in range(c.w):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            col = (10, 15, 19)
            if d > r - 0.6:
                col = (34, 37, 41)
            elif d > r - 1.5 and y <= cy + 0.5:
                col = (66, 196, 222)
                c.glow[x, y] = col
            elif d > r - 1.5 and (x + y) % 2 == 0:
                col = (150, 160, 166)
            elif abs((x - cx) - (y - cy) * 0.6) < 0.5 and y <= cy:
                col = (250, 164, 40)
                c.glow[x, y] = col
            c.cv[x, y] = col


def _glass(c):
    """Dark screen glass, switched off: near black with a faint blue depth and a soft diagonal sheen (no light)."""
    for y in range(c.h):
        for x in range(c.w):
            t = (x / max(1, c.w - 1) + (1 - y / max(1, c.h - 1))) / 2
            sheen = max(0.0, 1 - abs(t - 0.72) * 6) * 10
            c.cv[x, y] = _clamp((7 + sheen, 11 + sheen, 15 + sheen * 1.2))


def _keys(base, lit_cols):
    """A keypad: rows of square caps with a lit top edge and a shade under them; a few caps lit (self-lit)."""
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                c.cv[x, y] = _clamp(_add(base, -10))
        for ky in range(0, c.h - 1, 3):
            for kx in range(0, c.w - 1, 3):
                k = (kx * 5 + ky * 3 + c.w) % 9
                cap = lit_cols[k % len(lit_cols)] if k < 2 else _add(base, 22)
                for dy in (0, 1):
                    for dx in (0, 1):
                        if kx + dx < c.w and ky + dy < c.h:
                            col = cap if dy == 0 else _add(cap, -24)
                            c.cv[kx + dx, ky + dy] = _clamp(col)
                            if k < 2:
                                c.glow[kx + dx, ky + dy] = _clamp(col)
    return paint


def _vents(base):
    """A grille: thin dark slots across the face."""
    def paint(c):
        for y in range(c.h):
            for x in range(c.w):
                c.cv[x, y] = _clamp(_add(base, -24) if y % 2 == 1 and 0 < x < c.w - 1 else base)
    return paint


def _ticks(base, mark):
    """A throttle quadrant's scale: a tick every two texels along the long side, a long one every eight."""
    def paint(c):
        along_x = c.w >= c.h
        for y in range(c.h):
            for x in range(c.w):
                a, k = (x, y) if along_x else (y, x)
                n = c.h if along_x else c.w
                col = base
                if a % 2 == 0 and (k < n // 2 or a % 8 == 0):
                    col = mark
                c.cv[x, y] = _clamp(col)
    return paint


def cockpit_materials(m, line):
    """Interior materials. Military: matte dark grey paint worn to metal at the edges, black rubber, bare brushed metal,
    orange markings, amber and cyan lamps. Civil: white and light grey with blue markings."""
    military = line == 'military'
    wall = (62, 66, 72) if military else (206, 210, 214)
    console = (52, 56, 62) if military else (176, 182, 190)
    mark = (232, 128, 32) if military else (60, 120, 220)
    metal = (128, 134, 140)
    lit = [(255, 168, 36), (70, 210, 236)] if military else [(60, 160, 255), (120, 220, 130)]

    m.material('wall', _lit(_plate(wall)), smooth=70, f0=25)
    m.material('console', _lit(_plate(console, 6)), smooth=60, f0=25)
    m.material('console_dark', _lit(_plate(tuple(v - 12 for v in console), 6, screws=False)), smooth=50, f0=25)
    m.material('bezel', _lit(_plate((30, 32, 36), 32, screws=False)), smooth=90, f0=25)
    m.material('glare', _lit(_rubber(tuple(max(0, v - 20) for v in console))), smooth=20, f0=15)
    m.material('rubber', _lit(_rubber((22, 23, 25))), smooth=30, f0=15)
    m.material('gasket', _rubber((26, 27, 30)), smooth=60, f0=15)
    m.material('metal', _lit(_brushed(metal)), smooth=170, f0=230)
    m.material('metal_dark', _lit(_brushed((78, 82, 88), 4)), smooth=140, f0=230)
    m.material('canopy_metal', _brushed((196, 202, 208)), smooth=190, f0=230)
    m.material('trigger', _lit(_rubber((190, 38, 34))), smooth=110, f0=25)
    m.material('gauge', _gauge, smooth=230, f0=30)
    m.material('floor', _lit(_mat((34, 36, 40) if military else (120, 126, 134))), smooth=40, f0=15)
    m.material('seat', _lit(_pad((46, 48, 52) if military else (70, 86, 110), None, 4)), smooth=30, f0=12)
    m.material('seat_pad', _lit(_pad((52, 54, 58) if military else (76, 92, 116), None, 3)), smooth=30, f0=12)
    m.material('headrest', _lit(_pad((52, 54, 58) if military else (76, 92, 116), mark, 3)), smooth=30, f0=12)
    m.material('strap', _lit(_strap((70, 72, 68) if military else (60, 70, 92))), smooth=25, f0=12)
    m.material('marking', _lit(_rubber(mark)), smooth=120, f0=25)
    m.material('screen', _glass, smooth=250, f0=40)
    m.material('keys', _lit(_keys(console, lit)), smooth=120, f0=25)
    m.material('vents', _lit(_vents(console)), smooth=60, f0=25)
    m.material('ticks', _ticks((26, 28, 31), (210, 214, 216)), smooth=80, f0=25)
    m.material('hazard', mt.hazard, smooth=120, f0=25)
    m.material('cable_a', _rubber((26, 27, 30)), smooth=70, f0=15)
    m.material('cable_b', _rubber((74, 34, 30)), smooth=70, f0=15)
    m.material('cable_c', _rubber((60, 66, 74)), smooth=70, f0=15)
    m.material('lens_amber', mt.lens('amber'), smooth=220, f0=30)
    m.material('lens_cyan', mt.lens('cyan'), smooth=220, f0=30)
    m.material('lens_red', mt.lens('red'), smooth=220, f0=30)
    m.material('lens_blue', mt.lens('cyan'), smooth=220, f0=30)


def bev(b, fr, to, mat, c=0.4, faces=None, skip=(), sides='xyz'):
    """A box with its edges stepped back by ``c`` all round (three boxes, each shrunk across two axes): its edges catch
    light and shade like a bevelled edge. ``sides``: the axes whose faces are kept full size."""
    (x0, y0, z0), (x1, y1, z1) = fr, to
    if 'x' in sides:
        b.box([x0, y0 + c, z0 + c], [x1, y1 - c, z1 - c], mat, faces=faces, skip=tuple(skip) + ('up', 'down', 'north', 'south'))
    if 'y' in sides:
        b.box([x0 + c, y0, z0 + c], [x1 - c, y1, z1 - c], mat, faces=faces, skip=tuple(skip) + ('east', 'west', 'north', 'south'))
    if 'z' in sides:
        b.box([x0 + c, y0 + c, z0], [x1 - c, y1 - c, z1], mat, faces=faces, skip=tuple(skip) + ('east', 'west', 'up', 'down'))


def bezel(b, x0, x1, y0, y1, z_glass, z_front, rim=1.0, keys_below=0, keys_side=0):
    """A screen housing proud of the panel: a bevelled frame round an opening, the dark glass set back inside it, a
    thin dark rim round the glass, and soft keys along its bottom and sides."""
    back = z_front + 1.0
    for fx0, fx1, fy0, fy1 in ((x0 - rim, x0, y0 - rim, y1 + rim), (x1, x1 + rim, y0 - rim, y1 + rim),
                               (x0, x1, y0 - rim, y0), (x0, x1, y1, y1 + rim)):
        bev(b, [fx0, fy0, z_front], [fx1, fy1, back], 'bezel', c=0.25)
    b.box([x0, y0, z_glass], [x1, y1, back], 'screen', skip=('east', 'west', 'up', 'down', 'south'))
    # the rim: a hair inside the opening, from the frame's face back to the glass
    for rx0, rx1, ry0, ry1 in ((x0, x0 + 0.2, y0, y1), (x1 - 0.2, x1, y0, y1), (x0, x1, y0, y0 + 0.2), (x0, x1, y1 - 0.2, y1)):
        b.box([rx0, ry0, z_front + 0.15], [rx1, ry1, z_glass], 'gasket', skip=('north', 'south'))
    if keys_below:
        step = (x1 - x0) / keys_below
        for i in range(keys_below):
            kx = x0 + step * (i + 0.5)
            b.box([kx - 0.35, y0 - rim + 0.25, z_front - 0.3], [kx + 0.35, y0 - 0.25, z_front], 'metal_dark')
    if keys_side:
        step = (y1 - y0) / keys_side
        for i in range(keys_side):
            ky = y0 + step * (i + 0.5)
            for kx in (x0 - rim / 2, x1 + rim / 2):
                b.box([kx - 0.25, ky - 0.3, z_front - 0.3], [kx + 0.25, ky + 0.3, z_front], 'metal_dark')


def guarded_switch(b, x, y, z, up=0.5):
    """A toggle switch under a hinged guard: a metal base, a short lever, the guard's two cheeks and a striped bar."""
    b.box([x - 0.4, y, z - 0.4], [x + 0.4, y + 0.2, z + 0.4], 'metal_dark')
    b.box([x - 0.1, y + 0.2, z - 0.1], [x + 0.1, y + 0.2 + up, z + 0.1], 'metal')
    b.box([x - 0.18, y + 0.2 + up, z - 0.18], [x + 0.18, y + 0.4 + up, z + 0.18], 'metal')
    for s in (-1, 1):
        b.box([x + s * 0.5 - 0.08, y, z - 0.45], [x + s * 0.5 + 0.08, y + up + 0.55, z + 0.45], 'metal_dark')
    b.box([x - 0.58, y + up + 0.55, z - 0.45], [x + 0.58, y + up + 0.7, z + 0.45], 'metal_dark', faces={'up': 'hazard'})


def toggle(b, x, y, z, up=0.8):
    """A bare toggle switch on a round base."""
    b.box([x - 0.35, y, z - 0.35], [x + 0.35, y + 0.2, z + 0.35], 'metal_dark')
    b.box([x - 0.12, y + 0.2, z - 0.12], [x + 0.12, y + 0.2 + up, z + 0.12], 'metal')


def cable_run(b, x0, x1, y0, z0, z1, cols=('cable_a', 'cable_b', 'cable_c', 'cable_a'), r=0.5, clamps=6):
    """A bundle of cables along z, laid side by side up from (x0..x1, y0), held by metal clamps every ``clamps`` px."""
    for i, col in enumerate(cols):
        y = y0 + i * r
        b.box([x0, y, z0], [x1, y + r * 0.9, z1], col)
    z = z0 + clamps / 2
    while z < z1:
        b.box([x0 - 0.1, y0 - 0.15, z], [x1 + 0.1, y0 + len(cols) * r + 0.1, z + 0.6], 'metal')
        z += clamps


def _write_spec(nose, seats, screens, glass=(), hud=None, warning=None, throttle=None):
    """The seats, screens, window panes (quads of four corners), the head-up display's glass, the warning panel and the
    throttle's travel beside the model (blocks)."""
    path = os.path.join(ROOT, 'cockpit', f'{nose}.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = {
        'nose': nose,
        'seats': [[round(x / 16, 4), round(y / 16, 4), round(z / 16, 4)] for x, y, z in seats],
        'screens': [{'show': s[0], 'centre': [round(v / 16, 4) for v in s[1]], 'size': [round(s[2] / 16, 4), round(s[3] / 16, 4)],
                     'facing': s[4]} for s in screens],
        'glass': [[[round(v / 16, 4) for v in corner] for corner in pane] for pane in glass],
    }
    if hud:
        data['hud'] = {'centre': [round(v / 16, 4) for v in hud[0]], 'size': [round(hud[1] / 16, 4), round(hud[2] / 16, 4)]}
    if warning:
        data['warning'] = {'centre': [round(v / 16, 4) for v in warning[0]], 'size': [round(warning[1] / 16, 4), round(warning[2] / 16, 4)]}
    if throttle:
        data['throttle'] = {'idle': [round(v / 16, 4) for v in throttle[0]], 'full': [round(v / 16, 4) for v in throttle[1]]}
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


# the fighter's instrument layout (px, nose frame): three screens side by side, the warning panel under the middle one,
# the head-up display's glass above the glare shield
FIGHTER_SCREENS = (('fuel', 7.1), ('flight', 0.0), ('status', -7.1))
FIGHTER_SCREEN_W, FIGHTER_SCREEN_Y0, FIGHTER_SCREEN_Y1, FIGHTER_GLASS_Z = 6.5, 10.8, 15.0, 29.5
FIGHTER_WARNING = ((0, 8.3, 29.6), 6.5, 1.8)
FIGHTER_HUD = ((0, 18.6, 33.2), 6.0, 3.4)
# the throttle grip's travel on the left console: idle (pulled back) to full (pushed forward)
FIGHTER_THROTTLE = ((10, 8.3, 19.5), (10, 8.3, 27.5))


def cockpit_fighter():
    """The fighter's single seat under its framed bubble canopy. A narrow tub; an ejection seat with a quilted cushion,
    headrest, harness and a striped firing handle; side consoles with raised sub-panels, keypads, guarded switches,
    cable runs along the sills; a sculpted sidestick and (drawn by itself, sliding with the throttle) a throttle on a
    quadrant rail; a dash of three screen housings with soft keys, a warning panel, two dials, a stepped knee panel; a
    rubber-lipped glare shield carrying the head-up display's frame; the canopy's bevelled posts with gaskets; red and
    amber night lights under the canopy arch; the wedge nose dropping away ahead."""
    m = amodel('cockpit_nose_fighter')
    eye = (0, 18, 16)
    sx0 = [x - FIGHTER_SCREEN_W / 2 for _, x in FIGHTER_SCREENS]
    ys = (FIGHTER_SCREEN_Y0 + FIGHTER_SCREEN_Y1) / 2
    SPILL[:] = [((x, ys, FIGHTER_GLASS_Z - 1), (40, 120, 150), 7, 0.55) for _, x in FIGHTER_SCREENS] + [
        ((s * 8, 4.1, 29.5), (200, 120, 30), 3, 0.4) for s in (-1, 1)] + [
        ((0, 28.5, 26.5), (200, 40, 26), 20, 0.6),       # the red night lights under the canopy arch
        ((0, 28, 9), (200, 40, 26), 12, 0.35),            # and behind the head
        ((10.5, 9.5, 27.5), (200, 130, 30), 4, 0.3),      # amber lamps on the consoles
        ((-10.5, 9.5, 27.5), (40, 150, 170), 4, 0.3),
    ]
    cockpit_materials(m, 'military')
    b = m.bone('root', pivot=(0, 0, 0))
    seat = (eye[0], eye[1] - EYE_ABOVE_SEAT, eye[2])

    # -- the tub: floor grating, side walls up to the sills (cables along them), the bulkhead behind the seat
    b.box([-12, -6, 6], [12, -5, 40], 'floor')
    for s in (-1, 1):
        x0, x1 = sorted((s * 12, s * 13))
        b.box([x0, -6, 6], [x1, 15, 40], 'wall', faces={'east' if s < 0 else 'west': 'hull'})
        cx0, cx1 = sorted((s * 11.4, s * 12))
        cable_run(b, cx0, cx1, 11.2, 6.5, 30)
        # the sill's inner edge: a bevelled rail
        rx0, rx1 = sorted((s * 10.8, s * 12.2))
        bev(b, [rx0, 14.2, 6], [rx1, 15.4, 38], 'metal_dark', c=0.3)
    b.box([-13, -6, 4], [13, 24, 6], 'wall', faces={'north': 'hull'})
    bev(b, [-8, 12, 5.4], [8, 20, 6.2], 'console', c=0.3)            # a panel on the bulkhead
    b.box([-6, 13, 5.2], [6, 19, 5.4], 'vents')

    # -- the ejection seat: frame rails, a quilted pan and back with side bolsters, a headrest with orange piping, the
    # harness and its fittings, a striped firing handle between the knees
    for s in (-1, 1):
        fx0, fx1 = sorted((s * 6.6, s * 7.6))
        bev(b, [fx0, -5, 8], [fx1, 27, 10], 'metal_dark', c=0.3)      # the back's side rails
        bev(b, [fx0, -5, 10], [fx1, -2, 22], 'metal_dark', c=0.3)     # the pan's side rails
        bx0, bx1 = sorted((s * 5, s * 6.8))
        bev(b, [bx0, -2.5, 10], [bx1, 2.6, 21.5], 'seat', c=0.5)      # pan bolsters
        bev(b, [bx0, 1, 9.6], [bx1, 22, 12.2], 'seat', c=0.5)         # back bolsters
    b.box([-7, -5, 9.5], [7, -2.5, 22], 'metal_dark')
    bev(b, [-5, -2.5, 10.5], [5, 1.6, 21.6], 'seat_pad', c=0.5)
    bev(b, [-5, 1, 9.4], [5, 22.5, 11.6], 'seat_pad', c=0.5)
    bev(b, [-4.6, 23.5, 8.6], [4.6, 29.5, 11.6], 'headrest', c=0.6)  # headrest
    b.box([-5, 22.5, 8.2], [5, 23.5, 10.5], 'metal_dark')
    for s in (-1, 1):
        # shoulder straps lying on the back cushion, their fittings at the top; lap straps to the buckle
        hx0, hx1 = sorted((s * 1.6, s * 3))
        b.box([hx0, 3, 11.6], [hx1, 22, 11.9], 'strap')
        b.box([hx0 - 0.1, 21, 11.4], [hx1 + 0.1, 23.2, 12.2], 'metal')
        lx0, lx1 = sorted((s * 1.2, s * 5.2))
        b.box([lx0, 1.6, 14.6], [lx1, 1.9, 16], 'strap')
        b.box([s * 5.2 - 0.6, 0.8, 14.4], [s * 5.2 + 0.6, 2.1, 16.2], 'metal')
    b.box([-1.3, 1.6, 14.1], [1.3, 2.3, 16.5], 'metal')                # the quick-release buckle
    b.box([-0.6, 2.3, 14.8], [0.6, 2.5, 15.8], 'metal_dark')
    b.box([-1.8, -2, 21.6], [-1.2, 1.4, 22.2], 'hazard')               # the firing handle's loop
    b.box([1.2, -2, 21.6], [1.8, 1.4, 22.2], 'hazard')
    b.box([-1.8, 1.4, 21.6], [1.8, 2, 22.2], 'hazard')

    # -- side consoles: a bevelled body, raised sub-panels with keypads and switches, lamps; on the left (+x) the
    # throttle quadrant (the grip itself is a model of its own, slid along by the game)
    for s in (-1, 1):
        x0, x1 = sorted((s * 8, s * 12))
        bev(b, [x0, -5, 12], [x1, 8, 30.4], 'console', c=0.4)
        b.box([x0 + 0.2, -5, 30.4], [x1 - 0.2, 7, 31], 'console_dark')
        b.box([s * 8.1 - 0.05, -2, 13], [s * 8.1 + 0.05, 6, 29], 'vents', skip=('up', 'down'))
    # right console (-x): three raised sub-panels
    for z0, z1, top in ((12.8, 17.6, 'keys'), (18.2, 23.4, 'console'), (24, 29.6, 'keys')):
        bev(b, [-11.6, 8, z0], [-8.4, 8.5, z1], 'console', faces={'up': top}, c=0.2)
    for z in (19.2, 21.6):
        guarded_switch(b, -10.6, 8.5, z)
    toggle(b, -9.2, 8.5, 19.2)
    toggle(b, -9.2, 8.5, 21.6)
    for z, lens in ((13.4, 'lens_cyan'), (14.4, 'lens_amber')):
        b.box([-8.4, 8.5, z - 0.35], [-8.0, 9, z + 0.35], lens)
    # left console (+x): the throttle quadrant (two rails each side of a slot, a scale), and a sub-panel of switches
    b.box([8.6, 8, 17.4], [11.4, 8.25, 29.6], 'console_dark')
    for rx in (9.4, 10.6):
        bev(b, [rx - 0.35, 8.25, 17.4], [rx + 0.35, 8.75, 29.6], 'metal', c=0.12)
    b.box([9.75, 8.25, 17.4], [10.25, 8.3, 29.6], 'gasket')
    b.box([11.0, 8.25, 18], [11.5, 8.35, 29], 'ticks')
    b.box([8.6, 8.25, 27.4], [9.05, 8.6, 27.7], 'marking')              # the full-throttle detent
    bev(b, [8.4, 8, 12.6], [11.6, 8.5, 16.8], 'console', faces={'up': 'keys'}, c=0.2)
    guarded_switch(b, 10.4, 8.5, 14.6)

    # -- the sidestick between the knees: a pleated rubber boot, the shaft, a sculpted grip leaning forward with
    # finger grooves and a palm swell, a red trigger, a pinky lever, a hat switch and a thumb button on top
    for i, (w, y0) in enumerate(((2.2, -5), (1.8, -4.4), (2.1, -3.8), (1.6, -3.2), (1.9, -2.6), (1.3, -2.0))):
        b.box([-w, y0, 26 - w], [w, y0 + 0.6, 26 + w], 'rubber')
    b.box([-0.45, -1.4, 25.6], [0.45, 4.5, 26.5], 'metal')
    bev(b, [-1.0, 4.5, 25.0], [1.0, 6.2, 27.2], 'rubber', c=0.3)           # the grip's base flare
    bev(b, [-1.15, 6.2, 25.1], [1.15, 9.6, 27.6], 'rubber', c=0.35)        # the hand
    bev(b, [-1.0, 6.6, 24.6], [1.0, 9.2, 25.3], 'rubber', c=0.3)           # the palm swell (toward the pilot)
    for gy in (6.9, 7.8, 8.7):
        b.box([-0.9, gy, 27.6], [0.9, gy + 0.3, 27.75], 'gasket')          # finger grooves
    bev(b, [-1.05, 9.6, 25.4], [1.05, 11.1, 28.0], 'rubber', c=0.35)       # the head, leaning forward
    b.box([-0.55, 7.8, 27.75], [0.55, 9.3, 28.3], 'trigger')
    b.box([-0.45, 8.4, 28.3], [0.45, 9.1, 28.55], 'trigger')
    b.box([-0.4, 6.4, 27.6], [0.4, 6.9, 28.0], 'metal_dark')                # pinky lever
    b.box([-0.35, 11.1, 26.7], [0.35, 11.5, 27.4], 'metal')                # the hat switch and its nubs
    for dx, dz in ((0.5, 0), (-0.5, 0), (0, 0.5), (0, -0.5)):
        b.box([dx - 0.12, 11.1, 27.05 + dz - 0.12], [dx + 0.12, 11.3, 27.05 + dz + 0.12], 'metal_dark')
    b.box([0.5, 10.4, 25.9], [1.2, 11.2, 26.7], 'trigger')                 # thumb button

    # -- the dash: the instrument panel at z30, a knee panel stepped back below it, screen housings with soft keys,
    # the warning panel, two dials in ringed bezels, key rows, lamps
    bev(b, [-12, 6.8, 30], [12, 15.8, 40], 'console', c=0.4, faces={'north': 'console'})
    bev(b, [-12, -6, 31.6], [12, 6.8, 40], 'console_dark', c=0.4)
    b.box([-12, 6.2, 30.4], [12, 6.8, 31.6], 'metal_dark')                  # the step's edge
    cable_run(b, -11.6, -10.9, -5, 31.0, 31.6, cols=('cable_b', 'cable_a'), r=0.45, clamps=99)
    for s in (-1, 1):
        kx0, kx1 = sorted((s * 3.5, s * 11))
        b.box([kx0, -4.5, 31.4], [kx1, 4.5, 31.6], 'vents')                 # knee panel grilles
    for x0 in sx0:
        bezel(b, x0, x0 + FIGHTER_SCREEN_W, FIGHTER_SCREEN_Y0, FIGHTER_SCREEN_Y1, FIGHTER_GLASS_Z, 29.1, rim=0.5,
              keys_below=5)
    (wx, wy, wz), ww, wh = FIGHTER_WARNING
    bezel(b, wx - ww / 2, wx + ww / 2, wy - wh / 2, wy + wh / 2, wz, 29.3, rim=0.4)
    for s in (-1, 1):
        kx0, kx1 = sorted((s * 3.6, s * 10.6))
        bev(b, [kx0, 7.3, 29.6], [kx1, 9.3, 30], 'console', faces={'north': 'keys'}, c=0.15)
        # a dial in a ringed bezel, and a lamp beside it
        gx = s * 8
        b.box([gx - 1.6, 2.5, 29.7], [gx + 1.6, 5.7, 30.2], 'gauge')
        for fx0, fx1, fy0, fy1 in ((gx - 2, gx - 1.6, 2.1, 6.1), (gx + 1.6, gx + 2, 2.1, 6.1), (gx - 1.6, gx + 1.6, 2.1, 2.5),
                                   (gx - 1.6, gx + 1.6, 5.7, 6.1)):
            b.box([fx0, fy0, 29.4], [fx1, fy1, 30.2], 'metal')
        b.box([s * 4.6 - 0.45, 4.6, 29.8], [s * 4.6 + 0.45, 5.5, 30.2], 'lens_amber' if s > 0 else 'lens_cyan')
    for x in (-1.6, 0, 1.6):
        b.box([x - 0.45, 3.4, 29.8], [x + 0.45, 4.3, 30.2], 'lens_red' if x == 0 else 'metal_dark')
        b.box([x - 0.2, 4.3, 29.7], [x + 0.2, 5.4, 29.9], 'metal')

    # -- the glare shield: a matte hood over the dash with a raised rubber lip and an orange line, its corners
    # bevelled; on top, the head-up display's projector and its glass's frame
    bev(b, [-12.6, 15.8, 30.6], [12.6, 16.8, 40], 'glare', c=0.35)
    bev(b, [-12.6, 15.5, 29.9], [12.6, 17.0, 30.7], 'rubber', c=0.3)
    b.box([-12.2, 17.0, 30.0], [12.2, 17.06, 30.35], 'marking')
    (hx, hy, hz), hw, hh = FIGHTER_HUD
    bev(b, [-2.8, 16.8, hz + 0.4], [2.8, 17.6, hz + 3.6], 'metal_dark', c=0.25)
    b.box([-2.2, 17.6, hz + 0.8], [2.2, 17.7, hz + 3.0], 'vents')
    for s in (-1, 1):
        fx0, fx1 = sorted((s * (hw / 2), s * (hw / 2 + 0.45)))
        bev(b, [fx0, 16.8, hz - 0.25], [fx1, hy + hh / 2 + 0.3, hz + 0.25], 'metal_dark', c=0.12)
    b.box([-hw / 2 - 0.45, hy + hh / 2, hz - 0.25], [hw / 2 + 0.45, hy + hh / 2 + 0.3, hz + 0.25], 'metal_dark')

    # -- the canopy: sills, a windscreen of two panes either side of a centre post, side posts leaning back (each a
    # bevelled metal profile with rubber gaskets where the glass meets it), top rails, the arches
    def post(cx, gaskets):
        kw = dict(rotation=[-36.5, 0, 0], pivot=[cx, 16.5, 38])
        b.box([cx - 0.9, 16.5, 37.3], [cx + 0.9, 33.3, 37.6], 'canopy_metal', **kw)    # the inner flange
        b.box([cx - 0.5, 16.5, 37.6], [cx + 0.5, 33.3, 38.6], 'canopy_metal', **kw)    # the core
        b.box([cx - 0.3, 16.5, 38.6], [cx + 0.3, 33.3, 38.9], 'canopy_metal', **kw)    # the outer cap
        for g in gaskets:
            gx0, gx1 = sorted((cx + g * 0.5, cx + g * 0.85))
            b.box([gx0, 16.6, 37.6], [gx1, 33.2, 38.0], 'gasket', **kw)
    for s in (-1, 1):
        x0, x1 = sorted((s * 11, s * 13))
        bev(b, [x0, 15, 6], [x1, 16.5, 38.4], 'canopy_metal', c=0.3)
        b.box([min(s * 10.8, s * 11), 16.5, 6.5], [max(s * 10.8, s * 11), 16.8, 38], 'gasket')
        post(s * 11.5, (-s,))
        px0, px1 = sorted((s * 11, s * 12))
        bev(b, [px0, 29, 7.5], [px1, 30.2, 28], 'canopy_metal', c=0.25)               # top rail
        bev(b, [px0, 16.5, 6], [px1, 29.2, 7.6], 'canopy_metal', c=0.25)              # the rear hoop's legs
    post(0, (-1, 1))
    bev(b, [-12, 29, 6], [12, 30.2, 7.6], 'canopy_metal', c=0.25)
    bev(b, [-12, 29.4, 27], [12, 30.6, 28.4], 'canopy_metal', c=0.3)                # the front arch

    # -- night lighting: a slim panel under the front arch with two red floods and an amber one, and a pair of red
    # floods on the rear hoop over the headrest
    bev(b, [-5, 28.6, 26.4], [5, 29.4, 28.2], 'metal_dark', c=0.2)
    for x, lens in ((-3.2, 'lens_red'), (0, 'lens_amber'), (3.2, 'lens_red')):
        b.box([x - 0.7, 28.4, 26.9], [x + 0.7, 28.6, 27.7], lens)
    for s in (-1, 1):
        b.box([s * 4 - 1, 28.4, 6.4], [s * 4 + 1, 29, 7.8], 'metal_dark', faces={'down': 'lens_red'})

    # -- the hull round the tub (seen sideways out of the canopy) and the wedge nose ahead (seen through the windscreen)
    for s in (-1, 1):
        x0, x1 = sorted((s * 13, s * 32))
        b.box([x0, -14, 0], [x1, 14, 40], 'hull')
        c0, c1 = sorted((s * 32, s * 35))
        b.box([c0, -6, 2], [c1, 8, 30], 'armor')
        b.box([c0 - 0.2, 4, 4], [c1 + 0.2, 6, 28], 'stripe')
    b.box([-32, -14, 0], [32, -6, 6], 'hull')
    b.box([-13, -14, 40], [13, 10, 52], 'hull')
    b.box([-11, -12, 52], [11, 7, 62], 'hull')
    b.box([-9, -10, 62], [9, 4, 70], 'hull')
    b.box([-6, -8, 70], [6, 1, 78], 'hull2')
    b.box([-3, -6, 78], [3, -1, 84], 'carbon')
    b.box([-1.5, 9.8, 42], [1.5, 10.2, 52], 'stripe')
    m.write()
    SPILL[:] = []

    fighter_throttle()
    _write_spec('nose_fighter', [seat], [
        (show, (x, ys, FIGHTER_GLASS_Z), FIGHTER_SCREEN_W, FIGHTER_SCREEN_Y1 - FIGHTER_SCREEN_Y0, 'north')
        for show, x in FIGHTER_SCREENS
    ], glass=[
        # the windscreen's two panes and the side and top panes of the bubble
        # (the panes meet behind the posts, so no strip of bare sky shows beside them)
        [(11.5, 16.6, 38), (0, 16.6, 38), (0, 30, 28), (11.5, 30, 28)],
        [(0, 16.6, 38), (-11.5, 16.6, 38), (-11.5, 30, 28), (0, 30, 28)],
        [(11.5, 16.6, 7), (11.5, 16.6, 38), (11.5, 30, 28), (11.5, 29.8, 7)],
        [(-11.5, 16.6, 38), (-11.5, 16.6, 7), (-11.5, 29.8, 7), (-11.5, 30, 28)],
        [(11.5, 30, 28), (-11.5, 30, 28), (-11.5, 29.8, 7), (11.5, 29.8, 7)],
    ], hud=FIGHTER_HUD, warning=FIGHTER_WARNING, throttle=FIGHTER_THROTTLE)


def fighter_throttle():
    """The fighter's throttle grip, a model of its own drawn on the quadrant rail and slid along it with the throttle:
    origin on the rail's slot. A carriage in the slot, a short arm, a grip with finger ridges on its outboard face,
    a thumb button, a switch and a slider on its inboard face."""
    m = amodel('cockpit_nose_fighter_throttle')
    cockpit_materials(m, 'military')
    b = m.bone('root', pivot=(0, 0, 0))
    b.box([-0.25, -0.3, -1.1], [0.25, 0.4, 1.1], 'metal_dark')                # in the slot
    bev(b, [-0.9, 0.4, -1.3], [0.9, 0.9, 1.3], 'metal', c=0.15)                # the carriage over the rails
    b.box([-0.35, 0.9, -0.5], [0.35, 3.4, 0.5], 'metal')                        # the arm
    bev(b, [-1.1, 3.4, -1.5], [1.1, 6.6, 1.2], 'rubber', c=0.35)              # the grip
    bev(b, [-1.0, 6.6, -1.6], [1.0, 7.4, 1.6], 'rubber', c=0.3)               # its head, a palm rest leaning back
    for gy in (4.0, 4.9, 5.8):
        b.box([1.1, gy, -1.2], [1.25, gy + 0.35, 0.9], 'gasket')                 # finger ridges (outboard)
    b.box([-1.3, 6.0, -0.3], [-1.1, 6.8, 0.5], 'trigger')                       # thumb button (inboard)
    b.box([-1.25, 4.6, -0.9], [-1.1, 5.4, 0.6], 'metal_dark')                   # a slider's slot and knob
    b.box([-1.45, 4.8, -0.4], [-1.25, 5.2, 0.0], 'metal')
    b.box([-0.3, 7.4, -0.6], [0.3, 7.7, 0.2], 'lens_amber')                     # a lit switch on the head
    m.write()


def generate():
    cockpit_fighter()
