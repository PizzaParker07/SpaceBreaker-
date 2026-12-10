package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A nose's cockpit as the crew sees it: where the seats are and where the screens are and what each shows, in the
 * nose's frame (x and y round the craft's axis, z from the nose's rear ring forward; blocks). Written by
 * tools/models/modules/geo_ship_cockpits.py beside the cockpit's model ({@code assets/spacebreaker/cockpit/<nose>.json})
 * and read from the mod's own files, so the server (seats) and the client (screens) agree.
 *
 * @param nose    the nose module's name
 * @param seats   seat points (a seated crew member's eyes are {@link #EYE_ABOVE_SEAT} above)
 * @param screens the live screens
 * @param glass   the window panes, each four corners (drawn as faintly tinted glass)
 * @param hud     the head-up display's glass, if the cockpit has one (null otherwise)
 * @param warning the warning panel's glass, if the cockpit has one (null otherwise)
 * @param throttle the throttle grip's travel, if the cockpit has a grip of its own (null otherwise)
 */
public record CockpitSpec(String nose, List<Vec3> seats, List<Screen> screens, List<List<Vec3>> glass, Hud hud, Hud warning,
                          Throttle throttle) {
    /** How far a seated crew member's eyes are above the seat point (the player's vehicle attachment under its eye height). */
    public static final double EYE_ABOVE_SEAT = 1.02;

    /** What a screen shows. */
    public enum Show { FUEL, FLIGHT, STATUS }

    /**
     * One screen: its centre, width and height (blocks), and the way its face looks (north: back towards the seats,
     * up: to the sky).
     */
    public record Screen(Show show, Vec3 centre, float width, float height, String facing) {
    }

    /** A flat glass facing the seats (the head-up display's, the warning panel's): its centre and size. */
    public record Hud(Vec3 centre, float width, float height) {
    }

    /**
     * A throttle grip drawn by itself (model ship_&lt;cockpit&gt;_throttle, origin on its rail): where it stands at idle
     * and at full throttle.
     */
    public record Throttle(Vec3 idle, Vec3 full) {
        /** Where the grip stands at a throttle setting, 0..1. */
        public Vec3 at(double throttle) {
            return idle.lerp(full, Math.max(0, Math.min(1, throttle)));
        }
    }

    /** The name of a cockpit's throttle grip model. */
    public static String throttleModelName(ShipModule nose) {
        return modelName(nose) + "_throttle";
    }

    private static final Map<String, Optional<CockpitSpec>> CACHE = new HashMap<>();

    /** The cockpit of a nose, if it has one. */
    public static synchronized Optional<CockpitSpec> of(ShipModule nose) {
        return CACHE.computeIfAbsent(nose.id(), CockpitSpec::load);
    }

    /** The name of the nose's cockpit model (ship_&lt;name&gt; in geo/ship and textures/ship). */
    public static String modelName(ShipModule nose) {
        return "cockpit_" + nose.id();
    }

    private static Optional<CockpitSpec> load(String nose) {
        try (InputStream in = CockpitSpec.class.getResourceAsStream("/assets/spacebreaker/cockpit/" + nose + ".json")) {
            if (in == null) {
                return Optional.empty();
            }
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            List<Vec3> seats = new ArrayList<>();
            for (var e : o.getAsJsonArray("seats")) {
                seats.add(vec(e.getAsJsonArray()));
            }
            List<Screen> screens = new ArrayList<>();
            for (var e : o.getAsJsonArray("screens")) {
                JsonObject s = e.getAsJsonObject();
                JsonArray size = s.getAsJsonArray("size");
                screens.add(new Screen(Show.valueOf(s.get("show").getAsString().toUpperCase(java.util.Locale.ROOT)),
                        vec(s.getAsJsonArray("centre")), size.get(0).getAsFloat(), size.get(1).getAsFloat(), s.get("facing").getAsString()));
            }
            List<List<Vec3>> glass = new ArrayList<>();
            if (o.has("glass")) {
                for (var e : o.getAsJsonArray("glass")) {
                    List<Vec3> pane = new ArrayList<>();
                    for (var c : e.getAsJsonArray()) {
                        pane.add(vec(c.getAsJsonArray()));
                    }
                    glass.add(List.copyOf(pane));
                }
            }
            Throttle throttle = null;
            if (o.has("throttle")) {
                JsonObject t = o.getAsJsonObject("throttle");
                throttle = new Throttle(vec(t.getAsJsonArray("idle")), vec(t.getAsJsonArray("full")));
            }
            return Optional.of(new CockpitSpec(nose, List.copyOf(seats), List.copyOf(screens), List.copyOf(glass), pane(o, "hud"),
                    pane(o, "warning"), throttle));
        } catch (Exception e) {
            com.pizzaparker07.spacebreaker.Spacebreaker.LOGGER.warn("Could not read the cockpit of {}", nose, e);
            return Optional.empty();
        }
    }

    /** A flat glass (centre and size) named in the file, or null. */
    private static Hud pane(JsonObject o, String key) {
        if (!o.has(key)) {
            return null;
        }
        JsonObject h = o.getAsJsonObject(key);
        JsonArray size = h.getAsJsonArray("size");
        return new Hud(vec(h.getAsJsonArray("centre")), size.get(0).getAsFloat(), size.get(1).getAsFloat());
    }

    private static Vec3 vec(JsonArray a) {
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }
}
