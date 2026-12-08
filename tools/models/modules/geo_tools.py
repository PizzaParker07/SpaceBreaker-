"""The suit's hand tools as GeckoLib item models built by sbgeo (docs/STYLE.md section 0), in the suit's materials.

Block-model frame (16 px a block, front = north = -z, viewer's left = +x), as the vanilla item models they replace,
so the hand and GUI transforms in modules/suit.py stay the same.

Electric Drill, nose towards -z. Bones the Java side drives (client/suit/ToolGeoRenderer):
  bit / crown        the long fluted bit, or the titanium wide-bore crown with its pilot bit (wide_bore); both turn
                     about the drill axis while the holder is drilling
  trigger            pulled in while drilling
  led                amber status lamp, lit while the battery holds a charge
Environment Sensor, screen towards +z (the holder). Bones: sweep (a cyan line the Java side runs up the screen),
tip (the antenna's red lamp, blinking).
"""
from sbgeo import Model
from modules import geo_suit as S

W, D, CYAN, AMBER = S.W, S.D, S.CYAN, S.AMBER
ORANGE = [(170, 84, 30), (226, 126, 50), (244, 160, 84)]
RED = (236, 60, 48)


def housing(c):
    """Motor housing: white shell with a cyan band round it a third of the way back."""
    S.shell()(c)
    if c.face in ('east', 'west', 'up', 'down'):
        band = range(c.px(2.6), c.px(3.4))
        along_z = c.face in ('east', 'west')
        for y in range(c.h):
            for x in range(c.w):
                k = x if along_z else y
                if k in band:
                    c.cv[x, y] = CYAN


def grip(c):
    """Ribbed rubber grip: orange with dark ribs every half model px."""
    step = max(2, c.px(0.5))
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = ORANGE[0] if y % step == 0 else ORANGE[1]
    for x in range(c.w):
        c.cv[x, 0] = ORANGE[2]


def battery(c):
    """Battery pack: graphite with a row of cyan charge cells along the sides."""
    S.graphite(c)
    if c.face in ('east', 'west') and c.h >= 4:
        y = c.h // 2
        for x in range(1, c.w - 1, 2):
            c.cv[x, y] = CYAN
            c.glow[x, y] = CYAN


def flutes(c):
    """Fluted steel bit: diagonal flutes, dark in the grooves."""
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = D[2] if (x + y) % 3 == 0 else W[1] if (x + y) % 3 == 1 else W[0]


def crown(c):
    """Titanium core-drill crown: brushed grey, cutting teeth round the front rim."""
    S.aluminium(c)
    if c.face == 'north':
        for y in range(c.h):
            for x in range(c.w):
                edge = x in (0, c.w - 1) or y in (0, c.h - 1)
                c.cv[x, y] = (D[2] if (x + y) % 2 else W[3]) if edge else D[0]


def keys(c):
    """Sensor keypad face: dark buttons with lit tops."""
    S.fill(c, W[0])
    for x in range(0, c.w, 3):
        for y in range(c.h):
            if x + 1 < c.w:
                c.cv[x + 1, y] = D[1]
        if x + 1 < c.w:
            c.cv[x + 1, 0] = D[2]


def sensor_screen(c):
    """Readout: dark glass with three cyan rows (pressure, temperature, dose) and a small graph along the bottom."""
    S.fill(c, D[0])
    for i, frac in enumerate((0.8, 0.55, 0.35)):
        y = 2 + i * 3
        if y >= c.h - 4:
            break
        for x in range(2, 2 + int((c.w - 4) * frac)):
            c.cv[x, y] = CYAN
            c.glow[x, y] = CYAN
    base = c.h - 3
    for x in range(2, c.w - 2):
        y = base - (1 if (x // 2) % 3 == 1 else 0) - (1 if (x // 3) % 4 == 2 else 0)
        c.cv[x, y] = AMBER
        c.glow[x, y] = AMBER


def case(c):
    """Sensor case: light grey shell with a darker rubber edge (bumper) and two screws on the back."""
    S.shell([D[2], W[0], W[1], W[2]])(c)


def drill(m):
    root = m.bone('root', pivot=(8, 0, 8))
    root.box([6, 8, 4], [10, 12, 13], 'housing', faces={'south': 'vents', 'north': 'graphite'})
    root.box([6.5, 2, 9], [9.5, 8, 12], 'grip', rotation=[-22.5, 0, 0], pivot=[8, 8, 10.5])
    root.box([5.5, 0, 8], [10.5, 2.5, 14], 'battery', faces={'up': 'graphite'})
    root.box([6.5, 8.5, 2], [9.5, 11.5, 4], 'alu')                                      # chuck
    root.box([6.25, 8.25, 3.4], [9.75, 11.75, 3.9], 'graphite')                         # chuck collar
    root.box([5.75, 9, 9], [6, 11, 12], 'vents', skip=('east',))                        # side vents
    root.box([10, 9, 9], [10.25, 11, 12], 'vents', skip=('west',))
    trigger = m.bone('trigger', parent='root', pivot=(8, 6.75, 8.25))
    trigger.box([7.5, 6, 7.5], [8.5, 7.5, 9], 'graphite')
    led = m.bone('led', parent='root', pivot=(8, 12.15, 11.5))
    led.box([7.5, 12, 11], [8.5, 12.3, 12], 'led_amber', skip=('down',))
    bit = m.bone('bit', parent='root', pivot=(8, 10, 2))
    bit.box([7.5, 9.5, -4], [8.5, 10.5, 2], 'flutes', faces={'north': 'graphite'})
    crown_b = m.bone('crown', parent='root', pivot=(8, 10, 2))
    crown_b.box([7.5, 9.5, -3], [8.5, 10.5, 0], 'flutes', faces={'north': 'graphite'})
    crown_b.box([5, 7, 0], [11, 13, 2], 'crown')


def sensor(m):
    root = m.bone('root', pivot=(8, 0, 8))
    root.box([5, 1, 7], [11, 11, 9], 'case')
    # rubber bumpers down both sides, the grip
    root.box([4.75, 1.5, 7.25], [5, 10.5, 8.75], 'grip', skip=('east',))
    root.box([11, 1.5, 7.25], [11.25, 10.5, 8.75], 'grip', skip=('west',))
    root.box([6, 5, 9], [10, 10, 9.05], 'screen_s', skip=('north',))
    root.box([6, 2, 9], [10, 3.5, 9.15], 'keys', skip=('north',))
    root.box([7, 3.7, 9], [7.6, 4.3, 9.1], 'led_amber', skip=('north',))
    root.box([9.5, 11, 7.5], [10.5, 14, 8.5], 'alu', skip=('down',))
    sweep = m.bone('sweep', parent='root', pivot=(8, 5.5, 9.1))
    sweep.box([6.2, 5.3, 9.05], [9.8, 5.55, 9.1], 'led_cyan', skip=('north',))
    tip = m.bone('tip', parent='root', pivot=(10, 14.5, 8))
    tip.box([9.45, 13.95, 7.45], [10.55, 15.05, 8.55], 'led_red')


def materials(m):
    m.material('housing', housing, smooth=150, f0=25)
    m.material('grip', grip, smooth=40, f0=10, porosity=20)
    m.material('battery', battery, smooth=170, f0=20)
    m.material('graphite', S.graphite, smooth=170, f0=20)
    m.material('vents', S.vents, smooth=60, f0=12, porosity=30)
    m.material('alu', S.aluminium, smooth=205, f0=232)
    m.material('flutes', flutes, smooth=200, f0=230)
    m.material('crown', crown, smooth=200, f0=230)
    m.material('led_amber', S.led(AMBER), smooth=220, f0=30)
    m.material('led_cyan', S.led(CYAN), smooth=220, f0=30)
    m.material('led_red', S.led(RED), smooth=220, f0=30)
    m.material('case', case, smooth=140, f0=25)
    m.material('keys', keys, smooth=120, f0=20)
    m.material('screen_s', sensor_screen, smooth=230, f0=30)


def generate():
    m = Model('electric_drill_3d', density=8, atlas_width=256, kind='item')
    materials(m)
    drill(m)
    m.animation('idle', length=1.0, loop=True, bones={})
    m.write(post=S.fold_colours)
    m = Model('environment_sensor_3d', density=8, atlas_width=256, kind='item')
    materials(m)
    sensor(m)
    m.animation('idle', length=1.0, loop=True, bones={})
    m.write(post=S.fold_colours)
