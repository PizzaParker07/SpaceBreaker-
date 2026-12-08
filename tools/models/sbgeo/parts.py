"""Parametric parts for sbgeo models: lattice trusses, pipes with flanges, lamp blinking.

All sizes in Java block-model pixels (16 per block), front = north (z 0), viewer's left = +x, as in sbgeo."""
import math


def bar(bone, a, b, thickness, mat, axis):
    """A straight bar from point a to point b lying in a plane normal to `axis` ('x' or 'z'), as one cube rotated
    about that axis (diagonals for X braces). thickness: the bar's square section."""
    ax, ay, az = a
    bx, by, bz = b
    cx, cy, cz = (ax + bx) / 2, (ay + by) / 2, (az + bz) / 2
    t = thickness / 2
    if axis == 'z':
        # bar in the x-y plane: rotate about z
        length = math.hypot(bx - ax, by - ay)
        ang = math.degrees(math.atan2(by - ay, bx - ax))
        return bone.box([cx - length / 2, cy - t, cz - t], [cx + length / 2, cy + t, cz + t], mat,
                        rotation=[0, 0, ang], pivot=[cx, cy, cz])
    # bar in the z-y plane: rotate about x
    length = math.hypot(bz - az, by - ay)
    ang = math.degrees(math.atan2(by - ay, bz - az))
    return bone.box([cx - t, cy - t, cz - length / 2], [cx + t, cy + t, cz + length / 2], mat,
                    rotation=[-ang, 0, 0], pivot=[cx, cy, cz])


def truss(bone, x0, z0, width, depth, y0, height, bays, post=1.5, rail=1.0, brace=0.75,
          mat='steel_frame', faces=('north', 'south', 'east', 'west'), top_rail=True):
    """A square lattice tower section: four corner posts, a ring of rails at every bay line, and an X brace in
    each bay on each of `faces`. The footprint is x0..x0+width, z0..z0+depth; it rises from y0 by height,
    split into `bays` equal bays."""
    x1, z1 = x0 + width, z0 + depth
    bh = height / bays
    p = post
    for x in (x0, x1 - p):
        for z in (z0, z1 - p):
            bone.box([x, y0, z], [x + p, y0 + height, z + p], mat)
    r = rail
    levels = [y0 + k * bh for k in range(bays + (1 if top_rail else 0))]
    for y in levels:
        yy = min(y, y0 + height - r)
        bone.box([x0 + p, yy, z0], [x1 - p, yy + r, z0 + r], mat)           # north rail
        bone.box([x0 + p, yy, z1 - r], [x1 - p, yy + r, z1], mat)           # south rail
        bone.box([x0, yy, z0 + p], [x0 + r, yy + r, z1 - p], mat)           # west rail
        bone.box([x1 - r, yy, z0 + p], [x1, yy + r, z1 - p], mat)           # east rail
    h = brace / 2
    for k in range(bays):
        ya, yb = y0 + k * bh + r, y0 + (k + 1) * bh
        for f in faces:
            if f in ('north', 'south'):
                z = z0 + h if f == 'north' else z1 - h
                bar(bone, (x0 + p, ya, z), (x1 - p, yb, z), brace, mat, 'z')
                bar(bone, (x1 - p, ya, z), (x0 + p, yb, z), brace, mat, 'z')
            else:
                x = x0 + h if f == 'west' else x1 - h
                bar(bone, (x, ya, z0 + p), (x, yb, z1 - p), brace, mat, 'x')
                bar(bone, (x, ya, z1 - p), (x, yb, z0 + p), brace, mat, 'x')


def pipe(bone, start, end, radius, mat='aluminium', flanges=None, flange_mat='steel_dark'):
    """A straight, axis-aligned pipe from start to end with an octagonal section (a square cube plus the same cube
    turned 45 degrees about the pipe's axis). flanges: positions (fractions 0..1 along it) for bolted rings."""
    axis = [i for i in range(3) if abs(end[i] - start[i]) > 1e-6]
    assert len(axis) == 1, 'pipe runs must be axis-aligned; join runs with pipe_path'
    a = axis[0]
    lo, hi = min(start[a], end[a]), max(start[a], end[a])
    s = radius * 0.8284        # half-width of the square whose 45-degree twin makes a regular octagon
    centre = list(start)
    fr = [centre[i] - s for i in range(3)]
    to = [centre[i] + s for i in range(3)]
    fr[a], to[a] = lo, hi
    bone.box(fr, to, mat)
    rot = [0, 0, 0]
    rot[a] = 45
    piv = [(fr[i] + to[i]) / 2 for i in range(3)]
    bone.box(fr, to, mat, rotation=rot, pivot=piv, faces={'north' if a == 2 else 'up' if a == 1 else 'east': None,
                                                         'south' if a == 2 else 'down' if a == 1 else 'west': None})
    for f in flanges or ():
        c = lo + (hi - lo) * f
        ffr = [centre[i] - radius * 1.25 for i in range(3)]
        fto = [centre[i] + radius * 1.25 for i in range(3)]
        ffr[a], fto[a] = c - 0.5, c + 0.5
        bone.box(ffr, fto, flange_mat)


def pipe_path(bone, points, radius, mat='aluminium', joint_mat=None):
    """Axis-aligned pipe runs through `points`, with a cube joint (elbow body) at every corner."""
    for p, q in zip(points, points[1:]):
        pipe(bone, p, q, radius, mat)
    for c in points[1:-1]:
        r = radius * 1.1
        bone.box([c[0] - r, c[1] - r, c[2] - r], [c[0] + r, c[1] + r, c[2] + r], joint_mat or mat)


def blink(model, name, bones, period, on=0.5, phase=0.0):
    """An animation that switches bones on and off (scale 1 / 0): lit for `on` of each period, from `phase`."""
    t_on = round(phase * period, 3)
    t_off = round((phase + on) % 1.0 * period, 3)
    keys = {}
    if t_on < t_off:
        keys = {0: [0, 0, 0], t_on: [1, 1, 1], round(t_off - 0.001, 3): [1, 1, 1], t_off: [0, 0, 0],
                round(period - 0.001, 3): [0, 0, 0]}
    else:
        keys = {0: [1, 1, 1], round(t_off - 0.001, 3): [1, 1, 1], t_off: [0, 0, 0], round(t_on - 0.001, 3): [0, 0, 0],
                t_on: [1, 1, 1], round(period - 0.001, 3): [1, 1, 1]}
    keys = {k: v for k, v in keys.items() if 0 <= k <= period}
    model.animation(name, length=period, loop=True, bones={b: {'scale': dict(keys)} for b in bones})


# ---------------------------------------------------------------------------------------------- pad hardware

def swing_arm(model, name, parent, hinge, length, width=12, height=14, deck=1.5, direction=-1,
              panel='panel', frame='steel_frame', window='graphite', rail='aluminium'):
    """A crew access arm: a bone pivoting about a vertical hinge at `hinge` (x, y, z), carrying an enclosed walkway
    that runs `length` px along -z (direction -1, out of the front) or +z, `width` wide and `height` tall, with a
    floor deck, white panelled walls with a dark window band, a roof, frame members along its edges and a hand rail
    inside. Returns the bone; pair it with swing_animations()."""
    hx, hy, hz = hinge
    arm = model.bone(name, parent=parent, pivot=(hx, hy, hz))
    z0, z1 = (hz - length, hz) if direction < 0 else (hz, hz + length)
    x0, x1 = hx - width / 2, hx + width / 2
    y0, y1 = hy, hy + height
    arm.box([x0, y0, z0], [x1, y0 + deck, z1], frame)                       # deck
    wall_band = (y0 + height * 0.55, y0 + height * 0.8)
    for xa, xb in ((x0, x0 + 1), (x1 - 1, x1)):
        arm.box([xa, y0 + deck, z0], [xb, wall_band[0], z1], panel)          # lower wall
        arm.box([xa, wall_band[0], z0], [xb, wall_band[1], z1], window)      # window band
        arm.box([xa, wall_band[1], z0], [xb, y1 - 1, z1], panel)             # upper wall
    arm.box([x0, y1 - 1, z0], [x1, y1, z1], panel)                           # roof
    for xa in (x0 - 0.5, x1 - 0.5):                                         # frame members along the edges
        arm.box([xa, y0 - 0.5, z0], [xa + 1, y0 + 0.5, z1], frame)
        arm.box([xa, y1 - 0.5, z0], [xa + 1, y1 + 0.5, z1], frame)
    for z in range(int(z0) + 4, int(z1), 6):                                # wall ribs
        for xa in (x0 - 0.5, x1 - 0.5):
            arm.box([xa, y0, z], [xa + 1, y1, z + 1], frame)
    arm.box([x0 + 1.5, y0 + deck + 5, z0], [x0 + 2.5, y0 + deck + 6, z1], rail)  # inside hand rail
    # hinge drum at the root
    arm.box([hx - 2, y0 - 1, hz - 2], [hx + 2, y1 + 1, hz + 2], frame)
    return arm


def swing_animations(model, bone, angle=90, seconds=2.0, prefix=''):
    """'extend' (from stowed at 0 to `angle` degrees about y, held) and 'retract' (back, held), eased."""
    model.animation(prefix + 'extend', length=seconds, loop='hold_on_last_frame', bones={bone: {'rotation': {
        0: [0, 0, 0], seconds * 0.5: [0, angle * 0.5, 0], seconds: [0, angle, 0]}}})
    model.animation(prefix + 'retract', length=seconds, loop='hold_on_last_frame', bones={bone: {'rotation': {
        0: [0, angle, 0], seconds * 0.5: [0, angle * 0.5, 0], seconds: [0, 0, 0]}}})
    model.animation(prefix + 'stowed', length=1.0, loop=True, bones={bone: {'rotation': {0: [0, 0, 0]}}})
    model.animation(prefix + 'extended', length=1.0, loop=True, bones={bone: {'rotation': {0: [0, angle, 0]}}})


def umbilical(model, name, parent, root, reach, drop=6, hose_r=1.0, plate='aluminium', hose='foam'):
    """A fuel umbilical: two lagged hoses running `reach` px along -z from `root` (x, y, z) to a quick-disconnect
    plate. Bones: <name> (hoses, pivot at the root so they can droop), <name>_plate (the plate, separates).
    Pair with umbilical_animations()."""
    rx, ry, rz = root
    hoses = model.bone(name, parent=parent, pivot=(rx, ry, rz))
    for dx in (-2, 2):
        pipe(hoses, (rx + dx, ry, rz), (rx + dx, ry, rz - reach), hose_r, hose)
        hoses.box([rx + dx - 1.5, ry - 1.5, rz - 1.5], [rx + dx + 1.5, ry + 1.5, rz], 'steel_dark')  # root collars
    pl = model.bone(name + '_plate', parent=name, pivot=(rx, ry, rz - reach))
    pl.box([rx - 4.5, ry - 3, rz - reach - 1.5], [rx + 4.5, ry + 3, rz - reach], plate)
    pl.box([rx - 4.5, ry - 3.5, rz - reach - 1.5], [rx + 4.5, ry - 3, rz - reach], 'hazard')
    for dx in (-3.5, 3.5):
        pl.box([rx + dx - 0.5, ry + 1.5, rz - reach - 2], [rx + dx + 0.5, ry + 2.5, rz - reach - 1.5], 'steel_dark')
    return hoses, pl


def umbilical_animations(model, name, drop_angle=35, seconds=1.2, prefix=''):
    """'connected' (level, plate on), 'release' (the plate kicks off and drops, the hoses swing down and hold)."""
    model.animation(prefix + 'connected', length=1.0, loop=True, bones={
        name: {'rotation': {0: [0, 0, 0]}}, name + '_plate': {'position': {0: [0, 0, 0]}}})
    model.animation(prefix + 'release', length=seconds, loop='hold_on_last_frame', bones={
        name + '_plate': {'position': {0: [0, 0, 0], seconds * 0.25: [0, 0.5, -3], seconds: [0, -10, -5]},
                          'rotation': {0: [0, 0, 0], seconds: [-40, 0, 0]}},
        name: {'rotation': {0: [0, 0, 0], seconds * 0.3: [0, 0, 0], seconds: [-drop_angle, 0, 0]}}})


def tower_segment(model, parent, kind, blocks, width=32, depth=32, x0=0, z0=0, bays_per_block=0.5,
                  mat='steel_frame', lamp_bones=False):
    """One section of a lattice service tower, `blocks` blocks tall on a width x depth footprint starting at
    (x0, z0) model px: 'base' adds a tiled footing with hazard edges and anchor plates, 'middle' is the bare
    lattice (stack it), 'top' closes the lattice and adds a mast with a lamp head (bones lamp_amber and lamp_cyan
    when lamp_bones; blink them with blink()). Returns the bone holding the section."""
    seg = model.bone(kind + '_segment', parent=parent, pivot=(x0 + width / 2, 0, z0 + depth / 2))
    h = blocks * 16
    bays = max(1, round(blocks * bays_per_block))
    y0 = 0
    if kind == 'base':
        seg.box([x0 - 2, 0, z0 - 2], [x0 + width + 2, 2, z0 + depth + 2], 'tiles',
                faces={'north': 'hazard', 'south': 'hazard', 'east': 'hazard', 'west': 'hazard'})
        for x in (x0 - 1, x0 + width - 3):
            for z in (z0 - 1, z0 + depth - 3):
                seg.box([x, 2, z], [x + 4, 3, z + 4], 'steel_dark')
        y0 = 2
    truss(seg, x0, z0, width, depth, y0, h - y0, bays, mat=mat, top_rail=(kind == 'top'))
    if kind == 'top':
        cx, cz = x0 + width / 2, z0 + depth / 2
        seg.box([cx - 1, h, cz - 1], [cx + 1, h + 24, cz + 1], mat)
        seg.box([cx - 3, h, cz - 3], [cx + 3, h + 1, cz + 3], 'steel_dark')
        if lamp_bones:
            for i, colour in enumerate(('amber', 'cyan')):
                lamp = model.bone(f'lamp_{colour}', parent=seg.name, pivot=(cx, h + 24 + i * 3, cz))
                lamp.box([cx - 1.5, h + 24 + i * 3, cz - 1.5], [cx + 1.5, h + 26 + i * 3, cz + 1.5], 'lens_' + colour)
    return seg


# ---------------------------------------------------------------------------------------------- flagship machines

def screen_bezel(model, bone, x0, x1, y0, y1, lens_x=None, handles=True):
    """The flagship instrument front (docs/FLAGSHIP_STYLE.md): proud white trim round a screen opening
    (x0 + 1 .. x1 - 1, y0 + 1 .. y1 - 1, the canvas draws the screen there) on the plane z 0..1, a graphite sill under
    it carrying the light rail, and optionally grab handles on stand-offs at both sides. The rail's lenses sit at
    lens_x (default: 2 px apart, centred), each a dark lens always plus the lit sets as bones the Java side switches:
    lights_on (cyan, running), chase_k / warn_k / fault_k (amber chase, amber no-power, red fault).
    Returns the number of lenses (for flagship_animations)."""
    if lens_x is None:
        n = max(1, int((x1 - x0 - 2) // 2))
        mid = (x0 + x1) / 2
        lens_x = [mid + (n - 1) - 2 * k for k in range(n)]
    bone.box([x0, y1 - 1, 0], [x1, y1, 1], 'panel_plain')
    bone.box([x0, y0 + 1, 0], [x0 + 1, y1 - 1, 1], 'panel_plain')
    bone.box([x1 - 1, y0 + 1, 0], [x1, y1 - 1, 1], 'panel_plain')
    bone.box([x0, y0, 0.25], [x1, y0 + 1, 1], 'graphite')
    ly = y0 + 0.5
    on = model.bone('lights_on', parent=bone.name, pivot=((x0 + x1) / 2, ly, 0.4))
    for k, cx in enumerate(lens_x):
        bone.box([cx - 0.5, ly - 0.35, 0.2], [cx + 0.5, ly + 0.35, 0.25], 'lens_dark', skip=('south',))
        on.box([cx - 0.5, ly - 0.35, 0.15], [cx + 0.5, ly + 0.35, 0.2], 'lens_cyan', skip=('south',))
        for kind, colour in (('chase', 'amber'), ('warn', 'amber'), ('fault', 'red')):
            b = model.bone(f'{kind}_{k}', parent=bone.name, pivot=(cx, ly, 0.1))
            b.box([cx - 0.5, ly - 0.35, 0.05], [cx + 0.5, ly + 0.35, 0.1], 'lens_' + colour, skip=('south',))
    if handles:
        for x in (x0 - 0.75, x1 - 0.25):
            bone.box([x, y0 + 2, -0.75], [x + 1, y0 + 6, 0.25], 'aluminium')
            bone.box([x, y0 + 2, 0.25], [x + 1, y0 + 3, 1], 'aluminium')
            bone.box([x, y0 + 5, 0.25], [x + 1, y0 + 6, 1], 'aluminium')
    return len(lens_x)


def flagship_animations(model, lenses, working, working_length=1.0, beacon='beacon'):
    """The animation set every flagship machine has (FLAGSHIP_STYLE.md; ProcessingMachineBlockEntity's controllers):
    'working' (the given bone tracks) and 'idle' on the machine controller; 'lights_working' (amber chase along the
    rail), 'lights_no_power' (amber blink), 'lights_fault' (fast red blink) and 'lights_off' on the lights controller;
    'beacon' (a short flash every two seconds)."""
    model.animation('working', length=working_length, loop=True, bones=working)
    model.animation('idle', length=1.0, loop=True, bones={})
    step = 0.12
    chase = {}
    for k in range(lenses):
        t1 = (k + 1) * step
        end = lenses * step
        if k == 0:
            keys = {0: [1, 1, 1], round(t1 - 0.001, 3): [1, 1, 1], round(t1, 3): [0, 0, 0], end: [0, 0, 0]}
        else:
            keys = {0: [0, 0, 0], round(k * step - 0.001, 3): [0, 0, 0], round(k * step, 3): [1, 1, 1],
                    round(t1 - 0.001, 3): [1, 1, 1],
                    round(t1, 3): [0, 0, 0], end: [0, 0, 0]}
        chase[f'chase_{k}'] = {'scale': keys}
    model.animation('lights_working', length=lenses * step, loop=True, bones=chase)

    def blinking(prefix, period):
        half = period / 2
        return {f'{prefix}_{k}': {'scale': {0: [1, 1, 1], round(half - 0.001, 3): [1, 1, 1], half: [0, 0, 0],
                                            round(period - 0.001, 3): [0, 0, 0]}} for k in range(lenses)}
    model.animation('lights_no_power', length=1.0, loop=True, bones=blinking('warn', 1.0))
    model.animation('lights_fault', length=0.5, loop=True, bones=blinking('fault', 0.5))
    model.animation('lights_off', length=1.0, loop=True, bones={})
    if beacon:
        model.animation('beacon', length=2.0, loop=True, bones={
            beacon: {'scale': {0: [1, 1, 1], 0.2: [1, 1, 1], 0.201: [0, 0, 0], 1.999: [0, 0, 0]}}})


def flywheel(model, name, parent, centre, radius, width=1.0, rim=1.0, spokes=4, rim_mat='steel_dark',
             spoke_mat='aluminium', weight_mat='hazard'):
    """A spoked flywheel turning about the x axis: a bone `name` pivoting at centre (x, y, z) holding an octagonal
    rim (eight segments), `spokes` spokes, a hub and a hazard-striped balance weight on the rim so the turning reads
    at a glance. width: along x. Spin it with a rotation track on x."""
    cx, cy, cz = centre
    w = model.bone(name, parent=parent, pivot=(cx, cy, cz))
    x0, x1 = cx - width / 2, cx + width / 2
    seg = radius * 0.8284          # 2 r tan(22.5): the side of the octagon on radius r
    for k in range(8):
        w.box([x0, cy + radius - rim, cz - seg / 2 - 0.05], [x1, cy + radius, cz + seg / 2 + 0.05], rim_mat,
              rotation=[k * 45, 0, 0], pivot=[cx, cy, cz])
    inner = radius - rim
    for k in range(spokes):
        w.box([x0 + 0.15, cy - inner, cz - 0.4], [x1 - 0.15, cy + inner, cz + 0.4], spoke_mat,
              rotation=[k * 180 / spokes, 0, 0], pivot=[cx, cy, cz])
    w.box([x0 - 0.25, cy - 1, cz - 1], [x1 + 0.25, cy + 1, cz + 1], rim_mat)
    w.box([x0 - 0.1, cy + inner - 1.2, cz - 1.2], [x1 + 0.1, cy + inner, cz + 1.2], weight_mat)
    return w


def octagon(bone, centre, y0, y1, apothem, mat, faces=None):
    """A regular octagonal prism standing on y0 (centre (x, z), `apothem` from the axis to each flat side), built
    exactly as the union of four slabs: two axis-aligned and two turned 45 degrees about y, each 2 * apothem long
    and as wide as one side of the octagon, so their corners are the octagon's corners."""
    cx, cz = centre
    a = apothem
    h = a * 0.41421          # half a side: apothem * tan(22.5)
    bone.box([cx - a, y0, cz - h], [cx + a, y1, cz + h], mat, faces=faces)
    bone.box([cx - h, y0, cz - a], [cx + h, y1, cz + a], mat, faces=faces)
    for ang in (45, -45):
        bone.box([cx - a, y0, cz - h], [cx + a, y1, cz + h], mat, faces=faces, rotation=[0, ang, 0],
                 pivot=[cx, y0, cz])
