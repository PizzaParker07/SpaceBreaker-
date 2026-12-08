"""The launch pad's service tower as GeckoLib segments built by sbgeo (docs/STYLE.md section 0).

A tower is a stack of service_tower blocks; its bottom-most block of each segment draws that segment
(client/rocketry/TowerGeoRenderer): a base at the foot, middles stacked up, the top with the mast and lamps. A
2 x 2 block tower uses the wide models (32 x 32 px), a single column (light masts) the narrow ones (16 x 16 px).
Model space as in the JSON models; the segment's footprint starts at the drawing block's corner (x 0, z 0).
Bones the Java side drives: lamp_amber and lamp_cyan blink in the top's 'beacon' animation."""
from sbgeo import Model
from sbgeo import materials
from sbgeo.parts import tower_segment, blink

SEGMENTS = (('base', 2), ('middle', 2), ('middle_1', 1), ('top', 2))


def build(name, kind, blocks, width):
    m = Model(name, density=4 if width == 32 else 6, atlas_width=512)
    materials.standard(m)
    root = m.bone('root', pivot=(width / 2, 0, width / 2))
    seg_kind = 'middle' if kind.startswith('middle') else kind
    tower_segment(m, 'root', seg_kind, blocks, width=width, depth=width, x0=0, z0=0, lamp_bones=(kind == 'top'))
    if kind == 'top':
        blink(m, 'beacon', ['lamp_amber', 'lamp_cyan'], period=2.0, on=0.35)
    else:
        m.animation('idle', length=1.0, loop=True, bones={'root': {'rotation': {0: [0, 0, 0]}}})
    m.write()


def generate():
    for kind, blocks in SEGMENTS:
        build(f'service_tower_{kind}', kind, blocks, 32)
        build(f'service_tower_{kind}_narrow', kind, blocks, 16)
