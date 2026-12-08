"""The press as a GeckoLib model built by sbgeo (flagship style, docs/FLAGSHIP_STYLE.md): a four-column hydraulic
press on a tiled plinth. Model space: front = north (z 0), viewer's left = +x.

The bed with its bolster and lower die, four chrome columns (hazard sleeves on the front pair), the ram slide with
the upper die, the crown carrying the screen and the light rail on its front face, the hydraulic cylinder on top
with its hoses down the back to the power unit. Bones the Java side drives (client/machines/FlagshipGeoModel):
  ram     the slide and upper die, stroking down onto the work while running (animation)
  feed    the blank on the lower die, shown while the input slot holds something (code); squashed at each stroke
  lights_on, chase_k, warn_k, fault_k, beacon   as on the electrolyzer (parts.screen_bezel, flagship_animations)"""
from sbgeo import Model
from sbgeo import materials
from sbgeo import parts

NAME = 'press'
CYCLE = 1.5
STROKE = 1.75                  # the upper die comes down onto the squashed blank
COLUMNS = [(2.5, 3.0), (13.5, 3.0), (2.5, 13.5), (13.5, 13.5)]


def generate():
    m = Model(NAME, density=4, atlas_width=512)
    materials.standard(m)
    root = m.bone('root', pivot=(8, 0, 8))

    # ---- plinth: black heat tiles with hazard edges, feet
    root.box([0, 0, 1], [16, 2, 15], 'tiles', faces={'north': 'hazard', 'south': 'hazard'})
    for x in (0.5, 13.5):
        for z in (1.5, 12.5):
            root.box([x, 0, z], [x + 2, 0.5, z + 2], 'steel_dark', skip=('up',))

    # ---- bed: white base, steel bolster, the lower die
    root.box([1, 2, 1.5], [15, 6, 15], 'panel', faces={'up': 'steel_dark'})
    root.box([1, 5.5, 1], [15, 6, 1.5], 'hazard')
    root.box([3.5, 6, 4], [12.5, 6.75, 12.5], 'steel_dark')
    root.box([5.5, 6.75, 6], [10.5, 7.5, 10.5], 'jaw', faces={'up': 'aluminium'})

    # ---- the blank on the die
    feed = m.bone('feed', parent='root', pivot=(8, 7.5, 8.25))
    feed.box([6.2, 7.5, 6.7], [9.8, 8.1, 9.8], 'copper')

    # ---- four chrome columns from the bed into the crown, hazard sleeves at the front pair
    for (x, z) in COLUMNS:
        parts.pipe(root, (x, 6, z), (x, 13, z), 0.9, 'aluminium')
        root.box([x - 1.3, 6, z - 1.3], [x + 1.3, 6.6, z + 1.3], 'steel_dark')
    for (x, z) in COLUMNS[:2]:
        parts.pipe(root, (x, 6.6, z), (x, 8.4, z), 1.05, 'hazard')

    # ---- ram: slide plate guided by the columns, upper die under it, the piston rod into the crown
    ram = m.bone('ram', parent='root', pivot=(8, 11, 8.25))
    ram.box([1.5, 10.5, 4.5], [14.5, 12.5, 12], 'steel_frame', faces={'north': 'panel_plain'})
    for (x, z) in COLUMNS:
        ram.box([x - 1.4, 10.5, z - 1.4] if z < 8 else [x - 1.4, 10.5, z - 1.6],
                [x + 1.4, 12.5, z + 1.6] if z < 8 else [x + 1.4, 12.5, z + 1.4], 'steel_dark')
    ram.box([5.5, 9.6, 6], [10.5, 10.5, 10.5], 'jaw', faces={'down': 'aluminium'})
    parts.pipe(ram, (8, 12.5, 8.25), (8, 13.6, 8.25), 1.2, 'aluminium')

    # ---- crown: the head beam with the screen front, then the bezel and light rail
    root.box([1, 13, 1], [15, 20, 15], 'panel', faces={'north': 'graphite', 'up': 'foil', 'south': 'vents',
                                                     'down': 'steel_dark'})
    lenses = parts.screen_bezel(m, root, 1, 15, 13, 20, handles=False)

    # ---- hydraulic cylinder on the crown, pressure gauge, hoses down the back to the power unit
    parts.octagon(root, (8, 8.5), 20, 23.5, 2.6, 'aluminium')
    parts.octagon(root, (8, 8.5), 23.5, 24.2, 3.0, 'steel_dark')
    parts.octagon(root, (8, 8.5), 20, 20.6, 3.2, 'steel_dark')
    root.box([10.5, 21, 7.5], [12, 22.5, 9.5], 'graphite', faces={'north': 'lens_dark'})
    parts.pipe_path(root, [(6.5, 22.5, 10.8), (6.5, 22.5, 15.5), (6.5, 6, 15.5)], 0.45, 'foam', 'steel_dark')
    parts.pipe_path(root, [(9.5, 21.5, 10.8), (9.5, 21.5, 15.5), (9.5, 6, 15.5)], 0.45, 'foam', 'steel_dark')
    root.box([4, 2, 15], [12, 6, 16], 'panel_plain', faces={'south': 'vents'})
    root.box([7.6, 24.2, 8.1], [8.4, 25.4, 8.9], 'aluminium')
    beacon = m.bone('beacon', parent='root', pivot=(8, 26, 8.5))
    beacon.box([7.25, 25.4, 7.75], [8.75, 26.4, 9.25], 'lens_amber')

    # ---- animations: the ram waits, strokes down onto the blank, dwells, returns; the blank squashes at the hit
    t_down, t_hit, t_dwell, t_up = 0.55, 0.85, 1.0, 1.35
    ram_keys = {0: [0, 0, 0], t_down: [0, 0, 0], t_hit: [0, -STROKE, 0], t_dwell: [0, -STROKE, 0],
                t_up: [0, 0, 0], CYCLE: [0, 0, 0]}
    feed_keys = {0: [1, 1, 1], t_down: [1, 1, 1], t_hit: [1.08, 0.55, 1.08], t_dwell: [1.08, 0.55, 1.08],
                 t_up: [1, 1, 1], CYCLE: [1, 1, 1]}
    parts.flagship_animations(m, lenses, {
        'ram': {'position': ram_keys},
        'feed': {'scale': feed_keys},
    }, working_length=CYCLE)
    m.write()
