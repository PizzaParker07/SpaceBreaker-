package com.pizzaparker07.spacebreaker.client.rocketry;

import com.pizzaparker07.spacebreaker.content.audio.SbSounds;
import com.pizzaparker07.spacebreaker.content.rocketry.design.RocketLayout;
import com.pizzaparker07.spacebreaker.content.rocketry.entity.FlightState;
import com.pizzaparker07.spacebreaker.content.rocketry.entity.RocketEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * Looping rocket sounds that follow the rocket: the engine roar while it burns (louder and deeper with more
 * thrust, muffled in vacuum unless you ride it) and the roar of the plasma during atmospheric entry.
 */
public class EngineSound extends AbstractTickableSoundInstance {
    public enum Kind {
        ENGINE, REENTRY,
        /** The air tearing past during the climb's max Q (the entry roar, low and quieter). */
        BUFFET
    }

    private final RocketEntity rocket;
    private final Kind kind;

    public EngineSound(RocketEntity rocket, Kind kind) {
        super(kind == Kind.ENGINE ? SbSounds.ROCKET_ENGINE_LOOP.get() : SbSounds.ROCKET_REENTRY_LOOP.get(), SoundSource.NEUTRAL,
                SoundInstance.createUnseededRandom());
        this.rocket = rocket;
        this.kind = kind;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.01F;
        this.pitch = 1F;
        this.x = rocket.getX();
        this.y = rocket.getY();
        this.z = rocket.getZ();
    }

    /** Whether this sound should be playing for the rocket right now. */
    public static boolean wanted(RocketEntity rocket, Kind kind) {
        return switch (kind) {
            case ENGINE -> rocket.burning();
            case REENTRY -> rocket.state() == FlightState.REENTRY;
            case BUFFET -> rocket.state() == FlightState.ASCENT && rocket.location().atmosphere() && !rocket.location().orbit()
                    && rocket.ascentProgress() < 0.6F;
        };
    }

    @Override
    public void tick() {
        if (rocket.isRemoved() || !wanted(rocket, kind)) {
            stop();
            return;
        }
        x = rocket.getX();
        y = rocket.getY();
        z = rocket.getZ();
        boolean riding = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() == rocket;
        boolean vacuum = !rocket.location().atmosphere() || rocket.location().orbit();
        float target;
        if (kind == Kind.ENGINE) {
            target = riding ? (vacuum ? 0.35F : 1.0F) : (vacuum ? 0F : 1.6F);
            if (!vacuum) {
                if (rocket.state() == FlightState.COUNTDOWN) {
                    // engines spooling up on the pad: the roar builds
                    target *= 0.35F + 0.65F * Mth.clamp((RocketEntity.IGNITION_TICKS - rocket.timer()) / (float) RocketEntity.IGNITION_TICKS, 0, 1);
                } else if (rocket.state() == FlightState.ASCENT) {
                    // loudest just after liftoff, then thinner and quieter as the air runs out
                    target *= (1.15F - 0.75F * RocketClientEvents.spaceFactor());
                }
            }
            // more thrust: a deeper roar
            RocketLayout l = rocket.layout();
            int s = Math.min(rocket.activeStage(), l.stages().size() - 1);
            double kn = s >= 0 ? l.stages().get(s).thrustKn() : 0;
            pitch = (float) Mth.clamp(1.15 - kn / 4000.0, 0.7, 1.15);
        } else if (kind == Kind.BUFFET) {
            target = RocketCamera.maxQ(rocket.ascentProgress()) * (riding ? 0.55F : 0.8F) * (rocket.burning() ? 1F : 0.4F);
            pitch = 0.7F;
        } else {
            float t = rocket.timer();
            target = Mth.clamp(t / 30F, 0, 1) * Mth.clamp((170 - t) / 50F, 0, 1) * (riding ? 1.0F : 1.4F);
            pitch = 0.9F + (float) Math.min(0.2, rocket.getDeltaMovement().length() * 0.04);
        }
        volume = Mth.lerp(0.1F, volume, target);
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
