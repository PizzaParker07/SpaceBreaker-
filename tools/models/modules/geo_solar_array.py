"""The station solar array (SOLAR_ARRAY, a one-block tracker with three modules on a north-south torque tube) as
a GeckoLib model built by sbgeo, in the flagship look: deep blue cells with silver busbars in aluminium frames,
hinged module joints, struts from the tube to the frames, a white drive box on a lattice-braced mast.

The 'wing' bone turns about the torque tube (x 8, y 12.5, along z) to the sun: the Java side sets its z rotation
to the tracker's tilt every frame (client/machines/SolarArrayGeoModel). Panel top at y 15, like the old head, so
the dust film still lies on it."""
from sbgeo import Model
from sbgeo import materials
from sbgeo import parts

NAME = 'solar_array'
PIVOT = (8, 12.5, 8)


def generate():
    m = Model(NAME, density=4, atlas_width=1024)
    materials.standard(m)
    root = m.bone('root', pivot=(8, 0, 8))

    # ---- pedestal: bolted flange, braced mast, white drive box with a bearing either side
    root.box([3.5, 0, 3.5], [12.5, 1, 12.5], 'steel_dark')
    for x, z in ((4, 4), (11, 4), (4, 11), (11, 11)):
        root.box([x, 1, z], [x + 1, 1.5, z + 1], 'aluminium')
    root.box([6.75, 1, 6.75], [9.25, 10.5, 9.25], 'steel_frame')
    for a, b_ in (((5, 1, 8), (7, 7, 8)), ((11, 1, 8), (9, 7, 8))):
        parts.bar(root, a, b_, 0.6, 'steel_frame', 'z')
    for a, b_ in (((8, 1, 5), (8, 7, 7)), ((8, 1, 11), (8, 7, 9))):
        parts.bar(root, a, b_, 0.6, 'steel_frame', 'x')
    root.box([5.5, 9.5, 5], [10.5, 11.5, 11], 'panel', faces={'up': 'panel_plain'})
    root.box([6, 10, 4.5], [10, 11, 5], 'band_o2')
    root.box([6.5, 11, 4], [9.5, 13.5, 5], 'aluminium')       # bearing, north
    root.box([6.5, 11, 11], [9.5, 13.5, 12], 'aluminium')     # bearing, south
    m.bone('drive_lamp', parent='root', pivot=(8, 10.5, 4.9)).box([7.5, 10.25, 4.4], [8.5, 10.75, 4.5], 'lens_cyan')

    # ---- wing: torque tube, hinges, struts, three framed modules
    wing = m.bone('wing', parent='root', pivot=PIVOT)
    parts.pipe(wing, (8, 12.5, -16), (8, 12.5, 32), 1.0, 'aluminium', flanges=(1 / 3, 2 / 3))
    for z0 in (-16, 0, 16):
        z1 = z0 + 16
        # module: aluminium frame round a cell sheet (cells up, white backsheet down)
        wing.box([0, 14, z0 + 0.25], [16, 15, z1 - 0.25], 'aluminium', faces={'up': 'solar_cells', 'down': 'panel_plain'})
        wing.box([0, 14.75, z0 + 0.25], [0.5, 15.25, z1 - 0.25], 'aluminium')
        wing.box([15.5, 14.75, z0 + 0.25], [16, 15.25, z1 - 0.25], 'aluminium')
        wing.box([0, 14.75, z0 + 0.25], [16, 15.25, z0 + 0.75], 'aluminium')
        wing.box([0, 14.75, z1 - 0.75], [16, 15.25, z1 - 0.25], 'aluminium')
        # cross rails under the sheet and struts from the tube out to the frame edges
        for z in (z0 + 3, z1 - 4):
            wing.box([0.5, 13.5, z], [15.5, 14, z + 1], 'steel_frame')
            parts.bar(wing, (8, 12.5, z + 0.5), (1, 13.75, z + 0.5), 0.5, 'steel_frame', 'z')
            parts.bar(wing, (8, 12.5, z + 0.5), (15, 13.75, z + 0.5), 0.5, 'steel_frame', 'z')
        # hinge knuckles where the modules meet
        if z0 > -16:
            for x in (2, 13):
                wing.box([x, 13.75, z0 - 0.75], [x + 1, 14.75, z0 + 0.75], 'steel_dark')
    m.animation('idle', length=1.0, loop=True, bones={})
    m.write()
