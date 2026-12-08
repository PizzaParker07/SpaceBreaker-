"""The crusher as a GeckoLib model built by sbgeo (flagship style, docs/FLAGSHIP_STYLE.md): a jaw crusher on a tiled
plinth. Model space: front = north (z 0), viewer's left = +x.

From the front: the instrument cabinet with the live screen and the light rail, the discharge chute under it. Behind
the cabinet the jaw frame (two white cheek plates), the swing jaw hanging from the eccentric shaft at the top front,
the fixed jaw at the back, the feed hopper over the crushing chamber, a flywheel on each end of the shaft and the
drive motor at the back. Bones the Java side drives (client/machines/FlagshipGeoModel):
  flywheel_l, flywheel_r  spin while running (animation)
  jaw                     the swing jaw, rocked by the eccentric while running (animation)
  feed                    ore lumps in the hopper, shown while the input slot holds something (code); they settle
                          and jostle while running (animation)
  dust                    grit falling out of the chute, shown only while running (code); it falls in the animation
  lights_on, chase_k, warn_k, fault_k, beacon   as on the electrolyzer (parts.screen_bezel, flagship_animations)"""
from sbgeo import Model
from sbgeo import materials
from sbgeo import parts

NAME = 'crusher'
SHAFT = (12.5, 7.0)           # eccentric shaft: y, z
SPIN = 0.6                    # seconds per flywheel turn (and per jaw stroke)


def generate():
    m = Model(NAME, density=4, atlas_width=512)
    materials.standard(m)
    root = m.bone('root', pivot=(8, 0, 8))

    # ---- plinth: black heat tiles with hazard edges, feet
    root.box([0, 0, 1], [16, 2, 15], 'tiles', faces={'north': 'hazard', 'south': 'hazard'})
    for x in (0.5, 13.5):
        for z in (1.5, 12.5):
            root.box([x, 0, z], [x + 2, 0.5, z + 2], 'steel_dark', skip=('up',))

    # ---- instrument cabinet across the front: body, then the bezel with the light rail
    root.box([2, 5, 1], [14, 12, 4.5], 'panel', faces={'up': 'foil', 'down': 'panel_plain'})
    lenses = parts.screen_bezel(m, root, 2, 14, 5, 12, handles=False)
    # cable conduit from the cabinet's roof into the frame
    parts.pipe(root, (11.5, 12, 2.75), (11.5, 13.5, 2.75), 0.5, 'steel_dark')

    # ---- discharge chute under the cabinet: lagged sides, a dark throat, a lip; the dust falls out of it
    root.box([4, 2, 0.5], [12, 2.5, 6], 'aluminium')
    root.box([4, 2.5, 0.5], [4.5, 5, 6], 'panel_plain')
    root.box([11.5, 2.5, 0.5], [12, 5, 6], 'panel_plain')
    root.box([4.5, 2.5, 4.5], [11.5, 5, 5], 'graphite')
    root.box([3.75, 2, 0], [12.25, 2.75, 0.5], 'hazard')
    dust = m.bone('dust', parent='root', pivot=(8, 4.5, 2.5))
    falls = {}
    for i, (dx, dz) in enumerate([(5.6, 2.0), (7.2, 3.1), (8.8, 1.6), (10.1, 2.7), (6.4, 3.6), (9.6, 3.8)]):
        name = f'dust_{i}'
        d = m.bone(name, parent='dust', pivot=(dx, 4.5, dz))
        d.box([dx - 0.25, 4.25, dz - 0.25], [dx + 0.25, 4.75, dz + 0.25], 'rock')
        phase = round((i * 0.41) % 1.0, 3)
        a0 = -phase * 2.2
        top = round(1.0 - phase, 3)
        keys = {0: [0, a0, 0]}
        if 0 < top < 1:
            keys[top] = [0, -2.2, 0]
            keys[round(top + 0.001, 3)] = [0, 0, 0]
        keys[1.0] = [0, a0, 0]
        falls[name] = {'position': keys}

    # ---- jaw frame: two white cheek plates with a stiffening rib, cross members front and back
    for x0 in (2, 12):
        root.box([x0, 2, 4.5], [x0 + 2, 13.5, 13], 'panel', faces={'up': 'steel_frame'})
        rib_x = x0 - 0.5 if x0 == 2 else x0 + 2
        root.box([rib_x, 3, 8.5], [rib_x + 0.5, 11, 9.5], 'steel_frame')
    root.box([4, 2, 12], [12, 3, 13], 'steel_dark')
    # fixed jaw at the back of the chamber, teeth facing the swing jaw
    root.box([4, 3, 11], [12, 13, 12], 'jaw', faces={'south': 'steel_dark', 'up': 'steel_dark', 'down': 'steel_dark'})
    root.box([4, 3, 12], [12, 13.5, 13], 'panel_plain')
    # chamber floor (dark) between the jaws, open to the chute
    root.box([4, 2.5, 5], [12, 3, 11], 'graphite')

    # ---- swing jaw: a plate hanging from the shaft, teeth on its back face, a toggle plate behind its foot
    sy, sz = SHAFT
    jaw = m.bone('jaw', parent='root', pivot=(8, sy, sz))
    jaw.box([4.5, 4, sz - 1], [11.5, sy + 1, sz + 1], 'steel_dark', faces={'south': 'jaw'})
    jaw.box([4.25, sy - 1.25, sz - 1.25], [11.75, sy + 1.25, sz + 1.25], 'aluminium')     # eccentric housing
    jaw.box([5, 4, sz - 1.5], [11, 5.5, sz - 1], 'steel_dark')                            # toggle seat

    # ---- eccentric shaft through the cheeks, bearing blocks on top of them, a flywheel on each end
    parts.pipe(root, (0.75, sy, sz), (15.25, sy, sz), 0.6, 'aluminium')
    for x0 in (2, 12):
        root.box([x0, 13.5, sz - 1.5], [x0 + 2, 14.5, sz + 1.5], 'steel_dark')
        root.box([x0 + 0.25, 13.5, sz - 2], [x0 + 1.75, 14, sz - 1.5], 'aluminium')
    parts.flywheel(m, 'flywheel_l', 'root', (15, sy, sz), 4.5, width=1.2)
    parts.flywheel(m, 'flywheel_r', 'root', (1, sy, sz), 4.5, width=1.2)

    # ---- feed hopper over the chamber: three stepped rings of plate, wider at the top, a hazard rim
    rings = [(13.5, 15, 4, 12, 7.5, 12.5), (15, 16.5, 3.5, 12.5, 7, 13), (16.5, 17.5, 3, 13, 6.5, 13.5)]
    for k, (y0, y1, x0, x1, z0, z1) in enumerate(rings):
        mat = 'hazard' if k == len(rings) - 1 else 'panel_plain'
        t = 0.5
        root.box([x0, y0, z0], [x1, y1, z0 + t], mat)
        root.box([x0, y0, z1 - t], [x1, y1, z1], mat)
        root.box([x0, y0, z0 + t], [x0 + t, y1, z1 - t], mat)
        root.box([x1 - t, y0, z0 + t], [x1, y1, z1 - t], mat)
    feed = m.bone('feed', parent='root', pivot=(8, 14, 10))
    for (x, y, z, s) in [(5.0, 13.6, 8.2, 1.6), (7.0, 13.8, 9.6, 2.0), (9.4, 13.5, 8.4, 1.8), (6.0, 14.6, 10.6, 1.4),
                         (9.0, 14.9, 10.4, 1.7), (10.2, 13.9, 10.9, 1.3), (7.8, 15.4, 8.6, 1.2)]:
        feed.box([x, y, z], [x + s, y + s * 0.8, z + s], 'rock')

    # ---- drive motor at the back, belt guard up to the shaft, telemetry whip with the beacon
    root.box([4, 2, 13], [12, 7, 15.5], 'panel_plain', faces={'south': 'vents', 'up': 'vents'})
    root.box([4.5, 2.5, 15.5], [11.5, 6.5, 16], 'aluminium')
    root.box([12.5, 3, 13.25], [13.5, 6, 15.25], 'band_o2')
    root.box([13.5, 2, 13.5], [14.5, 14, 14.5], 'aluminium')
    beacon = m.bone('beacon', parent='root', pivot=(14, 14.5, 14))
    beacon.box([13.25, 14, 13.25], [14.75, 15, 14.75], 'lens_amber')

    # ---- animations: flywheels turn back over the top (as the shaft drives the jaw down onto the feed), the jaw
    # rocks once a turn, the lumps settle and jostle, the grit falls
    jostle = {0: [0, 0, 0], SPIN * 0.25: [0, -0.3, 0.1], SPIN * 0.5: [0, -0.1, 0], SPIN * 0.75: [0, -0.35, -0.1],
              SPIN: [0, 0, 0]}
    parts.flagship_animations(m, lenses, {
        'flywheel_l': {'rotation': {0: [0, 0, 0], SPIN / 2: [-180, 0, 0], SPIN: [-360, 0, 0]}},
        'flywheel_r': {'rotation': {0: [0, 0, 0], SPIN / 2: [-180, 0, 0], SPIN: [-360, 0, 0]}},
        'jaw': {'rotation': {0: [0, 0, 0], SPIN / 2: [-5, 0, 0], SPIN: [0, 0, 0]}},
        'feed': {'position': jostle},
        **{n: {'position': {k * SPIN: v for k, v in keys['position'].items()}} for n, keys in falls.items()},
    }, working_length=SPIN)
    m.write()
