# tools/ui

Interface art drawn by code: no third-party fonts, no generated images.

| File | What it does |
|---|---|
| `sbfont.py` | The flight-display font: every glyph is a few straight strokes on a 14-unit cap grid, round letters are chamfered octagons, digits are one width (tabular). Latin letters with Turkish İ ı Ş ş Ğ ğ Ü ü Ö ö Ç ç and â î û, digits, punctuation, ° % Δ × and arrows. `Font().draw(img, pos, text, size, color)` draws it supersampled at any size; `tr_num()` formats numbers the Turkish way (2.054 / 0,38). |
| `gen_font.py` | Bakes the font into `textures/font/flight.png` (64×96 px cells, 4 px per unit) and `font/flight.json` (a bitmap provider, 12 GUI px tall), writes each glyph's advance as the game measures it to `ui/flight_widths.json` (for `TextFit`'s tests), plus `docs/screenshots/ui/font_specimen.png`. |
| `cockpit_mockup.py` | Design mockups of the fighter cockpit (three displays, HUD, warning lamps, power-on frames) in the military (amber + cyan) and civil (white + blue) lines: `docs/screenshots/ui/cockpit_mockup_*.png`. Design only; nothing here runs in the game. |

    python3 tools/ui/gen_font.py
    python3 tools/ui/cockpit_mockup.py

The mockups follow general aviation and spacecraft conventions (attitude ball, speed and altitude tapes, pitch ladder,
heading tape, flight path marker, annunciator lamps with a lamp test at power-on); no layout, icon or lettering is
taken from any game.
