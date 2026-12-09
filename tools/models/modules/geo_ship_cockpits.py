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


def _shade(c, base, step=10):
    """A flat colour with a faint grain (at most a couple of shades), so a wide panel does not read as one block."""
    for y in range(c.h):
        for x in range(c.w):
            k = round(_noise(x, y) * step / 5)
            c.cv[x, y] = tuple(max(0, min(255, v + k)) for v in base)


def _panels(c, base, seam=8):
    """Wall panels at one texel per pixel: a seam every ``seam`` texels, a rivet in from each panel's corners, a faint
    grain, a slightly lighter top edge on each panel."""
    for y in range(c.h):
        for x in range(c.w):
            px, py = x % seam, y % seam
            col = [v + round(_noise(x, y) * 2) for v in base]
            if px == 0 or py == 0:
                col = [v - 16 for v in base]
            elif py == 1:
                col = [v + 6 for v in col]
            elif (px in (1, seam - 2)) and (py in (2, seam - 2)) and seam >= 6:
                col = [v + 22 for v in base]
            c.cv[x, y] = tuple(max(0, min(255, v)) for v in col)


def cockpit_materials(m, line):
    """Interior materials. Military: dark grey with orange markings, amber and cyan lamps. Civil: white and light
    grey with blue markings."""
    military = line == 'military'
    wall = (58, 62, 68) if military else (206, 210, 214)
    console = (40, 43, 48) if military else (176, 182, 190)
    mark = (232, 128, 32) if military else (60, 120, 220)

    m.material('wall', lambda c: _panels(c, wall), smooth=120, f0=25)
    m.material('console', lambda c: _panels(c, console, 6), smooth=130, f0=25)
    m.material('glare', lambda c: _shade(c, tuple(max(0, v - 14) for v in console), 3), smooth=40, f0=20)
    m.material('trigger', lambda c: _shade(c, (196, 40, 36), 4), smooth=160, f0=25)
    m.material('gauge', _gauge, smooth=230, f0=30)
    m.material('floor', lambda c: _grate(c, (34, 36, 40) if military else (120, 126, 134)), smooth=90, f0=230)
    m.material('seat', lambda c: _seat(c, (46, 48, 52) if military else (70, 86, 110), mark), smooth=40, f0=12)
    m.material('marking', lambda c: _shade(c, mark, 4), smooth=150, f0=25)
    m.material('screen', _screen, smooth=240, f0=30)
    m.material('buttons', lambda c: _buttons(c, console, military), smooth=150, f0=25)
    m.material('lens_amber', mt.lens('amber'), smooth=220, f0=30)
    m.material('lens_cyan', mt.lens('cyan'), smooth=220, f0=30)
    m.material('lens_red', mt.lens('red'), smooth=220, f0=30)
    m.material('lens_blue', mt.lens('cyan'), smooth=220, f0=30)


def _grate(c, base):
    """A floor grating: small holes in a frame, two texels apart."""
    for y in range(c.h):
        for x in range(c.w):
            hole = x % 2 == 1 and y % 2 == 1
            c.cv[x, y] = tuple(max(0, v - 22) for v in base) if hole else tuple(max(0, min(255, v + round(_noise(x, y) * 2))) for v in base)


def _gauge(c):
    """A small round dial: dark face, a lit cyan arc and needle."""
    cx, cy = (c.w - 1) / 2, (c.h - 1) / 2
    r = min(c.w, c.h) / 2
    for y in range(c.h):
        for x in range(c.w):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            col = (10, 16, 20)
            if d > r - 0.6:
                col = (40, 44, 48)
            elif d > r - 1.6 and y <= cy:
                col = (70, 210, 236)
                c.glow[x, y] = col
            elif abs((x - cx) - (y - cy) * 0.6) < 0.5 and y <= cy:
                col = (255, 168, 36)
                c.glow[x, y] = col
            c.cv[x, y] = col


def _seat(c, base, mark):
    """Padded rows and a thin coloured piping along the edges."""
    for y in range(c.h):
        for x in range(c.w):
            edge = x == 0 or y == 0 or x == c.w - 1 or y == c.h - 1
            seam = y % 4 == 0
            col = mark if edge and c.w > 3 and c.h > 3 else tuple(max(0, v - 12) for v in base) if seam else base
            c.cv[x, y] = col


def _screen(c):
    """A dark screen glass with a faint lit grid (the live picture is drawn on top by the game)."""
    for y in range(c.h):
        for x in range(c.w):
            grid = x % 4 == 0 or y % 4 == 0
            col = (14, 30, 34) if grid else (8, 16, 20)
            c.cv[x, y] = col
            c.glow[x, y] = col


def _buttons(c, base, military):
    """A switch panel: rows of small keys, a few of them lit."""
    lit = [(255, 168, 36), (70, 210, 236)] if military else [(60, 160, 255), (120, 220, 130)]
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = base
            if x % 3 == 1 and y % 3 == 1:
                k = (x * 5 + y * 3) % 7
                if k < 2:
                    c.cv[x, y] = lit[k]
                    c.glow[x, y] = lit[k]
                else:
                    c.cv[x, y] = tuple(max(0, v - 20) for v in base)


def _write_spec(nose, seats, screens, glass=(), hud=None):
    """The seats, screens, window panes (quads of four corners) and the head-up display beside the model (blocks)."""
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
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def cockpit_fighter():
    """The fighter's single seat under its framed bubble canopy: a narrow tub, a sidestick with a red trigger and a
    throttle on the left, side consoles of switches (some under guards) and lamps, a dash of three screens framed by
    switch rows and two small dials, a head-up display's glass above them, a matte glare shield with an orange edge,
    the canopy's slim posts and rails, and the wedge nose dropping away ahead."""
    m = amodel('cockpit_nose_fighter')
    cockpit_materials(m, 'military')
    b = m.bone('root', pivot=(0, 0, 0))
    # the pilot's eyes under the canopy's crown, more than a block from the screens; the seat point right below
    eye = (0, 18, 16)
    seat = (eye[0], eye[1] - EYE_ABOVE_SEAT, eye[2])
    # the tub: floor grating, side walls up to the sill, the bulkhead behind the seat
    b.box([-12, -6, 6], [12, -5, 40], 'floor')
    for s in (-1, 1):
        x0, x1 = sorted((s * 12, s * 13))
        b.box([x0, -6, 6], [x1, 15, 40], 'wall', faces={'east' if s < 0 else 'west': 'hull'})
    b.box([-13, -6, 4], [13, 24, 6], 'wall', faces={'north': 'hull'})
    # the seat: cushion, back with an orange-piped headrest, harness straps
    b.box([-7, -5, 9], [7, 3, 22], 'seat')
    b.box([-7, 3, 8], [7, 25, 11], 'seat')
    b.box([-5, 25, 8.5], [5, 30, 11], 'seat')
    for x in (-4, 3):
        b.box([x, 3, 11], [x + 1, 24, 11.4], 'marking')
    # side consoles: switch rows on top, guarded switches, lamps; the throttle on the left (+x, facing the nose)
    for s in (-1, 1):
        x0, x1 = sorted((s * 8, s * 12))
        b.box([x0, -5, 12], [x1, 8, 30], 'console', faces={'up': 'buttons'})
        for i, z in enumerate((24, 26.5)):
            gx = s * 9.5
            b.box([gx - 0.5, 8, z], [gx + 0.5, 9.2, z + 1], 'steel_dark')
            b.box([gx - 0.6, 9.2, z - 0.1], [gx + 0.6, 9.6, z + 1.1], 'trigger')
        b.box([s * 11 - 0.4, 8, 14], [s * 11 + 0.4, 8.5, 14.8], 'lens_amber' if s > 0 else 'lens_cyan')
    b.box([9, 8, 16.5], [11, 9, 21.5], 'steel_dark')
    b.box([9.6, 9, 18.5], [10.4, 15, 19.5], 'steel_dark')
    b.box([9, 15, 17.8], [11, 17.5, 20.5], 'carbon', faces={'up': 'marking'})
    # the sidestick between the knees: boot, shaft, grip, a red trigger in front and a button on top
    b.box([-2, -5, 24], [2, -3, 28], 'console')
    b.box([-0.5, -3, 25.5], [0.5, 6, 26.5], 'steel_dark')
    b.box([-1.2, 6, 25], [1.2, 11, 27.5], 'carbon')
    b.box([-0.6, 8, 27.5], [0.6, 9.5, 28.1], 'trigger')
    b.box([-0.5, 11, 25.7], [0.5, 11.5, 26.7], 'trigger')
    # the dash: three framed screens, a row of switches under them, two dials, a matte glare shield with an orange edge
    b.box([-12, -6, 30], [12, 15.5, 40], 'console', faces={'north': 'console'})
    for x0, x1 in ((-10.4, -3.8), (-3.3, 3.3), (3.8, 10.4)):
        b.box([x0 - 0.3, 10.7, 29.7], [x1 + 0.3, 15.3, 30], 'steel_dark')
        b.box([x0, 11, 29.6], [x1, 15, 29.7], 'screen')
    b.box([-10.4, 7, 29.8], [10.4, 10, 30], 'buttons')
    for x in (-8, 8):
        b.box([x - 1.6, 2.5, 29.7], [x + 1.6, 5.7, 30], 'gauge')
    for x in (-3, 0, 3):
        b.box([x - 0.5, 4, 29.8], [x + 0.5, 5, 30], 'lens_amber' if x else 'lens_red')
    b.box([-12.5, 15.5, 31], [12.5, 16.5, 40], 'glare')
    b.box([-12.5, 15.5, 30.6], [12.5, 16.5, 31], 'marking')
    # the head-up display: a small glass on two thin legs above the middle screen (the picture is drawn by the game)
    for x in (-3.2, 2.7):
        b.box([x, 16.5, 33], [x + 0.5, 19.5, 33.5], 'steel_dark')
    # the canopy: sills, a windscreen of three panes between slim posts, top rails, a hoop behind the head
    for s in (-1, 1):
        x0, x1 = sorted((s * 11, s * 13))
        b.box([x0, 15, 6], [x1, 16.5, 38], 'steel_frame')
        # side post of the windscreen, leaning back
        px0, px1 = sorted((s * 11, s * 12))
        b.box([px0, 16.5, 37.5], [px1, 33.3, 38.5], 'steel_frame', rotation=[-36.5, 0, 0], pivot=[s * 11.5, 16.5, 38])
        # top rail, the hoop behind the head
        b.box([px0, 29, 7.5], [px1, 30, 28], 'steel_frame')
        b.box([px0, 16.5, 6], [px1, 29, 7.5], 'steel_frame')
    b.box([-0.5, 16.5, 37.5], [0.5, 33.3, 38.5], 'steel_frame', rotation=[-36.5, 0, 0], pivot=[0, 16.5, 38])
    b.box([-12, 29, 6], [12, 30, 7.5], 'steel_frame')
    b.box([-12, 29.5, 27], [12, 30.5, 28.2], 'steel_frame')
    # the hull round the tub (seen sideways out of the canopy) and the wedge nose ahead (seen through the windscreen)
    for s in (-1, 1):
        x0, x1 = sorted((s * 13, s * 32))
        b.box([x0, -14, 0], [x1, 14, 40], 'hull')
        c0, c1 = sorted((s * 32, s * 35))
        b.box([c0, -6, 2], [c1, 8, 30], 'armor')
        b.box([c0 - 0.2, 4, 4], [c1 + 0.2, 6, 28], 'stripe')
    b.box([-32, -14, 0], [32, -6, 6], 'hull')
    # the nose ahead drops in tiers below the windscreen, so the view forward is open
    b.box([-13, -14, 40], [13, 10, 52], 'hull')
    b.box([-11, -12, 52], [11, 7, 62], 'hull')
    b.box([-9, -10, 62], [9, 4, 70], 'hull')
    b.box([-6, -8, 70], [6, 1, 78], 'hull2')
    b.box([-3, -6, 78], [3, -1, 84], 'carbon')
    b.box([-1.5, 9.8, 42], [1.5, 10.2, 52], 'stripe')
    m.write()
    _write_spec('nose_fighter', [seat], [
        ('fuel', (7.1, 13, 29.6), 6.6, 4, 'north'),
        ('flight', (0, 13, 29.6), 6.6, 4, 'north'),
        ('status', (-7.1, 13, 29.6), 6.6, 4, 'north'),
    ], glass=[
        # windscreen (two panes either side of the middle post) and the side and top panes of the bubble
        [(12, 16.5, 38), (0, 16.5, 38), (0, 30, 28), (12, 30, 28)],
        [(0, 16.5, 38), (-12, 16.5, 38), (-12, 30, 28), (0, 30, 28)],
        [(12, 16.5, 7), (12, 16.5, 38), (12, 30, 28), (12, 29.5, 7)],
        [(-12, 16.5, 38), (-12, 16.5, 7), (-12, 29.5, 7), (-12, 30, 28)],
        [(12, 30, 28), (-12, 30, 28), (-12, 29.5, 7), (12, 29.5, 7)],
    ], hud=((0, 18, 33.2), 6, 3.4))


def generate():
    cockpit_fighter()
