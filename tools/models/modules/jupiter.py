"""Jupiter's moons: soils with boot prints, ices, rock families, ores, vents and items."""
from sbmodels.common import *  # noqa: F401,F403
from modules.moon import soil, stairs, slab, wall

FAMILIES = [
    ('europan_ice_bricks', 'europan_ice_bricks', 'europan_ice_brick'),
    ('ionian_basalt', 'ionian_basalt', 'ionian_basalt'),
    ('callistan_rock', 'callistan_rock', 'callistan_rock'),
]


def vent(name):
    t = {'top': b(name + '_top'), 'bottom': b(name + '_side'), 'side': b(name + '_side')}
    write(f'models/block/{name}.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': t})
    write(f'blockstates/{name}.json', {'variants': {'': {'model': b(name)}}})
    write(f'models/item/{name}.json', {'parent': b(name)})


def glowing(name, base, glow, top=None, side=None):
    """A full cube with a full-bright cutout overlay for its glowing pixels: shader packs in their default mode ignore
    LabPBR emission, but they do keep a quad's own block light. top/side: separate base textures (glow on top only)."""
    faces = ('down', 'up', 'north', 'south', 'west', 'east')
    tex = {'particle': b(side or base), 'base': b(base), 'glow': b(glow)}
    if top:
        tex.update({'top': b(top), 'side': b(side)})
    base_faces = {f: {'texture': ('#top' if f == 'up' else '#side') if top else '#base', 'cullface': f} for f in faces}
    glow_faces = {f: {'texture': '#glow', 'cullface': f} for f in (('up',) if top else faces)}
    write(f'models/block/{name}.json', {
        'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout', 'textures': tex,
        'elements': [{'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': base_faces},
                     {'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': glow_faces, 'shade': False,
                      'neoforge_data': {'block_light': 15, 'sky_light': 15}}]})
    write(f'blockstates/{name}.json', {'variants': {'': {'model': b(name)}}})
    write(f'models/item/{name}.json', {'parent': b(name)})


def generate():
    for s in ('europan_frost', 'sulfur_sand', 'so2_frost', 'red_sulfur', 'ganymede_regolith', 'callisto_regolith', 'bright_frost'):
        soil(s)
    for base, tex, stem in FAMILIES:
        simple_block(base, b(tex))
        stairs(f'{stem}_stairs', tex)
        slab(f'{stem}_slab', tex, base)
        wall(f'{stem}_wall', tex)
    for s in ('europan_ice', 'stained_ice', 'refrozen_brine', 'grooved_ice', 'dark_ice_crust'):
        simple_block(s)
    ore('salt_ore', b('europan_ice'), 'salt_ore_overlay')
    ore('ionian_sulfur_ore', b('ionian_basalt'), 'ionian_sulfur_ore_overlay')
    vent('ice_geyser')
    glowing('sulfur_vent', 'sulfur_vent_side', 'sulfur_vent_top_glow', top='sulfur_vent_top', side='sulfur_vent_side')
    glowing('io_lava_crust', 'io_lava_crust', 'io_lava_crust_glow')
    generated_item('ocean_salt')
    for e in ('glow_serpent', 'sulfur_crab', 'groove_grazer', 'crater_hopper'):
        write(f'models/item/{e}_spawn_egg.json', {'parent': 'minecraft:item/template_spawn_egg'})
