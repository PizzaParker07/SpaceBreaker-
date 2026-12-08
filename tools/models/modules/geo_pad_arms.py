"""The crew access arm and the fuel umbilical as GeckoLib models built by sbgeo (docs/STYLE.md section 0).

Both are tower attachments authored facing north: the tower is behind (south), the pad in front (north).
crew_access_arm: a hinge housing on the tower and the enclosed walkway (bone 'arm') reaching 24 px out to the
rocket; animations 'out' and 'folded' (poses), 'unfold' and 'fold' (swings, held).
fuel_umbilical: a mounting plate and valve housing on the tower, two lagged lines (bone 'umb') to a
quick-disconnect plate (bone 'umb_plate'); animations 'connected' and 'release' (held)."""
from sbgeo import Model
from sbgeo import materials
from sbgeo.parts import swing_arm, umbilical, umbilical_animations


def crew_arm():
    m = Model('crew_access_arm', density=4, atlas_width=512)
    materials.standard(m)
    root = m.bone('root', pivot=(8, 0, 8))
    # hinge housing bolted to the tower face
    root.box([2, 0, 12], [14, 2, 16], 'steel_dark')
    root.box([3, 2, 13], [7, 15, 16], 'panel', faces={'north': 'hazard'})
    root.box([10, 2, 14], [14, 6, 16], 'aluminium')
    arm = swing_arm(m, 'arm', 'root', hinge=(5, 1, 12), length=24, width=10, height=12)
    secs = 2.0
    m.animation('out', length=1.0, loop=True, bones={'arm': {'rotation': {0: [0, 0, 0]}}})
    m.animation('folded', length=1.0, loop=True, bones={'arm': {'rotation': {0: [0, -90, 0]}}})
    m.animation('fold', length=secs, loop='hold_on_last_frame', bones={'arm': {'rotation': {
        0: [0, 0, 0], secs * 0.5: [0, -45, 0], secs: [0, -90, 0]}}})
    m.animation('unfold', length=secs, loop='hold_on_last_frame', bones={'arm': {'rotation': {
        0: [0, -90, 0], secs * 0.5: [0, -45, 0], secs: [0, 0, 0]}}})
    m.write()


def fuel_umbilical():
    m = Model('fuel_umbilical', density=4, atlas_width=512)
    materials.standard(m)
    root = m.bone('root', pivot=(8, 0, 8))
    root.box([2, 1, 13], [14, 15, 16], 'panel', faces={'north': 'hazard'})          # mounting plate on the tower
    root.box([3, 3, 6], [13, 13, 13], 'aluminium')                                  # valve housing
    root.box([4, 12, 7], [12, 14, 12], 'foam')                                      # lagged manifold on top
    umbilical(m, 'umb', 'root', root=(8, 7.5, 6), reach=12)
    umbilical_animations(m, 'umb')
    # the released pose, for an umbilical first seen after liftoff (the end of 'release')
    m.animation('released', length=1.0, loop=True, bones={
        'umb_plate': {'position': {0: [0, -10, -5]}, 'rotation': {0: [-40, 0, 0]}},
        'umb': {'rotation': {0: [-35, 0, 0]}}})
    m.write()


def generate():
    crew_arm()
    fuel_umbilical()
