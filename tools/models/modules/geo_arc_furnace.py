"""The arc furnace as a GeckoLib model built by sbgeo (flagship style, docs/FLAGSHIP_STYLE.md): a small electric arc
furnace on a tiled plinth. Model space: front = north (z 0), viewer's left = +x.

From the front: the instrument cabinet (live screen, light rail). Behind it the furnace: a dark steel hearth, the
shell of white water-cooled panels with two cooling rings, the refractory roof with its brick centre, three graphite
electrodes through the roof in a triangle, each held by a copper clamp on its own arm from the mast at the back, the
fume elbow on the roof and the tapping spout on the left flank. Bones the Java side drives
(client/machines/FlagshipGeoModel):
  electrode_k   electrode k with its clamp and arm; the regulator moves them up and down while running (animation)
  arc           the glow round the electrodes' roof ports, the spout's melt; shown only while running (code); arc_k
                flicker (animation)
  lights_on, chase_k, warn_k, fault_k, beacon   as on the electrolyzer (parts.screen_bezel, flagship_animations)"""
from sbgeo import Model
from sbgeo import materials
from sbgeo import parts

NAME = 'arc_furnace'
CZ = 9.4                                          # furnace axis: x 8, z CZ
ELECTRODES = [(8.0, CZ - 2.3), (10.0, CZ + 1.15), (6.0, CZ + 1.15)]
ARM_Y = [16.5, 17.8, 19.1]
CYCLE = 0.8


def generate():
    m = Model(NAME, density=4, atlas_width=512)
    materials.standard(m)
    root = m.bone('root', pivot=(8, 0, 8))

    # ---- plinth: black heat tiles with hazard edges, feet
    root.box([0, 0, 1], [16, 2, 15], 'tiles', faces={'north': 'hazard', 'south': 'hazard'})
    for x in (0.5, 13.5):
        for z in (1.5, 12.5):
            root.box([x, 0, z], [x + 2, 0.5, z + 2], 'steel_dark', skip=('up',))

    # ---- instrument cabinet across the front, the bezel and light rail
    root.box([2, 2, 1], [14, 9, 4.5], 'panel', faces={'up': 'foil', 'down': 'panel_plain'})
    lenses = parts.screen_bezel(m, root, 2, 14, 2, 9, handles=False)

    # ---- the furnace: hearth, water-cooled shell with cooling rings, refractory roof with a brick centre
    parts.octagon(root, (8, CZ), 2, 6, 5.4, 'steel_dark')
    parts.octagon(root, (8, CZ), 6, 11, 5.2, 'panel')
    for y in (7.2, 9.4):
        parts.octagon(root, (8, CZ), y, y + 0.6, 5.5, 'foam')
    parts.octagon(root, (8, CZ), 11, 12, 5.0, 'tiles')
    parts.octagon(root, (8, CZ), 12, 12.8, 3.6, 'refractory')

    # ---- tapping spout on the left flank (+x), its melt part of the arc bone
    root.box([13.5, 4.5, CZ - 1], [16, 5.25, CZ + 1], 'refractory')
    root.box([13.5, 5.25, CZ - 1], [16, 6, CZ - 0.6], 'steel_dark')
    root.box([13.5, 5.25, CZ + 0.6], [16, 6, CZ + 1], 'steel_dark')

    # ---- fume elbow from the fourth roof port back over the mast
    parts.pipe_path(root, [(4.0, 12, CZ + 2.5), (4.0, 14.5, CZ + 2.5), (4.0, 14.5, 16)], 0.9, 'aluminium', 'steel_dark')

    # ---- mast at the back carrying the three arms; the beacon on top
    root.box([5, 2, 14.5], [11, 20.5, 16], 'steel_frame', faces={'north': 'panel_plain'})
    root.box([5.5, 2, 14], [10.5, 6, 14.5], 'vents')
    root.box([7.5, 20.5, 15], [8.5, 21.5, 16], 'aluminium')
    beacon = m.bone('beacon', parent='root', pivot=(8, 22, 15.5))
    beacon.box([7.25, 21.5, 14.75], [8.75, 22.5, 16.25], 'lens_amber')

    # ---- electrodes: graphite column through the roof, copper clamp, arm back to the mast; glow at the port
    arc = m.bone('arc', parent='root', pivot=(8, 12, CZ))
    for k, (ex, ez) in enumerate(ELECTRODES):
        e = m.bone(f'electrode_{k}', parent='root', pivot=(ex, 12, ez))
        e.box([ex - 0.7, 12.2, ez - 0.7], [ex + 0.7, ARM_Y[k] + 2.5, ez + 0.7], 'electrode')
        e.box([ex - 1.1, ARM_Y[k] - 0.6, ez - 1.1], [ex + 1.1, ARM_Y[k] + 1.2, ez + 1.1], 'copper')
        e.box([ex - 0.5, ARM_Y[k], ez + 1.1], [ex + 0.5, ARM_Y[k] + 1, 14.5], 'steel_frame')
        e.box([ex - 0.25, ARM_Y[k] + 1, ez + 1.1], [ex + 0.25, ARM_Y[k] + 1.4, 14.5], 'copper')
        # the roof port: a dark collar always, the glow round it while running
        root.box([ex - 1.1, 12, ez - 1.1], [ex + 1.1, 12.9, ez + 1.1], 'steel_dark', skip=('down',))
        g = m.bone(f'arc_{k}', parent='arc', pivot=(ex, 12.9, ez))
        g.box([ex - 0.9, 12.9, ez - 0.9], [ex + 0.9, 13.1, ez + 0.9], 'molten', skip=('down',))
    arc.box([14, 5.25, CZ - 0.6], [16.05, 5.6, CZ + 0.6], 'molten', skip=('down',))

    # ---- animations: the regulator hunts each electrode up and down on its own phase, the arcs flicker
    def hunt(k):
        a = 0.35 + 0.1 * k
        o = k / 3
        keys = {}
        for i in range(5):
            t = round(i * CYCLE / 4, 3)
            phase = (i / 4 + o) % 1.0
            dy = a * (1 if phase < 0.25 else -0.4 if phase < 0.5 else 0.6 if phase < 0.75 else -1)
            keys[t] = [0, round(dy, 3), 0]
        keys[CYCLE] = keys[0]
        return {'position': keys}

    def flicker(k):
        seq = [1.0, 1.4, 0.8, 1.6, 0.9, 1.2, 0.7, 1.0]
        seq = seq[k:] + seq[:k]
        n = len(seq)
        keys = {round(i * CYCLE / n, 3): [round(v, 2), 1, round(v, 2)] for i, v in enumerate(seq)}
        keys[CYCLE] = keys[0]
        return {'scale': keys}

    working = {}
    for k in range(3):
        working[f'electrode_{k}'] = hunt(k)
        working[f'arc_{k}'] = flicker(k)
    parts.flagship_animations(m, lenses, working, working_length=CYCLE)
    m.write()
