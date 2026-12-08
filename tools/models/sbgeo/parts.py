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
