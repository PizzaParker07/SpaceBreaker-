"""Research: Research Lab (bench cabinet + analyser + microscope), tech disk, samples, kit, mission tablet."""
from sbmodels.common import *  # noqa: F401,F403

LAB_TEX = {
    'front': b('research_lab_front'), 'side': b('research_lab_side'), 'top': b('research_lab_top'),
    'unit': b('research_lab_unit'), 'screen': b('research_lab_screen'), 'screen_on': b('research_lab_screen_on'),
    'scope': b('research_lab_microscope'), 'particle': b('research_lab_side'),
}


def lab_elements(on: bool):
    sides = ('east', 'west', 'south')
    els = [
        # bench cabinet, 9 px high
        cube([0, 0, 0], [16, 9, 16], {'north': 'front', 'up': 'top', 'down': 'side', **{s: 'side' for s in sides}},
             per_face={'north': [0, 7, 16, 16], 'east': [0, 7, 16, 16], 'west': [0, 7, 16, 16], 'south': [0, 7, 16, 16],
                       'up': [0, 0, 16, 16], 'down': [0, 0, 16, 16]}, cull=False),
        # analyser unit on the back half of the worktop
        cube([2, 9, 8], [14, 16, 15], {'north': 'screen', 'up': 'unit', 'east': 'unit', 'west': 'unit', 'south': 'unit', 'down': 'unit'},
             per_face={'north': [2, 2, 14, 9], 'up': [2, 1, 14, 8], 'east': [1, 2, 8, 9], 'west': [8, 2, 15, 9],
                       'south': [2, 2, 14, 9], 'down': [2, 1, 14, 8]}),
        # microscope: foot, column and tube (front left of the worktop)
        cube([3, 9, 2], [7, 10, 6], 'scope', per_face={'up': [0, 0, 4, 4], 'down': [0, 0, 4, 4], 'north': [0, 4, 4, 5],
                                                         'south': [0, 4, 4, 5], 'east': [0, 4, 4, 5], 'west': [0, 4, 4, 5]}),
        cube([5, 10, 5], [6, 14, 6], 'scope', per_face={s: [4, 0, 5, 4] for s in ('north', 'south', 'east', 'west')} | {'up': [4, 0, 5, 1], 'down': [4, 0, 5, 1]}),
        cube([4, 11, 3], [6, 15, 5], 'scope', per_face={s: [8, 8, 10, 12] for s in ('north', 'south', 'east', 'west')} | {'up': [0, 0, 2, 2], 'down': [8, 8, 10, 10]}),
    ]
    if on:
        el = cube([6, 10, 7.95], [12, 15, 7.95], 'screen_on', faces=('north',), per_face={'north': [4, 3, 10, 8]})
        el['shade'] = False
        el['faces']['north']['neoforge_data'] = {'block_light': 15, 'sky_light': 15, 'ambient_occlusion': False}
        els.append(el)
    return els


def research_lab():
    for name, on in (('research_lab', False), ('research_lab_on', True)):
        write(f'models/block/{name}.json', {
            'parent': 'minecraft:block/block', 'textures': LAB_TEX, 'elements': lab_elements(on)})
    variants = {}
    for facing, rot in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        for working in ('false', 'true'):
            m = {'model': b('research_lab_on' if working == 'true' else 'research_lab')}
            if rot:
                m['y'] = rot
            variants[f'facing={facing},working={working}'] = m
    write('blockstates/research_lab.json', {'variants': variants})
    write('models/item/research_lab.json', {'parent': b('research_lab')})


def items():
    write('models/item/tech_disk.json', {'parent': 'minecraft:item/generated',
                                          'textures': {'layer0': i('tech_disk'), 'layer1': i('tech_disk_label')}})
    write('models/item/field_sample.json', {'parent': 'minecraft:item/generated',
                                             'textures': {'layer0': i('field_sample'), 'layer1': i('field_sample_contents')}})
    write('models/item/experiment_data.json', {'parent': 'minecraft:item/generated',
                                                'textures': {'layer0': i('experiment_data'), 'layer1': i('experiment_data_band')}})
    write('models/item/sample_kit.json', {'parent': 'minecraft:item/handheld', 'textures': {'layer0': i('sample_kit')}})


SIX = ('north', 'south', 'east', 'west', 'up', 'down')
GLOW = {'block_light': 15, 'sky_light': 15}


def _box(fr, to, tex, name):
    return {'from': fr, 'to': to, 'faces': {f: {'texture': tex} for f in SIX}, 'name': name}


def _face(tex, uv, lit):
    f = {'texture': tex, 'uv': uv}
    if lit:
        f['neoforge_data'] = dict(GLOW)
    return f


def tablet_elements(lit: bool):
    """The mission tablet (item guide_book): white aluminium body, gold foil on the back, a screen and keys on the
    front, amber and cyan status lights, orange foam bumpers on the corners. Lit (held): the screen and keys glow."""
    return [
        _box([1, 3, 7], [15, 13, 9], '#shell', 'shell'),
        {'from': [3, 5, 6.9], 'to': [13, 11, 7], 'faces': {'north': {'texture': '#gold'}}, 'name': 'gold foil'},
        {'from': [2.5, 4.5, 9], 'to': [13.5, 11.5, 9.05], 'faces': {'south': _face('#screen', [0, 0, 16, 16], lit)}, 'name': 'screen'},
        {'from': [6, 3.4, 9], 'to': [10, 4.1, 9.15], 'faces': {'south': _face('#keys', [0, 0, 15, 2], lit),
                                                              'up': _face('#keys', [0, 0, 15, 1], lit)}, 'name': 'keys'},
        {'from': [13.9, 9.6, 9], 'to': [14.5, 10.6, 9.12], 'faces': {'south': _face('#keys', [0, 2, 4, 6], True)}, 'name': 'amber led'},
        {'from': [13.9, 8.2, 9], 'to': [14.5, 9.2, 9.12], 'faces': {'south': _face('#keys', [6, 2, 9, 6], True)}, 'name': 'cyan led'},
        _box([0.5, 2.5, 6.5], [3.5, 5.5, 9.5], '#foam', 'foam bumper'),
        _box([12.5, 2.5, 6.5], [15.5, 5.5, 9.5], '#foam', 'foam bumper'),
        _box([0.5, 10.5, 6.5], [3.5, 13.5, 9.5], '#foam', 'foam bumper'),
        _box([12.5, 10.5, 6.5], [15.5, 13.5, 9.5], '#foam', 'foam bumper'),
    ]


def _tablet_display():
    def t(rot, tr, sc):
        return {'rotation': rot, 'translation': tr, 'scale': [sc, sc, sc]}
    return {
        'gui': t([0, 0, 0], [0, 0, 0], 1),
        'ground': t([0, 0, 0], [0, 2, 0], 0.5),
        'fixed': t([0, 180, 0], [0, 0, 0], 1),
        'head': t([0, 180, 0], [0, 13, 7], 1),
        'thirdperson_righthand': t([-20, 0, 0], [0, 2, 2], 0.55),
        'thirdperson_lefthand': t([-20, 0, 0], [0, 2, 2], 0.55),
        'firstperson_righthand': t([-20, -30, 0], [1.5, 3.2, -1], 0.42),
        'firstperson_lefthand': t([-20, 30, 0], [1.5, 3.2, -1], 0.42),
    }


def tablet():
    for name, lit in (('guide_book', False), ('guide_book_lit', True)):
        model = {
            'credit': 'PizzaParker07 / Pizzacı Çocuk',
            'textures': {'particle': i('tablet_shell'), 'shell': i('tablet_shell'), 'gold': i('tablet_gold'),
                         'screen': i('tablet_screen_on' if lit else 'tablet_screen_off'), 'keys': i('tablet_keys'),
                         'foam': i('tablet_foam')},
            'elements': tablet_elements(lit),
            'display': _tablet_display(),
        }
        if not lit:
            model['overrides'] = [{'predicate': {'spacebreaker:lit': 1}, 'model': i('guide_book_lit')}]
        write(f'models/item/{name}.json', model)


def generate():
    research_lab()
    items()
    tablet()
