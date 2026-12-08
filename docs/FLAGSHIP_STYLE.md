# Flagship machine style (pilot: electrolyzer)

The new visual identity for industry machines: **real space-agency hardware, alive**. The pilot is the
electrolyzer. If the owner approves it, the same rules go to every machine. Everything is still drawn by code
(`tools/textures`, `tools/models`, block entity renderers), with no painted images.

Screenshots: `docs/screenshots/industry_flagship/` (`vanilla_*` without shaders, `iris_*` with Iris +
Complementary Reimagined, `*_running.gif` = eight frames of the unit at work).

## Materials (tools/textures/modules/machines_flagship.py)

| Texture | Use | LabPBR (_s) |
|---|---|---|
| `flagship_panel`, `flagship_panel_plain` | white painted aluminium panels, 1 px seams, 1 px screws | paint: smooth 150, dielectric; screws are steel (f0 230) |
| `flagship_aluminium` | brushed aluminium: handles, caps, stubs, clamps | aluminium (f0 232), smooth 205 |
| `flagship_foam` | orange insulation foam: lagged lines, valve bodies, collars | rough, porous |
| `flagship_foil` | gold multi-layer insulation on lids | gold (f0 231), smooth 215 |
| `flagship_tiles`, `flagship_vents` | black heat tiles: plinths, rear louvres | rough, porous |
| `flagship_hazard` | yellow/black stripes on plinth edges | – |
| `flagship_bezel` | graphite screen surround | – |
| `flagship_label_h2/_o2` | gas line colour bands: H2 red, O2 green (industrial gas code) | ink: rough dielectric |
| `flagship_lamps`, `flagship_lamps_on` | status light rail; lit lenses are emissive (alpha of _s) | lenses: emission 200 |
| `flagship_grille`, `flagship_cell_glass` | see-through parts: the renderer draws behind them | – |
| `flagship_white` | one white sprite for the renderer's flat colours | – |

Each texture stays within the 6-colour lint limit, so the detail comes from model depth and the renderer, not from
noisy textures. 1 texel = 1 model pixel everywhere: small faces use a crop of a texture, never a squeezed one.

## Model (tools/models/modules/machines_flagship.py)

- A clear silhouette in three tiers: a **plinth** (tiles, hazard edge), a **working tier** (glass cells, pump
  bay) and an **instrument head** (screen bezel, flanks, foil lid).
- Depth: the bezel trim stands 1 px proud, the pump bay is recessed 2 px, the cells stand out in front, and there
  are grab handles on stand-offs, valves and clamps.
- Function shows on the outside: the gas leaves where its outlet is (H2 on the viewer's left, as in the code), each
  outlet has its colour band, and the lagged lines run to a rear manifold.

## Live parts (client/machines/ElectrolyzerRenderer.java)

- **Screen** (12 × 6 px, readable from 2–3 blocks): the unit's name, a status light, level bars (H2O / H2 / O2),
  a charge graph over the last 20 s and the batch progress. It is full-bright, so it glows under shader packs.
- **Motion**: water in the cells at the input level, bubbles while running (2 H2 : 1 O2), the pump impeller spins
  up and coasts down, and a light chase runs on the rail. The rail blinks amber without power and red when an outlet
  is full.
- **Paint**: "SB-01" and "H2 OUT" / "O2 OUT" stencilled on the flanks. The paint takes the world light, so it is not
  emissive.
- **Network**: a machine with a live screen (`MachineBlockEntity#liveScreen`) adds its charge, progress and status
  to the client update. It is sent at most twice a second, and only when what the screen shows has changed. Machines
  without a screen still send their tanks only (GameTest
  `electrolyzerScreenSyncsChargeProgressAndStatus`).

## Screen (client/machines/FlagshipScreenStyle.java)

- Dark glass panel on a faint drafting grid, with cyan corner ticks.
- The process is drawn as a schematic: water tank → electrolysis cell (− / + electrodes, fills amber with the
  batch) → H2 tank, with an O2 branch over to its tank. The lines brighten and carry a moving dash while it runs.
- Slim cyan-edged gauges, a segmented energy column, and the formula under each tank.
- The numbers stay in the tooltips. Slot and gauge positions come from `MachineLayout.tidy()` as before.

## Rolling it out

Per machine: one model function in `machines_flagship.py` (the same materials), a renderer for its moving parts and
screen (reuse `ElectrolyzerRenderer.Quads`), `liveScreen()` on its block entity, and its schematic in
`FlagshipScreenStyle`. Add a flagship showcase shot for each one.
