package com.pizzaparker07.spacebreaker.compat.client;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.compat.AsyncProbe;
import com.pizzaparker07.spacebreaker.compat.Compat;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * What Distant Horizons is drawing, through its public API by reflection (DH stays optional; every query answers
 * "no DH" when it is missing or its API cannot be reached). For effects that hand the ground over to something else
 * high up, such as the planet ball of a seamless ascent: with DH the real (LOD) ground reaches much further than the
 * vanilla view distance, so the hand-over should follow {@link #lodReachBlocks()} and {@link #lodUnder(double, double)}
 * instead of the vanilla view distance.
 * <p>
 * Results are cached for a few ticks; the terrain query asks DH's data store for one column.
 */
public final class DhCompat {
    private static final String DH = "distanthorizons";
    private static boolean resolved;
    private static ClassLoader loader;
    private static final java.util.Set<String> noted = new java.util.HashSet<>();
    private static Field configs;
    private static Field terrainRepo;
    private static Field worldProxy;
    private static Method graphics;
    private static Method chunkRenderDistance;
    private static Method renderingEnabled;
    private static Method curvature;
    private static Method configValue;
    private static boolean hiding;
    private static boolean hidingFog;
    private static boolean fogRequested;
    private static boolean lodsRequested;
    private static boolean lodsAuto;
    /** After leaving an orbit world: the LODs stay held back until this time or the next {@link #hideLods} call. */
    private static long lodsAutoHoldUntil;
    private static boolean fogAuto;
    private static boolean fogWarned;
    private static Method worldLoaded;
    private static Method singlePlayerLevel;
    private static Method levelsNamed;
    private static Method columnData;
    private static Method createSoftCache;
    /** DH 3.3 refuses column queries without a cache ("Missing [IDhApiTerrainDataCache]"): one soft cache, per world. */
    private static Object columnCache;
    private static boolean warned;

    private static long cachedTick = Long.MIN_VALUE;
    private static long cachedAt;
    private static Object cachedLevel;
    private static boolean reported;
    private static int cachedReach;
    private static int cachedCurvature;
    private static Object columnLevel;
    private static final AsyncProbe PROBE = new AsyncProbe("Spacebreaker DH column probe", 1_000_000_000L, 3_000_000_000L,
            why -> Spacebreaker.LOGGER.warn("Distant Horizons' terrain query stopped answering ({}); LOD-aware effects carry on without it", why));

    private DhCompat() {
    }

    /**
     * The class loader that holds DH's API as DH itself uses it: the loader of DH's NeoForge entry class if that can
     * be found, else ours. Null without DH.
     */
    private static ClassLoader dhLoader() {
        ClassLoader own = DhCompat.class.getClassLoader();
        for (String entry : new String[]{"com.seibel.distanthorizons.neoforge.NeoforgeMain", "com.seibel.distanthorizons.api.DhApi"}) {
            try {
                return Class.forName(entry, false, own).getClassLoader();
            } catch (ClassNotFoundException | LinkageError ignored) {
                // try the next one
            }
        }
        return null;
    }

    private static Class<?> find(String name) throws ClassNotFoundException {
        return Class.forName(name, true, loader);
    }

    private static void note(String key, String message, Object... args) {
        if (noted.add(key)) {
            Spacebreaker.LOGGER.info("DH state: " + message, args);
        }
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        boolean listed = Compat.isInstalled(DH);
        loader = dhLoader();
        if (loader == null) {
            if (listed) {
                Spacebreaker.LOGGER.info("DH state: in the mod list, but its classes are not visible to Spacebreaker");
            }
            return;
        }
        if (!listed) {
            Spacebreaker.LOGGER.info("DH state: classes present although the mod list has no '{}'; using them", DH);
        }
        try {
            Class<?> delayed = find("com.seibel.distanthorizons.api.DhApi$Delayed");
            configs = delayed.getField("configs");
            graphics = find("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig").getMethod("graphics");
            Class<?> g = find("com.seibel.distanthorizons.api.interfaces.config.client.IDhApiGraphicsConfig");
            chunkRenderDistance = g.getMethod("chunkRenderDistance");
            renderingEnabled = g.getMethod("renderingEnabled");
            Class<?> value = find("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue");
            configValue = value.getMethod("getValue");
        } catch (ReflectiveOperationException | LinkageError e) {
            configs = null;
            Spacebreaker.LOGGER.warn("Distant Horizons is installed but its config API could not be reached", e);
            return;
        }
        // The rest is optional: each part that a DH version lacks only switches off what needs it.
        try {
            curvature = find("com.seibel.distanthorizons.api.interfaces.config.client.IDhApiGraphicsConfig")
                    .getMethod("earthCurvatureRatio");
        } catch (ReflectiveOperationException | LinkageError e) {
            curvature = null;
            Spacebreaker.LOGGER.warn("Distant Horizons' earth curvature setting could not be reached", e);
        }
        try {
            Class<?> delayed = find("com.seibel.distanthorizons.api.DhApi$Delayed");
            terrainRepo = delayed.getField("terrainRepo");
            worldProxy = delayed.getField("worldProxy");
            Class<?> world = find("com.seibel.distanthorizons.api.interfaces.world.IDhApiWorldProxy");
            worldLoaded = world.getMethod("worldLoaded");
            singlePlayerLevel = world.getMethod("getSinglePlayerLevel");
            try {
                levelsNamed = world.getMethod("getAllLoadedLevelsWithDimensionNameLike", String.class);
            } catch (NoSuchMethodException e) {
                levelsNamed = null; // older DH: the single-player level only
            }
            Class<?> repo = find("com.seibel.distanthorizons.api.interfaces.data.IDhApiTerrainDataRepo");
            Class<?> level = find("com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper");
            Class<?> cache = find("com.seibel.distanthorizons.api.interfaces.data.IDhApiTerrainDataCache");
            columnData = repo.getMethod("getColumnDataAtBlockPos", level, int.class, int.class, cache);
            try {
                createSoftCache = repo.getMethod("createSoftCache");
            } catch (NoSuchMethodException e) {
                createSoftCache = null; // a DH without caches: queries go without one
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            columnData = null;
            Spacebreaker.LOGGER.warn("Distant Horizons' terrain data API could not be reached", e);
        }
    }

    /** Whether DH is installed, its API reachable and its rendering switched on. */
    public static boolean active() {
        refresh();
        return cachedReach > 0;
    }

    /** How far DH draws LOD terrain around the camera, in blocks; 0 without DH or with its rendering off. */
    public static int lodReachBlocks() {
        refresh();
        return cachedReach;
    }

    /**
     * DH's earth curvature setting (0 = flat; otherwise LOD terrain drops away as on a ball this many times smaller
     * than the real Earth, DH's own look). Effects that draw their own curved horizon may want to match or note it.
     */
    public static int curvatureRatio() {
        refresh();
        return cachedCurvature;
    }

    /**
     * Whether DH holds LOD terrain for the column at (x, z) in the current world, i.e. whether LOD ground is drawn
     * there once it is inside {@link #lodReachBlocks()}. Asked at most once a second for the same column.
     */
    public static boolean lodUnder(double x, double z) {
        if (!active() || columnData == null) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != columnLevel) {
            // another world: forget the answers, close the cache on the probe's own thread
            PROBE.reset(DhCompat::dropColumnCache);
            columnLevel = mc.level;
        }
        if (mc.level == null) {
            return false;
        }
        int bx = Mth.floor(x), bz = Mth.floor(z);
        String dimension = mc.level.dimension().location().getPath();
        if (PROBE.stuck()) {
            // DH's data store never answered (its query waits on a file-handler task that does not run in single
            // player): fall back to what DH draws, LOD terrain on a few percent of the screen at least
            return LodDepth.coverage() > 0.03F;
        }
        // never on this thread: DH waits on a future inside the query, which froze the game on the render thread
        return PROBE.get(AsyncProbe.key(bx >> 4, bz >> 4), () -> queryColumn(bx, bz, dimension));
    }

    /** One column query, on the probe's thread only. */
    private static boolean queryColumn(int bx, int bz, String dimension) {
        boolean columnFound = false;
        try {
            Object proxy = worldProxy.get(null);
            Object repo = terrainRepo.get(null);
            if (proxy == null || repo == null) {
                note("col-api", "lodUnder: DH's world proxy or terrain repository is not set yet");
                return false;
            }
            if (!(Boolean) worldLoaded.invoke(proxy)) {
                note("col-world", "lodUnder: DH says no world is loaded");
                return false;
            }
            // the single-player level first, then every level DH has loaded for this dimension: in single player the
            // one DH answers for may not be the one the client draws from
            java.util.List<Object> levels = new java.util.ArrayList<>();
            try {
                Object sp = singlePlayerLevel.invoke(proxy);
                if (sp != null) {
                    levels.add(sp);
                }
            } catch (java.lang.reflect.InvocationTargetException e) {
                note("col-sp", "lodUnder: getSinglePlayerLevel threw " + e.getCause());
            }
            if (levelsNamed != null) {
                Object named = levelsNamed.invoke(proxy, dimension);
                if (named instanceof Iterable<?> it) {
                    for (Object l : it) {
                        if (l != null && !levels.contains(l)) {
                            levels.add(l);
                        }
                    }
                }
            }
            if (levels.isEmpty()) {
                note("col-nolevel", "lodUnder: DH has no level wrapper for " + dimension);
                return false;
            }
            for (int i = 0; i < levels.size(); i++) {
                Object level = levels.get(i);
                Object result = columnData.invoke(repo, level, bx, bz, cache(repo));
                boolean ok = result.getClass().getField("success").getBoolean(result);
                Object points = result.getClass().getField("payload").get(result);
                int n = points instanceof Object[] array ? array.length : -1;
                if (ok && n > 0) {
                    columnFound = true;
                    note("col-ok-" + i, "lodUnder: LOD data found through level wrapper #" + i + " of " + levels.size()
                            + " (" + level.getClass().getSimpleName() + ")");
                    break;
                }
                note("col-miss-" + i + "-" + ok, "lodUnder: level wrapper #" + i + " of " + levels.size() + " ("
                        + level.getClass().getSimpleName() + ") at " + bx + " " + bz + ": success " + ok + ", "
                        + (n < 0 ? "no payload" : n + " points") + ", message '" + result.getClass().getField("message").get(result) + "'");
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
        }
        return columnFound;
    }

    /**
     * Stops DH drawing its LOD terrain while {@code hide} is true, by cancelling its before-render event each frame
     * (see {@link DhRenderGate}); no DH setting is touched, so nothing can reach the player's config file. For a view
     * that covers the whole ground with something else, such as the planet ball high in a seamless ascent: LOD terrain
     * is drawn after it, wherever the depth is still the far value, so its far edge would show around the ball.
     * Cheap to call every frame.
     */
    public static void hideLods(boolean hide) {
        lodsRequested = hide;
        if (lodsAuto && lodsAutoHoldUntil != 0) {
            lodsAuto = false; // left an orbit world and the flight has decided for the new one
            lodsAutoHoldUntil = 0;
        }
        applyLods();
    }

    /**
     * DH's LOD terrain is always held back in orbit worlds (Earth orbit, the shared orbit, the Earth-Moon scene): they
     * are open space over a void, and DH would otherwise draw the LODs it builds for them (a flat ocean-blue plane with
     * stepped edges where the planet ball should be). Surfaces (the Moon, Mars, ...) keep their LODs.
     */
    private static void autoLods(Minecraft mc) {
        boolean orbit = mc.level != null && SpaceSky.kind(mc.level) == com.pizzaparker07.spacebreaker.compat.SpaceWorlds.Kind.ORBIT;
        // Leaving an orbit world (a re-entry starts high over the planet, LODs hidden behind the ball): keep them back
        // for a second or until the flight's own view says otherwise with hideLods, so the first frames of the new
        // world do not flash the LOD terrain before the flight has had its first tick there.
        long now = System.nanoTime();
        if (orbit) {
            lodsAutoHoldUntil = 0;
        } else if (lodsAuto) {
            if (lodsAutoHoldUntil == 0) {
                lodsAutoHoldUntil = now + 1_000_000_000L;
                return;
            }
            if (now < lodsAutoHoldUntil) {
                return;
            }
            lodsAutoHoldUntil = 0;
        }
        if (orbit != lodsAuto) {
            lodsAuto = orbit;
            applyLods();
        }
    }

    private static void applyLods() {
        boolean hide = lodsRequested || lodsAuto;
        if (hide == hiding) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Spacebreaker.LOGGER.info("DH state: LODs {} (asked {}, orbit world {}, dimension {})", hide ? "held back" : "shown",
                lodsRequested, lodsAuto, mc.level == null ? "none" : mc.level.dimension().location());
        resolve();
        if (loader == null || configs == null) {
            hiding = false;
            return;
        }
        try {
            if (hide) {
                DhRenderGate.install();
                DhDeferredRenderGate.install(); // translucent LODs (water) come in a pass of their own under packs
            }
            DhRenderGate.closed = hide;
            hiding = hide;
            cachedTick = Long.MIN_VALUE;
        } catch (RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                Spacebreaker.LOGGER.warn("Could not register with Distant Horizons' render event; LODs stay on", e);
            }
        }
    }

    /** Whether {@link #hideLods} is holding DH's LOD terrain back right now. */
    public static boolean hidingLods() {
        return hiding;
    }

    /**
     * Stops DH drawing its own fog (far fog and height fog together) while {@code hide} is true, by cancelling its
     * before-fog event (see {@link DhFogGate}); no DH setting is touched. For a flight that climbs far above the ground, where
     * DH's fog, tuned for standing on it, would wash the LOD terrain and the sky behind it. Vanilla's fog and DH's
     * "disable vanilla fog" setting are left alone. Cheap to call every frame.
     */
    public static void hideFog(boolean hide) {
        fogRequested = hide;
        applyFog();
    }

    /** DH's fog is always held back in airless worlds (orbits, the Moon): it would paint them with the Overworld's haze. */
    private static void autoFog(Minecraft mc) {
        boolean airless = mc.level != null && SpaceSky.kind(mc.level).airless();
        if (airless != fogAuto) {
            fogAuto = airless;
            applyFog();
        }
    }

    private static void applyFog() {
        boolean hide = fogRequested || fogAuto;
        if (hide == hidingFog) {
            return;
        }
        resolve();
        if (loader == null || configs == null) {
            hidingFog = false;
            return;
        }
        try {
            if (hide) {
                DhFogGate.install();
            }
            DhFogGate.closed = hide;
            hidingFog = hide;
        } catch (RuntimeException | LinkageError e) {
            if (!fogWarned) {
                fogWarned = true;
                Spacebreaker.LOGGER.warn("Could not register with Distant Horizons' fog event; its fog stays on", e);
            }
        }
    }

    private static Object cache(Object repo) throws ReflectiveOperationException {
        if (columnCache == null && createSoftCache != null) {
            columnCache = createSoftCache.invoke(repo);
        }
        return columnCache;
    }

    private static void dropColumnCache() {
        Object c = columnCache;
        columnCache = null;
        if (c instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception e) {
                warn(e);
            }
        }
    }

    /** Share of the screen where DH drew LOD terrain lately (0..1), from its depth texture; 0 without DH. */
    public static float lodOnScreen() {
        return active() ? LodDepth.coverage() : 0F;
    }

    /** Once a client tick: keeps the automatic parts (fog in airless worlds) up to date while nothing else asks. */
    public static void tick() {
        if (loader != null || !resolved) {
            refresh();
        }
    }

    /** Lifts every override (on logout): an override must not outlive the world. */
    public static void reset() {
        lodsRequested = false;
        lodsAuto = false;
        lodsAutoHoldUntil = 0;
        applyLods();
        PROBE.reset(DhCompat::dropColumnCache);
        columnLevel = null;
        if (loader != null) {
            DhFogGate.fade = 0F; // DH's classes are there (the gate class extends one of them)
        }
        fogRequested = false;
        fogAuto = false;
        applyFog();
    }

    /**
     * Fades DH's LOD terrain out gradually ({@code amount} 0..1) by pulling DH's far fog in and thickening it to opaque
     * in {@code rgb}, per frame through DH's before-fog event (no setting is touched). For a hand-over that should not
     * be a cut: ramp this up to 1 and then {@link #hideLods}. Works where DH draws its own fog: not while {@link #hideFog}
     * holds it back (an airless world, or asked for), not with DH's fog switched off by the player, and not under a
     * shader pack (DH leaves the fog of its LOD terrain to the pack there); in those cases only the hide/show switch
     * is left. Cheap to call every frame.
     */
    public static void fadeLods(float amount, int rgb) {
        resolve();
        if (loader == null || configs == null) {
            return;
        }
        try {
            if (amount > 0F) {
                DhFogGate.install();
            }
            DhFogGate.fadeColor = rgb;
            DhFogGate.fade = Math.max(0F, Math.min(1F, amount));
        } catch (RuntimeException | LinkageError e) {
            if (!fogWarned) {
                fogWarned = true;
                Spacebreaker.LOGGER.warn("Could not register with Distant Horizons' fog event; LODs cannot fade", e);
            }
        }
    }

    /** Whether {@link #fadeLods} can have an effect right now (DH's own fog pass runs: no shader pack, fog not held back). */
    public static boolean canFadeLods() {
        return active() && !hidingFog && !ShaderState.shaderPackInUse();
    }

    /** Whether DH's fog is held back right now (asked for with {@link #hideFog}, or in an airless world). */
    public static boolean hidingFog() {
        return hidingFog;
    }

    private static void refresh() {
        Minecraft mc = Minecraft.getInstance();
        long tick = mc.level == null ? 0 : mc.level.getGameTime();
        long now = System.nanoTime();
        // Once per game tick, but also again after a quarter second and on a world change: DH's API objects appear only
        // after its own start-up, and the game time can stand still (a frozen tick rate, the same time in a new world).
        if (tick == cachedTick && mc.level == cachedLevel && now - cachedAt < 250_000_000L) {
            return;
        }
        cachedTick = tick;
        cachedAt = now;
        cachedLevel = mc.level;
        cachedReach = 0;
        cachedCurvature = 0;
        resolve();
        if (configs == null) {
            note("unresolved", "API not resolved (see the lines above), reported as off");
            return;
        }
        try {
            Object config = configs.get(null);
            if (config == null) {
                note("config-null", "DhApi.Delayed.configs is still null (class loader {}), reported as off",
                        configs.getDeclaringClass().getClassLoader());
                return;
            }
            Object g = graphics.invoke(config);
            autoFog(mc);
            autoLods(mc);
            Object rendering = configValue.invoke(renderingEnabled.invoke(g));
            if (!hiding && !Boolean.TRUE.equals(rendering)) {
                note("rendering-" + rendering, "rendering switch reads {} ({}), reported as off", rendering,
                        rendering == null ? "null" : rendering.getClass().getName());
                return;
            }
            Object chunks = configValue.invoke(chunkRenderDistance.invoke(g));
            cachedReach = chunks instanceof Integer c ? Math.max(0, c) * 16 : 0;
            if (!reported && mc.level != null) {
                reported = true;
                Spacebreaker.LOGGER.info("Distant Horizons seen: LOD reach {} blocks, terrain data {}",
                        cachedReach, columnData != null ? "reachable" : "missing");
            }
            if (curvature != null) {
                Object ratio = configValue.invoke(curvature.invoke(g));
                cachedCurvature = ratio instanceof Integer r ? r : 0;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
        }
    }

    private static void warn(Exception e) {
        if (!warned) {
            warned = true;
            Spacebreaker.LOGGER.warn("Could not read Distant Horizons' state", e);
        }
    }
}
