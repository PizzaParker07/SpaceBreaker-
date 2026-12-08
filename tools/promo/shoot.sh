#!/usr/bin/env bash
# Films the promo banners with the showcase (Iris + Complementary, see docs/DEV_WORKFLOW.md "Shader compatibility test
# downloads") and turns them into docs/promo/<name>.gif / .mp4 / .jpg with make_banner.py.
#
#   tools/promo/shoot.sh                # every scene
#   tools/promo/shoot.sh io_lava tablet # only the named scenes
#   FRAMES=2 OUT=/tmp/x tools/promo/shoot.sh io_lava   # a quick look at the framing
#
# Each line of SCENES: name | scenario | shot | promoFrom | promoMove | fov | title | subtitle
# promoFrom / promoMove: "forward,right,up,yaw,pitch" relative to the shot's view (blocks, degrees). A negative yaw turns
# left, which puts the subject right of centre, clear of the title panel; a negative pitch looks up. fov 0 = unchanged.
# The launch and the descent are the rocketry flight burst (69_flight_*), cut into two banners; the tablet is a
# slideshow of its pages, placed right of the title.
set -euo pipefail
cd "$(dirname "$0")/../.."

FRAMES=${FRAMES:-30}
W=1280
H=480
SHOTS=run-showcase/screenshots
OUT=${OUT:-docs/promo}
mkdir -p "$OUT"

SCENES=(
  "rocket_night|rocketry|73_pad_hero_night|4,0,0,-20,-4|2,0,0.3,-3,0|55|READY ON THE PAD|Real launch hardware, lit for a night launch"
  "moon_earth|moon|10c_earthshine_full|0,0,0,-12,-15|0,1,0.2,-2,0|30|EARTH FROM THE MOON|384,400 km away, right where it should be"
  "electrolysis|flagship|flagship_06_close_screen|-0.7,0,0.1,-24,0|0.3,0.3,0,-4,0|70|MACHINES SHOW THEIR WORK|Live screens: levels, flow and output"
  "mars_rover|rover_mars|mars_01_rover|1,0,-0.6,-16,0|0.8,1.2,0,-6,0|55|DRIVE ON MARS|Pressurised rovers, real Martian terrain"
  "io_lava|io|04_lava_lake|0,0,-3,-18,-8|2,0,0,-4,0|50|THE LAVA LAKES OF IO|Jupiter's volcanic moon"
  "saturn_rings|enceladus|01_saturn_over_enceladus|0,0,0,-12,-12|0,2,0,-4,-2|0|SATURN'S RINGS|Seen from the ice of Enceladus"
  # held back until the station modules get their new look
  # "space_station|rocketry|38_orbit_day|0,0,0,-23,0|1.5,1,0,-5,0|0|BUILD A SPACE STATION|Modules, docking and solar wings in orbit"
)

want() {
  [ $# -eq 1 ] && return 0   # no scene names given: every scene
  local n=$1; shift
  for w in "$@"; do [ "$w" = "$n" ] && return 0; done
  return 1
}

run() { LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew runShowcase -PwithCompat=true \
          -PshotWidth=$W -PshotHeight=$H "$@"; }

for line in "${SCENES[@]}"; do
  case "$line" in \#*) continue ;; esac
  IFS='|' read -r name scenario shot from move fov title subtitle <<< "$line"
  want "$name" "$@" || continue
  rm -f "$SHOTS"/promo_"${name}"_*.png 2>/dev/null || true
  run -Pscenario="$scenario" "-Pshots=$shot" -PshotPrefix="promo_$name" -PpromoFrames="$FRAMES" \
      "-PpromoFrom=$from" "-PpromoMove=$move" -PpromoFov="$fov"
  python3 tools/promo/make_banner.py --frames "$SHOTS/promo_${name}_${shot}_p*.png" --pingpong \
      --title "$title" --subtitle "$subtitle" --out "$OUT/$name"
done

# The mission tablet: its start-up and pages as a slideshow, right of the title.
if want tablet "$@"; then
  rm -f "$SHOTS"/promo_tablet_*.png 2>/dev/null || true
  run -Pscenario=research '-Pshots=(3[03458])_.*' -PshotPrefix=promo_tablet
  python3 tools/promo/make_banner.py --frames "$SHOTS/promo_tablet_3*.png" --place right --hold 14 --fade 5 --fps 12 \
      --title 'MISSION CONTROL IN YOUR POCKET' --subtitle 'Guide, missions and worlds on one tablet' --out "$OUT/tablet"
fi

# Launch and descent: one burst flight, 10 game ticks per frame.
if want launch "$@" || want reentry "$@"; then
  SB_FLIGHT_FRAMES=${FLIGHT_FRAMES:-150} run -Pscenario=rocketry '-Pshots=69_.*' -PshotPrefix=promo_flight
  if want launch "$@"; then
    python3 tools/promo/make_banner.py --frames "$SHOTS/promo_flight_69_flight_*.png" \
        --select "${LAUNCH_SELECT:-12:58}" --crop 60,40,860,323 --crossfade 4 --fps 12 \
        --title 'FROM THE PAD TO ORBIT' --subtitle 'One seamless flight, no loading screen' --out "$OUT/launch"
  fi
  if want reentry "$@"; then
    python3 tools/promo/make_banner.py --frames "$SHOTS/promo_flight_69_flight_*.png" \
        --select "${REENTRY_SELECT:-86:138}" --crop 60,40,860,323 --crossfade 4 --fps 12 \
        --title 'REENTRY AND PARACHUTES' --subtitle 'Bring the crew home' --out "$OUT/reentry"
  fi
fi
