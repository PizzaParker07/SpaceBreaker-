"""The electrolysis plant (2 x 2 x 2 multiblock, tier 2) as a GeckoLib model built by sbgeo.

Model space as for every machine: front = north (z 0), viewer's left = +x. The controller is the front right
bottom block (x 0..16, z 0..16, y 0..16); the model fills x 0..32, y 0..32, z 0..32. Hydrogen is gathered on the
viewer's left half (+x, red bands, the orange foam-lagged cryogenic store), oxygen on the right (green bands, the
white store). Bones the Java side drives (client/machines/FlagshipGeoModel with this model's settings):
  water_0..3            scaled on y to the input tank's level
  bubbles               shown while running; bubble_* rise in the working animation
  impeller_l/_r         flank pumps, spin while running
  trolley               the bridge crane, travels while running
  lights_on, chase_k, warn_k, fault_k (k 0..11), beacon   as on the electrolyzer
The live screen (26 x 11 px) and the flank paint are drawn by the renderer."""
from sbgeo import Model
from sbgeo import materials
from sbgeo import parts

NAME = 'electrolysis_plant'
CELLS = [(2, 'o2'), (9, 'o2'), (17, 'h2'), (24, 'h2')]     # cell x0 (6 px wide) and the gas band
LENSES = 12
LENS_X = [30.0 - 2.5 * k for k in range(LENSES)]           # viewer's left to right


def octo(bone, x0, y0, z0, x1, y1, z1, mat):
    """A box with its vertical edges cut at 45 degrees (a second box turned 45 degrees about y): a rounded tank."""
    bone.box([x0, y0, z0], [x1, y1, z1], mat)
    cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
    s = (x1 - x0) * 0.354
    bone.box([cx - s, y0, cz - s], [cx + s, y1, cz + s], mat, rotation=[0, 45, 0], pivot=[cx, (y0 + y1) / 2, cz],
             skip=('up', 'down'))


def store(bone, x0, x1, z0, z1, y0, y1, shell, gas):
    """A vertical gas store: domed ends (narrower tiers), a rounded shell, a colour band, a relief valve."""
    octo(bone, x0 + 2, y0, z0 + 2, x1 - 2, y0 + 2, z1 - 2, shell)
    octo(bone, x0, y0 + 2, z0, x1, y1 - 2, z1, shell)
    octo(bone, x0 + 2, y1 - 2, z0 + 2, x1 - 2, y1, z1 - 2, shell)
    bone.box([x0 - 0.25, y0 + 7, z0 - 0.25], [x1 + 0.25, y0 + 8, z1 + 0.25], 'band_' + gas, skip=('up', 'down'))
    cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
    bone.box([cx - 1, y1, cz - 1], [cx + 1, y1 + 2, cz + 1], 'aluminium')
    bone.box([cx - 1.5, y1 + 2, cz - 1.5], [cx + 1.5, y1 + 2.5, cz + 1.5], 'steel_dark')


def generate():
    m = Model(NAME, density=4, atlas_width=1024)
    materials.standard(m)
    root = m.bone('root', pivot=(16, 0, 16))

    # ---- plinth: heat tiles, hazard edges all round, feet
    root.box([0, 0, 1], [32, 2, 31], 'tiles', faces={f: 'hazard' for f in ('north', 'south', 'east', 'west')})
    for x in (0.5, 29.5):
        for z in (1.5, 28.5):
            root.box([x, 0, z], [x + 2, 0.5, z + 2], 'steel_dark', skip=('up',))

    # ---- working tier: body, four glass cell stacks in front, two flank pumps behind round grilles
    root.box([1, 2, 9], [31, 15, 31], 'panel_plain', faces={'south': 'vents', 'up': None, 'down': None})
    for i, (x0, gas) in enumerate(CELLS):
        x1 = x0 + 6
        root.box([x0, 2.5, 1.5], [x1, 13, 9], 'glass', skip=('up', 'down', 'south'))
        root.box([x0, 2, 1.5], [x1, 2.5, 9], 'aluminium')
        root.box([x0 - 0.25, 13, 1.25], [x1 + 0.25, 14, 9.25], 'foam')
        root.box([x0 - 0.25, 12.5, 1.25], [x1 + 0.25, 13, 9.25], 'band_' + gas)
        w = m.bone(f'water_{i}', parent='root', pivot=(x0 + 3, 2.5, 5))
        w.box([x0 + 0.4, 2.5, 1.9], [x1 - 0.4, 12.4, 8.6], 'water')
    # electrode bus bars between the stacks
    for x in (8.25, 15.5, 23.25):
        root.box([x, 2, 3], [x + 0.75, 14, 8], 'steel_dark')
    bubbles = m.bone('bubbles', parent='root', pivot=(16, 2.5, 5))
    rises = {}
    spots = []
    for i, (x0, gas) in enumerate(CELLS):
        n = 4 if gas == 'h2' else 2          # 2 H2 for every O2
        for k in range(n):
            spots.append((x0 + 1.5 + (k * 1.3) % 3.5, 3.0 + (k * 1.9) % 4.5))
    for i, (bx, bz) in enumerate(spots):
        name = f'bubble_{i}'
        b = m.bone(name, parent='bubbles', pivot=(bx, 2.7, bz))
        b.box([bx - 0.3, 2.6, bz - 0.3], [bx + 0.3, 3.2, bz + 0.3], 'bubble')
        phase = round((i * 0.37) % 1.0, 3)
        a0 = phase * 9.0
        top = round(1.0 - phase, 3)
        keys = {0: [0, a0, 0]}
        if 0 < top < 1:
            keys[top] = [0, 9.0, 0]
            keys[round(top + 0.001, 3)] = [0, 0, 0]
        keys[1.0] = [0, a0, 0]
        rises[name] = {'position': keys}
    for side, x in (('l', 32), ('r', 0)):
        xo = x - 0.5 if side == 'l' else x
        # grille ring (four bars) standing proud of the flank, the impeller turning inside
        root.box([xo, 4, 17], [xo + 0.5, 5, 27], 'aluminium')
        root.box([xo, 12, 17], [xo + 0.5, 13, 27], 'aluminium')
        root.box([xo, 5, 17], [xo + 0.5, 12, 18], 'aluminium')
        root.box([xo, 5, 26], [xo + 0.5, 12, 27], 'aluminium')
        px = x - 0.75 if side == 'l' else x + 0.25
        fan = m.bone('impeller_' + side, parent='root', pivot=(px + 0.25, 8.5, 22))
        fan.box([px, 8, 18.5], [px + 0.5, 9, 25.5], 'aluminium')
        fan.box([px, 5.5, 21.5], [px + 0.5, 11.5, 22.5], 'aluminium')
        fan.box([px - 0.1, 8, 21.5], [px + 0.6, 9, 22.5], 'steel_dark')

    # ---- instrument head: the screen wall, white flanks, foil lid; light rail and handles
    root.box([1, 15, 1], [31, 29, 20], 'panel', faces={'north': 'graphite', 'up': 'foil', 'down': 'panel_plain'})
    root.box([1, 28, 0], [31, 29, 1], 'panel_plain')
    root.box([1, 16, 0], [2, 28, 1], 'panel_plain')
    root.box([30, 16, 0], [31, 28, 1], 'panel_plain')
    root.box([1, 15, 0.25], [31, 16, 1], 'graphite')
    on = m.bone('lights_on', parent='root', pivot=(16, 15.5, 0.4))
    for k, cx in enumerate(LENS_X):
        root.box([cx - 0.6, 15.15, 0.2], [cx + 0.6, 15.85, 0.25], 'lens_dark', skip=('south',))
        on.box([cx - 0.6, 15.15, 0.15], [cx + 0.6, 15.85, 0.2], 'lens_cyan', skip=('south',))
        for kind, colour in (('chase', 'amber'), ('warn', 'amber'), ('fault', 'red')):
            bone = m.bone(f'{kind}_{k}', parent='root', pivot=(cx, 15.5, 0.1))
            bone.box([cx - 0.6, 15.15, 0.05], [cx + 0.6, 15.85, 0.1], 'lens_' + colour, skip=('south',))
    for x in (0.25, 30.75):
        root.box([x, 18, -0.75], [x + 1, 26, 0.25], 'aluminium')
        root.box([x, 18, 0.25], [x + 1, 19, 1], 'aluminium')
        root.box([x, 25, 0.25], [x + 1, 26, 1], 'aluminium')

    # ---- gas stores behind the head: hydrogen (left, +x) lagged in orange foam, oxygen (right) white
    store(root, 18, 30, 20, 31, 15, 29, 'foam', 'h2')
    store(root, 2, 14, 20, 31, 15, 29, 'panel_plain', 'o2')
    # lines from the cell banks up the flanks into the stores
    parts.pipe_path(root, [(31.5, 6, 6), (31.5, 22, 6), (31.5, 22, 25), (30, 22, 25)], 0.9, 'foam', joint_mat='aluminium')
    parts.pipe_path(root, [(0.5, 6, 6), (0.5, 22, 6), (0.5, 22, 25), (2, 22, 25)], 0.9, 'aluminium', joint_mat='steel_dark')
    # ladder on the right flank up to the bridge
    for y in range(4, 30, 3):
        root.box([-0.75, y, 12], [-0.25, y + 0.5, 16], 'steel_frame')
    root.box([-0.75, 2, 11.5], [-0.25, 31, 12], 'steel_frame')
    root.box([-0.75, 2, 16], [-0.25, 31, 16.5], 'steel_frame')

    # ---- maintenance bridge across the top: two lattice girders and a deck, the crane trolley rides on it
    for z in (8, 14):
        root.box([0, 29, z], [32, 30, z + 1], 'steel_frame')
        root.box([0, 32, z], [32, 33, z + 1], 'steel_frame')
        for k in range(4):
            xa, xb = k * 8 + 0.5, k * 8 + 7.5
            parts.bar(root, (xa, 30, z + 0.5), (xb, 32, z + 0.5), 0.6, 'steel_frame', 'z')
            parts.bar(root, (xb, 30, z + 0.5), (xa, 32, z + 0.5), 0.6, 'steel_frame', 'z')
    root.box([0, 29, 9], [32, 29.5, 14], 'steel_frame')
    for x in (0, 31):
        root.box([x, 29, 8], [x + 1, 33, 15], 'steel_frame')
    trolley = m.bone('trolley', parent='root', pivot=(6, 33, 11.5))
    trolley.box([3, 33, 7.5], [9, 35, 15.5], 'hazard', faces={'up': 'panel_plain'})
    trolley.box([5.75, 26, 11], [6.25, 33, 12], 'steel_dark')       # cable
    trolley.box([5, 25, 10.5], [7, 26, 12.5], 'hazard')              # hook block
    m.bone('beacon', parent='root', pivot=(31.5, 34, 8.5)).box([30.75, 33, 7.75], [32.25, 34.5, 9.25], 'lens_amber')

    # ---- animations
    m.animation('working', length=4.0, loop=True, bones={
        'impeller_l': {'rotation': {0: [0, 0, 0], 2: [-360, 0, 0], 4: [-720, 0, 0]}},
        'impeller_r': {'rotation': {0: [0, 0, 0], 2: [360, 0, 0], 4: [720, 0, 0]}},
        'trolley': {'position': {0: [0, 0, 0], 1.6: [20, 0, 0], 2.0: [20, 0, 0], 3.6: [0, 0, 0], 4.0: [0, 0, 0]}},
        **{k: {'position': {round(t * 4, 3): v for t, v in ch['position'].items()}} for k, ch in rises.items()},
    })
    m.animation('idle', length=1.0, loop=True, bones={})
    step = 0.08
    chase = {}
    for k in range(LENSES):
        t0, t1 = round(k * step, 3), round((k + 1) * step, 3)
        if k == 0:
            keys = {0: [1, 1, 1], round(t1 - 0.001, 3): [1, 1, 1], t1: [0, 0, 0], round(LENSES * step, 3): [0, 0, 0]}
        else:
            keys = {0: [0, 0, 0], round(t0 - 0.001, 3): [0, 0, 0], t0: [1, 1, 1], round(t1 - 0.001, 3): [1, 1, 1], t1: [0, 0, 0],
                    round(LENSES * step, 3): [0, 0, 0]}
        chase[f'chase_{k}'] = {'scale': keys}
    m.animation('lights_working', length=round(LENSES * step, 3), loop=True, bones=chase)
    parts.blink(m, 'lights_no_power', [f'warn_{k}' for k in range(LENSES)], 1.0)
    parts.blink(m, 'lights_fault', [f'fault_{k}' for k in range(LENSES)], 0.5)
    m.animation('lights_off', length=1.0, loop=True, bones={})
    parts.blink(m, 'beacon', ['beacon'], 2.0, on=0.1)
    m.write()
