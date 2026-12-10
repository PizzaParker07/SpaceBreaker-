"""sbgeo: code-built GeckoLib models (bones, cubes, a painted atlas, animations).

A model is described in Java block-model pixels (x, y, z in 0..16 for one block, front = north = z 0, viewer's
left = +x), the same frame as the vanilla JSON models and the block entity renderers. Each cube face gets a
*material* (a painter function) and its own rectangle in a generated texture atlas at ``density`` texels per model
pixel, so the detail of a face scales with its size and every face is painted for exactly its own shape: seams,
bolts, stencils and bands land where they belong instead of a 16 x 16 texture being cropped or squeezed.

Outputs (under assets/spacebreaker):
  geo/block/<name>.geo.json             Bedrock geometry 1.12.0, read by GeckoLib
  animations/block/<name>.animation.json
  textures/block/<name>.png             the atlas
  textures/block/<name>_glowmask.png    emissive texels (GeckoLib's AutoGlowingGeoLayer); not written when
                                        nothing glows (GeckoLib rejects an empty mask), Model.has_glow says which
  textures/block/<name>_n.png / _s.png  LabPBR maps (normals from the painting, specular from the materials)

Use::

    m = Model('electrolyzer', density=2)
    root = m.bone('root')
    root.box([0, 0, 1], [16, 2, 15], 'tiles', faces={'north': 'hazard'})
    fan = m.bone('impeller', parent='root', pivot=[8, 4.5, 3.75])
    ...
    m.animation('working', length=1.0, loop=True, bones={'impeller': {'rotation': {0: [0, 0, 0], 1: [0, 0, -360]}}})
    m.write()

Armour (``Model(name, kind='armor')``): coordinates are the player model's own, as Bedrock and GeckoLib's armour
template use them: x to the wearer's left, y up from the soles (the neck at 24), z to the back, the face looking
along -z (``north``). Bones named armorHead, armorBody, armorRightArm, armorLeftArm, armorRightLeg, armorLeftLeg,
armorRightBoot and armorLeftBoot follow the wearer's limbs (pivots 0,24,0 / -+5,22,0 / -+1.9,12,0). Files go to
geo/armor, animations/armor and textures/armor. ``write(skins=...)`` paints the same geometry once per skin, each
skin replacing some materials (one model, several suits); a cube's own ``density`` gives small parts (a name tag,
a patch) finer texels than the rest of the atlas.

Painters have the signature ``paint(c: Face)`` and draw into ``c.cv`` (a Canvas of the face's size); they may also
mark texels as glowing (``c.glow``) and set per-texel material values for the specular map (``c.spec``).
"""
import json
import math
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', '..', 'textures'))

from sbtex.core import Canvas  # noqa: E402
from sbtex import pbr  # noqa: E402
from PIL import Image  # noqa: E402

from sbmodels.common import ASSETS, written  # noqa: E402

FACES = ('north', 'south', 'east', 'west', 'up', 'down')


class Face:
    """One cube face being painted: its canvas (w x h texels), the cube's extent in model px, the face direction,
    the face's size in model px, and the model's density. ``spec`` defaults to the material's values."""

    def __init__(self, cv, cube, face, w_px, h_px, density, seed):
        self.cv = cv
        self.cube = cube
        self.face = face
        self.w_px = w_px
        self.h_px = h_px
        self.d = density
        self.rng = random.Random(seed)
        self.glow = Canvas(cv.w, cv.h)
        self.spec = None    # optional Canvas of LabPBR (smooth, f0, porosity, emission) per texel
        self.w = cv.w
        self.h = cv.h

    def px(self, v):
        """Model pixels to texels on this face."""
        return int(round(v * self.d))

    def point(self, tx, ty):
        """The model point (x, y, z in model px) at the centre of texel (tx, ty), with the cube's rotation about z
        applied: two faces that lie in the same plane get the same point for the same spot, so a painter that colours
        by point paints overlapping coplanar faces alike (no visible z-fighting)."""
        x, y, z = _face_point(self.cube, self.face, (tx + 0.5) / self.w, (ty + 0.5) / self.h)
        rot = self.cube.rotation
        if rot and rot[2]:
            piv = self.cube.pivot or [(self.cube.fr[i] + self.cube.to[i]) / 2 for i in range(3)]
            a = -math.radians(rot[2])    # a positive z turn renders clockwise seen from +z
            dx, dy = x - piv[0], y - piv[1]
            x, y = piv[0] + dx * math.cos(a) - dy * math.sin(a), piv[1] + dx * math.sin(a) + dy * math.cos(a)
        return x, y, z


class Material:
    """A painter plus its default LabPBR values: smoothness, f0 (or metal id >= 230), porosity."""

    def __init__(self, paint, smooth=128, f0=20, porosity=0):
        self.paint = paint
        self.smooth = smooth
        self.f0 = f0
        self.porosity = porosity


def face_size(fr, to, face):
    """(width, height) of a face in model px, as the viewer facing it sees it."""
    sx, sy, sz = to[0] - fr[0], to[1] - fr[1], to[2] - fr[2]
    return {'north': (sx, sy), 'south': (sx, sy), 'east': (sz, sy), 'west': (sz, sy),
            'up': (sx, sz), 'down': (sx, sz)}[face]


def _face_point(c, face, u, v):
    """Model point of a face texel (u right, v down as the viewer facing the face sees it), ignoring the cube's
    rotation (close enough for laying paint patterns)."""
    (x0, y0, z0), (x1, y1, z1) = c.fr, c.to
    ly = y1 - v * (y1 - y0)
    if face == 'north':
        return (x1 - u * (x1 - x0), ly, z0)
    if face == 'south':
        return (x0 + u * (x1 - x0), ly, z1)
    if face == 'east':
        return (x0, ly, z0 + u * (z1 - z0))
    if face == 'west':
        return (x1, ly, z1 - u * (z1 - z0))
    if face == 'up':
        return (x1 - u * (x1 - x0), y1, z0 + v * (z1 - z0))
    return (x1 - u * (x1 - x0), y0, z1 - v * (z1 - z0))


class Cube:
    def __init__(self, fr, to, mats, inflate=0.0, rotation=None, pivot=None, density=None):
        self.density = density      # texels per model px for this cube (None = the model's)
        self.fr = [float(v) for v in fr]
        self.to = [float(v) for v in to]
        self.mats = mats            # face -> material name (None = no face)
        self.inflate = inflate
        self.rotation = rotation
        self.pivot = pivot
        self.uv = {}


class Bone:
    def __init__(self, model, name, parent=None, pivot=(8, 0, 8)):
        self.model = model
        self.name = name
        self.parent = parent
        self.pivot = list(pivot)
        self.cubes = []

    def box(self, fr, to, mat, faces=None, skip=(), **kw):
        """A cube from fr to to (model px). mat: material for all faces; faces: {face: material} overrides;
        skip: faces left out (hidden against other parts)."""
        mats = {f: mat for f in FACES}
        mats.update(faces or {})
        for f in skip:
            mats[f] = None
        c = Cube(fr, to, mats, **kw)
        self.cubes.append(c)
        return c


class Model:
    def __init__(self, name, density=2, atlas_width=256, kind='block'):
        """kind: 'block' or 'item' (block-model frame, files under .../block or .../item), 'armor' (player frame) or
        'ship' (a spacecraft module: x and y centred on the craft's long axis, z from the module's rear ring forward;
        files under .../ship)."""
        assert kind in ('block', 'item', 'armor', 'ship')
        self.mask_materials = {}
        self.kind = kind
        self.name = name
        self.d = density
        self.atlas_width = atlas_width
        self.bones = []
        self.by_name = {}
        self.materials = {}
        self.animations = {}

    def material(self, name, paint, smooth=128, f0=20, porosity=0):
        self.materials[name] = Material(paint, smooth, f0, porosity)

    def bone(self, name, parent=None, pivot=(8, 0, 8)):
        b = Bone(self, name, parent, pivot)
        self.bones.append(b)
        self.by_name[name] = b
        return b

    # ------------------------------------------------------------------ atlas
    def _pack(self):
        rects = []
        for b in self.bones:
            for c in b.cubes:
                for f in FACES:
                    if c.mats.get(f) is None:
                        continue
                    w_px, h_px = face_size(c.fr, c.to, f)
                    d = c.density or self.d
                    w, h = max(1, math.ceil(w_px * d)), max(1, math.ceil(h_px * d))
                    if w_px <= 0 or h_px <= 0:
                        continue
                    rects.append((h, w, c, f, w_px, h_px))
        rects.sort(key=lambda r: (-r[0], -r[1]))
        x = y = row = 0
        W = self.atlas_width
        for h, w, c, f, w_px, h_px in rects:
            if x + w > W:
                x, y, row = 0, y + row, 0
            c.uv[f] = (x, y, w, h, w_px, h_px)
            x += w
            row = max(row, h)
        H = 1
        while H < y + row:
            H *= 2
        return W, H

    def _paint(self, W, H, skin=None):
        atlas = Canvas(W, H)
        glow = Canvas(W, H)
        spec = Image.new('RGBA', (W, H), (0, 0, 0, 255))
        normal = Image.new('RGBA', (W, H), (128, 128, 255, 255))
        sp = spec.load()
        seed = 1
        for b in self.bones:
            for c in b.cubes:
                for f, (x, y, w, h, w_px, h_px) in c.uv.items():
                    mat = (skin or {}).get(c.mats[f]) or self.materials[c.mats[f]]
                    face = Face(Canvas(w, h), c, f, w_px, h_px, c.density or self.d, seed)
                    seed += 1
                    mat.paint(face)
                    atlas.paste(face.cv, x, y)
                    glow.paste(face.glow, x, y)
                    for ty in range(h):
                        for tx in range(w):
                            if face.spec is not None and face.spec.alpha(tx, ty):
                                sp[x + tx, y + ty] = tuple(face.spec[tx, ty])
                            else:
                                e = 255
                                if face.glow.alpha(tx, ty):
                                    e = 200
                                sp[x + tx, y + ty] = (mat.smooth, mat.f0, mat.porosity, e)
                    region = face.cv.img.copy()
                    normal.paste(pbr.normal_map(region, strength=1.5, wrap=False), (x, y))
        return atlas, glow, spec, normal

    # ------------------------------------------------------------------ export
    def _geo(self, W, H):
        bones = []
        armor = self.kind == 'armor'

        ship = self.kind == 'ship'

        def point(p):
            # the player frame is Bedrock's own; the block frame mirrors x and centres the block; a ship module is
            # already centred on its axis and only mirrors x
            if ship:
                return [-p[0], p[1], p[2]]
            return list(p) if armor else [8 - p[0], p[1], p[2] - 8]
        for b in self.bones:
            out = {'name': b.name, 'pivot': point(b.pivot)}
            if b.parent:
                out['parent'] = b.parent
            cubes = []
            for c in b.cubes:
                size = [c.to[i] - c.fr[i] for i in range(3)]
                origin = [-c.to[0], c.fr[1], c.fr[2]] if ship else list(c.fr) if armor else [8 - c.to[0], c.fr[1], c.fr[2] - 8]
                cube = {'origin': origin, 'size': size, 'uv': {}}
                if c.inflate:
                    cube['inflate'] = c.inflate
                if c.rotation:
                    piv = c.pivot or [(c.fr[i] + c.to[i]) / 2 for i in range(3)]
                    cube['pivot'] = point(piv)
                    cube['rotation'] = list(c.rotation) if armor else [c.rotation[0], -c.rotation[1], -c.rotation[2]]
                for f, (x, y, w, h, w_px, h_px) in c.uv.items():
                    # Bedrock's east/west swap with the x mirror between Bedrock and Java model space
                    bf = f if armor else {'east': 'west', 'west': 'east'}.get(f, f)
                    if f in ('up', 'down'):
                        cube['uv'][bf] = {'uv': [x + w, y + h] if f == 'down' else [x + w, y + h],
                                          'uv_size': [-w, -h]}
                    else:
                        cube['uv'][bf] = {'uv': [x, y], 'uv_size': [w, h]}
                cubes.append(cube)
            if cubes:
                out['cubes'] = cubes
            bones.append(out)
        # visible bounds from the model's extent (blocks), so large models are not culled while on screen
        off = 0 if ship else 8
        xs = [v for b in self.bones for c in b.cubes for v in (c.fr[0] - off, c.to[0] - off, c.fr[2] - off, c.to[2] - off)] or [8]
        ys = [v for b in self.bones for c in b.cubes for v in (c.fr[1], c.to[1])] or [16]
        vw = max(3, int(2 * max(abs(v) for v in xs) / 16) + 2)
        vh = max(3, int(max(abs(v) for v in ys) / 16) + 2) * (2 if ship else 1)
        return {'format_version': '1.12.0', 'minecraft:geometry': [{
            'description': {'identifier': f'geometry.{self.name}', 'texture_width': W, 'texture_height': H,
                            'visible_bounds_width': vw, 'visible_bounds_height': vh,
                            'visible_bounds_offset': [0, vh / 2, 0]},
            'bones': bones}]}

    def paint_mask(self, materials):
        """Faces of these materials take the owner's paint: ``write`` adds ``<name>_paint.png``, whose red channel is
        the paint zone (``materials`` maps a material to a zone: 1 main colour, 2 trim colour, 3 stripe), green the
        texel's place along the model's z (0..255 over its length) and blue its angle round the z axis (0..255), so a
        pattern (split, stripes, chevrons) can be laid over the model at run time. Other texels are clear."""
        self.mask_materials = dict(materials)

    def _paint_mask(self, W, H):
        img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
        px = img.load()
        zs = [v for b in self.bones for c in b.cubes for v in (c.fr[2], c.to[2])] or [0, 1]
        z0, z1 = min(zs), max(zs)
        span = max(1e-6, z1 - z0)
        for b in self.bones:
            for c in b.cubes:
                for f, (x, y, w, h, w_px, h_px) in c.uv.items():
                    zone = self.mask_materials.get(c.mats[f])
                    if not zone:
                        continue
                    for ty in range(h):
                        for tx in range(w):
                            u, v = (tx + 0.5) / w, (ty + 0.5) / h
                            p = _face_point(c, f, u, v)
                            along = int(255 * (p[2] - z0) / span)
                            around = int(255 * ((math.atan2(p[1], p[0]) / (2 * math.pi)) % 1.0))
                            px[x + tx, y + ty] = (zone, max(0, min(255, along)), around, 255)
        return img

    def animation(self, name, length, loop=True, bones=None):
        """bones: {bone: {'rotation'|'position'|'scale': {time_s: [x, y, z]}}}. loop: True, False or
        'hold_on_last_frame'. Vectors are in Java model space; x is mirrored here for Bedrock (rotation y/z and
        position x flip sign)."""
        conv = {}
        for bone, chans in (bones or {}).items():
            conv[bone] = {}
            for ch, keys in chans.items():
                out = {}
                for t, v in sorted(keys.items()):
                    vec = list(v)
                    if self.kind == 'armor':
                        pass
                    elif ch == 'rotation':
                        vec = [vec[0], -vec[1], -vec[2]]
                    elif ch == 'position':
                        vec = [-vec[0], vec[1], vec[2]]
                    out[f'{float(t):.4f}'.rstrip('0').rstrip('.') if float(t) else '0.0'] = vec
                conv[bone][ch] = out
        self.animations[f'animation.{self.name}.{name}'] = {
            'loop': loop, 'animation_length': length, 'bones': conv}

    def write(self, skins=None, post=None):
        """skins: {suffix: {material name: Material}}: one texture set <name>_<suffix> per skin, the listed
        materials replacing the model's own (None: one texture set named after the model). post(atlas, glow): called
        on each painted atlas before it is saved."""
        W, H = self._pack()
        folder = self.kind
        tex = os.path.join(ASSETS, 'textures', folder)
        os.makedirs(tex, exist_ok=True)
        self.has_glow = False
        for suffix, skin in (skins or {None: None}).items():
            atlas, glow, spec, normal = self._paint(W, H, skin)
            if post:
                post(atlas, glow)       # e.g. fold the sheet to its colour budget
            base = self.name if suffix is None else f'{self.name}_{suffix}'
            atlas.save(os.path.join(tex, f'{base}.png'))
            # GeckoLib rejects a glow mask without a single lit texel and AutoGlowingGeoLayer then draws the model
            # black: a texture set with nothing emissive gets no glow mask (and must not be given the glow layer)
            glow_path = os.path.join(tex, f'{base}_glowmask.png')
            lit = any(glow.alpha(x, y) for y in range(glow.h) for x in range(glow.w))
            self.has_glow = self.has_glow or lit
            if lit:
                glow.save(glow_path)
            else:
                if os.path.exists(glow_path):
                    os.remove(glow_path)
                print(f'  sbgeo: {base} has no emissive texels: no glow mask written, '
                      f'do not add AutoGlowingGeoLayer to its renderer')
            if self.mask_materials:
                self._paint_mask(W, H).save(os.path.join(tex, f'{base}_paint.png'))
            spec.save(os.path.join(tex, f'{base}_s.png'))
            normal.save(os.path.join(tex, f'{base}_n.png'))
        for rel, obj in ((f'geo/{folder}/{self.name}.geo.json', self._geo(W, H)),
                         (f'animations/{folder}/{self.name}.animation.json',
                          {'format_version': '1.8.0', 'animations': self.animations})):
            path = os.path.join(ASSETS, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, 'w', encoding='utf-8') as fh:
                json.dump(obj, fh, indent=1)
                fh.write('\n')
            written.append(rel)
        return W, H
