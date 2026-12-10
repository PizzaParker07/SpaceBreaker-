"""The electrolyzer as a GeckoLib model built by sbgeo (flagship pilot, docs/STYLE.md section 0).

Model space as in the JSON models: front = north (z 0), viewer's left = +x (east); hydrogen leaves on the left,
oxygen on the right. Bones the Java side drives (client/machines/FlagshipGeoModel):
  impeller            spins while running (animation)
  water_h2, water_o2  scaled on y to the input tank's level (code)
  bubbles             shown only while running; each bubble_* rises in the working animation
  lights_on           cyan lenses, shown while running (code)
  chase_k             amber lens k, lit in turn while running (animation 'lights_working')
  warn_k / fault_k    amber / red lenses blinking without power / with a full outlet (animations)
  beacon              antenna lamp, slow blink whenever it has power
The live screen and the flank paint are drawn by the renderer over the bezel and the flanks."""
from sbgeo import Model
from sbgeo import materials
from sbgeo import parts

NAME = 'electrolyzer'
LENS_X = [13.5 - 2 * k for k in range(6)]     # lens centres on the light rail, viewer's left to right


def generate():
    m = Model(NAME, density=4, atlas_width=512)
    materials.standard(m)
    root = m.bone('root', pivot=(8, 0, 8))

    # ---- plinth: black heat tiles, hazard edges front and back
    root.box([0, 0, 1], [16, 2, 15], 'tiles', faces={'north': 'hazard', 'south': 'hazard'})
    # feet under the plinth corners
    for x in (0.5, 13.5):
        for z in (1.5, 12.5):
            root.box([x, -0.0, z], [x + 2, 0.5, z + 2], 'steel_dark', skip=('up',))

    # ---- working tier: body behind the cells and the pump bay
    root.box([2, 2, 4], [14, 7, 15], 'panel_plain', faces={'south': 'vents', 'up': None, 'down': None})
    # pump bay: recessed back plate with a ring frame drawn as four bars, the impeller turns inside it
    root.box([5, 2, 3.5], [11, 2.5, 4], 'aluminium')
    root.box([5, 6.5, 3.5], [11, 7, 4], 'aluminium')
    root.box([5, 2.5, 3.5], [5.5, 6.5, 4], 'aluminium')
    root.box([10.5, 2.5, 3.5], [11, 6.5, 4], 'aluminium')
    fan = m.bone('impeller', parent='root', pivot=(8, 4.5, 3.75))
    fan.box([5.75, 4.1, 3.6], [10.25, 4.9, 3.9], 'aluminium')
    fan.box([7.6, 2.75, 3.6], [8.4, 6.25, 3.9], 'aluminium')
    fan.box([7.5, 4.0, 3.55], [8.5, 5.0, 3.95], 'steel_dark')

    # ---- the two electrolysis cells: glass on three sides, aluminium caps, lagged collar with the colour band
    for x0, gas in ((11, 'h2'), (1, 'o2')):
        x1 = x0 + 4
        root.box([x0, 2.5, 1], [x1, 6.5, 4], 'glass', skip=('up', 'down', 'south'))
        root.box([x0, 2, 1], [x1, 2.5, 4], 'aluminium')
        root.box([x0 - 0.25, 6.5, 0.75], [x1 + 0.25, 7, 4.25], 'foam')
        root.box([x0 - 0.25, 6, 0.75], [x1 + 0.25, 6.5, 4.25], 'band_' + gas)
        water = m.bone('water_' + gas, parent='root', pivot=(x0 + 2, 2.5, 2.5))
        water.box([x0 + 0.3, 2.5, 1.3], [x1 - 0.3, 6.4, 3.7], 'water')
    bubbles = m.bone('bubbles', parent='root', pivot=(8, 2.5, 2.5))
    rises = {}
    # hydrogen cell (+x) gets twice the bubbles of the oxygen cell: 2 H2 for every O2
    spots = [(12.0, 1.9), (13.4, 3.0), (12.6, 2.4), (14.0, 1.8), (13.0, 3.2), (12.2, 3.0),
             (2.3, 2.2), (3.4, 3.0), (2.8, 1.8)]
    for i, (bx, bz) in enumerate(spots):
        name = f'bubble_{i}'
        b = m.bone(name, parent='bubbles', pivot=(bx, 2.7, bz))
        b.box([bx - 0.25, 2.6, bz - 0.25], [bx + 0.25, 3.1, bz + 0.25], 'bubble')
        phase = round((i * 0.37) % 1.0, 3)
        # rise 3.3 px a cycle, each bubble starting at its own height; at the top it drops back to the bottom
        a0 = phase * 3.3
        top = round(1.0 - phase, 3)
        keys = {0: [0, a0, 0]}
        if 0 < top < 1:
            keys[top] = [0, 3.3, 0]
            keys[round(top + 0.001, 3)] = [0, 0, 0]
        keys[1.0] = [0, a0, 0]
        rises[name] = {'position': keys}

    # ---- instrument head: screen bezel, white flanks, gold foil lid, louvred back
    root.box([1, 7, 1], [15, 15, 15], 'panel', faces={'north': 'graphite', 'up': 'foil', 'south': 'vents',
                                                    'down': 'panel_plain'})
    # proud white trim round the screen, the light rail under it, grab handles
    lenses = parts.screen_bezel(m, root, 1, 15, 7, 15, lens_x=LENS_X)

    # ---- gas take-offs on the lower body: stub, colour band, lagged valve body (H2 +x, O2 -x)
    for side, gas in ((1, 'h2'), (-1, 'o2')):
        x0, x1 = (14, 16) if side == 1 else (0, 2)
        hx0, hx1 = (15.5, 16.5) if side == 1 else (-0.5, 0.5)
        root.box([x0, 3.5, 9], [x1, 5.5, 11], 'aluminium')
        root.box([x0 + (0.5 if side == 1 else 0), 3.25, 8.75], [x1 - (0 if side == 1 else 0.5), 5.75, 11.25], 'band_' + gas)
        root.box([hx0, 2.5, 8], [hx1, 6.5, 12], 'foam')
        # hand wheel on the valve
        root.box([hx0 + (1 if side == 1 else -0.5), 4, 9.5], [hx1 + (0.5 if side == 1 else -1), 5, 10.5], 'aluminium')

    # ---- lid: lagged lines, clamps, rear manifold, telemetry whip with a beacon
    root.box([3, 15, 2], [5, 16.5, 14], 'foam')
    root.box([11, 15, 2], [13, 16.5, 14], 'foam')
    for z in (4, 9):
        root.box([2.75, 15, z], [5.25, 16.75, z + 1], 'aluminium')
        root.box([10.75, 15, z], [13.25, 16.75, z + 1], 'aluminium')
    root.box([2.5, 15, 12], [13.5, 17, 14.5], 'aluminium')
    root.box([7.5, 15, 12.5], [8.5, 20, 13.5], 'aluminium')
    beacon = m.bone('beacon', parent='root', pivot=(8, 20.5, 13))
    beacon.box([7.25, 20, 12.25], [8.75, 21, 13.75], 'lens_amber')

    # ---- animations
    parts.flagship_animations(m, lenses, {
        'impeller': {'rotation': {0: [0, 0, 0], 0.5: [0, 0, -180], 1.0: [0, 0, -360]}},
        **rises,
    })
    m.write()
