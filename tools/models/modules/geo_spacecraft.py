"""The spacecraft (content/spaceflight) as a GeckoLib model built by sbgeo.

Model space in Java block-model pixels, 16 per block: the nose points north (z 0) and the craft lies along +z, centred
on x = 8, its axis 24 px above the entity's feet. From the nose back:
  docking port      aluminium collar and hatch ring
  crew capsule      a stepped cone in off-white panels, two side windows, a thin heat-shield ring at its base
  service module    an octagonal drum (two square boxes, one turned 45°) in white panels with a gold foil band,
                    four RCS quads at 45°, a high-gain antenna, and two solar wings on booms
  engine            thrust structure and a stepped bell
Bones the Java side drives (client/spaceflight/ShipGeoModel):
  flame             the exhaust plume, shown only while the engine fires (glowing)
  rcs_glow          small glowing puffs at the RCS quads, shown with the flame
"""
from sbgeo import Model
from sbgeo import materials

NAME = 'spacecraft'
CX, CY = 8.0, 24.0
# the hull is modelled from the nose at z 0; it is written shifted so the service module's middle (z 52) lands on the
# entity's position (model z 8 is the entity's centre)
SHIFT = 44


def _centered(bone, half_x, half_y, z0, z1, mat, **kw):
    return bone.box([CX - half_x, CY - half_y, z0], [CX + half_x, CY + half_y, z1], mat, **kw)


def flame(c):
    """Exhaust: white-hot core fading to orange at the edges, all of it glowing."""
    w, h = c.cv.w, c.cv.h
    for y in range(h):
        for x in range(w):
            dx = abs((x + 0.5) / w - 0.5) * 2
            t = y / max(1, h - 1)
            k = min(1.0, dx * 0.8 + t * 0.5)
            col = (255, int(250 - 120 * k), int(220 - 200 * k), 255)
            c.cv[x, y] = col
            c.glow[x, y] = col


def solar(c):
    """Solar cells: dark blue cells in a thin silver grid."""
    w, h = c.cv.w, c.cv.h
    cell = max(2, c.px(3))
    for y in range(h):
        for x in range(w):
            grid = x % cell == 0 or y % cell == 0
            c.cv[x, y] = (150, 158, 168, 255) if grid else ((34, 52, 96, 255) if (x // cell + y // cell) % 2 else (40, 60, 108, 255))


def generate():
    m = Model(NAME, density=2, atlas_width=512)
    materials.standard(m)
    m.material('flame', flame, smooth=0, f0=0)
    m.material('solar', solar, smooth=200, f0=40)
    root = m.bone('root', pivot=(CX, 0, 56))

    # ---- docking port at the nose
    _centered(root, 6, 6, -3, 0, 'aluminium')
    _centered(root, 4, 4, -4, -3, 'steel_dark')

    # ---- crew capsule: a stepped cone, windows on both flanks
    for (z0, z1, half) in ((0, 6, 10), (6, 12, 13.5), (12, 18, 17), (18, 24, 20), (24, 28, 22)):
        _centered(root, half, half, z0, z1, 'offwhite')
    for side in (-1, 1):
        x = CX + side * 17.2
        root.box([min(x, x + side * 0.6), CY + 2, 13], [max(x, x + side * 0.6), CY + 6, 17], 'glass')
    # heat-shield ring
    _centered(root, 23, 23, 28, 30, 'tiles')

    # ---- service module: octagonal drum
    _centered(root, 21, 21, 30, 80, 'panel', skip=('north',))
    _centered(root, 21, 21, 30, 80, 'panel', skip=('north',), rotation=(0, 0, 45), pivot=(CX, CY, 55))
    _centered(root, 21.5, 21.5, 70, 76, 'foil')
    _centered(root, 21.5, 21.5, 70, 76, 'foil', rotation=(0, 0, 45), pivot=(CX, CY, 73))
    # RCS quads at 45 degrees, near the front of the module
    rcs = m.bone('rcs_glow', parent='root', pivot=(CX, CY, 40))
    import math
    for k in range(4):
        a = math.radians(45 + 90 * k)
        px, py = CX + math.cos(a) * 21, CY + math.sin(a) * 21
        root.box([px - 2, py - 2, 38], [px + 2, py + 2, 44], 'aluminium')
        for dz in (-1, 1):
            root.box([px - 0.75, py - 0.75, 41 + dz * 3.2 - 0.75], [px + 0.75, py + 0.75, 41 + dz * 3.2 + 0.75], 'steel_dark')
        rcs.box([px - 0.6, py - 0.6, 34.5], [px + 0.6, py + 0.6, 36], 'flame')
    # high-gain antenna on a short mast (top)
    root.box([CX - 0.75, CY + 21, 60], [CX + 0.75, CY + 27, 61.5], 'aluminium')
    root.box([CX - 4, CY + 27, 58], [CX + 4, CY + 28, 63.5], 'offwhite')
    # solar wings on booms, port and starboard
    for side in (-1, 1):
        x0 = CX + side * 21
        x1 = CX + side * 30
        root.box([min(x0, x1), CY - 0.75, 54], [max(x0, x1), CY + 0.75, 56], 'aluminium')
        xa, xb = CX + side * 30, CX + side * 76
        root.box([min(xa, xb), CY - 0.5, 46], [max(xa, xb), CY + 0.5, 64], 'solar')

    # ---- engine: thrust structure and a stepped bell
    _centered(root, 13, 13, 80, 84, 'steel_dark')
    for (z0, z1, half) in ((84, 89, 7), (89, 94, 9.5), (94, 99, 12), (99, 103, 14)):
        _centered(root, half, half, z0, z1, 'graphite', skip=('south',))

    # ---- exhaust plume, shown while the engine fires
    plume = m.bone('flame', parent='root', pivot=(CX, CY, 103))
    _centered(plume, 11, 11, 103, 115, 'flame')
    _centered(plume, 8, 8, 115, 130, 'flame')
    _centered(plume, 5, 5, 130, 146, 'flame')

    # centre the hull lengthwise on the entity (its hitbox and seats sit about its middle)
    for b in m.bones:
        b.pivot[2] -= SHIFT
        for c in b.cubes:
            c.fr = [c.fr[0], c.fr[1], c.fr[2] - SHIFT]
            c.to = [c.to[0], c.to[1], c.to[2] - SHIFT]
            if c.pivot:
                c.pivot = [c.pivot[0], c.pivot[1], c.pivot[2] - SHIFT]
    m.write()
