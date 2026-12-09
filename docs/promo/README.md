# Promo banners

Looping banners for the mod page, filmed in the game with Iris + Complementary Reimagined r5.9.3 (no generated or
outside images). Each scene comes as a 1280×480 MP4, an 800×300 GIF and a 1280×480 JPG still. `overview.jpg` shows
the stills side by side.

| File | Scene | Source |
|---|---|---|
| `launch` | From the pad to orbit, one seamless flight | `rocketry` flight burst `69_flight_*`, frames 12–57, cropped so the rocket sits right of the title |
| `electrolysis` | The electrolyser's live screen | `flagship` / `flagship_06_close_screen`, camera drift |
| `moon_earth` | Earth low over the Moon | `moon` / `10c_earthshine_full`, telephoto (fov 30) drift |
| `mars_rover` | A rover on Mars, close | `rover_mars` / `mars_01_rover`, camera drift |
| `rocket_night` | The rocket on the night pad under its floodlights | `rocketry` / `73_pad_hero_night`, camera drift |
| `io_lava` | Io's crusted lava lakes from low down | `io` / `04_lava_lake`, camera drift |
| `saturn_rings` | Saturn from Enceladus | `enceladus` / `01_saturn_over_enceladus`, camera drift |
| `tablet` | The mission tablet: start-up and pages | `research` / `3[03458]_*`, slideshow right of the title |
| `reentry` | The capsule under its main canopy, close | `rocketry` / `68_chute_third_person`, filmed riding the capsule, first 17 frames |

Held back: the space station (until the station modules get their new look); its line is in `shoot.sh`.

## Making them again

Put Sodium, Iris and the pack in place as in `docs/DEV_WORKFLOW.md` ("Shader compatibility test downloads"), then:

```
tools/promo/shoot.sh                 # every scene, about 10 minutes on a software renderer
tools/promo/shoot.sh io_lava launch  # only some
```

`shoot.sh` holds the scene list: the showcase scenario and shot, where the clip starts (`promoFrom`), how the camera
drifts (`promoMove`, both "forward,right,up,yaw,pitch" relative to the shot's view), the title and the subtitle. Drift
clips are played forward and back so they loop; the flight clips loop with a short crossfade.
`tools/promo/make_banner.py` composes the title card (a pixel font defined in the script, one palette for every
banner) and writes the files; run it with `--help` for its options.

The showcase side: `-PpromoFrames=N` films N frames per shot, one per rendered frame, moving the camera between them
(`ShowcaseDriver`); `-PpromoFrom`, `-PpromoMove` and `-PpromoSettle` as above.
