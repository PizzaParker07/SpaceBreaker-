package com.pizzaparker07.spacebreaker.client.rocketry;

import com.pizzaparker07.spacebreaker.content.audio.SbSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * The berth hologram's hum: one quiet loop per console, from the berth's middle, heard up to {@value #RANGE} blocks
 * away. The hologram's renderer keeps it alive each frame it draws; once it stops drawing (a craft came in, the design
 * was cleared, the chunk went away or the player left) the hum fades out within half a second and is forgotten.
 */
final class HologramHum extends AbstractTickableSoundInstance {
    /** Heard up to this far, blocks. */
    static final double RANGE = 12;
    private static final float LOUDEST = 0.2F;
    /** Ticks without a frame of the hologram before the hum fades out. */
    private static final int STALE = 10;
    private static final Map<BlockPos, HologramHum> PLAYING = new HashMap<>();

    private final BlockPos console;
    private Vec3 centre;
    private long seen;
    private final long started;
    private float fade = 0;

    private HologramHum(BlockPos console, Vec3 centre, long now) {
        super(SbSounds.SHIPYARD_HOLOGRAM_LOOP.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.console = console;
        this.centre = centre;
        this.seen = now;
        this.started = now;
        this.looping = true;
        this.delay = 0;
        this.attenuation = SoundInstance.Attenuation.NONE;   // the distance fade is ours (tick), so the range is exact
        this.volume = 0.0001F;
        this.relative = false;
        this.x = centre.x;
        this.y = centre.y;
        this.z = centre.z;
    }

    /** The hologram of a console is drawn this frame, centred here. */
    static void keep(BlockPos console, Vec3 centre) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        long now = mc.level.getGameTime();
        HologramHum hum = PLAYING.get(console);
        // (the sound engine can drop a sound without telling it, on a reload or a world change: start a new one then)
        if (hum != null && !hum.isStopped() && (mc.getSoundManager().isActive(hum) || now - hum.started < 5)) {
            hum.seen = now;
            hum.centre = centre;
            return;
        }
        if (mc.player.position().distanceTo(centre) > RANGE + 2) {
            return;   // out of earshot: nothing to start
        }
        if (hum != null) {
            hum.finish();
        }
        hum = new HologramHum(console.immutable(), centre, now);
        PLAYING.put(hum.console, hum);
        mc.getSoundManager().play(hum);
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            finish();
            return;
        }
        boolean drawn = mc.level.getGameTime() - seen <= STALE;
        double d = mc.player.getEyePosition().distanceTo(centre);
        if (!drawn || d > RANGE + 2) {
            fade -= 0.1F;
            if (fade <= 0) {
                finish();
                return;
            }
        } else {
            fade = Math.min(1, fade + 0.05F);
        }
        x = centre.x;
        y = centre.y;
        z = centre.z;
        float near = (float) Math.max(0, 1 - d / RANGE);
        volume = Math.max(0.0001F, LOUDEST * fade * near);
    }

    private void finish() {
        stop();
        PLAYING.remove(console, this);
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
