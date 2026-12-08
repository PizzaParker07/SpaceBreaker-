"""Rocketry: rocket part models (3D in hand / on the rocket, 2D icon in the GUI).

Every axial part is a stack of "pixel-circle" prisms: a round body built from a few axis-aligned
boxes whose union is a chunky pixel-art circle (no rotated boxes, whole pixels only, like vanilla).
The body is 32 px (two blocks) across, centred on x = z = 8; y = 0 is the bottom of the part.

UVs are projected the way vanilla projects auto-UVs onto blocks, so a part's texture sheet is simply
a set of orthographic views of the part:

  axial parts (64x64 sheet)            radial parts (64x64 sheet, mounted on the north side)
    side   (0,0)   32 x 32  any side     front   (0,0)   32 x 48  north/south view, y in [-16, 32]
    top    (32,0)  32 x 32  from above   profile (32,0)  16 x 48  east/west view,  z in [-16, 0]
    bottom (32,32) 32 x 32  from below   top     (0,48)  32 x 16  from above
    aux    (0,32)  32 x 32  extra view   bottom  (32,48) 32 x 16  from below

The texture painter (tools/textures/modules/rocketry.py) imports PARTS from here, so geometry and
texture always agree.
"""
import math

from sbmodels.common import *  # noqa: F401,F403

SHEET = 64
TEX = 'spacebreaker:block/rocket/'


def circle_boxes(r, step=1):
    """Half-extents (hx, hz) of boxes whose union is a pixel circle of radius r (in px).
    step = 2 draws the circle on a 2-px grid (chunkier, fewer boxes) for big radii."""
    rr = r / step
    rows = int(math.ceil(rr))
    widths = []
    for k in range(rows):
        w = math.sqrt(max(0.0, rr * rr - (k + 0.5) ** 2))
        widths.append(max(1, int(round(w))))
    boxes = []
    for w in sorted(set(widths), reverse=True):
        hz = sum(1 for x in widths if x >= w)
        boxes.append((w * step, hz * step))
    return boxes


def _uv(u0, v0, u1, v1):
    k = 16.0 / SHEET
    return [round(u0 * k, 4), round(v0 * k, 4), round(u1 * k, 4), round(v1 * k, 4)]


AXIAL_REGIONS = {'side': (0, 0), 'top': (32, 0), 'bottom': (32, 32), 'aux': (0, 32)}


def axial_uv(face, fr, to, region='side', top_region='top', bottom_region='bottom'):
    """Projected UV of a face of an axial part (see module docstring). Side regions use v = 32 - y."""
    x0, y0, z0 = fr
    x1, y1, z1 = to
    if face in ('north', 'south', 'east', 'west'):
        ox, oy = AXIAL_REGIONS[region]
        v0, v1 = 32 - y1, 32 - y0
        if face == 'north':
            u0, u1 = 24 - x1, 24 - x0
        elif face == 'south':
            u0, u1 = x0 + 8, x1 + 8
        elif face == 'east':
            u0, u1 = 24 - z1, 24 - z0
        else:
            u0, u1 = z0 + 8, z1 + 8
    elif face == 'up':
        ox, oy = AXIAL_REGIONS[top_region]
        u0, u1, v0, v1 = x0 + 8, x1 + 8, z0 + 8, z1 + 8
    else:
        ox, oy = AXIAL_REGIONS[bottom_region]
        u0, u1, v0, v1 = x0 + 8, x1 + 8, 24 - z1, 24 - z0
    return _uv(ox + u0, oy + v0, ox + u1, oy + v1)


RADIAL_REGIONS = {'front': (0, 0), 'profile': (32, 0), 'top': (0, 48), 'bottom': (32, 48)}


def radial_uv(face, fr, to):
    """Projected UV of a face of a radial part (north side, z in [-16, 0], y in [-16, 32])."""
    x0, y0, z0 = fr
    x1, y1, z1 = to
    if face in ('north', 'south'):
        ox, oy = RADIAL_REGIONS['front']
        v0, v1 = 32 - y1, 32 - y0
        u0, u1 = (24 - x1, 24 - x0) if face == 'north' else (x0 + 8, x1 + 8)
    elif face in ('east', 'west'):
        ox, oy = RADIAL_REGIONS['profile']
        v0, v1 = 32 - y1, 32 - y0
        u0, u1 = (-z1, -z0) if face == 'east' else (z0 + 16, z1 + 16)
    elif face == 'up':
        ox, oy = RADIAL_REGIONS['top']
        u0, u1, v0, v1 = x0 + 8, x1 + 8, z0 + 16, z1 + 16
    else:
        ox, oy = RADIAL_REGIONS['bottom']
        u0, u1, v0, v1 = x0 + 8, x1 + 8, -z1, -z0
    return _uv(ox + u0, oy + v0, ox + u1, oy + v1)


ALL_FACES = ('north', 'south', 'east', 'west', 'up', 'down')
SIDES = ('north', 'south', 'east', 'west')


def box(fr, to, faces=ALL_FACES, radial=False, **regions):
    el = {'from': [round(v, 4) for v in fr], 'to': [round(v, 4) for v in to], 'faces': {}}
    for f in faces:
        uv = radial_uv(f, fr, to) if radial else axial_uv(f, fr, to, **regions)
        el['faces'][f] = {'texture': '#tex', 'uv': uv}
    return el


def prism(y0, y1, r, step=None, top=True, bottom=True, **regions):
    """Round body of radius r between y0 and y1."""
    if step is None:
        step = 2 if r >= 12 else 1
    faces = SIDES + (('up',) if top else ()) + (('down',) if bottom else ())
    els = []
    for hx, hz in circle_boxes(r, step):
        els.append(box([8 - hx, y0, 8 - hz], [8 + hx, y1, 8 + hz], faces, **regions))
    return els


# ----------------------------------------------------------------------------- axial parts

def tank(h):
    return prism(0, h, 16)


def kerosene_engine():
    els = []
    els += prism(16, 20, 16)                              # thrust structure / aft skirt
    els += prism(13, 16, 7, top=False)                    # thrust cone + gimbal
    els += prism(12, 13, 4, top=False, bottom=False)      # throat
    els += prism(10, 12, 5, top=False, bottom=False)      # short sea-level bell
    els += prism(7, 10, 7, top=False, bottom=False)
    els += prism(3, 7, 8, top=False, bottom=False)
    els += prism(0, 3, 9, top=False)
    # turbopump and gas generator exhaust on the side (aux view)
    els.append(box([13, 9, 5], [17, 15, 9], region='aux', top_region='top', bottom_region='bottom'))
    els.append(box([14, 4, 6], [16, 9, 8], region='aux'))
    return els


def vacuum_engine():
    els = []
    els += prism(24, 28, 16)                              # mount ring
    els += prism(21, 24, 7, top=False)                    # thrust cone
    els += prism(19, 21, 4, top=False, bottom=False)      # throat
    els += prism(16, 19, 6, top=False, bottom=False)      # long vacuum bell
    els += prism(12, 16, 8, top=False, bottom=False)
    els += prism(8, 12, 10, top=False, bottom=False)
    els += prism(4, 8, 12, top=False, bottom=False)
    els += prism(0, 4, 13, top=False)
    els.append(box([13, 19, 5], [17, 24, 9], region='aux'))
    return els


def methalox_engine():
    """Methane sea-level engine: compact steel bell, two turbopumps (one each for methane and oxygen)."""
    els = []
    els += prism(16, 20, 16)                              # thrust structure / aft skirt
    els += prism(14, 16, 6, top=False)                    # powerhead
    els += prism(12, 14, 4, top=False, bottom=False)      # throat
    els += prism(9, 12, 6, top=False, bottom=False)       # regeneratively cooled bell
    els += prism(5, 9, 7, top=False, bottom=False)
    els += prism(2, 5, 8, top=False, bottom=False)
    els += prism(0, 2, 9, top=False)
    els.append(box([13, 10, 5], [17, 16, 9], region='aux', top_region='top', bottom_region='bottom'))
    els.append(box([-1, 10, 7], [3, 16, 11], region='aux', top_region='top', bottom_region='bottom'))
    return els


def methalox_vacuum_engine():
    """Methane vacuum engine: very wide bell with a dark radiatively cooled extension."""
    els = []
    els += prism(26, 30, 16)                              # mount ring
    els += prism(23, 26, 6, top=False)                    # powerhead
    els += prism(21, 23, 4, top=False, bottom=False)      # throat
    els += prism(18, 21, 7, top=False, bottom=False)
    els += prism(14, 18, 9, top=False, bottom=False)
    els += prism(10, 14, 11, top=False, bottom=False)
    els += prism(5, 10, 13, top=False, bottom=False)
    els += prism(0, 5, 14, top=False)
    els.append(box([13, 21, 5], [17, 26, 9], region='aux'))
    els.append(box([-1, 21, 7], [3, 26, 11], region='aux'))
    return els


def hydrolox_engine():
    """Hydrogen sea-level engine: a large regeneratively cooled bell under a tall powerhead with two preburners."""
    els = []
    els += prism(18, 22, 16)                              # thrust structure
    els += prism(15, 18, 6, top=False)                    # powerhead
    els += prism(13, 15, 4, top=False, bottom=False)      # throat
    els += prism(10, 13, 6, top=False, bottom=False)
    els += prism(6, 10, 8, top=False, bottom=False)
    els += prism(3, 6, 9, top=False, bottom=False)
    els += prism(0, 3, 10, top=False)
    els.append(box([13, 12, 5], [17, 18, 9], region='aux', top_region='top', bottom_region='bottom'))
    els.append(box([-1, 12, 7], [3, 18, 11], region='aux', top_region='top', bottom_region='bottom'))
    return els


def hydrolox_vacuum_engine():
    """Hydrogen vacuum engine: small and light, with a long slender gold-coloured nozzle extension."""
    els = []
    els += prism(26, 30, 16)                              # mount ring
    els += prism(23, 26, 5, top=False)                    # pump and injector
    els += prism(21, 23, 3, top=False, bottom=False)      # throat
    els += prism(17, 21, 5, top=False, bottom=False)
    els += prism(12, 17, 7, top=False, bottom=False)
    els += prism(6, 12, 9, top=False, bottom=False)
    els += prism(0, 6, 12, top=False)
    els.append(box([12, 22, 6], [15, 26, 9], region='aux'))
    return els


# the nuclear thermal engine's bell, (from y, to y, radius) from the exit up to the throat
NTR_BELL = [(y, y + 1, r) for y, r in enumerate([11, 10, 9, 8, 8, 7, 6, 6, 5, 5, 4, 4])]   # flares towards the exit


def nuclear_thermal_engine():
    """Nuclear thermal engine: thick shadow shield, cylindrical reactor with coolant pipes, a smooth bell."""
    els = []
    els += prism(28, 32, 16)                              # mount ring
    els += prism(24, 28, 13, top=False)                   # tungsten shadow shield
    els += prism(14, 24, 8, top=False, bottom=False)      # reactor vessel
    els += prism(12, 14, 4, top=False, bottom=False)      # nozzle throat
    for y0, y1, r in NTR_BELL:                            # regeneratively cooled bell: an even octagon per row, so the
        k = round(r * 0.42, 1)                            # facets line up from throat to exit; ledges in copper (top view)
        faces = SIDES + ('up',) + (('down',) if y0 == 0 else ())
        els.append(box([8 - r, y0, 8 - k], [8 + r, y1, 8 + k], faces))
        els.append(box([8 - k, y0, 8 - r], [8 + k, y1, 8 + r], faces))
        d = round(r * 0.71, 1)
        els.append(box([8 - d, y0, 8 - d], [8 + d, y1, 8 + d], faces))
    # four hydrogen coolant pipes running down the outside of the vessel
    for fr, to in (([7.5, 12, -1], [8.5, 24, 0]), ([7.5, 12, 16], [8.5, 24, 17]),
                   ([-1, 12, 7.5], [0, 24, 8.5]), ([16, 12, 7.5], [17, 24, 8.5])):
        els.append(box(fr, to, region='aux'))
    return els


def _wings(y0, y1):
    """Two solar panel wings on short booms (aux view), spanning the full two-block width."""
    return [
        box([-8, y0, 7.5], [0, y1, 8.5], region='aux', top_region='aux', bottom_region='aux'),
        box([16, y0, 7.5], [24, y1, 8.5], region='aux', top_region='aux', bottom_region='aux'),
        box([0, (y0 + y1) / 2 - 0.5, 7.5], [2, (y0 + y1) / 2 + 0.5, 8.5]),
        box([14, (y0 + y1) / 2 - 0.5, 7.5], [16, (y0 + y1) / 2 + 0.5, 8.5]),
    ]


def comm_satellite():
    """Communications relay: gold-foil bus, a big dish on top and two solar wings."""
    els = []
    els += prism(0, 3, 7)                                  # launch adapter ring
    els.append(box([2, 3, 2], [14, 17, 14]))               # bus
    els += prism(17, 19, 9, bottom=True)                   # dish
    els += prism(19, 20, 6, bottom=False)
    els.append(box([7.5, 20, 7.5], [8.5, 24, 8.5]))         # feed horn mast
    els.append(box([6.5, 23, 6.5], [9.5, 24, 9.5]))
    els += _wings(6, 15)
    return els


def observation_satellite():
    """Observation satellite: a telescope looking down out of the bottom, bus, wings and a small antenna."""
    els = []
    els += prism(0, 9, 5)                                  # telescope tube (aperture at the bottom)
    els += prism(8, 10, 7)                                 # telescope collar
    els.append(box([3, 10, 3], [13, 21, 13]))              # bus
    els.append(box([7, 21, 7], [9, 24, 9]))                # antenna mast
    els += prism(23, 24, 3, bottom=True)
    els += _wings(12, 20)
    return els


def space_probe():
    """Lander probe: round gold body on four legs, a dish and an instrument mast."""
    els = []
    els += prism(5, 12, 9)                                 # body
    els += prism(12, 13, 7, bottom=False)                  # deck
    els += prism(14, 15, 5)                                # dish
    els.append(box([7.5, 13, 7.5], [8.5, 14, 8.5]))
    els.append(box([12, 13, 3], [13, 20, 4]))              # instrument mast
    els.append(box([11, 19, 2], [14, 20, 5]))              # camera head
    for lx, lz in ((-2.5, 7.5), (17.5, 7.5), (7.5, -2.5), (7.5, 17.5)):   # legs and foot pads
        els.append(box([lx, 1, lz], [lx + 1, 6, lz + 1]))
        els.append(box([lx - 0.5, 0, lz - 0.5], [lx + 1.5, 1, lz + 1.5]))
    return els


def cargo_module():
    """Cargo module: a pressurised can with a launch adapter below and a docking hatch on top."""
    els = []
    els += prism(0, 2, 10)                                 # launch adapter
    els += prism(2, 20, 16)                                # cargo can
    els += prism(20, 22, 8)                                # docking hatch
    return els


def station_core_part():
    """Station core module, folded for launch: adapter, a tall pressurised can, the roof docking ring on top."""
    els = []
    els += prism(0, 2, 10)                                 # launch adapter
    els += prism(2, 28, 16)                                # the folded core
    els += prism(28, 31, 8)                                # docking ring
    return els


def docking_module_part():
    """Docking module, folded for launch: adapter, tunnel can, the docking ring on its nose."""
    els = []
    els += prism(0, 2, 10)
    els += prism(2, 20, 14)
    els += prism(20, 23, 8)
    return els


def station_can_part(height, width, ring=8):
    """A folded station module: launch adapter, a pressurised can, a docking ring on top."""
    return prism(0, 2, 10) + prism(2, height - 3, width) + prism(height - 3, height, ring)


def solar_wings_part():
    """Folded solar wings: adapter, the folded panel stack, a short boom cap."""
    return prism(0, 2, 10) + prism(2, 16, 12) + prism(16, 18, 6)


def decoupler():
    return prism(0, 3, 16)


def interstage():
    return prism(0, 28, 16)


def heat_shield():
    return prism(1, 3, 16) + prism(0, 1, 14, top=False)


CAPSULE_PROFILE = [(0, 4, 16), (4, 8, 15), (8, 12, 14), (12, 16, 12), (16, 20, 11), (20, 23, 9), (23, 26, 7)]


def crew_capsule():
    els = []
    for y0, y1, r in CAPSULE_PROFILE:
        # the front (north) side uses the aux view: hatch and window
        for hx, hz in circle_boxes(r, 2 if r >= 12 else 1):
            fr, to = [8 - hx, y0, 8 - hz], [8 + hx, y1, 8 + hz]
            el = box(fr, to, ('south', 'east', 'west', 'up', 'down'))
            el['faces']['north'] = {'texture': '#tex', 'uv': axial_uv('north', fr, to, region='aux')}
            els.append(el)
    return els


LARGE_CAPSULE_PROFILE = [(0, 6, 16), (6, 12, 15), (12, 17, 14), (17, 22, 12), (22, 26, 10), (26, 29, 8), (29, 32, 6)]


def crew_capsule_large():
    """Three-seat capsule: taller, with three windows on the front (aux view) and a docking port on top."""
    els = []
    for y0, y1, r in LARGE_CAPSULE_PROFILE:
        for hx, hz in circle_boxes(r, 2 if r >= 12 else 1):
            fr, to = [8 - hx, y0, 8 - hz], [8 + hx, y1, 8 + hz]
            el = box(fr, to, ('south', 'east', 'west', 'up', 'down'))
            el['faces']['north'] = {'texture': '#tex', 'uv': axial_uv('north', fr, to, region='aux')}
            els.append(el)
    return els


def parachute():
    return prism(0, 5, 6) + prism(5, 6, 4, bottom=False)


NOSE_PROFILE = [(0, 4, 16), (4, 8, 15), (8, 11, 13), (11, 14, 11), (14, 17, 9), (17, 20, 6), (20, 22, 4), (22, 24, 2)]


def nose_cone():
    els = []
    for y0, y1, r in NOSE_PROFILE:
        els += prism(y0, y1, r, top=True, bottom=(y0 == 0))
    return els


# ----------------------------------------------------------------------------- radial parts (north side)

def fins():
    """Swept delta fin; root along the body (z = -8), tip 8 px out. y = 0 is the top of the engine."""
    els = []
    for z0, z1, y0, y1 in [(-10, -8, -4, 16), (-12, -10, -7, 12), (-14, -12, -10, 8), (-16, -14, -12, 4)]:
        els.append(box([7, y0, z0], [9, y1, z1], radial=True))
    return els


def grid_fins():
    """Hinge bracket and a lattice paddle; y = 0 is the top of the stage."""
    return [
        box([6, -6, -10], [10, -2, -8], radial=True),
        box([3, -4, -16], [13, -2, -10], radial=True),
    ]


def landing_legs():
    """Folded leg: strut, knee brace and foot pad; y = 0 is the bottom of the stage (offset in the renderer)."""
    return [
        box([6.5, -14, -10], [9.5, 18, -8], radial=True),     # main strut
        box([7, 16, -9], [9, 20, -8], radial=True),           # hinge block
        box([5, -16, -11], [11, -14, -8], radial=True),       # foot pad
    ]


def rcs_thrusters():
    """Quad thruster block; y = 0 is the top of the stage."""
    return [
        box([6, -7, -11], [10, -3, -8], radial=True),          # pod
        box([5, -6, -10], [6, -4, -9], radial=True),           # side nozzles
        box([10, -6, -10], [11, -4, -9], radial=True),
        box([7, -3, -10], [9, -2, -9], radial=True),           # up/down nozzles
        box([7, -8, -10], [9, -7, -9], radial=True),
    ]


# name: (geometry, radial)
PARTS = {
    'fuel_tank_small': (lambda: tank(16), False),
    'fuel_tank_medium': (lambda: tank(24), False),
    'fuel_tank_large': (lambda: tank(32), False),
    'fuel_tank_small_insulated': (lambda: tank(16), False),
    'fuel_tank_medium_insulated': (lambda: tank(24), False),
    'fuel_tank_large_insulated': (lambda: tank(32), False),
    'kerosene_engine': (kerosene_engine, False),
    'vacuum_engine': (vacuum_engine, False),
    'methalox_engine': (methalox_engine, False),
    'methalox_vacuum_engine': (methalox_vacuum_engine, False),
    'hydrolox_engine': (hydrolox_engine, False),
    'hydrolox_vacuum_engine': (hydrolox_vacuum_engine, False),
    'nuclear_thermal_engine': (nuclear_thermal_engine, False),
    'comm_satellite': (comm_satellite, False),
    'observation_satellite': (observation_satellite, False),
    'space_probe': (space_probe, False),
    'cargo_module': (cargo_module, False),
    'station_core_module': (station_core_part, False),
    'docking_module': (docking_module_part, False),
    'habitation_module': (lambda: station_can_part(30, 16), False),
    'airlock_module': (lambda: station_can_part(20, 12), False),
    'solar_wings': (solar_wings_part, False),
    'shipyard_module': (lambda: station_can_part(32, 14, 10), False),
    'decoupler': (decoupler, False),
    'interstage': (interstage, False),
    'heat_shield': (heat_shield, False),
    'crew_capsule': (crew_capsule, False),
    'crew_capsule_large': (crew_capsule_large, False),
    'parachute': (parachute, False),
    'nose_cone': (nose_cone, False),
    'fins': (fins, True),
    'grid_fins': (grid_fins, True),
    'landing_legs': (landing_legs, True),
    'rcs_thrusters': (rcs_thrusters, True),
}

# Display transforms: parts are two blocks wide, so they are shrunk in hand, on the ground and in frames.
PART_DISPLAY = {
    'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.22, 0.22, 0.22]},
    'thirdperson_lefthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.22, 0.22, 0.22]},
    'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 2, 0], 'scale': [0.24, 0.24, 0.24]},
    'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, 2, 0], 'scale': [0.24, 0.24, 0.24]},
    'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.2, 0.2, 0.2]},
    'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.4, 0.4, 0.4]},
    'head': {'rotation': [0, 0, 0], 'translation': [0, 13, 0], 'scale': [0.4, 0.4, 0.4]},
}


def part_models():
    for name, (geo, radial) in PARTS.items():
        tex = TEX + name
        write(f'models/item/{name}_3d.json', {
            'parent': 'minecraft:block/block',
            'textures': {'tex': tex, 'particle': tex},
            'elements': geo(),
            'display': PART_DISPLAY,
        })
        write(f'models/item/{name}_icon.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': i(name)}})
        write(f'models/item/{name}.json', {
            'loader': 'neoforge:separate_transforms',
            'gui_light': 'front',
            'base': {'parent': i(name + '_3d')},
            'perspectives': {'gui': {'parent': i(name + '_icon')}},
        })


def generate():
    part_models()
    generated_item('rocket')


# ----------------------------------------------------------------------------- launch facility and machines

def facing_states(name, model, extra=None):
    """Horizontal facing blockstate (model authored facing north)."""
    variants = {}
    for facing, rot in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        if extra:
            for k, v in extra.items():
                variants[f'facing={facing},{k}'] = {'model': v, 'y': rot} if rot else {'model': v}
        else:
            variants[f'facing={facing}'] = {'model': model, 'y': rot} if rot else {'model': model}
    write(f'blockstates/{name}.json', {'variants': variants})


def el(fr, to, tex, faces=ALL_FACES, uv=None, rot=None, light=None, shade=True):
    e = {'from': fr, 'to': to, 'faces': {}}
    for f in faces:
        t = tex[f] if isinstance(tex, dict) else tex
        face = {'texture': '#' + t}
        if uv and f in uv:
            face['uv'] = uv[f]
        e['faces'][f] = face
    if rot:
        e['rotation'] = rot
    if light:
        e['neoforge_data'] = {'block_light': light, 'sky_light': light, 'ambient_occlusion': False}
    if not shade:
        e['shade'] = False
    return e


def launch_facility():
    # pad plating and trench grate: plain cubes
    # concrete slabs that vary: plain (turned four ways), sooty, cracked, burnt, an anchor plate
    pad_variants = []
    for v, weight in ((0, 8), (1, 3), (2, 2), (3, 1), (4, 1)):
        name = 'launch_pad' if v == 0 else f'launch_pad_{v}'
        if v:
            write(f'models/block/{name}.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
                'top': b(f'launch_pad_top_{v}'), 'side': b('launch_pad_side'), 'bottom': b('launch_pad_side')}})
        for rot in (0, 90, 180, 270):
            entry = {'model': b(name), 'weight': weight}
            if rot:
                entry['y'] = rot
            pad_variants.append(entry)
    write('blockstates/launch_pad.json', {'variants': {'': pad_variants}})
    write('models/block/launch_pad.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        'top': b('launch_pad_top'), 'side': b('launch_pad_side'), 'bottom': b('launch_pad_side')}})
    write('models/item/launch_pad.json', {'parent': b('launch_pad')})

    write('blockstates/flame_trench.json', {'variants': {'': {'model': b('flame_trench')}}})
    write('models/block/flame_trench.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        'top': b('flame_trench_top'), 'side': b('flame_trench_side'), 'bottom': b('launch_pad_side')}})
    write('models/item/flame_trench.json', {'parent': b('flame_trench')})

    write('blockstates/service_tower.json', {'variants': {'': {'model': b('service_tower')}}})
    # a steel truss: corner posts, girders at the floor, X bracing on every side and an open grating floor
    full = [0, 0, 16, 16]
    tower = []
    for x0, z0 in ((0, 0), (14, 0), (0, 14), (14, 14)):
        tower.append(el([x0, 0, z0], [x0 + 2, 16, z0 + 2], 'beam'))
    for fr, to in (([2, 0, 0], [14, 2, 2]), ([2, 0, 14], [14, 2, 16]), ([0, 0, 2], [2, 2, 14]), ([14, 0, 2], [16, 2, 14])):
        tower.append(el(fr, to, 'beam', uv={f: [0, 7, 16, 9] for f in ('north', 'south', 'east', 'west')}))
    for fr, to, faces in (([2, 2, 1], [14, 16, 1], ('north', 'south')), ([2, 2, 15], [14, 16, 15], ('north', 'south')),
                          ([1, 2, 2], [1, 16, 14], ('east', 'west')), ([15, 2, 2], [15, 16, 14], ('east', 'west'))):
        tower.append(el(fr, to, 'brace', faces=faces, uv={f: full for f in faces}))
    tower.append(el([2, 1.5, 2], [14, 1.5, 14], 'grate', faces=('up', 'down'), uv={'up': full, 'down': full}))
    write('models/block/service_tower.json', {
        'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout', 'ambientocclusion': False,
        'textures': {'beam': b('tower_beam'), 'brace': b('tower_brace'), 'grate': b('tower_grate'), 'particle': b('tower_beam')},
        'elements': tower})
    write('models/item/service_tower.json', {'parent': b('service_tower')})

    # crew access arm: hinge housing (block) + walkway (drawn by the block entity renderer)
    tex = {'steel': b('tower_steel'), 'orange': b('service_tower_paint'), 'grate': b('crew_arm_walkway'),
           'rail': b('crew_arm_rail'), 'panel': b('crew_arm_panel'), 'particle': b('tower_steel')}
    housing = [
        el([2, 0, 10], [14, 2, 16], 'steel'),
        el([2, 2, 12], [6, 14, 16], 'orange'),
        el([3, 14, 11], [5, 16, 13], 'steel'),
        el([10, 2, 13], [14, 6, 16], 'steel'),
    ]
    for state, model in (('extended=true', 'crew_access_arm'), ('extended=false', 'crew_access_arm')):
        pass
    write('models/block/crew_access_arm.json', {'parent': 'minecraft:block/block', 'textures': tex, 'elements': housing})
    walkway = [
        el([3, 1, -12], [13, 2, 12], 'grate'),                                     # floor grating
        el([3, 2, -12], [4, 12, -11], 'rail'), el([12, 2, -12], [13, 12, -11], 'rail'),   # posts
        el([3, 2, 0], [4, 12, 1], 'rail'), el([12, 2, 0], [13, 12, 1], 'rail'),
        el([3, 11, -12], [4, 12, 12], 'rail'), el([12, 11, -12], [13, 12, 12], 'rail'),   # hand rails
        el([3, 6, -12], [4, 7, 12], 'rail'), el([12, 6, -12], [13, 7, 12], 'rail'),
        el([4, 0, -11], [12, 1, 10], 'steel', faces=('down', 'north', 'south', 'east', 'west')),  # truss under the floor
        # enclosed walkway: white side walls with a window band and a roof
        el([3.5, 2, -11], [4, 11, 11], 'panel', faces=('east', 'west')), el([12, 2, -11], [12.5, 11, 11], 'panel', faces=('east', 'west')),
        el([3, 12, -12], [13, 13, 12], 'rail'),
    ]
    # the walkway reaches out of its block: give its long faces whole-texture UVs (automatic ones would run off the texture)
    for e in walkway:
        for f, face in e['faces'].items():
            if f in ('up', 'down', 'east', 'west') and 'uv' not in face:
                face['uv'] = [0, 0, 16, 16]
    write('models/block/crew_access_arm_walkway.json', {'parent': 'minecraft:block/block', 'textures': tex,
                                                        'ambientocclusion': False, 'elements': walkway})
    facing_states('crew_access_arm', b('crew_access_arm'), extra={'extended=true': b('crew_access_arm'), 'extended=false': b('crew_access_arm')})
    write('models/item/crew_access_arm.json', {'parent': 'minecraft:block/block', 'textures': tex, 'elements': housing + walkway,
                                               'display': {'gui': {'rotation': [30, 225, 0], 'translation': [0, 0, 0], 'scale': [0.5, 0.5, 0.5]},
                                                           'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.5, 0.5, 0.5]}}})

    # fuel umbilical
    utex = {'steel': b('tower_steel'), 'front': b('fuel_umbilical_front'), 'hose': b('fuel_umbilical_hose'),
            'orange': b('service_tower_paint'), 'particle': b('tower_steel')}
    umb = [
        el([2, 1, 13], [14, 15, 16], 'orange'),                                   # mounting plate on the tower
        el([3, 3, 6], [13, 13, 13], {'north': 'front', 'south': 'steel', 'east': 'steel', 'west': 'steel', 'up': 'steel', 'down': 'steel'}),
        el([5, 6, -6], [8, 9, 6], 'hose'),                                         # RP-1 line
        el([9, 6, -6], [12, 9, 6], 'hose'),                                        # LOX line
        el([4, 5, -8], [13, 10, -6], {'north': 'front', 'south': 'steel', 'east': 'steel', 'west': 'steel', 'up': 'steel', 'down': 'steel'}),  # quick-disconnect plate
    ]
    write('models/block/fuel_umbilical.json', {'parent': 'minecraft:block/block', 'textures': utex, 'elements': umb})
    # let go at liftoff: the lines hang straight down from the housing, the coupling plate at their ends
    released = umb[:2] + [
        el([5, -9, 6], [8, 6, 9], 'hose'),
        el([9, -9, 6], [12, 6, 9], 'hose'),
        el([4, -11, 5], [13, -9, 10], {'north': 'front', 'south': 'steel', 'east': 'steel', 'west': 'steel', 'up': 'steel', 'down': 'front'}),
    ]
    write('models/block/fuel_umbilical_released.json', {'parent': 'minecraft:block/block', 'textures': utex, 'elements': released})
    facing_states('fuel_umbilical', b('fuel_umbilical'),
                  extra={'connected=true': b('fuel_umbilical'), 'connected=false': b('fuel_umbilical_released')})
    write('models/item/fuel_umbilical.json', {'parent': b('fuel_umbilical')})

    # launch control console
    ctex = {'body': b('console_body'), 'top': b('console_top'), 'screen': b('console_screen'), 'panel': b('console_panel'),
            'particle': b('console_body')}
    console = [
        el([1, 0, 1], [15, 9, 15], {'north': 'panel', 'south': 'body', 'east': 'body', 'west': 'body', 'up': 'top', 'down': 'body'}),
        el([1, 9, 9], [15, 16, 15], {'north': 'screen', 'south': 'body', 'east': 'body', 'west': 'body', 'up': 'body', 'down': 'body'},
           uv={'north': [1, 0, 15, 7]}, light=None),
        el([2, 10, 8.9], [14, 15.4, 9], {'north': 'screen'}, faces=('north',), uv={'north': [1, 8, 15, 14]}, light=15, shade=False),
    ]
    write('models/block/launch_control_console.json', {'parent': 'minecraft:block/block', 'textures': ctex, 'elements': console})
    facing_states('launch_control_console', b('launch_control_console'))
    write('models/item/launch_control_console.json', {'parent': b('launch_control_console')})

    # rocket assembler: a heavy workbench with a blueprint top
    atex = {'top': b('rocket_assembler_top'), 'front': b('rocket_assembler_front'), 'side': b('rocket_assembler_side'),
            'bottom': b('launch_pad_side'), 'particle': b('rocket_assembler_side')}
    write('models/block/rocket_assembler.json', {'parent': 'minecraft:block/orientable_with_bottom', 'textures': atex})
    facing_states('rocket_assembler', b('rocket_assembler'))
    write('models/item/rocket_assembler.json', {'parent': b('rocket_assembler')})


def canopy():
    """Parachute canopy (drawn above a descending capsule): a shallow stepped dome with alternating gores."""
    els = []
    for y0, y1, r in [(0, 2, 16), (2, 4, 14), (4, 6, 11), (6, 7, 7)]:
        for hx, hz in circle_boxes(r, 2 if r >= 12 else 1):
            els.append(el([8 - hx, y0, 8 - hz], [8 + hx, y1, 8 + hz], 'tex',
                          uv={'up': [(8 - hx + 8) / 2, (8 - hz + 8) / 2, (8 + hx + 8) / 2, (8 + hz + 8) / 2],
                              'down': [(8 - hx + 8) / 2, (8 - hz + 8) / 2, (8 + hx + 8) / 2, (8 + hz + 8) / 2],
                              **{f: [0, 0, 16, 2] for f in SIDES}}))
    # suspension lines down to the capsule
    for x, z in ((-6, -6), (22, -6), (-6, 22), (22, 22)):
        pass
    write('models/item/parachute_canopy.json', {'parent': 'minecraft:block/block', 'textures': {'tex': b('rocket/parachute_canopy'),
                                                                                                'particle': b('rocket/parachute_canopy')},
                                                'elements': els})


def extra_items():
    generated_item('propellant_cartridge')
    generated_item('emergency_beacon')


_old_generate = generate


def _stairs(name, tex):
    t = {'bottom': b(tex), 'side': b(tex), 'top': b(tex)}
    write(f'models/block/{name}.json', {'parent': 'minecraft:block/stairs', 'textures': t})
    write(f'models/block/{name}_inner.json', {'parent': 'minecraft:block/inner_stairs', 'textures': t})
    write(f'models/block/{name}_outer.json', {'parent': 'minecraft:block/outer_stairs', 'textures': t})
    yrot = {'east': 0, 'south': 90, 'west': 180, 'north': 270}
    variants = {}
    for facing, fy in yrot.items():
        for half in ('bottom', 'top'):
            for shape in ('straight', 'inner_left', 'inner_right', 'outer_left', 'outer_right'):
                model = b(name) if shape == 'straight' else b(f"{name}_{shape.split('_')[0]}")
                y = fy
                if shape in ('inner_left', 'outer_left'):
                    y = (fy + 270) % 360
                x = 0
                if half == 'top':
                    x = 180
                    if shape in ('inner_left', 'outer_left'):
                        y = fy
                    elif shape in ('inner_right', 'outer_right'):
                        y = (fy + 90) % 360
                v = {'model': model}
                if x:
                    v['x'] = x
                if y:
                    v['y'] = y
                if x or y:
                    v['uvlock'] = True
                variants[f'facing={facing},half={half},shape={shape}'] = v
    write(f'blockstates/{name}.json', {'variants': variants})
    write(f'models/item/{name}.json', {'parent': b(name)})


def _slab(name, tex, full):
    t = {'bottom': b(tex), 'side': b(tex), 'top': b(tex)}
    write(f'models/block/{name}.json', {'parent': 'minecraft:block/slab', 'textures': t})
    write(f'models/block/{name}_top.json', {'parent': 'minecraft:block/slab_top', 'textures': t})
    write(f'blockstates/{name}.json', {'variants': {
        'type=bottom': {'model': b(name)}, 'type=top': {'model': b(f'{name}_top')}, 'type=double': {'model': b(full)}}})
    write(f'models/item/{name}.json', {'parent': b(name)})


def _wall(name, tex):
    write(f'models/block/{name}_post.json', {'parent': 'minecraft:block/template_wall_post', 'textures': {'wall': b(tex)}})
    write(f'models/block/{name}_side.json', {'parent': 'minecraft:block/template_wall_side', 'textures': {'wall': b(tex)}})
    write(f'models/block/{name}_side_tall.json', {'parent': 'minecraft:block/template_wall_side_tall', 'textures': {'wall': b(tex)}})
    write(f'models/item/{name}.json', {'parent': 'minecraft:block/wall_inventory', 'textures': {'wall': b(tex)}})
    parts = [{'when': {'up': 'true'}, 'apply': {'model': b(f'{name}_post')}}]
    for d, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        for height, suffix in (('low', '_side'), ('tall', '_side_tall')):
            apply = {'model': b(name + suffix), 'uvlock': True}
            if y:
                apply['y'] = y
            parts.append({'when': {d: height}, 'apply': apply})
    write(f'blockstates/{name}.json', {'multipart': parts})


def station_blocks():
    # the hull breaks up into differently fitted panels: plain ones, EVA handrails, gold foil blankets, vents
    hull_variants = []
    for name, weight in (('station_hull', 10), ('station_hull_rail', 3), ('station_hull_foil', 3), ('station_hull_vent', 2)):
        if name != 'station_hull':
            write(f'models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': b(name)}})
        hull_variants.append({'model': b(name), 'weight': weight})
    write('blockstates/station_hull.json', {'variants': {'': hull_variants}})
    write('models/block/station_hull.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': b('station_hull')}})
    write('models/item/station_hull.json', {'parent': b('station_hull')})
    # inside panel on the north face (the cabin side), the hull's outside variants everywhere else
    wall_models = []
    for name, weight in (('station_hull', 10), ('station_hull_rail', 3), ('station_hull_foil', 3), ('station_hull_vent', 2)):
        model = 'station_wall' if name == 'station_hull' else 'station_wall_' + name.split('_')[-1]
        write(f'models/block/{model}.json', {'parent': 'minecraft:block/cube', 'textures': {
            'north': b('station_wall'), 'south': b(name), 'east': b(name), 'west': b(name), 'up': b(name), 'down': b(name),
            'particle': b('station_wall')}})
        wall_models.append((model, weight))
    rots = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
    write('blockstates/station_wall.json', {'variants': {f'facing={f}': [dict({'model': b(m), 'weight': w}, **r) for m, w in wall_models]
                                                         for f, r in rots.items()}})
    write('models/item/station_wall.json', {'parent': b('station_wall')})
    write('blockstates/station_window.json', {'variants': {'': {'model': b('station_window')}}})
    # frame on the cutout layer, tinted glass on the translucent layer: shaders darken only the glass
    write('models/block/station_window.json', {
        'loader': 'neoforge:composite', 'parent': 'minecraft:block/block',
        'children': {
            'frame': {'parent': 'minecraft:block/cube_all', 'render_type': 'minecraft:cutout', 'textures': {'all': b('station_window_frame')}},
            'pane': {'parent': 'minecraft:block/cube_all', 'render_type': 'minecraft:translucent', 'textures': {'all': b('station_window_pane')}}},
        'textures': {'particle': b('station_window')}})
    write('models/item/station_window.json', {'parent': b('station_window')})
    write('models/block/docking_port.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        'top': b('docking_port_top'), 'side': b('docking_port_side'), 'bottom': b('station_hull')}})
    rot = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180},
           'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}
    write('blockstates/docking_port.json', {'variants': {f'facing={f}': dict({'model': b('docking_port')}, **r) for f, r in rot.items()}})
    write('models/item/docking_port.json', {'parent': b('docking_port')})
    # module mouth hatches (front = the face that points out of the module; the middle one is marked)
    for name, front in (('station_hatch', 'station_hatch'), ('station_hatch_center', 'station_hatch_center')):
        write(f'models/block/{name}.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
            'top': b(front), 'side': b('station_hull'), 'bottom': b('station_hull')}})
    write('blockstates/station_hatch.json', {'variants': {f'center={c},facing={f}': dict({'model': b('station_hatch_center' if c == 'true' else 'station_hatch')}, **r)
                                                          for f, r in rot.items() for c in ('false', 'true')}})
    write('models/item/station_hatch.json', {'parent': b('station_hatch_center')})
    # station core console: a screen on the front
    write('models/block/station_core.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'front': b('station_core_front'), 'side': b('station_hull'), 'top': b('station_core_top')}})
    write('blockstates/station_core.json', {'variants': {f'facing={f}': dict({'model': b('station_core')}, **({'y': y} if y else {}))
                                                         for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    write('models/item/station_core.json', {'parent': b('station_core')})
    write('models/block/shipyard_console.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'front': b('shipyard_console_front'), 'side': b('station_hull'), 'top': b('station_core_top')}})
    write('blockstates/shipyard_console.json', {'variants': {f'facing={f}': dict({'model': b('shipyard_console')}, **({'y': y} if y else {}))
                                                             for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    write('models/item/shipyard_console.json', {'parent': b('shipyard_console')})
    generated_item('station_kit')
    generated_item('habitat_kit')
    # base blocks: panel and plate families, glass and porthole (opaque frame + translucent pane), open grate
    for base, has_wall in (('aluminum_panel', True), ('titanium_deck', False)):
        simple_block(base, b(base))
        _stairs(f'{base}_stairs', base)
        _slab(f'{base}_slab', base, base)
        if has_wall:
            _wall(f'{base}_wall', base)
    for name in ('pressure_glass', 'porthole'):
        write(f'models/block/{name}.json', {
            'loader': 'neoforge:composite', 'parent': 'minecraft:block/block',
            'children': {
                'frame': {'parent': 'minecraft:block/cube_all', 'render_type': 'minecraft:cutout', 'textures': {'all': b(name + '_frame')}},
                'pane': {'parent': 'minecraft:block/cube_all', 'render_type': 'minecraft:translucent', 'textures': {'all': b(name + '_pane')}}},
            'textures': {'particle': b(name)}})
        write(f'blockstates/{name}.json', {'variants': {'': {'model': b(name)}}})
        write(f'models/item/{name}.json', {'parent': b(name)})
    # sliding door: two leaves meeting in the middle; open, they hide in the frame at the sides
    def leaf(x0, x1, u0, u1):
        f = {'north': {'uv': [u0, 0, u1, 16], 'texture': '#face'}, 'south': {'uv': [16 - u1, 0, 16 - u0, 16], 'texture': '#face'}}
        for d in ('east', 'west', 'up', 'down'):
            f[d] = {'uv': [0, 0, 4, 16] if d in ('east', 'west') else [x0, 6, x1, 10], 'texture': '#frame'}
        return {'from': [x0, 0, 6], 'to': [x1, 16, 10], 'faces': f}
    for half in ('lower', 'upper'):
        tex = {'face': b(f'sliding_door_{half}'), 'frame': b('sliding_door_frame'), 'particle': b('sliding_door_frame')}
        write(f'models/block/sliding_door_{half}.json', {'parent': 'minecraft:block/block', 'textures': tex,
                                                        'elements': [leaf(0, 8, 0, 8), leaf(8, 16, 8, 16)]})
        write(f'models/block/sliding_door_{half}_open.json', {'parent': 'minecraft:block/block', 'textures': tex,
                                                             'elements': [leaf(0, 2, 6, 8), leaf(14, 16, 8, 10)]})
    door_rot = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
    dv = {}
    for facing, y in door_rot.items():
        for half in ('lower', 'upper'):
            for opened in ('false', 'true'):
                for powered in ('false', 'true'):
                    v = {'model': b(f'sliding_door_{half}' + ('_open' if opened == 'true' else ''))}
                    if y:
                        v['y'] = y
                    dv[f'facing={facing},half={half},open={opened},powered={powered}'] = v
    write('blockstates/sliding_door.json', {'variants': dv})
    generated_item('sliding_door')
    generated_item('multi_layer_insulation')
    # hazard stripes (block, stairs, slab); LED panel and duct covers; floodlight; ladder; railing; grate platform
    simple_block('hazard_stripe', b('hazard_stripe'))
    _stairs('hazard_stripe_stairs', 'hazard_stripe')
    _slab('hazard_stripe_slab', 'hazard_stripe', 'hazard_stripe')
    for name in ('led_panel', 'cable_duct', 'pipe_duct'):
        simple_block(name, b(name))
    write('models/block/floodlight.json', {'parent': 'minecraft:block/block',
        'textures': {'face': b('floodlight_face'), 'side': b('floodlight_side'), 'particle': b('floodlight_side')},
        'elements': [{'from': [2, 0, 2], 'to': [14, 6, 14], 'faces': {
            'up': {'texture': '#face', 'neoforge_data': {'block_light': 15, 'sky_light': 15}},
            'down': {'texture': '#side', 'cullface': 'down'},
            'north': {'uv': [2, 10, 14, 16], 'texture': '#side'}, 'south': {'uv': [2, 10, 14, 16], 'texture': '#side'},
            'east': {'uv': [2, 10, 14, 16], 'texture': '#side'}, 'west': {'uv': [2, 10, 14, 16], 'texture': '#side'}}}]})
    frot = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}
    write('blockstates/floodlight.json', {'variants': {f'facing={f}': dict({'model': b('floodlight')}, **r) for f, r in frot.items()}})
    write('models/item/floodlight.json', {'parent': b('floodlight')})
    write('models/block/steel_ladder.json', {'parent': 'minecraft:block/ladder', 'render_type': 'minecraft:cutout',
                                              'textures': {'texture': b('steel_ladder'), 'particle': b('steel_ladder')}})
    lrot = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
    write('blockstates/steel_ladder.json', {'variants': {f'facing={f}': dict({'model': b('steel_ladder')}, **({'y': y} if y else {}))
                                                         for f, y in lrot.items()}})
    generated_item('steel_ladder', b('steel_ladder'))
    for part in ('post', 'post_ends', 'side', 'side_alt', 'cap', 'cap_alt'):
        write(f'models/block/railing_{part}.json', {'parent': f'minecraft:block/iron_bars_{part}', 'render_type': 'minecraft:cutout',
                                                     'textures': {'bars': b('railing'), 'edge': b('railing'), 'particle': b('railing')}})
    rail = [{'apply': {'model': b('railing_post_ends')}},
            {'when': {'north': 'false', 'west': 'false', 'south': 'false', 'east': 'false'}, 'apply': {'model': b('railing_post')}},
            {'when': {'north': 'true', 'west': 'false', 'south': 'false', 'east': 'false'}, 'apply': {'model': b('railing_cap')}},
            {'when': {'north': 'false', 'west': 'false', 'south': 'false', 'east': 'true'}, 'apply': {'model': b('railing_cap'), 'y': 90}},
            {'when': {'north': 'false', 'west': 'false', 'south': 'true', 'east': 'false'}, 'apply': {'model': b('railing_cap_alt')}},
            {'when': {'north': 'false', 'west': 'true', 'south': 'false', 'east': 'false'}, 'apply': {'model': b('railing_cap_alt'), 'y': 90}},
            {'when': {'north': 'true'}, 'apply': {'model': b('railing_side')}},
            {'when': {'east': 'true'}, 'apply': {'model': b('railing_side'), 'y': 90}},
            {'when': {'south': 'true'}, 'apply': {'model': b('railing_side_alt')}},
            {'when': {'west': 'true'}, 'apply': {'model': b('railing_side_alt'), 'y': 90}}]
    write('blockstates/railing.json', {'multipart': rail})
    generated_item('railing', b('railing'))
    gt = {'bottom': b('grate'), 'side': b('grate'), 'top': b('grate')}
    write('models/block/grate_platform.json', {'parent': 'minecraft:block/slab', 'render_type': 'minecraft:cutout', 'textures': gt})
    write('models/block/grate_platform_top.json', {'parent': 'minecraft:block/slab_top', 'render_type': 'minecraft:cutout', 'textures': gt})
    write('blockstates/grate_platform.json', {'variants': {'type=bottom': {'model': b('grate_platform')},
                                                           'type=top': {'model': b('grate_platform_top')}, 'type=double': {'model': b('grate')}}})
    write('models/item/grate_platform.json', {'parent': b('grate_platform')})
    write('models/block/grate.json', {'parent': 'minecraft:block/cube_all', 'render_type': 'minecraft:cutout', 'textures': {'all': b('grate')}})
    write('blockstates/grate.json', {'variants': {'': {'model': b('grate')}}})
    write('models/item/grate.json', {'parent': b('grate')})
    # warning light: steel base, ribbed amber dome, little cap; the lit dome glows at full brightness
    def light_model(lens, glow):
        bright = {'neoforge_data': {'block_light': 15, 'sky_light': 15, 'ambient_occlusion': False}} if glow else {}
        def faces(tex, cull_down=False):
            f = {d: dict({'texture': tex}, **(bright if tex == '#lens' else {})) for d in ('north', 'south', 'east', 'west', 'up', 'down')}
            if cull_down:
                f['down']['cullface'] = 'down'
            return f
        return {'parent': 'minecraft:block/block', 'textures': {'base': b('warning_light_base'), 'lens': b(lens), 'particle': b('warning_light_base')},
                'elements': [
                    {'from': [3, 0, 3], 'to': [13, 2, 13], 'faces': faces('#base', True)},
                    {'from': [4, 2, 4], 'to': [12, 9, 12], 'faces': faces('#lens')},
                    {'from': [5, 9, 5], 'to': [11, 10, 11], 'faces': faces('#base')}]}
    write('models/block/warning_light.json', light_model('warning_light_lens', False))
    write('models/block/warning_light_on.json', light_model('warning_light_lens_on', True))
    write('models/block/warning_light_red.json', light_model('warning_light_lens_red', False))
    write('models/block/warning_light_red_on.json', light_model('warning_light_lens_red_on', True))
    write('models/block/warning_light_green.json', light_model('warning_light_lens_green', False))
    write('models/block/warning_light_green_on.json', light_model('warning_light_lens_green_on', True))
    frot = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}
    variants = {}
    for f, r in frot.items():
        for lit in ('false', 'true'):
            for powered in ('false', 'true'):
                for colour, suffix in (('amber', ''), ('red', '_red'), ('green', '_green')):
                    model = b('warning_light' + suffix + ('_on' if lit == 'true' else ''))
                    variants[f'color={colour},facing={f},lit={lit},powered={powered}'] = dict({'model': model}, **r)
    write('blockstates/warning_light.json', {'variants': variants})
    write('models/item/warning_light.json', {'parent': b('warning_light_on')})
    write('models/block/landing_beacon.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        'top': b('landing_beacon_top'), 'side': b('landing_beacon_side'), 'bottom': b('station_hull')}})
    write('blockstates/landing_beacon.json', {'variants': {'': {'model': b('landing_beacon')}}})
    write('models/item/landing_beacon.json', {'parent': b('landing_beacon')})
    write('models/block/fuel_depot.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        'top': b('fuel_depot_top'), 'side': b('fuel_depot_side'), 'bottom': b('fuel_depot_top')}})
    write('blockstates/fuel_depot.json', {'variants': {'': {'model': b('fuel_depot')}}})
    write('models/item/fuel_depot.json', {'parent': b('fuel_depot')})
    # bunk: a 7-px sleeping bag strapped to a frame, the head end towards FACING
    write('models/block/station_bunk.json', {
        'parent': 'minecraft:block/block', 'textures': {'top': b('station_bunk_top'), 'side': b('station_bunk_side'),
                                                         'bottom': b('station_hull'), 'particle': b('station_bunk_top')},
        'elements': [{'from': [0, 0, 0], 'to': [16, 7, 16], 'faces': {
            'up': {'uv': [0, 0, 16, 16], 'texture': '#top'},
            'down': {'uv': [0, 0, 16, 16], 'texture': '#bottom', 'cullface': 'down'},
            'north': {'uv': [0, 9, 16, 16], 'texture': '#side', 'cullface': 'north'},
            'south': {'uv': [0, 9, 16, 16], 'texture': '#side', 'cullface': 'south'},
            'west': {'uv': [0, 9, 16, 16], 'texture': '#side', 'cullface': 'west'},
            'east': {'uv': [0, 9, 16, 16], 'texture': '#side', 'cullface': 'east'}}}]})
    hrot = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}}
    write('blockstates/station_bunk.json', {'variants': {f'facing={f}': dict({'model': b('station_bunk')}, **r) for f, r in hrot.items()}})
    write('models/item/station_bunk.json', {'parent': b('station_bunk')})


def generate():  # noqa: F811
    _old_generate()
    station_blocks()
    launch_facility()
    canopy()
    extra_items()
