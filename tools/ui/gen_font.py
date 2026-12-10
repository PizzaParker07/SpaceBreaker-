"""Bakes the flight-display font (sbfont.py) into a high-resolution glyph atlas for the game.

    python3 tools/ui/gen_font.py

Writes
  src/main/resources/assets/spacebreaker/textures/font/flight.png   (16 glyphs a row, 64x96 px cells, white on clear)
  src/main/resources/assets/spacebreaker/font/flight.json           (a bitmap provider: 12 GUI px tall, ascent 9)
  src/main/resources/assets/spacebreaker/ui/flight_widths.json      (each glyph's advance as the game measures it)
  docs/screenshots/ui/font_specimen.png                             (every glyph, plus sample lines)
The atlas is drawn at 4 px per font unit, so it is about four times the resolution of the GUI at scale 1 and stays
sharp at GUI scale 2 to 4.
"""
import json
import os
import sys

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from sbfont import CAP, G, Font, FILLED  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
ASSETS = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'spacebreaker')
UNIT = 4                 # px per font unit
CELL_W, CELL_H = 64, 96  # 16 x 24 units
BASELINE = 19 * UNIT     # from the cell top: 5 units of accents above the cap height
COLS = 16
SS = 4


def glyph(ch, weight=1.6):
    layer = Image.new('L', (CELL_W * SS, CELL_H * SS), 0)
    d = ImageDraw.Draw(layer)
    if ch != ' ':
        _, lines = G[ch]
        pen = weight / 2
        stroke = round(weight * UNIT * SS)
        for line in lines:
            pts = [((0.5 + pen + x) * UNIT * SS, (BASELINE - y * UNIT) * SS) for x, y in line]
            if ch in FILLED:
                d.polygon(pts, fill=255)
            d.line(pts, fill=255, width=stroke, joint='curve')
            r = stroke / 2
            for px, py in (pts[0], pts[-1]):
                d.ellipse((px - r, py - r, px + r, py + r), fill=255)
    mask = layer.resize((CELL_W, CELL_H), Image.LANCZOS)
    out = Image.new('RGBA', (CELL_W, CELL_H), (255, 255, 255, 0))
    out.putalpha(mask)
    return out


def main():
    chars = [c for c in G.keys()]
    rows = [chars[i:i + COLS] for i in range(0, len(chars), COLS)]
    atlas = Image.new('RGBA', (COLS * CELL_W, len(rows) * CELL_H), (255, 255, 255, 0))
    for r, row in enumerate(rows):
        for c, ch in enumerate(row):
            atlas.alpha_composite(glyph(ch), (c * CELL_W, r * CELL_H))
    # pad short rows with NUL (an empty cell) so every row has COLS characters
    rows = [''.join(row) + '\u0000' * (COLS - len(row)) for row in rows]
    tex = os.path.join(ASSETS, 'textures', 'font')
    os.makedirs(tex, exist_ok=True)
    atlas.save(os.path.join(tex, 'flight.png'))
    font_dir = os.path.join(ASSETS, 'font')
    os.makedirs(font_dir, exist_ok=True)
    provider = {
        'providers': [
            {'type': 'space', 'advances': {' ': 3.5}},
            {'type': 'bitmap', 'file': 'spacebreaker:font/flight.png', 'height': 12, 'ascent': 9, 'chars': rows},
        ]
    }
    with open(os.path.join(font_dir, 'flight.json'), 'w', encoding='utf-8') as f:
        json.dump(provider, f, indent=2, ensure_ascii=False)
        f.write('\n')
    widths(atlas, chars, provider)
    specimen()
    print(f'{len(chars)} glyphs, atlas {atlas.size[0]}x{atlas.size[1]}')


def widths(atlas, chars, provider):
    """The advance of every glyph in GUI pixels exactly as the game works it out for a bitmap font (the rightmost
    non-clear column of the cell, scaled to the provider's height, rounded, plus one), for TextFit's tests."""
    height = provider['providers'][1]['height']
    scale = height / CELL_H
    alpha = atlas.getchannel('A')
    out = {}
    for i, ch in enumerate(chars):
        cx, cy = (i % COLS) * CELL_W, (i // COLS) * CELL_H
        cell = alpha.crop((cx, cy, cx + CELL_W, cy + CELL_H))
        bbox = cell.getbbox()
        w = 0 if bbox is None else bbox[2]
        out[ch] = int(0.5 + w * scale) + 1
    out[' '] = provider['providers'][0]['advances'][' ']
    path = os.path.join(ASSETS, 'ui', 'flight_widths.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump({'height': height, 'advances': out}, f, ensure_ascii=False, indent=1, sort_keys=True)
        f.write('\n')


def specimen():
    f = Font()
    img = Image.new('RGBA', (1920, 760), (6, 12, 22, 255))
    d = ImageDraw.Draw(img)
    cyan, amber, white = (154, 244, 251), (255, 196, 87), (232, 244, 248)
    f.draw(img, (60, 60), 'SPACEBREAKER UÇUŞ EKRANI YAZI TİPİ', 22, (120, 150, 170))
    lines = [('ABCÇDEFGĞHIİJKLMNOÖPQRSŞTUÜVWXYZ', cyan, 44),
             ('abcçdefgğhıijklmnoöpqrsştuüvwxyz  âîû ÂÎÛ', white, 44),
             ('0123456789  . , : ; · - + = × / % ° Δ ( ) [ ] ! ? < > ← → ↑ ↓ ▲ ▼', amber, 44),
             ('YAKIT %62   Δv 2.054 m/s   İRTİFA 12.480 m   DİKEY HIZ -3,2 m/s', cyan, 30),
             ('DÜŞÜK YAKIT · İNİŞ TAKIMI · DESTEK · ACİL DÖNÜŞ · MOTOR 640 °C', amber, 30)]
    y = 150
    for text, col, size in lines:
        f.draw(img, (60, y), text, size, col)
        y += size + 62
    for size, x in ((10, 60), (14, 520), (20, 1060)):
        f.draw(img, (x, 700), f'{size} px: Ay 384.400 km · varış 3 sa 12 dk', size, white)
    d.line((60, 105, 1860, 105), fill=(26, 157, 176), width=1)
    os.makedirs(os.path.join(ROOT, 'docs', 'screenshots', 'ui'), exist_ok=True)
    img.convert('RGB').save(os.path.join(ROOT, 'docs', 'screenshots', 'ui', 'font_specimen.png'))


if __name__ == '__main__':
    main()
