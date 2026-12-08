#!/usr/bin/env python3
"""Turns showcase frames into a looping promo banner (GIF and MP4) with the Spacebreaker title card.

Frames come from the showcase driver: either a promo clip (-PpromoFrames, files <prefix>_<shot>_p000.png ...) or a
burst sequence (69_flight_*, 70_transfer_*). The title is drawn with the pixel font below, defined here in code, so
every banner has the same lettering without any font file or outside image.

Example:
  python3 tools/promo/make_banner.py --frames 'run-showcase/screenshots/promo_moon_03_earth_quarter_p*.png' \\
      --pingpong --title 'EARTH FROM THE MOON' --subtitle 'Real Solar System, real distances' --out docs/promo/moon_earth
"""
import argparse
import glob
import os
import shutil
import subprocess
import sys
import tempfile

from PIL import Image, ImageDraw

# 5x7 pixel glyphs: each row is 5 characters, '#' = lit.
GLYPHS = {
    'A': [" ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #"],
    'B': ["#### ", "#   #", "#   #", "#### ", "#   #", "#   #", "#### "],
    'C': [" ####", "#    ", "#    ", "#    ", "#    ", "#    ", " ####"],
    'D': ["#### ", "#   #", "#   #", "#   #", "#   #", "#   #", "#### "],
    'E': ["#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#####"],
    'F': ["#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#    "],
    'G': [" ####", "#    ", "#    ", "#  ##", "#   #", "#   #", " ### "],
    'H': ["#   #", "#   #", "#   #", "#####", "#   #", "#   #", "#   #"],
    'I': ["#####", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "#####"],
    'J': ["  ###", "   # ", "   # ", "   # ", "#  # ", "#  # ", " ##  "],
    'K': ["#   #", "#  # ", "# #  ", "##   ", "# #  ", "#  # ", "#   #"],
    'L': ["#    ", "#    ", "#    ", "#    ", "#    ", "#    ", "#####"],
    'M': ["#   #", "## ##", "# # #", "# # #", "#   #", "#   #", "#   #"],
    'N': ["#   #", "##  #", "# # #", "#  ##", "#   #", "#   #", "#   #"],
    'O': [" ### ", "#   #", "#   #", "#   #", "#   #", "#   #", " ### "],
    'P': ["#### ", "#   #", "#   #", "#### ", "#    ", "#    ", "#    "],
    'Q': [" ### ", "#   #", "#   #", "#   #", "# # #", "#  # ", " ## #"],
    'R': ["#### ", "#   #", "#   #", "#### ", "# #  ", "#  # ", "#   #"],
    'S': [" ####", "#    ", "#    ", " ### ", "    #", "    #", "#### "],
    'T': ["#####", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "  #  "],
    'U': ["#   #", "#   #", "#   #", "#   #", "#   #", "#   #", " ### "],
    'V': ["#   #", "#   #", "#   #", "#   #", "#   #", " # # ", "  #  "],
    'W': ["#   #", "#   #", "#   #", "# # #", "# # #", "## ##", "#   #"],
    'X': ["#   #", "#   #", " # # ", "  #  ", " # # ", "#   #", "#   #"],
    'Y': ["#   #", "#   #", " # # ", "  #  ", "  #  ", "  #  ", "  #  "],
    'Z': ["#####", "    #", "   # ", "  #  ", " #   ", "#    ", "#####"],
    '0': [" ### ", "#   #", "#  ##", "# # #", "##  #", "#   #", " ### "],
    '1': ["  #  ", " ##  ", "  #  ", "  #  ", "  #  ", "  #  ", " ### "],
    '2': [" ### ", "#   #", "    #", "   # ", "  #  ", " #   ", "#####"],
    '3': ["#### ", "    #", "    #", " ### ", "    #", "    #", "#### "],
    '4': ["   # ", "  ## ", " # # ", "#  # ", "#####", "   # ", "   # "],
    '5': ["#####", "#    ", "#### ", "    #", "    #", "#   #", " ### "],
    '6': [" ### ", "#    ", "#    ", "#### ", "#   #", "#   #", " ### "],
    '7': ["#####", "    #", "   # ", "  #  ", "  #  ", "  #  ", "  #  "],
    '8': [" ### ", "#   #", "#   #", " ### ", "#   #", "#   #", " ### "],
    '9': [" ### ", "#   #", "#   #", " ####", "    #", "    #", " ### "],
    ' ': ["     "] * 7,
    '-': ["     ", "     ", "     ", " ### ", "     ", "     ", "     "],
    '.': ["     ", "     ", "     ", "     ", "     ", " ##  ", " ##  "],
    ',': ["     ", "     ", "     ", "     ", " ##  ", "  #  ", " #   "],
    ':': ["     ", " ##  ", " ##  ", "     ", " ##  ", " ##  ", "     "],
    "'": ["  #  ", "  #  ", " #   ", "     ", "     ", "     ", "     "],
    '&': [" ##  ", "#  # ", "# #  ", " #   ", "# # #", "#  # ", " ## #"],
    '/': ["    #", "    #", "   # ", "  #  ", " #   ", "#    ", "#    "],
    '+': ["     ", "  #  ", "  #  ", "#####", "  #  ", "  #  ", "     "],
}

# One palette for every banner: deep-space panel, off-white title, mission-orange accent, steel-blue subtitle.
PANEL = (8, 12, 26)
TITLE = (242, 244, 248)
ACCENT = (255, 122, 26)
SUBTITLE = (166, 186, 208)
SHADOW = (0, 0, 0)


def text_width(text, scale):
    return sum((6 if c != ' ' else 4) * scale for c in text.upper()) - scale


def draw_text(img, x, y, text, scale, color, shadow=True):
    d = ImageDraw.Draw(img)
    for pass_no in ((1, 0) if shadow else (0,)):
        off = scale if pass_no == 1 else 0
        cx = x
        for c in text.upper():
            g = GLYPHS.get(c, GLYPHS[' '])
            for row, line in enumerate(g):
                for col, px in enumerate(line):
                    if px == '#':
                        x0 = cx + col * scale + off
                        y0 = y + row * scale + off
                        d.rectangle([x0, y0, x0 + scale - 1, y0 + scale - 1], fill=SHADOW if pass_no == 1 else color)
            cx += (6 if c != ' ' else 4) * scale


def cover(frame, w, h):
    """Scales and centre-crops a frame to exactly w x h."""
    fw, fh = frame.size
    s = max(w / fw, h / fh)
    frame = frame.resize((max(w, round(fw * s)), max(h, round(fh * s))), Image.LANCZOS)
    fw, fh = frame.size
    left, top = (fw - w) // 2, (fh - h) // 2
    return frame.crop((left, top, left + w, top + h))


def place_right(frame, w, h, inset):
    """For screens (UI): the frame fits inside the right part of the banner, on the panel colour."""
    box_w, box_h = int(w * 0.60) - inset, h - 2 * inset
    fw, fh = frame.size
    s = min(box_w / fw, box_h / fh)
    frame = frame.resize((round(fw * s), round(fh * s)), Image.LANCZOS)
    out = Image.new('RGB', (w, h), PANEL)
    out.paste(frame, (w - inset - frame.size[0], (h - frame.size[1]) // 2))
    return out


def card(w, h, title, subtitle):
    """The overlay: a left panel fading out to the right, the wordmark, an accent bar, the title and the subtitle."""
    overlay = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    px = overlay.load()
    # solid behind the text, then a soft fade: the subject belongs in the right half, never under the lettering
    solid_end, fade_end = int(w * 0.40), int(w * 0.56)
    for x in range(fade_end):
        t = 0.0 if x < solid_end else (x - solid_end) / (fade_end - solid_end)
        a = int(232 * (1 - t * t * (3 - 2 * t)))
        for y in range(h):
            px[x, y] = PANEL + (a,)
    margin = round(h * 0.11)
    unit = max(1, round(h / 300 * 2))           # 2 px per font pixel at 300 px height
    title_scale = unit * 3
    # wrap the title to fit the panel: one or two lines
    max_w = int(w * 0.40) - 2 * margin
    lines = wrap(title, title_scale, max_w)
    while (len(lines) > 2 or max(text_width(l, title_scale) for l in lines) > max_w) and title_scale > unit:
        title_scale -= 1
        lines = wrap(title, title_scale, max_w)
    line_h = 9 * title_scale
    sub_scale = max(1, unit)
    sub_lines = wrap(subtitle, sub_scale, max_w) if subtitle else []
    block_h = 7 * unit + 4 * unit + len(lines) * line_h + 3 * unit + len(sub_lines) * 9 * sub_scale
    top = (h - block_h) // 2
    draw_text(overlay, margin + 3 * unit, top, 'SPACEBREAKER', unit, ACCENT, shadow=False)
    y = top + 7 * unit + 4 * unit
    d = ImageDraw.Draw(overlay)
    d.rectangle([margin, y, margin + unit - 1 + unit, y + len(lines) * line_h - 2 * title_scale], fill=ACCENT)
    for l in lines:
        draw_text(overlay, margin + 3 * unit, y, l, title_scale, TITLE)
        y += line_h
    y += 3 * unit
    for l in sub_lines:
        draw_text(overlay, margin + 3 * unit, y, l, sub_scale, SUBTITLE)
        y += 9 * sub_scale
    return overlay


def wrap(text, scale, max_w):
    """Greedy word wrap for the pixel font."""
    lines, line = [], ''
    for word in text.split():
        trial = (line + ' ' + word).strip()
        if line and text_width(trial, scale) > max_w:
            lines.append(line)
            line = word
        else:
            line = trial
    lines.append(line)
    return lines


def pick(files, select):
    if not select:
        return files
    a, b, c = (select.split(':') + ['', '', ''])[:3]
    return files[int(a) if a else None:int(b) if b else None:int(c) if c else None]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--frames', required=True, help='glob of source frames, sorted by name')
    ap.add_argument('--select', default='', help='python slice start:end:step over the sorted frames')
    ap.add_argument('--pingpong', action='store_true', help='play forward then back (seamless loop for camera drifts)')
    ap.add_argument('--crossfade', type=int, default=0, help='blend the last N frames into the first ones to loop')
    ap.add_argument('--place', choices=('cover', 'right'), default='cover',
                    help='cover: the frame fills the banner; right: it sits in the right part (screens, UI)')
    ap.add_argument('--crop', default='', help='x,y,w,h of the source frames to use (to bring a subject right and closer)')
    ap.add_argument('--hold', type=int, default=1, help='show each source frame this many times (slideshows)')
    ap.add_argument('--fade', type=int, default=0, help='frames of cross-fade between held frames (slideshows)')
    ap.add_argument('--title', required=True)
    ap.add_argument('--subtitle', default='')
    ap.add_argument('--out', required=True, help='output path without extension')
    ap.add_argument('--fps', type=int, default=15)
    ap.add_argument('--size', default='1280x480', help='MP4 size; the GIF is made at --gif-size')
    ap.add_argument('--gif-size', default='800x300')
    ap.add_argument('--gif-fps', type=int, default=12)
    args = ap.parse_args()

    files = pick(sorted(glob.glob(args.frames)), args.select)
    if len(files) < 2:
        sys.exit('need at least two frames, found %d for %s' % (len(files), args.frames))
    w, h = (int(v) for v in args.size.split('x'))
    crop = tuple(int(v) for v in args.crop.split(',')) if args.crop else None

    def load(f):
        im = Image.open(f).convert('RGB')
        if crop:
            x, y, cw, ch = crop
            im = im.crop((x, y, x + cw, y + ch))
        return im

    if args.place == 'right':
        frames = [place_right(load(f), w, h, round(h * 0.06)) for f in files]
    else:
        frames = [cover(load(f), w, h) for f in files]
    if args.hold > 1 or args.fade > 0:
        shown = []
        for i, f in enumerate(frames):
            shown += [f] * max(1, args.hold)
            nxt = frames[(i + 1) % len(frames)]
            shown += [Image.blend(f, nxt, (k + 1) / (args.fade + 1)) for k in range(args.fade)]
        frames = shown
    if args.crossfade > 0 and len(frames) > 2 * args.crossfade:
        n = args.crossfade
        head, tail = frames[:n], frames[-n:]
        frames = frames[n:-n] + [Image.blend(tail[i], head[i], (i + 1) / (n + 1)) for i in range(n)]
    if args.pingpong:
        frames = frames + frames[-2:0:-1]
    overlay = card(w, h, args.title, args.subtitle)

    tmp = tempfile.mkdtemp(prefix='sb_promo_')
    try:
        for i, f in enumerate(frames):
            out = f.convert('RGBA')
            out.alpha_composite(overlay)
            out.convert('RGB').save(os.path.join(tmp, '%04d.png' % i))
        os.makedirs(os.path.dirname(args.out) or '.', exist_ok=True)
        src = os.path.join(tmp, '%04d.png')
        subprocess.run(['ffmpeg', '-hide_banner', '-loglevel', 'error', '-y', '-framerate', str(args.fps), '-i', src,
                        '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-crf', '20', '-preset', 'slow', '-movflags', '+faststart',
                        args.out + '.mp4'], check=True)
        gw, gh = args.gif_size.split('x')
        subprocess.run(['ffmpeg', '-hide_banner', '-loglevel', 'error', '-y', '-framerate', str(args.fps), '-i', src,
                        '-vf', 'fps=%d,scale=%s:%s:flags=lanczos,split[a][b];[a]palettegen=max_colors=192:stats_mode=diff[p];'
                               '[b][p]paletteuse=dither=bayer:bayer_scale=4:diff_mode=rectangle' % (args.gif_fps, gw, gh),
                        '-loop', '0', args.out + '.gif'], check=True)
        Image.open(os.path.join(tmp, '%04d.png' % (len(frames) // 3))).save(args.out + '.jpg', quality=88)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    for ext in ('.mp4', '.gif', '.jpg'):
        print('%s%s  %d KB' % (args.out, ext, os.path.getsize(args.out + ext) // 1024))


if __name__ == '__main__':
    main()
