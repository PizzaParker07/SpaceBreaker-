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


def _shade(c, base, step=10):
    """A flat colour with a faint pixel grain, so a wide panel does not read as one block."""
    for y in range(c.h):
        for x in range(c.w):
            k = ((x * 7 + y * 13) % 5 - 2) * step // 4
            c.cv[x, y] = tuple(max(0, min(255, v + k)) for v in base)


def cockpit_materials(m, line):
    """Interior materials. Military: dark grey with orange markings, amber and cyan lamps. Civil: white and light
    grey with blue markings."""
    military = line == 'military'
    wall = (58, 62, 68) if military else (206, 210, 214)
    console = (40, 43, 48) if military else (176, 182, 190)
    mark = (232, 128, 32) if military else (60, 120, 220)

    m.material('wall', lambda c: _shade(c, wall), smooth=120, f0=25)
    m.material('console', lambda c: _shade(c, console, 6), smooth=130, f0=25)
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
    for y in range(c.h):
        for x in range(c.w):
            hole = x % 4 == 3 or y % 4 == 3
            c.cv[x, y] = tuple(max(0, v - 18) for v in base) if hole else base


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


def _write_spec(nose, seats, screens, eye_note=''):
    """The seats (blocks) and screens beside the model."""
    path = os.path.join(ROOT, 'cockpit', f'{nose}.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = {
        'nose': nose,
        'seats': [[round(x / 16, 4), round(y / 16, 4), round(z / 16, 4)] for x, y, z in seats],
        'screens': [{'show': s[0], 'centre': [round(v / 16, 4) for v in s[1]], 'size': [round(s[2] / 16, 4), round(s[3] / 16, 4)],
                     'facing': s[4]} for s in screens],
    }
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def cockpit_fighter():
    """The fighter's single seat under its bubble canopy: a narrow tub, a sidestick and a throttle, side consoles of
    switches, a three-screen dash under a glare shield with an orange edge, the canopy bows and sills, and the wedge
    nose running out ahead of the windscreen."""
    m = amodel('cockpit_nose_fighter')
    cockpit_materials(m, 'military')
    b = m.bone('root', pivot=(0, 0, 0))
    # the pilot's eyes under the canopy's crown, a block from the screens; the seat point right below them
    eye = (0, 18, 16)
    seat = (eye[0], eye[1] - EYE_ABOVE_SEAT, eye[2])
    # the tub: floor, side walls up to the sill, the bulkhead behind the seat
    b.box([-12, -6, 6], [12, -5, 40], 'floor')
    for s in (-1, 1):
        x0, x1 = sorted((s * 12, s * 13))
        b.box([x0, -6, 6], [x1, 14, 40], 'wall', faces={'east' if s < 0 else 'west': 'hull'})
    b.box([-13, -6, 4], [13, 24, 6], 'wall', faces={'north': 'hull'})
    # the seat: cushion, back, headrest
    b.box([-7, -5, 9], [7, 4, 22], 'seat')
    b.box([-7, 4, 8], [7, 27, 11], 'seat')
    b.box([-5, 27, 9], [5, 31, 11], 'seat')
    # side consoles of switches, a throttle on the left and a stick between the knees
    for s in (-1, 1):
        x0, x1 = sorted((s * 8, s * 12))
        b.box([x0, -5, 12], [x1, 8, 30], 'console', faces={'up': 'buttons'})
    # (facing the nose, +x is the pilot's left)
    b.box([9.5, 8, 18], [10.5, 13, 19], 'steel_dark')
    b.box([9, 13, 17.5], [11, 15, 19.5], 'marking')
    b.box([-0.5, -5, 26], [0.5, 8, 27], 'steel_dark')
    b.box([-1, 8, 25.5], [1, 12, 27.5], 'carbon', faces={'up': 'lens_red'})
    # the dash: a block with three screens on its face, a glare shield with an orange edge behind them (it must not
    # hang over the screens, or it hides them from the seat), lamps on top
    b.box([-12, -6, 30], [12, 15.5, 40], 'console')
    # (kept inside the sills' line: from the seat the sills hide the dash's outer edges)
    for x0, x1 in ((-10.4, -3.8), (-3.3, 3.3), (3.8, 10.4)):
        b.box([x0, 11, 29.6], [x1, 15, 30], 'screen')
    b.box([-12.5, 15.5, 31], [12.5, 16.5, 40], 'armor', faces={'north': 'marking'})
    for x in (-9, -6, 6, 9):
        b.box([x - 0.4, 16.5, 35], [x + 0.4, 16.9, 35.8], 'lens_amber' if x > 0 else 'lens_cyan')
    # canopy: sills, a windscreen bow, a rear hoop and a spine bar; the panes are left open
    for s in (-1, 1):
        x0, x1 = sorted((s * 11, s * 13))
        b.box([x0, 14, 6], [x1, 16, 40], 'steel_frame')
        b.box([x0, 16, 38.5], [x1, 28, 40], 'steel_frame')
        b.box([x0, 16, 6], [x1, 30, 7.5], 'steel_frame')
    b.box([-13, 28, 38.5], [13, 30, 40], 'steel_frame')
    b.box([-13, 30, 6], [13, 32, 7.5], 'steel_frame')
    b.box([-0.6, 30, 7.5], [0.6, 31.2, 38.5], 'steel_frame')
    # the hull round the tub (seen sideways out of the canopy) and the wedge nose ahead (seen through the windscreen)
    for s in (-1, 1):
        x0, x1 = sorted((s * 13, s * 32))
        b.box([x0, -14, 0], [x1, 14, 40], 'hull', faces={'up': 'hull'})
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
    ])


def generate():
    cockpit_fighter()
