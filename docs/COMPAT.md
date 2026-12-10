# Spacebreaker — Renderer compatibility (Sodium, Iris, shader packs)

Owner's rule: **the mod must work with Sodium and with Iris shader packs.** Both are optional — the mod never
needs them at compile time or at run time.

Tested with (state of 2026-11-08, Minecraft 1.21.1, NeoForge 21.1.265; all optional, none bundled):

| Mod | Version tested | Status | Section |
|---|---|---|---|
| Vanilla renderer | – | reference look | – |
| Sodium | 0.8.13 | works: terrain, block entity renderers, translucent glass/visor, emissive layers as in vanilla | 4 |
| Iris + Complementary Reimagined | Iris 1.8.14-beta.1, r5.9.3 | works: our space sky, planets, haze, orbit day/night, glass, glows (fixes in section 2) | 2, 3 |
| Iris + BSL / MakeUp Ultra Fast | v10.1.8 / 9.6 | works (same fixes; MakeUp's ground a little cooler) | 2, 3 |
| Distant Horizons | 3.3.3 | works with Iris: LOD terrain kept under our sky, hazed on Venus/Titan; structures appear in LODs once visited | 3 |
| Voxy | – | not supported by the sky pass (no depth API): `AUTO` leaves the pack's sky | 3 |
| JEI | 19.70.0.469 | categories, recipes, uses and info pages for all our machines | 5 |
| EMI | 1.1.24 | same as JEI | 5 |
| Jade | 15.10.6 | extra lines (solar dust, gas machines), drawn above our HUDs; checked in game by the integrator | 6 |
| WTHIT | 12.10.2 | same lines as Jade; compiled and covered by GameTests, not run in game here | 6 |
| LambDynamicLights | 4.8.11 | helmet lamps and rover headlights give real light; fallback pools when absent | 8 |

Per world with Complementary (vanilla reference shots live in each area's screenshot folder):

| World | Kind | Shader result |
|---|---|---|
| Moon | airless | black sky, stars, Earth with phases, grey regolith, sun shadows |
| Earth orbit / Moon orbit | orbit | planet below, Sun, stars; station plates neutral grey |
| Mercury | airless | huge Sun disc, grey crust at noon and at sunrise (`iris_mercury_*`) |
| Mars | thin | own butterscotch sky, blue sunset; dust storm haze (`iris_mars_11_dust_storm` vs `vanilla_mars_11_dust_storm`), a little brighter than vanilla |
| Venus | thick | dark ground, dense orange haze, whiteout in the clouds, cloud sea above (`venus_vanilla_bug_fixed.jpg`: vanilla / before / after) |
| Titan | thick | orange haze and dim light from the generic haze pass, no Titan code (`iris_titan_*` vs `vanilla_titan_01_dunes`); ground a little warmer than vanilla, the small methane drizzle particles are hard to see under the pack |
| Pluto, Charon | airless | black sky, Charon/Pluto in the sky, Pluto's blue haze layers (drawn by its sky, so the sky pass carries them) (`iris_pluto_*`, `vanilla_pluto_05_blue_haze`); ground a little cooler than vanilla |
| Triton | airless | Neptune with its terminator, nitrogen geysers (`iris_triton_*`) |
| Enceladus | airless | black sky with Saturn and its rings, crescent phase (`iris_enceladus_*`): same as vanilla |
| Europa, Io (and Ganymede, Callisto) | airless | black sky, stars, the huge Jupiter with its terminator, Io's plumes (`iris_europa_01_jupiter`, `iris_io_02_sulfur_plume`); as dark as vanilla where Jupiter's night side faces the ground |
| Phobos, Deimos | airless | classified and handled like the Moon; no separate shader screenshots yet |

Screen effects and HUDs (all in the GUI layer, drawn over the pack's final frame) were checked under Complementary:
rocket camera and cockpit window (`iris_rocketry_24_rocket_camera`, `iris_rocketry_25_cockpit`), the transit animation
that replaces the loading screen during dimension changes (`iris_rocketry_26/27/28_transit_*`; the frames differ from
vanilla only in the animation phase, the shader run is slower), orbit HUD (`iris_rocketry_12_orbit_hud`), suit HUD on the Moon (`iris_suit_moon_03_hud_vacuum`), launch
(`iris_rocketry_07_ignition`), Mars dust tint. The reentry plasma overlay (`iris_13_reentry_plasma`, compat shot 13 with
a short view distance so the frame is ready during the heating phase) is drawn over the pack's frame as well.

Sodium only: the compat scenario shots match vanilla; chunk meshing of freshly generated Moon and Mars terrain at
12 chunks finished within the same minimum shot wait as vanilla (no stalls or timeouts). No deeper profiling done.

Screenshots: `docs/screenshots/compat/` (`vanilla_*`, `sodium_*`, `iris_*` = Complementary, `bsl_*`, `makeup_*`;
`iris_bug_*` are the state before the fix, `before_after_complementary.jpg` puts both side by side). All taken with
Sodium 0.8.13 + Iris 1.8.14-beta.1 on Mesa llvmpipe (software GL 4.5).

## 1. The problem

Iris chooses a shader pack's program set from the dimension id (`Iris.getCurrentDimension()`): first the pack's
`dimension.properties`, then `effects = minecraft:the_end / the_nether`, otherwise the id itself — which packs map to
the Overworld programs (Complementary: `dimension.world0=*`). The Overworld programs then

1. paint their own atmosphere over every pixel without geometry (`gbuffers_skybasic` overwrites colours,
   `deferred1` adds volumetric clouds and aurora) — the sky our `DimensionSpecialEffects` draws never reaches the
   screen: brown/grey sky with clouds on the Moon, grey void in orbit with no planet below;
2. read vanilla's weather (space worlds inherit the Overworld's rain in vanilla) — wet, rainy Moon;
3. light the ground with their warm, atmosphere-filtered sun plus an ambient fill derived from the `skyColor`
   uniform — black biome sky = no fill, grey regolith looks like sand.

**Why not the End program?** Mapping airless worlds to `world1` was examined in Complementary's source: the End
`deferred1` overwrites every sky pixel with the purple End sky and End stars, `gbuffers_skytextured` outputs a flat
colour, and terrain gets a dim purple light with no day/night. The Moon needs hard white sunlight and shadows that
follow the Sun, which only the Overworld programs give. So we keep the Overworld programs and correct their inputs.

## 2. How it works (package `compat/`)

| Piece | What it does |
|---|---|
| `SpaceWorlds` | classifies every dimension from its celestial body JSON: `ORBIT`, `AIRLESS` (vacuum), `THIN_ATMOSPHERE` (< 20 kPa, Mars), `THICK_ATMOSPHERE` (Venus, Titan), `VANILLA` (Overworld, Nether, End, unknown). New worlds are covered by adding `dimension` / `orbit_dimension` to their body JSON — a GameTest fails if a `spacebreaker:` dimension has no body. |
| `client/ShaderSkyPass` | **sky replacement.** Iris renders into Minecraft's own depth buffer, which still holds the scene depth after the pack's final pass. NeoForge fires `RenderLevelStageEvent.Stage.AFTER_LEVEL` in `GameRenderer` right after `LevelRenderer.renderLevel` returns — after Iris's composite/final passes, before the depth clear for the hand. There our normal sky (`level.effects().renderSky`, unchanged vanilla code) is drawn into an off-screen target and copied onto the frame with `glDepthRange(1,1)` + `GL_LEQUAL`, i.e. only where the depth is still the cleared far value: the sky. Terrain, entities and the hand keep the pack's shading. Works with any pack, no pack-specific code. |
| `client/HazePass` | **thick and dusty air.** Packs ignore vanilla fog and the light map, so Venus was a bright beige desert. At `AFTER_SOLID_BLOCKS` the terrain fog the world set up this frame is captured (start, end, shape, colour — after every mod's `ViewportEvent` fog handlers); the world's own `adjustLightmapColors` gives its full-daylight colour. After the pack's final pass (and after the sky pass) the depth buffer is copied (`glCopyTexSubImage2D`, avoids a feedback loop and converts formats) and the core shader `spacebreaker:compat_haze` applies `frame * tint * (1 - f) + fog * f` to scene pixels only (two blended draws). Thick atmospheres get haze + tint; thin ones (Mars) get haze only while their fog is closer than 80 % of the render distance (dust storms). Generic: Titan or any new world uses its own fog and light map. |
| dawn white balance (`HazePass.dawnBalance`) | packs colour sunlight by the sun's height as if it shone through Earth's air, so the Moon and Mercury turned orange/pink at sunrise and sunset. Packs take the height from vanilla's sun angle; from the same angle the pass pulls red and green back toward blue on scene pixels of airless worlds (up to −42 % / −18 % at the horizon, nothing above ~40° or at night). A multiply can only darken, which suits a grazing sun. Checked with Complementary on the Moon and Mercury. |
| `mixin/iris/PackCloudsMixin` | `DimensionSpecialEffects.getCloudHeight` → 25000 in space worlds while a pack is active. Iris passes it as `cloudHeight`; pack clouds move beyond their draw distance (no clouds in front of distant terrain, no cloud shadows). Our sky effects draw clouds themselves, vanilla never reads it there. |
| `mixin/iris/PackAmbientMixin` | `ClientLevel.getSkyColor` → a cool fill in airless worlds while a pack is active (Iris passes it as `skyColor`). Packs use it differently: Complementary adds `pow(skyColor, 0.75)` to a warm, atmosphere-filtered sun and needs (0.20, 0.30, 0.72) to bring grey regolith back to neutral; MakeUp mixes 60 % of it into an already neutral ambient, so other packs get a near-neutral (0.20, 0.23, 0.32); BSL ignores it. The pack family is read from Iris's current pack name (internal method, by reflection; unknown → moderate value). Mars keeps its biome sky colour (butterscotch fill is right there). |
| `mixin/ClientWeatherMixin` | client-side `getRainLevel` / `getThunderLevel` = 0 in space worlds (always, with or without Iris). Server-side weather is untouched. |
| `CompatMixinPlugin` | the `iris.*` mixins are only applied when Iris (or Oculus) is installed: without it the game runs the exact vanilla code paths. |
| `client/ShaderState` | Iris is reached only through its public API `net.irisshaders.iris.api.v0.IrisApi` (`isShaderPackInUse`) by reflection. |
| glass pass (`compat_sky_glass`) | our sky blended in behind glass and water: where only translucent blocks cover the sky (Iris's `depthtex1` vs. our depth copy after the translucent blocks), the pack's glass colour is kept at 35 % (section 3, "Windows"). |
| `client/LateEffects` | glows that write no depth (plumes, beams, lamp cones) are queued while the sky pass is active and drawn after our sky and haze, against the scene depth (`drawOrDefer`). |
| `client/PackTime` + `iris.PackSunMixin` / `iris.PackWorldTimeMixin` | in orbit worlds the pack's sun angle and world time follow the orbit's own day and night. |
| `client/InfoOverlayDepth` | with Jade or WTHIT installed, clears the GUI depth before their box is drawn, so it is never hidden behind our HUD layers. |
| `client/ClippedLines` | outline boxes cut just in front of the camera: Iris's line programs stretch an edge that runs behind the camera across the view. |
| `client/LodDepth` | Distant Horizons' depth texture through its API, so the sky and haze passes keep LOD terrain. |
| `ShaderSkyPass.spaceView` | a hook (default off) for features that turn a vanilla-sky world's sky into space for a while (rocketry's seamless ascent and descent on Earth): while it answers true, the pack's sky and clouds are replaced there as in our space worlds, so the climb ends in the same sky the orbit shows. |
| `client/DhCompat` | what Distant Horizons draws, by reflection: `active()`, `lodReachBlocks()` (its LOD distance), `curvatureRatio()` (its earth curvature setting), `lodUnder(x, z)` (LOD data in that column), `hideLods(boolean)` and `hideFog(boolean)` hold DH's LOD pass and its fog pass back by cancelling DH's before-render and before-fog events (`DhRenderGate`, `DhFogGate`, compiled against DH but loaded only when it is there), lifted on logout. No DH setting is touched. **Do not override DH's `renderingEnabled` through its config API:** in DH 3.3 that setting is linked to its quick render toggle, whose listener saves the override to `config/DistantHorizons.toml` (`rendererMode = "DISABLED"`), so a player's LODs stayed off for good after one rocket flight (found by the integrator, b302218e and earlier). `lodUnder` passes DH a soft terrain-data cache (`createSoftCache`, one per world, closed on logout): DH 3.3.3 refuses a column query without one ("Missing [IDhApiTerrainDataCache]"), so every query failed and LOD-aware hand-overs never saw LOD ground (integrator, r67). Under a shader pack DH draws its translucent LODs (water) in a deferred pass announced by its own `DhApiBeforeDeferredRenderEvent`, which DH fires by that class: `DhDeferredRenderGate` cancels it too, or the LOD water stays as a pale square sheet 4096 blocks across over the planet ball (integrator, r66). Cancelling the before-render event is what DH itself does for dimensions the player told it to ignore. In orbit worlds (`SpaceWorlds.Kind.ORBIT`: Earth orbit, the shared orbit, the Earth–Moon scene) the LODs are always held back, on top of what `hideLods` asks for (a client tick keeps it current): DH builds LODs for those void pocket worlds too and drew them as a flat, light blue plane with stepped edges where the Earth ball should be (integrator, ship garage under Complementary with DH, dd85fa04). Surfaces (Moon, Mars, ...) keep their LODs. DH still builds LOD data for those worlds ("Unknown Chunk Generator detected: PlanetChunkGenerator"); stopping that would need DH's per-dimension settings, which live in the player's config file, so it is left alone. Verified by the integrator on f08bce96 with DH 3.3.3 (whole 69+70 flight): `rendererMode` stays `DEFAULT` after the run, DH is seen (LOD reach 4096 blocks), the sky wedge and band are gone, and DH's fog is off in space worlds (black Moon sky). The state is read again every game tick, and at the latest every quarter second or on a world change (DH's API objects appear only after its start-up; game time can stand still); the first reading in a world is logged once ("Distant Horizons seen: …"). Every reason it reports DH as off is logged once as an INFO line starting "DH state:" (not in the mod list or classes not visible, `Delayed.configs` still null, the rendering switch's value and type). DH's classes are taken from the class loader of its NeoForge entry class. In airless worlds (orbits, the Moon) DH's fog is always held back (it would paint them with the Overworld's haze), on top of what `hideFog` asks for; a client tick keeps this current. The curvature and terrain-data parts are looked up separately, so one a DH version lacks only switches off what needs it. For effects that hand the ground over high up (the seamless ascent's planet ball): DH draws its LODs after our terrain passes wherever the depth is still far, so far LOD ground shows around a ball that only covers the normal terrain. |

Full-screen effects and HUDs stay in the GUI layer (drawn on top of the pack's final frame) — unchanged.

### Settings — `config/spacebreaker-compat-client.toml`
```
[shaders]
spaceSky = "AUTO"        # AUTO | ALWAYS | OFF
hidePackClouds = true
atmosphereHaze = true    # haze/tint/dawn pass (two full-screen draws); off on slow GPUs
```
`AUTO` replaces the pack's sky in space worlds; with Distant Horizons it also tests DH's depth texture, with Voxy
(no depth API) it stays off. `ALWAYS` does it anyway; `OFF` leaves the pack alone.

### Drawing "right after the sky"
Code that draws sky decorations at `RenderLevelStageEvent.Stage.AFTER_SKY` (planet dots, the ascent darkening) works
with shader packs too: on vanilla-sky worlds (Earth) the pack keeps them; in our space worlds `ShaderSkyPass` replays
the AFTER_SKY stage into its off-screen sky, so they come back on top of the pack's frame
(`iris_planet_dots_mars_earth`, `iris_planet_dots_earth_jupiter`). `ShaderSkyPass.replayingAfterSky()` tells a
listener which of the two calls it is in (draw nothing that is not sky, e.g. no depth writes).

## 2b. Holograms and previews: `compat/client/GhostBlocks`

For structure projectors, placement previews and other "ghost" blocks: `GhostBlocks.render(poseStack, buffers, state,
r, g, b, alpha)` at `RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS` (pose stack translated to the camera,
`Minecraft.getInstance().renderBuffers().bufferSource()`), then `GhostBlocks.flush(buffers)` once per frame. It draws
the block's baked model through `Sheets.translucentCullBlockSheet()` with scaled alpha and full-bright light, so Iris
batches it as a translucent entity and packs shade it with their translucent program (correct alpha and sorting).
Avoid immediate-mode position/colour drawing for world-space holograms: packs may discard or recolour it.
The Hologram Projector (`client/blueprint`) uses the same technique (translucent block sheet, tinted, alpha) plus
`RenderType.lines()` outlines; checked with Complementary: `iris_blueprint_01_launch_site`, `iris_blueprint_04_habitat`.
`vanilla_14_ghost_blocks` / `iris_14_ghost_blocks`: a 4×2×2 ghost (steel, tanks, glass) between the prop rows; with
Complementary the tint is weaker (the pack re-lights translucent entities) but the ghost stays clearly visible.

## 3. Known limitations

- **Ground tint differs slightly per pack:** the ambient fill above is a compromise per pack family; packs not
  tested here may look a little warm (sandy) or cool (lavender) on the Moon by day.
- **Haze strength:** the pack's own (brighter) lighting sits under our haze, so Mars storms read a little lighter
  than vanilla at mid distance; Venus matches closely. Translucent blocks and particles in front of terrain are hazed
  by the depth of what is behind them.
- **Low sun on airless worlds:** the dawn white balance removes most of the packs' orange; the result is a little
  cool and darker than vanilla right at the horizon. Packs that tint dawn much more or less than Complementary are
  only partly corrected.
- **Pack bloom/lens flare** around the pack's own sun can bleed a little onto terrain silhouettes; the Sun disc
  itself is ours.
- **Distant Horizons / Voxy:** their far terrain lives in its own depth buffer, not in Minecraft's.
  - Distant Horizons: `LodDepth` reads DH's depth texture through DH's public API (`DhApi.Delayed.renderProxy
    .getDhDepthTextureId()`, the same texture Iris attaches to its DH framebuffers) and its far value; the sky
    composite (core shader `compat_sky_composite`) keeps pixels where DH drew terrain, and the haze pass treats them
    as beyond the render distance (fully hazed on Venus/Titan). With that, `AUTO` stays on with DH.
  - Tested with DH 3.3.3 + Iris + Complementary before the DH depth support: `AUTO` then switched our passes off and
    the Moon showed the pack's blue Overworld sky (`dh_auto_moon_before_lod_support`); `ALWAYS` gave the right sky
    (`dh_always_moon`).
  - Verified with the DH depth support (DH 3.3.3 + Iris + Complementary, `AUTO`, fresh world,
    `-Pscenario=lod -PwithCompat=true`): on the Moon the LOD terrain beyond the 6-chunk view stays visible under the
    black sky and stars (`dh_lod_moon_verified`); on Venus it is covered by the thick haze as intended
    (`dh_lod_venus_verified`); no errors from our passes in the log. The curved horizon and the dithered fade
    between real and LOD chunks on the Moon are DH's own settings. If DH's texture cannot be read, `AUTO` falls
    back to off as before.
  - Voxy: no depth API; `AUTO` keeps the passes off, `ALWAYS` paints over its terrain.
- **Sun direction vs. shadows:** packs cast shadows from vanilla's sun path (plus their own `sunPathRotation`); our
  drawn Sun also tilts with the observer's latitude. Near the poles the two differ by up to the latitude.
- Shader packs that use a different dimension mapping (custom `dimension.properties` entries for `spacebreaker:*`)
  get the program set they ask for; the sky replacement still applies.
- Not part of this layer, noticed while testing: server-side, `level.isRaining()` on the Moon follows the
  Overworld's weather (vanilla's derived level data). `SolarPanelBlockEntity` uses it — solar output drops on the
  Moon when it rains on Earth (industry area).

- **Blue "water" particles are faded by Complementary:** its `gbuffers_textured` recognises blue particles
  (`b > 1.15·(r+g)`, as vanilla `FALLING_WATER` / `RAIN`), pales them and drops ~60 % of them by dither. Titan's drizzle
  now uses its own methane drop particle and is visible under the pack (`iris_titan_03_methane_rain`); it reads darker
  than in vanilla because Titan's dim light and haze apply to the drops too. Other areas: avoid blue-dominant vanilla
  water particles for effects that must stay visible with shaders.

- **Light pools / added light (helmet lamps):** re-drawing lit blocks full-bright through a translucent type works,
  but packs light full-bright vertices as torch light, so the pool turns orange (`iris_eva_lamp_pool_current`).
  Drawn additively with `RenderType.eyes(TextureAtlas.LOCATION_BLOCKS)` (packs: emissive "eyes" program) it stays
  white under Complementary and looks the same in vanilla (`iris_eva_lamp_pool_eyes`): recommended for light effects.
  The safety tether (`RenderType.leash()`) and the MMU gas puffs (particles) are visible under the pack
  (`iris_eva_tether`, `iris_eva_mmu`).
- **Rovers, satellites, station (checked with Complementary):** rover headlights and light cones show on the Moon and
  on Mars at night, wheel tracks stay visible, the HUD is unchanged (`rover_moon_vanilla_vs_iris`,
  `rover_mars_vanilla_vs_iris`). Satellites in orbit, the station and the capsule render as without shaders
  (`rocketry_satellites_station_vanilla_vs_iris`). The rover's blob shadow is replaced by the pack's real shadow.
  Station window: its texture is semi-transparent but the model is `cutout`, so vanilla draws an opaque blue pane while
  the pack shows it dark (`rocketry_station_window`); it is `translucent` now (see the next point).
  Habitat module, Heat Siphon at night and the solar array: `habitat_siphon_solar_vanilla_vs_iris.jpg`.
- **Windows, water and other translucent surfaces in front of the sky:** they write depth, so the sky pass alone
  left the pack's (pale, Overworld) sky behind them. Iris keeps a copy of the depth from just before its translucent
  pass (the pack's `depthtex1`: terrain and entities, no glass or water), read by reflection in
  `ShaderState.opaqueDepthTexture()`; where only translucent geometry covers the sky, our sky is blended in and the
  pack's glass colour is kept at 35 % (`compat_sky_glass`). (A copy of our own at `AFTER_BLOCK_ENTITIES` was tried
  first: Iris draws entities after that point, so rockets in front of the sky turned dark.) After the translucent
  pass the opaque frame of a window cannot be told from its pane, so a block whose texture mixes an opaque frame with
  a see-through pane puts them in two layers (NeoForge `neoforge:composite` model: frame `cutout`, pane
  `translucent`), as the station window does. `habitat_window_steps.jpg`: vanilla, pack before, after, and with the
  split model; `station_jolt_coldtrap_aerostat_vanilla_vs_iris.jpg`: habitat inside, docked capsule, docking jolt,
  polar cold-trap crater, Venus aerostat.
- **Day and night in orbit:** orbits have their own day and night (the planet's shadow, `OrbitDaylight`), shown
  through our sky and the world's light map, which packs ignore: the pack lit the station from vanilla's sun angle,
  so it stayed in full sun on the night side. While a pack is active in an orbit world, Iris's sun angle and
  worldTime follow the orbit instead (`compat/client/PackTime`, mixins `iris.PackSunMixin` and
  `iris.PackWorldTimeMixin`): orbital noon in sunlight, midnight in the shadow, dusk across the penumbra
  (`orbit_day_night_vanilla_vs_iris.jpg`). Without a pack nothing changes.
- **Very dark and very bright surfaces (Uranus' moons):** checked with Complementary on Umbriel (dark plains, the
  bright Wunda floor) and Oberon (dark-floored crater, mountain, chasma): the pack's exposure keeps both ends: Wunda
  stays white without blowing out, the dark crater floor stays clearly darker than its rim, nothing turns black.
  As on the Moon, the pack's ground is brighter and a little warmer than vanilla (`umbriel_habitat_night_vanilla_vs_iris`,
  `oberon_vanilla_vs_iris`). The habitat module at night (lamp inside) looks as without shaders, with the night
  sky in the windows (last row of the Umbriel sheet).
- **Lunar shuttle on a landing beacon pad, Venus descent probes, regolith excavator:** same as without shaders
  (`shuttle_probe_excavator_vanilla_vs_iris.jpg`); the probes under their parachutes take Venus' daylight tint and
  haze like the ground around them. Showcase note: `server.tell(new TickTask(t, ...))` does not wait for tick `t`
  (it only defers under load); delayed showcase actions use `RocketryScenario.later`. With a pack the client is
  much slower than the server, so moving things are released continuously rather than timed to the frame.
- **Mars dust storm:** the storm closes vanilla's terrain fog in to 22 blocks; the haze pass captures exactly that
  (start 0, end 22 at full strength) and applies it over the pack's frame. The pack adds next to no fog of its own
  there, so the two do not stack. With a pack the storm looks a little thinner than vanilla because the pack lights
  the ground brighter under the same fog amount and colour. Dust devils render and cast pack shadows.
  `mars_storm_haze_steps.jpg`: vanilla, pack with `atmosphereHaze = false`, pack with the haze, dust devil.
- **Mars lander and the launch console:** the lander on Mars looks as without shaders; the console is a screen,
  drawn after the pack's frame, so its rows (including the cargo route row of uncrewed cargo rockets) cannot be
  affected by a pack (`mars_lander_console_vanilla_vs_iris.jpg`).
- **Micrometeorite streaks and tiny worlds:** the streaks are drawn right after the sky (AFTER_SKY), which the sky
  pass replays, so they show with a pack; at very low frame rates there are fewer of them (one spawn batch per
  frame, reported to the planet engine area). Dark Bennu and bright Hydra keep their contrast under the pack's
  exposure: Bennu's rubble stays dark but readable, Hydra's ice is bright without blowing out
  (`meteor_bennu_hydra_vanilla_vs_iris.jpg`).
- **Comets:** in space worlds the comet tails are part of our sky. On the Overworld the pack keeps its own sky
  and clouds: Halley in 2061 is drawn, its dust tail partly hidden behind the pack's blocky night clouds (they are in
  front of it, as clouds are). 67P's surface and jets look as without shaders (`comets_vanilla_vs_iris.jpg`).
- **Base blocks (pressurised glass, porthole, LED panels, sliding door, warning light):** the glass is see-through and
  tinted under the pack, the LED panels light the corridor at night as in vanilla, door and warning light render
  (`base_blocks_vanilla_vs_iris.jpg`). The rotating warning-light beam was not caught in a still frame.
- **Glows without depth (rocket plumes, beams) in front of the sky:** emissive translucent render types
  (`entityTranslucentEmissive`, `eyes`) write no depth, so the sky pass, which copies our sky wherever the depth is
  still far, painted over them (the NTR plume vanished under the pack). `compat/client/LateEffects.drawOrDefer(pose,
  buffers, (p, b) -> ...)` draws such an effect at once without a pack, and with the sky pass active queues it and
  draws it after our sky and haze, tested against the scene depth (`ntr_plume_late_effects.jpg`: vanilla, pack before,
  pack with the deferral). Effects that do write depth (glass, water, ice) get our sky blended in behind them; that
  blend now only covers translucent blocks (depth after AFTER_TRANSLUCENT_BLOCKS), not translucent entities.
- **Mars clouds, canyon fog, seasonal frost:** clouds are part of our sky; the canyon morning fog is the world's fog,
  applied by the haze pass; frost blocks render as in vanilla (`mars_clouds_fog_frost_vanilla_vs_iris.jpg`). The
  ground looks browner than vanilla's grey basalt under the pack's warm sunlight.
- **Blocky planets (`BlockyBodyRenderer`, voxel ball or cube):** drawn in the sky, so the sky pass carries them over to
  the pack unchanged: Earth over the Moon by day and night looks the same with and without Complementary in both styles
  (`blocky_earth_vanilla_vs_iris.jpg`; rows: voxel vanilla/pack ×2, cube vanilla/pack ×2).
  Since the bodies depth-test among themselves (hidden corners), the sky pass's off-screen target has a depth
  buffer and clears it with depth writes on: `glClear` skips depth while the mask is off, and the never-cleared 0
  hid every planet under the pack (`blocky_earth_depth_iris.jpg`, with moon's 0c04bca9: columns voxel vanilla/pack,
  cube vanilla/pack). Shot 10c shows no ground under the pack only because the 80-tick wait is too short for the
  slower chunk builds; with 400 ticks the ground is there and not hidden by the planet.
- **Docking jolt:** a camera roll/pitch from `ViewportEvent.ComputeCameraAngles`; Iris builds its matrices from the
  same camera, so the shake is the same with a pack (at most about 2°, too small to tell apart in a still frame).
- **Inside a closed module the pack's ambient fill is blue:** the airless sky colour handed to the pack
  (see above) is what lights a room that only gets sky light through windows; a lamp brings it back to neutral.
- **Pack border fog on airless worlds:** terrain at the edge of the render distance fades to the pack's fog colour,
  derived from the sky colour we hand it (pale blue), not to black.
- **Silhouette halo at night on thin-air worlds:** where the pack's own sky is much brighter than ours (Mars at night),
  its anti-aliasing leaves a one-pixel pack-coloured rim along terrain edges.

## 3b. Performance

Measured with the `perf` scenario (`-Pscenario=perf`, Mesa llvmpipe software GL at 1920×1080 — absolute frame rates
are far below a real GPU; the relative numbers matter) and GL timer queries (`-Dspacebreaker.compat.profile=true`).

| | Moon | Mars | Titan | Europa |
|---|---|---|---|---|
| Server: 81 fresh chunks (ms/chunk) | 13.6 | 22.1 | 10.4 | 11.4 |
| Client view built (vanilla / Sodium / Iris) | ≤ 1.1 s / ≤ 1.1 s / ≤ 1.1 s | same | 2.1 / 1.1 / 1.1 s | ≤ 1.1 s all |
| Vanilla fps (llvmpipe) | 19.5 | 18.5 | 24.6 | 23.4 |
| Sodium fps (llvmpipe) | 15.9 | 15.7 | 18.9 | 23.2 |
| Iris + Complementary fps (llvmpipe) | 1.5–1.8 | 1.6–1.7 | 1.7–1.9 | 1.9–2.0 |
| Sky pass GPU ms/frame (Iris) | ~7 | ~14.6 | ~7.3 | ~7.7–12 |
| Haze pass GPU ms/frame (Iris) | – | – (no storm) | ~17–19 | – |

- With Iris the frame takes ~550 ms on llvmpipe; our passes are 1–2 % (sky) and ~3 % (haze) of it. On a GPU both are
  a full-screen draw or two: well under a millisecond.
- Sodium is slower than vanilla on llvmpipe (it is tuned for GPUs); not a mod issue. Chunk generation is the same with
  and without Sodium/Iris (server side), Mars being the most expensive terrain.
- `GhostBlocks`: 16 ghost blocks ≈ 0.15–0.23 ms/frame GPU (vanilla, llvmpipe).
- Optimisations: the duplicate sky inside the pack's world pass is skipped (`SkipPackSkyMixin`), but only while
  ours replaces it fully (`ShaderSkyPass.replacesPackSkyFully()`: a space world, or the space view at full strength);
  during a partial hand-over of the seamless ascent ours is blended over the pack's, which is then still drawn
  (3fd0468b; checked by the integrator with DH + Complementary, k 0.05–0.89: no cut or black band. Also checked without DH
  under BSL v10.1.9 and MakeUp UltraFast 9.6b, which draw the sky through `gbuffers_skybasic`: the whole climb and
  the re-entry blend smoothly from the pack's day sky into ours, no cut, no black band, no second sun; the night pad's
  floodlight beams keep their fades; the Moon's sky is black with the Earth in place. Contact sheets
  `docs/screenshots/compat/skybasic_{bsl,makeup}_ascent_pad_moon.jpg`. Pack look, not ours: MakeUp lights the rocket
  in the mid climb almost black from behind and washes the ball in its teal fog until the space view is in); the haze pass only
  runs where it changes something and can be switched off (`atmosphereHaze`). Further steps if needed on real
  hardware: half-resolution sky target, merging the two haze draws.

## 4. How to test

Downloads for testing only (never committed) — see `docs/DEV_WORKFLOW.md` → "Shader compatibility test downloads".
Other packs used for the cross-check (Modrinth, free):
```
curl -sL -o run-showcase/shaderpacks/BSL_v10.1.8.zip https://cdn.modrinth.com/data/Q1vvjJYV/versions/Y68yiql9/BSL_v10.1.8.zip
curl -sL -o run-showcase/shaderpacks/MakeUp-UltraFast-9.6.zip https://cdn.modrinth.com/data/izsIPI7a/versions/t4YRxQug/MakeUp-UltraFast-9.6.zip
```
The `compat` showcase scenario shoots the same 12 views in every setup: Moon by day/low sun/night with Earth,
a prop stage (solar panels, tanks, filler, console, glass, lanterns), a suited player (visor), Earth orbit
(down and up), Moon orbit, Mars day/sunset/night.
```
# vanilla
LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew runShowcase -Pscenario=compat
# Sodium only: run-mods/ holds only sodium.jar, or iris.properties has enableShaders=false
... ./gradlew runShowcase -Pscenario=compat -PwithCompat=true -PshotPrefix=sodium
# Sodium + Iris + pack named in run-showcase/config/iris.properties
... ./gradlew runShowcase -Pscenario=compat -PwithCompat=true -PshotPrefix=iris
# a subset of shots
... -Pshots='0[1357]_.*'
```
Showcase properties for compatibility runs: `-PwithCompat=true` (copies `run-mods/*.jar`: Sodium, Iris, DH),
`-PwithJei`, `-PwithEmi`, `-PwithJade`, `-PwithWthit`, `-PwithDynLights` (from Maven/Modrinth), `-PshotWidth` /
`-PshotHeight` (window), `-PguiScale` (0 = auto), `-Poffhand=<item id>`, `-Pretreat=N` (a second shot from N blocks
back and N/5 up, looking at the same spot with a 6-chunk view, `<name>_far`, for LOD checks; `-PretreatTicks` = wait there, default 1500). With a pack, chunks build slowly: a shot taken right after a
teleport can show only sky; give it a longer wait before calling it a bug.

`./gradlew runGameTestServer` runs `testmod/compat/CompatGameTests` (classification of every body/dimension, no
Overworld weather in space kinds, server weather untouched, Iris-only mixins gated, config defaults).

What to look at: sky pure black with stars in airless worlds; Earth/planet discs present and correctly occluded by
terrain and blocks (sharp silhouettes, no halo); no clouds or rain; regolith grey, not sand; Mars sky butterscotch
by day, blue-ish around the setting Sun; hand, held items and GUI effects on top.

## 5. Recipe viewers: JEI and EMI

Optional, like the renderer integrations: JEI loads `compat/jei/SpacebreakerJeiPlugin` through its `@JeiPlugin`
annotation and EMI loads `compat/emi/SpacebreakerEmiPlugin` through `@EmiEntrypoint`; without them nothing in those
packages is ever loaded. Only their APIs are on the compile classpath (`compileOnly`, versions in
`gradle.properties`: JEI 19.70.0.469, EMI 1.1.24+1.21.1); they are never bundled.

What is shown (data in `compat/recipes/RecipeViewerData`, shared by both plugins and the GameTests):

| Category | Machine (icon and catalyst) |
|---|---|
| Crushing, Arc Smelting, Pressing, Fabricating | crusher, arc furnace, press, fabricator |
| Refining, Electrolysis, Cryogenic Liquefaction | refinery, electrolyzer, cryogenic liquefier |
| Sabatier Reaction, Regolith Heating, Ice Melting, Chemical Reaction | Sabatier reactor, regolith heater, ice melter, chemical reactor |
| Sintering, Uranium Enrichment | sintering furnace, gas centrifuge (`jei_emi_enrichment_item_duct.jpg`) |
| Suit Modules (smithing) | smithing table: template + suit piece + module = fitted piece, every fitting combination |
| Smelting (vanilla) | the arc furnace is added as a catalyst (it smelts anything a furnace can) |
| Information pages | Rocket Assembler (rockets are assembled from parts, not crafted), Atmosphere Processor, Item Duct (sneak-use an end: pull / filter) |

Each processing recipe shows its item inputs, fluid inputs and outputs as tanks with amounts, the press die or other
tool (not consumed), bonus outputs with their chance, energy (FE/t and total), time, and in red
"Research needed: X" / "Gereken araştırma: X" when a technology's `unlocks` lists the recipe id or its result item.
New recipe kinds only need a line in `RecipeViewerData.CATEGORIES` and a title in `CompatModule` (a GameTest fails
when a `ProcessingRecipe.Kind` in `MachinesModule` has no category).

Vehicles and spacecraft made at a crafting table (rover, RTG, space probe, communication and observation
satellites, 3-crew capsule) are plain `minecraft:crafting_shaped` recipes: both viewers list them in their own
Crafting category with no help from us (`jei_crafted_vehicles.jpg`, `emi_crafted_vehicles.jpg`; showcase shots
`*_recipe_<item>`). Also checked: cargo module, landing beacon, suit maintenance station, regolith excavator,
aerostat platform kit, Venus descent probe and solar array (`jei_emi_night_additions.jpg`, JEI top, EMI bottom);
their recipe tags are named, so EMI reports no untranslated tags. The Sintering category (industry) shows with the sintering furnace as icon and catalyst
(`jei_emi_sintering.jpg`). Asteroid mining (`jei_emi_asteroid_mining.jpg`, uses of Bennu and Eros regolith): carbonaceous rubble
in Regolith Heating (water, CO2, coal dust), stony rubble in Crushing (iron, nickel dust); the `c:regoliths/*` tags
are named. JEI opens a uses view on its own Block Tags tab; our categories are the other tabs. Comet ice melts in Ice Melting (it is in `c:ices/water`);
comet dust (and Encke and Halley dust) now has its own Regolith Heating recipe (water, CO2, tholin) and is
also a carbonaceous regolith (`emi_comet_dust_recipes.jpg`). The Mars lander, like every rocket, is assembled,
not crafted: the Rocket Assembler information page covers it.

Screenshots: `jei_*` and `emi_*`. Test: `./gradlew runShowcase -Pscenario=jei -PwithJei=true` or
`-Pscenario=emi -PwithEmi=true` (JEI/EMI come from maven.blamejared.com / maven.terraformersmc.com).

Tag names: viewers show `tag.item.<ns>.<path>` on tag slots. Every item tag of ours used in a recipe has one now
(metals in `EarthModule`, the rest as fallbacks in `CompatModule.TAG_NAMES`, added only when the owning area has not
named it); the GameTest `everyRecipeTagOfOursHasAName` fails for a new unnamed one. REI is not covered yet.

## 6. Block info overlays: Jade and WTHIT

Optional, compile-only (Modrinth Maven, `jade_version` / `wthit_version` in `gradle.properties`, never bundled).
Jade finds `compat/jade/SpacebreakerJadePlugin` through `@WailaPlugin`; WTHIT finds `compat/wthit/SpacebreakerWthitPlugin`
through `waila_plugins.json`. Both show the lines of `compat/info/BlockInfoLines`, client side only (the values are
already synced to the client by the block entities):

- Solar panel: "Dust: 42%, output: 66%" / "Toz: %42, verim: %66" (dust on the cells, `SolarPanelBlockEntity`).
- Gas machines (Oxygen Filler, Oxygen Distributor, Suit Station; `GasMachineBlockEntity`, which have no screen):
  "Tank: 2:30 / 5:00 (50%)", "Holding: <item>" or "Nothing inserted", and "Piped oxygen: 0:30 / 53:20". The piped
  oxygen is not synced to the client, so it comes as server data: Jade `register` → `registerBlockDataProvider`,
  WTHIT `SpacebreakerWthitCommonPlugin` (`common` entrypoint in `waila_plugins.json`) → `blockData`, both through
  `BlockInfoLines.serverData`, only for gas machines. Energy (FE) and the item slot are shown by the overlays' own
  NeoForge capability views (Jade's built-ins, WTHIT's `waila:neo`). Jade's own fluid view of the oxygen input reads
  "Empty" because the pipe input handler reports no fluid; the piped line is the real amount.

New lines go into `BlockInfoLines.lines` and show in both overlays. GameTests: `dustySolarPanelShowsDustAndOutput`,
`gasMachineShowsTankAndPipedOxygen`.
Showcase: `-Pscenario=info -PwithJade=true` or `-PwithWthit=true` (01: a dusty panel, 02: an Oxygen Filler with a half-full tank and piped oxygen, under the crosshair).
**Not yet run in the game here:** starting the client with the Jade or WTHIT jar was not permitted in this test
environment; the plugins compile against both APIs and the line itself is covered by the GameTest.

## 7. Release checklist (1.0)

- **Dedicated server:** the GameTest server runs on the dedicated-server side with every module (all tests pass).
  Client classes are only referenced from client packages, from compat plugins that only the client-side mods load,
  and from mixins in the client list. Play-to-client payload handlers in common code go through hooks the client
  fills in at setup (`SuitNetwork.onSuitStatus` and friends, `MachineBlock.CLIENT_LOOP`): no client class is named.
- **Optional mods:** Iris, Sodium, JEI, EMI, Jade and WTHIT are `optional` dependencies with minimum versions in
  `neoforge.mods.toml` (an older one is refused with a message, not a crash); Distant Horizons and Voxy are only read by
  reflection and need no entry. Without any of them the mod runs unchanged.
- **Showcase pass with a pack** (`-PwithCompat=true`, Iris + Sodium + Complementary in `run-mods/`; add DH for `lod`):
  `compat`, `moon`, `mars`, `mars_dust`, `mars_clouds`, `mars_frost`, `venus`, `mercury`, `mercury_sunrise`,
  `inner_orbit`, `phobos`, `rocketry -Pshots='(32|34|35|37|47|49|50|52)_.*'`, `rover_moon`, `rover_mars`,
  `sky_planets`, `coma_sky`, `jovian`, `io`, `ganymede`, `saturnian`, `suit_eva_titan`, `enceladus`, `miranda`,
  `umbriel`, `oberon`, `triton`, `pluto`, `churyumov_gerasimenko`, `halley`, `bennu`, `hydra`, `lod`.
  Look for: our black sky with stars and planets (not the pack's blue), no pack clouds, haze on Venus/Titan/Mars
  storms, plumes and glows in front of space, windows showing space, orbit night darkening.

- **Shared orbit world (`spacebreaker:orbit`):** the orbit space of every body without its own orbit world (Mars
  and the rest) belongs to no body file, so it was classified as a vanilla world: under a pack it showed the pack's
  grey sky and clouds instead of space and the planet below (and would have shown Overworld rain). `SpaceWorlds`
  now classifies it as ORBIT (GameTest `spaceWorldsAreClassified`). `space_scene_orbits_vanilla_vs_iris.jpg`: the
  Earth-Moon space scene (01, 02, 04) and orbit views (10, 14, 38) vanilla left, pack right; the Mars orbit row is
  the pack before (left) and after (right) the fix.
- **Round 32 content (2026-11-08):** rovers and the pressurised cabin (HUD beside the hotbar, panoramic windscreen,
  dashboard), the Venus aerostat and gondola, the Ceres outpost, the Mercury ice mine, the Moon outpost, launch and
  station consoles, the shipyard and its design screen, and the helmet HUD all look the same under Complementary
  apart from its lighting (`round32_vanilla_vs_iris.jpg`, vanilla left). Where a pack shot shows only sky or no ground
  right after a teleport (Mercury 07, Moon 10c), the pack had not built the chunks yet: with a longer wait the scene
  is there.
- **GUI scale and window size (2026-11-08):** showcase properties `-PshotWidth`, `-PshotHeight`, `-PguiScale` (0 =
  auto) and `-Poffhand=<item>`. Layout depends only on the scaled size, so six runs cover the range: 1280x720 at 3
  (427x240, the smallest Minecraft allows) and 2, 1366x768 at 3 and auto, 1920x1080 at 4 and 1, each with a torch in
  the off hand. Suit HUD, rover HUD, cabin HUD, helmet panel, research lab, research tree, field guide, rocket
  assembler, launch console and shipyard design screen: nothing overlaps the hotbar or off-hand slot (the HUDs flip
  sides with the main hand) and nothing is cut off at 427x240 (`gui_scale_smallest_427x240.jpg`,
  `gui_scale_largest_1920x1080.jpg`). Notes passed to the owners: the research tree opens panned so its left column is
  cut at 427x240; the shipyard drawing grows with the screen while its buttons stay small at scale 1; the rover and
  cockpit HUDs sit where the vanilla attack indicator goes in its "hotbar" mode; the helmet radio and sensor card at
  the top left grow with their text and can reach under a centred Jade/WTHIT box on narrow screens (the box stays on
  top, `InfoOverlayDepth`). Jade/WTHIT themselves were not run here.
- **Dynamic lights, round 32 (2026-11-08):** helmet lamps (wide and long beam) and rover headlights with
  LambDynamicLights 4.8.11, vanilla and Complementary (`dynlights_lamps_headlights.jpg`: columns no LDL, LDL, LDL +
  pack). Both give real block light along the beams; the fallback pools are off. With LDL the long beam lights the
  ground near the wearer much like the wide one (block light falls off over ~15 blocks), so the narrow far pool of
  the fallback was not reproduced; since suit a7f048dc the long beam ends in a short brighter line light, which
  gives a pool ahead (checked on 430789f9). Sensor card at 427x240 after suit d016748c: smaller text, height capped,
  clear of the chat lines.
- **Distant Horizons and the new structures:** not run here this time (starting the client with the downloaded DH
  jar was not permitted in this environment). The showcase has `-Pretreat=N` for it: after each shot a second one from
  N blocks back and N/5 up, looking at the same spot with a 6-chunk view distance (`<name>_far`), e.g.
  `-Pscenario=moon '-Pshots=30_.*' -Pretreat=300 -PwithCompat=true` with DH in `run-mods`. Expected: the outposts are
  StructurePieces, so DH shows them in LODs once their chunks have been generated (visited); DH's own far generation
  in its default FEATURES mode does not place structures.
- **Layout fixes re-checked (2026-11-08, on a merge of dev/industry 21a62a79, dev/rocketry 2f6b32e6, dev/suit
  58349cb5, dev/research c8b16b87):** with the attack indicator in "hotbar" mode the rover and cockpit HUDs move 20 px
  out, mirrored for the left hand, clear of the off-hand slot (`hud_attack_indicator_hotbar.jpg`; showcase
  `-PattackIndicator=hotbar -PmainHand=left`). At 427x240 the research tree opens at its left edge with the branch
  names visible; the sensor card wraps to 97 px but then grows tall enough to reach the subtitle text near the bottom
  on Mars (`gui_scale_fixes_427x240.jpg`, passed to the suit area).
- **Night round 2 (2026-11-08, 8314188d):** 143 shot pairs, vanilla and Complementary: all reworked creatures
  (`inner_creatures`, `moon_creatures`, `outer_creatures`), the 40 survey worlds (`outer_survey`, `moon_survey`: fresh
  regolith rays, mare ridges, the big crater), Io with its lava flows and observatory, Titan with Saturn's glow through
  the haze, the rover cabin. Translucent creatures (Cloud Jelly, Heat Siphon, Geyser Drifter, Polar Worm) keep their
  see-through parts and are not lost against the sky; the gas giants' air shells and night sides look as without
  shaders. Only the pack's lighting differs (warmer ground, real shadows, a blue ambient on night sides and indoors).
  `round2_creatures_worlds_vanilla_vs_iris.jpg` (pairs, vanilla left).
- **Seamless ascent and descent (rocketry 161755c9, 2026-11-09):** whole flights in burst mode (69_flight, 70_transfer)
  under vanilla, Sodium, Complementary, BSL and MakeUp. The Earth is a vanilla-sky world, so the packs kept their sky
  and clouds during the climb: a sharp light-blue wedge in Complementary and BSL (the sky gradient's cube through the
  pack's sky program), and no darkening at all in MakeUp, so the climb did not end in the orbit's sky. With the
  `ShaderSkyPass.spaceView` hook wired to `SpaceView.factor() > 0.02` the pack's sky and clouds are replaced as soon as
  the view starts to leave the ground: no wedge, black sky with stars in all three packs, the cut to orbit lines up
  (`seamless_ascent_packs_before_after.jpg`; columns vanilla, Complementary before/after, BSL before/after, MakeUp
  before/after). Left with Complementary: the planet ball looks pale blue for part of the climb (its pixels keep the
  far terrain's depth, which the pack fogs). A one-frame tilted slab at the first ground hand-over frame appears
  without shaders too (`seamless_vanilla_slab_024.jpg`, rocketry). With a pack the client is much slower than the
  server, so burst frames land on other moments of the flight than in vanilla.
- **Seamless ascent, rocketry 385c819f (2026-11-09):** the space sky takes over under a pack only once the ball covers
  the far ground (`factor() > 0.6 || ball > 0.5`), and the ball leaves the far depth where it covers the ground. In
  all three packs: no black frames and no pale, fogged ball any more; the hand-over is a cut from the pack's hazy sky
  (the ball showing faintly through it) to black sky with stars (`seamless_385c819f_packs_handover.jpg`; rows
  Complementary, BSL, MakeUp, the last pack-sky frame and the two after it). Still open, with packs only (not in
  vanilla or Sodium, already in e17f02a5): for about six burst frames after the take-over a thin, stepped
  horizontal line in sky and green tints crosses the whole view near a quarter of its height, drifting down slowly.
  Isolated with `SB_SPACEVIEW_OFF` (Complementary, frames 16-19; rows gradient off, overTerrain off, ball off):
  the line goes only with the gradient off, so it belongs to the sky gradient's horizon band
  (`seamless_385c819f_line_isolation.jpg`; reported to rocketry).
  Fixed in rocketry b415c1aa (with a pack the gradient's horizon alpha equals the sky above it): no line in any of 40
  Complementary frames, the sky darkens evenly to navy and then black (`seamless_b415c1aa_complementary.jpg`, frames
  15-22). Left, minor: in the last frame under the pack's own sky the ball shows through the haze as pale overlapping
  slabs (gone with `SB_SPACEVIEW_OFF=ball`, see the isolation image).
  Fixed in rocketry 315a4107 (under a pack the ball comes with the hand-over): a clean cut from the pack's hazy sky
  to the space view, no slabs, no line, no dark frame in 40 Complementary frames
  (`seamless_315a4107_complementary.jpg`, frames 13-20).
  On 1.21.1 dbeb7887 the same holds for BSL and MakeUp (60 frames each: no line, no dark frame, a clean cut to the
  space view; `seamless_dbeb7887_bsl_makeup.jpg`, top BSL frames 16-23, bottom MakeUp frames 24-31).
- **MakeUp on the Moon:** the airless ambient handed to packs other than Complementary was (0.20, 0.27, 0.55); MakeUp
  mixes it into its own ambient strongly enough that the Moon turned lilac, most of all at a low sun (seamless
  landing frames). Now (0.20, 0.23, 0.32): near-neutral grey by day, shadows a little cool
  (`makeup_moon_ambient_before_after.jpg`, before left). Complementary keeps its own value; BSL ignores it.
- **Outline boxes (`RenderType.lines()`):** Iris's line programs widen each segment in screen space, so an edge
  that runs behind the camera becomes a large flat quad across the view (seen as a lavender square over the station
  core while holding a docking module: the outline reaches back past the player). `compat.client.ClippedLines` cuts
  edges at a plane just in front of the camera (`box` for world boxes with the pose moved by minus the camera,
  `boxRelative` for camera-relative boxes); without a pack it draws what `renderLineBox` does
  (`station_stage1_machines_vanilla_vs_iris.jpg`: rows 55, 56 before, 56 with the clipped outline, 57, 58, and the
  excavator with its bucket wheel; vanilla left, Complementary right). The station modules, the voxel Earth below,
  and the reworked and animated machines (`machine_lineup`) look the same under the pack apart from its lighting.

- **Light beams under a pack (`LateEffects.drawAfterPack`, rocketry 0e1873e3):** the pad floodlight beams are soft
  `beaconBeam` cones that fade along their length and towards their silhouette through the vertex alpha. Complementary's
  program for beacon beams ignores that alpha, so they became bright opaque sheets filling the sky behind the pad, cut
  by the pack's clouds. `drawAfterPack` defers such draws to the end of the frame whenever a pack is active (in any
  world, unlike `drawOrDefer`), where they are drawn with the vanilla shader over the finished image and the scene's
  depth: the fades are back and the tower and the rocket still hide the beam behind them
  (`floodlight_beams_after_pack.jpg`: night top, dusk bottom; columns no pack, pack before, pack after). The beams get
  none of the pack's fog or lighting, which suits light.

- **Our `_n` / `_s` maps and Complementary's material mode:** Complementary Reimagined ships with
  `RP_MODE=1` ("Integrated PBR+"): it works out materials and glows itself, from the vanilla block ids in its
  `block.properties`, and reads no resource-pack or mod `_n` / `_s` maps at all. Our maps (normals, smoothness, metalness,
  emission in the alpha of `_s`, 0–254 = glowing, 255 = none) are used only with `RP_MODE=3` (labPBR, an option in the
  pack's menu; for tests `run-showcase/shaderpacks/<pack>.zip.txt` with `RP_MODE=3`). With it the station's rivets and
  panel seams get their relief, the floodlight faces and the tower's lamp boxes glow, and the position-light lenses
  brighten (`complementary_default_vs_labpbr.jpg`, rocketry 3f4d978e: left default, right labPBR; station, night pad,
  tower). So the look of a modded block under a pack's default settings rests on its base texture, its model and the
  light it gives off; maps are a bonus for labPBR players. A lens that must read as lit with any pack needs light
  emission (block light level) or full-bright faces as well as `_s` emission. Earlier notes here that "the `_s` maps
  give the metal shine" under Complementary were wrong: that shine was the pack's own integrated PBR.

- **New space dimensions must be classified (`SpaceWorlds.classify`):** a dimension our sky draws but `classify`
  does not know counts as `VANILLA`, so under a pack the pack's own day sky, clouds and fog fill it. The Earth–Moon
  travel scene (`spacebreaker:space_earth_moon`, spaceflight stage b) showed exactly that with Complementary: a pale
  blue day sky with clouds around the spacecraft. It is now `ORBIT` (`CompatGameTests` checks it). Any new space or
  orbit dimension needs a line there (or a celestial body whose `orbitDimension` names it).

- **Distant Horizons' terrain queries never complete in single player (draft bug report, not filed):** our
  `lodUnder` asks DH which columns hold LOD data. Drafted for DH's issue tracker, to be filed by the owner if wanted:

  > **DH version:** 3.3.3 (NeoForge 1.21.1, file `DistantHorizons-3.3.3-1.21.1-fabric-neoforge.jar`), with Sodium
  > 0.8.13 and Iris 1.8.14-beta.1 (Complementary Reimagined r5.9.3); same without a shader pack.
  > **Call:** `DhApi.Delayed.terrainRepo.getColumnDataAtBlockPos(levelWrapper, x, z, terrainRepo.createSoftCache())`
  > from a mod, in single player, with the level wrapper from `DhApi.Delayed.worldProxy.getSinglePlayerLevel()` (also
  > tried every wrapper from `getAllLoadedLevelsWithDimensionNameLike`: `ClientLevelWrapper` and `ServerLevelWrapper`).
  > **Expected:** a `DhApiResult` with the column's data points (LOD terrain is visibly drawn around the player), or a
  > failure result.
  > **Actual:** with a `null` cache the call fails at once ("Missing [IDhApiTerrainDataCache] ..."). With a soft cache it
  > never returns: `DhApiTerrainDataRepo.getTerrainDataColumnArray` calls `FullDataSourceProviderV2.getAsync(sectionPos)`,
  > which is `CompletableFuture.supplyAsync(..., ThreadPoolUtil.getFileHandlerExecutor())`, then `get()` without a
  > timeout; the task is never picked up (a thread dump shows no file-handler thread working, DH's other threads idle:
  > Full Data Migration waiting in `take`, DataSource Request Ticker and Chunk Update Queue sleeping, World Gen Queue
  > waiting). Called on the render thread this freezes the game for good.
  > **Steps:** new single-player world with DH (distant generation on), wait until LODs are drawn around the spawn,
  > call the method above from any thread (e.g. a client tick handler), see it never return (jstack: parked in
  > `CompletableFuture.get` at `DhApiTerrainDataRepo.getTerrainDataColumnArray:260`).
  > **Suggestion:** a timeout on that `get`, or a failure result when the file handler executor cannot take the task.

  Our side: queries run on their own thread (`compat.AsyncProbe`); after 3 s without an answer they stop and
  `lodUnder` falls back to `LodDepth.coverage()` (share of the screen where DH's depth texture shows LOD terrain, a
  16×9 grid read back through a pixel-pack buffer, only while something asks for it). Verified by the integrator (r71, 4c5f656f,
  llvmpipe + Iris + Complementary + DH 3.3.3): "dh-wait: 16/16 … ready" and "LOD flight true" at the start of the
  flight. DH needs a while after a world loads before it draws LODs (about 2900 ticks, ~2.5 min, in that run); until
  then `lodFlight` starts false, and a launch before that point hands over the old way, without LOD ground.

## 8. Notes for 1.1, dynamic lights

- **HUD layers vs. Jade / WTHIT:** vanilla stacks GUI layers 200 units apart in depth (`LayeredDraw.Z_SEPARATION`) and
  draws them with the depth test; Jade draws in `RenderGuiEvent.Post`, WTHIT from a `Gui` mixin, both after all layers
  but near depth 0. Our overlay layers (visor frame, helmet panels, rocket and rover HUDs) therefore hide the info box
  wherever they draw semi-transparent pixels. `compat/client/InfoOverlayDepth` clears the GUI depth at the start of
  `RenderGuiEvent.Post` when Jade or WTHIT is installed, so their box is always on top; HUD code needs no change.
  Keep panels away from the top centre anyway, where both overlays sit by default.
- **Dynamic lights:** LambDynamicLights 4.8 (NeoForge 1.21.1) has an API (`lambdynlights:initializer` entrypoint
  in `neoforge.mods.toml` mod properties, `DynamicLightsContext`, `LineLightBehavior` for beam-like lights,
  `DynamicLightHandlers.registerDynamicLightHandler` for entities); the NeoForge port of Sodium Dynamic Lights is older
  (LDL 2.x API). `lambdynlights` is an optional dependency (`[4.8,)`, declared with the suit lamps). With a shader pack, dynamic light is ordinary block light and is tinted like torch light by the pack.
  Helmet lamps (suit, `client/light`): checked on the Moon at night, vanilla / Complementary × fallback pool /
  LambDynamicLights (`helmet_lamps_iris_dynlights.jpg`; rows shots 06, 07, 11, 13, 14; columns vanilla, pack,
  vanilla + LDL, pack + LDL). The fallback pool shows under the pack (a little dimmer and bluer); with LDL the pool is
  off and the light is real block light, which the pack warms to a reddish brown on grey regolith. The glow cones
  (`entityTranslucentEmissive`, no depth write) were much stronger under the pack (bloom) and, like the NTR plume,
  painted over by the sky pass where only sky was behind them; they are drawn through `LateEffects.drawOrDefer` now
  and fainter while a pack is active, close to vanilla (suit 6d6e7379, alpha 0x58).
  `extractLambDynLightsApi` works from a clean Gradle home (`./gradlew build`, Modrinth reachable); the mod jar holds
  no LambDynamicLights classes.

## 9. Known issues for players (release notes)

English:
- **LambDynamicLights:** dynamic light is block light: shader packs tint it like torch light (warm), and it reaches
  about 15 blocks around each light. Without LambDynamicLights the lamps draw a soft light pool instead.
- **Shader packs (Iris):** right after joining a world or arriving at a new one, the pack may show only sky for a
  moment until it has built the terrain around you; this takes longer on weak graphics cards.
- **Shader packs:** the ground on airless worlds is a little warmer or cooler than without shaders depending on the
  pack; closed modules lit only through windows look blue until a lamp is placed; terrain at the edge of the view
  fades to pale blue instead of black.
- **Distant Horizons:** outposts, mines and other structures appear in the far terrain only after their area has
  been visited once (Distant Horizons does not place structures when it generates far terrain itself). Voxy is not
  supported: with it the shader pack's own sky stays in space.
- **Realistic sound (off by default):** muffled sound in thin air and vacuum needs a sound device with OpenAL EFX;
  without it only the volume is lowered.
- **WTHIT:** the extra block info lines are built for WTHIT as for Jade but were only checked in game with Jade.

Türkçe:
- **LambDynamicLights:** dinamik ışık blok ışığıdır: shader paketleri onu meşale ışığı gibi sıcak renge boyar ve
  her ışığın çevresinde yaklaşık 15 bloğa ulaşır. LambDynamicLights yoksa lambalar yumuşak bir ışık lekesi çizer.
- **Shader paketleri (Iris):** bir dünyaya girince ya da başka bir dünyaya varınca paket çevredeki araziyi kurana kadar
  bir an yalnız gök görünebilir; zayıf ekran kartlarında bu daha uzun sürer.
- **Shader paketleri:** havasız dünyalarda zemin pakete göre shader'sız halinden biraz daha sıcak ya da soğuk
  görünür; yalnız pencereden ışık alan kapalı modüller lamba konana kadar mavimsi görünür; görüş sınırındaki arazi
  siyaha değil açık maviye solar.
- **Distant Horizons:** karakollar, madenler ve diğer yapılar uzak arazide ancak o bölge bir kez ziyaret edildikten
  sonra görünür (Distant Horizons uzak araziyi kendi ürettiğinde yapı yerleştirmez). Voxy desteklenmez: onunla
  uzayda shader paketinin kendi göğü kalır.
- **Gerçekçi ses (varsayılan kapalı):** ince havada ve boşlukta boğuk ses OpenAL EFX destekli bir ses aygıtı ister;
  yoksa yalnız ses seviyesi düşer.
- **WTHIT:** ek blok bilgisi satırları WTHIT için de Jade'deki gibi hazır, ama oyun içinde yalnız Jade ile denendi.
