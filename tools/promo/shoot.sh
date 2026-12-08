#!/usr/bin/env bash
# Films the promo banners with the showcase (Iris + Complementary, see docs/DEV_WORKFLOW.md "Shader compatibility test
# downloads") and turns them into docs/promo/<name>.gif / .mp4 / .jpg with make_banner.py.
#
#   tools/promo/shoot.sh            # every scene
#   tools/promo/shoot.sh io_lava    # only the named scenes
#
# Each line of SCENES: name | scenario | shot | promoFrom | promoMove | title | subtitle
# promoFrom / promoMove: "forward,right,up,yaw,pitch" relative to the shot's view (blocks, degrees). A negative yaw turns
# left, which puts the subject right of centre, clear of the title panel. The launch and the descent are not drifts but
# the rocketry flight burst (69_flight_*), cut into two banners.
set -euo pipefail
cd "$(dirname "$0")/../.."

FRAMES=${FRAMES:-30}
W=1280
H=480
SHOTS=run-showcase/screenshots
OUT=docs/promo
mkdir -p "$OUT"

SCENES=(
  "moon_earth|moon|03_earth_quarter|0,0,0,-24,6|1.5,0,0.4,-4,0|EARTH FROM THE MOON|384,400 km away, right where it should be"
  "mars_rover|rover_mars|mars_02_driving|0,0,0,-27,0|1.5,1.5,0.2,-5,0|DRIVE ON MARS|Pressurised rovers, real Martian terrain"
  # held back until the station modules get their new look
  # "space_station|rocketry|38_orbit_day|0,0,0,-23,0|1.5,1,0,-5,0|BUILD A SPACE STATION|Modules, docking and solar wings in orbit"
  "io_lava|io|04_lava_lake|0,0,0,-18,-4|2,0,0,-5,0|THE LAVA LAKES OF IO|Jupiter's volcanic moon"
  "saturn_rings|enceladus|01_saturn_over_enceladus|0,0,0,-12,-12|0,2,0,-4,-2|SATURN'S RINGS|Seen from the ice of Enceladus"
)

want() {
  [ $# -eq 0 ] && return 0
  local n=$1; shift
  for w in "$@"; do [ "$w" = "$n" ] && return 0; done
  return 1
}

run() { LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew runShowcase -PwithCompat=true \
          -PshotWidth=$W -PshotHeight=$H "$@"; }

for line in "${SCENES[@]}"; do
  IFS='|' read -r name scenario shot from move title subtitle <<< "$line"
  want "$name" "$@" || continue
  rm -f "$SHOTS"/promo_"${name}"_*.png 2>/dev/null || true
  run -Pscenario="$scenario" "-Pshots=$shot" -PshotPrefix="promo_$name" -PpromoFrames="$FRAMES" \
      "-PpromoFrom=$from" "-PpromoMove=$move"
  python3 tools/promo/make_banner.py --frames "$SHOTS/promo_${name}_${shot}_p*.png" --pingpong \
      --title "$title" --subtitle "$subtitle" --out "$OUT/$name"
done

# Launch and descent: one burst flight, 10 game ticks per frame.
if want launch "$@" || want reentry "$@"; then
  SB_FLIGHT_FRAMES=${FLIGHT_FRAMES:-150} run -Pscenario=rocketry '-Pshots=69_.*' -PshotPrefix=promo_flight
  want launch "$@" && python3 tools/promo/make_banner.py --frames "$SHOTS/promo_flight_69_flight_*.png" \
      --select "${LAUNCH_SELECT:-12:58}" --crossfade 4 --fps 12 \
      --title 'FROM THE PAD TO ORBIT' --subtitle 'One seamless flight, no loading screen' --out "$OUT/launch"
  want reentry "$@" && python3 tools/promo/make_banner.py --frames "$SHOTS/promo_flight_69_flight_*.png" \
      --select "${REENTRY_SELECT:-86:138}" --crossfade 4 --fps 12 \
      --title 'REENTRY AND PARACHUTES' --subtitle 'Bring the crew home' --out "$OUT/reentry"
fi
