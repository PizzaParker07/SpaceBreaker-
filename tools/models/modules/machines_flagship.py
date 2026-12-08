"""Flagship look, piloted on the electrolyzer (called from machines_polish so it runs last and replaces the earlier
model). Space-agency hardware: a white, gold-foiled instrument head with a big screen bezel over two glass
electrolysis cells and the circulation pump, black heat tiles and hazard stripes on the plinth, white flanks
(the renderer paints "SB-01" and the outlet marks on them), the H2 and O2 take-offs on the side the gas leaves (H2 on the viewer's left, O2 on the right), foam
lagged lines on the lid. In the world the block is drawn as its GeckoLib model (modules/geo_electrolyzer.py, same
geometry, animated); this JSON model is the item's and gives the breaking particles.

Model space: front = north (z = 0), viewer's left = +x (east)."""
from sbmodels.common import *  # noqa: F401,F403

from modules.machines_industry import box, GLOW_DATA, SIDES


def t(name):
    return b('flagship_' + name)


def glow(el):
    el['neoforge_data'] = GLOW_DATA
    el['shade'] = False
    return el


def electrolyzer():
    from modules.machines_polish import polished
    tex = {k: t(k) for k in ('panel_plain', 'aluminium', 'foam', 'foil', 'tiles', 'hazard',
                             'bezel', 'grille', 'cell_glass', 'lamps', 'vents', 'label_h2', 'label_o2')}
    tex['white'] = t('panel')
    tex['particle'] = t('panel')
    els = [
        # plinth: black heat tiles, hazard stripes front and back
        box([0, 0, 1], [16, 2, 15], {'north': 'hazard', 'south': 'hazard', 'east': 'tiles', 'west': 'tiles',
                                     'up': 'tiles', 'down': 'tiles'}, uv={'north': [0, 7, 16, 9], 'south': [0, 7, 16, 9]}),
        # lower body behind the cells and the pump bay
        box([2, 2, 4], [14, 7, 15], {'north': 'panel_plain', 'east': 'panel_plain', 'west': 'panel_plain',
                                     'south': 'vents'}),
        # instrument head: screen bezel in front, white panelled flanks (the renderer paints "SB-01" and the gas
        # outlet marks on them), gold foil lid, louvred back
        box([1, 7, 1], [15, 15, 15], {'north': 'bezel', 'east': 'white', 'west': 'white', 'up': 'foil',
                                      'down': 'panel_plain', 'south': 'vents'},
            uv={'north': [1, 0, 15, 8], 'east': [1, 1, 15, 9], 'west': [1, 1, 15, 9], 'down': [1, 1, 15, 15]}),
        # white trim round the bezel: lintel and the two cheeks stand a pixel proud
        box([1, 14, 0], [15, 15, 1], 'white', uv={f: [1, 1, 15, 2] for f in SIDES + ('up', 'down')}),
        box([1, 8, 0], [2, 14, 1], 'white', uv={f: [1, 2, 2, 8] for f in SIDES + ('up', 'down')}),
        box([14, 8, 0], [15, 14, 1], 'white', uv={f: [14, 2, 15, 8] for f in SIDES + ('up', 'down')}),
        # status light rail under the screen
        box([2, 7, 0.5], [14, 8, 1], 'lamps', uv={f: [2, 4, 14, 5] for f in SIDES + ('up', 'down')}),
        # grab handles on the cheeks: bar on two stand-offs
        box([0.25, 9, -0.75], [1.25, 13, 0.25], 'aluminium'),
        box([0.25, 9, 0.25], [1.25, 10, 1], 'aluminium'), box([0.25, 12, 0.25], [1.25, 13, 1], 'aluminium'),
        box([14.75, 9, -0.75], [15.75, 13, 0.25], 'aluminium'),
        box([14.75, 9, 0.25], [15.75, 10, 1], 'aluminium'), box([14.75, 12, 0.25], [15.75, 13, 1], 'aluminium'),
        # pump bay: round grille, recessed between the cells
        box([5, 2, 3], [11, 7, 3.5], 'grille', faces=('north', 'south'), uv={'north': [0, 0, 6, 5], 'south': [6, 0, 0, 5]}),
        box([5, 2, 3.5], [11, 2.5, 4], 'aluminium'),
    ]
    # the two cells: glass windows on three sides, aluminium caps, a lagged collar with the gas colour band
    for x0, label in ((1, 'label_o2'), (11, 'label_h2')):
        x1 = x0 + 4
        els += [
            box([x0, 2.5, 1], [x1, 6.5, 4], 'cell_glass', faces=('north', 'east', 'west', 'south'),
                uv={'north': [0, 0, 4, 4], 'south': [0, 0, 4, 4], 'east': [0, 0, 3, 4], 'west': [0, 0, 3, 4]}),
            box([x0, 2, 1], [x1, 2.5, 4], 'aluminium'),
            box([x0 - 0.25, 6.5, 0.75], [x1 + 0.25, 7, 4.25], 'foam'),
            box([x0 - 0.25, 6, 0.75], [x1 + 0.25, 6.5, 4.25], label, uv={f: [1, 10, 5, 11] for f in SIDES}),
        ]
    # gas take-offs on the lower body, under the head's overhang: a stub with its colour band and a lagged valve
    # body, H2 on the viewer's left (+x), O2 on the right
    for side in (1, -1):
        x0, x1 = (14, 16) if side == 1 else (0, 2)
        hx0, hx1 = (15.5, 16.5) if side == 1 else (-0.5, 0.5)
        label = 'label_h2' if side == 1 else 'label_o2'
        els += [
            box([x0, 3.5, 9], [x1, 5.5, 11], 'aluminium'),
            box([x0 + (0.5 if side == 1 else 0), 3.25, 8.75], [x1 - (0 if side == 1 else 0.5), 5.75, 11.25], label,
                uv={f: [1, 10, 3, 11] for f in SIDES + ('up', 'down')}),
            box([hx0, 2.5, 8], [hx1, 6.5, 12], 'foam'),
        ]
    # lagged lines on the lid: foam over the foil, from the cells to the rear manifold
    els += [
        box([3, 15, 2], [5, 16.5, 14], 'foam'), box([11, 15, 2], [13, 16.5, 14], 'foam'),
        # aluminium clamps holding the lagged lines down
        box([2.75, 15, 4], [5.25, 16.75, 5], 'aluminium'), box([10.75, 15, 4], [13.25, 16.75, 5], 'aluminium'),
        box([2.75, 15, 9], [5.25, 16.75, 10], 'aluminium'), box([10.75, 15, 9], [13.25, 16.75, 10], 'aluminium'),
        box([2.5, 15, 12], [13.5, 17, 14.5], 'aluminium'),
        # whip antenna for the telemetry the screen shows
        box([7.5, 15, 12.5], [8.5, 20, 13.5], 'aluminium'), box([7, 20, 12], [9, 20.5, 14], 'foam'),
    ]
    on = [glow(box([2, 7, 0.45], [14, 8, 0.5], 'lamps_on', faces=('north',), uv={'north': [2, 4, 14, 5]}))]
    polished('electrolyzer', tex, els, on_textures={'lamps_on': t('lamps_on')}, on_glow=on)


def electrolysis_plant():
    """The plant draws itself as a GeckoLib model from its controller; its blockstate only needs a model for the
    breaking particles, and the item shows the electrolyzer's JSON model (the same family)."""
    variants = {}
    from modules.machines_industry import ROT
    for facing, y in ROT.items():
        for lit in ('false', 'true'):
            v = {'model': b('electrolyzer')}
            if y:
                v['y'] = y
            variants[f'facing={facing},lit={lit}'] = v
    write('blockstates/electrolysis_plant.json', {'variants': variants})
    write('models/item/electrolysis_plant.json', {'parent': b('electrolyzer')})
