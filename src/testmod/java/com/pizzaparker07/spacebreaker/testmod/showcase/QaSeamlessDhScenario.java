package com.pizzaparker07.spacebreaker.testmod.showcase;

import com.pizzaparker07.spacebreaker.compat.client.DhCompat;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.pizzaparker07.spacebreaker.testmod.showcase.ShowcaseDriver.Shot;

/**
 * {@code qa_seamless} as a Distant Horizons player sees it: in a fresh world DH has built no LOD terrain yet, so a
 * flight straight after loading shows none, and the clash of LOD ground with the planet ball high in the climb never
 * appears. Before boarding, the camera stands above the pad looking out to the horizon with a long view until DH holds
 * LOD data for most of a ring of columns out to 2048 blocks (or {@code -Dspacebreaker.dhWaitTicks}, default 12000 ticks,
 * has passed); then the flights run as in {@code qa_seamless}. Log lines "[showcase] dh-wait: …" give the progress
 * (columns with LOD data, LOD reach) every 10 seconds and the outcome. Without DH the wait ends at once ("no DH").
 */
final class QaSeamlessDhScenario implements ShowcaseScenario {
    private static final int WAIT_TICKS = Integer.getInteger("spacebreaker.dhWaitTicks", 12000);
    private static final double[] RADII = {256, 512, 1024, 2048};
    private static final double WANT = 0.9;
    private final QaSeamlessScenario seamless;

    QaSeamlessDhScenario(QaSeamlessScenario seamless) {
        this.seamless = seamless;
    }

    @Override
    public void build(ServerLevel level) {
        seamless.build(level);
    }

    @Override
    public ResourceKey<Level> dimension() {
        return seamless.dimension();
    }

    @Override
    public List<Shot> shots() {
        List<Shot> s = new ArrayList<>();
        // high over the pad, looking out across the land (the shot is taken once the LODs are in, as a record)
        s.add(new Shot("00a_dh_lods_ready", 6000, 0.5, 220, 0.5, 45F, 12F, true, CameraType.FIRST_PERSON, 100, null,
                QaSeamlessDhScenario::startWait));
        s.add(new Shot("00b_dh_lods_down", 6000, 0.5, 400, 0.5, 45F, 60F, true, CameraType.FIRST_PERSON, 40, null,
                () -> ShowcaseDriver.hold = null));
        s.addAll(seamless.shots());
        return s;
    }

    private static long started;
    private static long lastLog;
    private static long lastCheck;
    private static boolean checked;
    private static boolean saidNoDh;

    private static void startWait() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.renderDistance().set(12);
        started = mc.level == null ? 0 : mc.level.getGameTime();
        lastLog = started;
        checked = false;
        ShowcaseDriver.holdLimitTicks = WAIT_TICKS;
        ShowcaseDriver.hold = QaSeamlessDhScenario::lodsReady;
        ShowcaseDriver.log("dh-wait: waiting for Distant Horizons to build LOD terrain around the pad (up to " + WAIT_TICKS + " ticks)");
    }

    private static boolean lodsReady() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return false;
        }
        long tick = mc.level.getGameTime();
        if (checked && tick - lastCheck < 20) {
            return false; // one round of column queries a second
        }
        checked = true;
        lastCheck = tick;
        if (!DhCompat.active()) {
            if (!saidNoDh) {
                saidNoDh = true;
                ShowcaseDriver.log("dh-wait: no DH (or its rendering is off), not waiting");
            }
            return true;
        }
        int found = 0, total = 0;
        for (double r : RADII) {
            for (int a = 0; a < 4; a++) {
                double ang = Math.PI / 2 * a + Math.PI / 4;
                total++;
                if (DhCompat.lodUnder(Math.cos(ang) * r, Math.sin(ang) * r)) {
                    found++;
                }
            }
        }
        long now = mc.level.getGameTime();
        boolean done = found >= Math.ceil(total * WANT);
        if (done || now - lastLog >= 200) {
            lastLog = now;
            ShowcaseDriver.log(String.format(Locale.ROOT, "dh-wait: %d/%d columns with LOD data after %d ticks, LOD reach %d blocks%s",
                    found, total, now - started, DhCompat.lodReachBlocks(), done ? " - ready" : ""));
        }
        if (!done && now - started >= WAIT_TICKS - 1) {
            ShowcaseDriver.log("dh-wait: gave up waiting, flying with the LOD terrain there is");
        }
        return done;
    }
}
