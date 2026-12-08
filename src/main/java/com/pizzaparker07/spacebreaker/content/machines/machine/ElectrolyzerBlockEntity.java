package com.pizzaparker07.spacebreaker.content.machines.machine;

import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineSpec;
import com.pizzaparker07.spacebreaker.content.machines.base.ProcessingMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Electrolyzer with separate outlet manifolds, so the two gases never mix:
 * hydrogen leaves on the left side and oxygen on the right side (as seen standing in front of it).
 * Its front carries a live screen (tank levels, progress, a charge graph), so clients get its charge, progress and
 * status too ({@link #liveScreen()}). Drawn as a GeckoLib model built by tools/models/modules/geo_electrolyzer.py.
 */
public class ElectrolyzerBlockEntity extends ProcessingMachineBlockEntity implements GeoBlockEntity {
    /** Client only: the charge graph on the screen, one sample per half second, newest last (fraction 0..1). */
    public final float[] chargeHistory = new float[40];
    /** Client only: game time of the last graph sample, -1 before the first. */
    public long chargeSampledAt = -1;

    public ElectrolyzerBlockEntity(MachineSpec spec, BlockPos pos, BlockState state) {
        super(spec, pos, state);
    }

    // ------------------------------------------------------------------ GeckoLib model (client animation)

    private static final RawAnimation WORKING = RawAnimation.begin().thenLoop("animation.electrolyzer.working");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.electrolyzer.idle");
    private static final RawAnimation LIGHTS_WORKING = RawAnimation.begin().thenLoop("animation.electrolyzer.lights_working");
    private static final RawAnimation LIGHTS_NO_POWER = RawAnimation.begin().thenLoop("animation.electrolyzer.lights_no_power");
    private static final RawAnimation LIGHTS_FAULT = RawAnimation.begin().thenLoop("animation.electrolyzer.lights_fault");
    private static final RawAnimation LIGHTS_OFF = RawAnimation.begin().thenLoop("animation.electrolyzer.lights_off");
    private static final RawAnimation BEACON = RawAnimation.begin().thenLoop("animation.electrolyzer.beacon");
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public boolean running() {
        return getBlockState().hasProperty(MachineBlock.LIT) && getBlockState().getValue(MachineBlock.LIT);
    }

    /**
     * Three controllers: the machine (pump and bubbles while running; the 8-tick blend lets the impeller run down),
     * the light rail by state (chase while running, amber blink without power, red blink with a full outlet) and
     * the antenna beacon.
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "machine", 8, s -> s.setAndContinue(running() ? WORKING : IDLE)));
        controllers.add(new AnimationController<>(this, "lights", 0, s -> s.setAndContinue(switch (status) {
            case 1 -> LIGHTS_NO_POWER;
            case 2 -> LIGHTS_FAULT;
            default -> running() ? LIGHTS_WORKING : LIGHTS_OFF;
        })));
        controllers.add(new AnimationController<>(this, "beacon", 0, s -> s.setAndContinue(BEACON)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    @Override
    protected boolean liveScreen() {
        return true;
    }

    /** Client: takes a graph sample every 10 ticks (the renderer calls this each frame). */
    public void sampleCharge(long gameTime) {
        if (chargeSampledAt >= 0 && gameTime - chargeSampledAt < 10) {
            return;
        }
        float f = energy.getEnergyStored() / (float) Math.max(1, energy.getMaxEnergyStored());
        if (chargeSampledAt < 0) {
            java.util.Arrays.fill(chargeHistory, f);
        } else {
            System.arraycopy(chargeHistory, 1, chargeHistory, 0, chargeHistory.length - 1);
            chargeHistory[chargeHistory.length - 1] = f;
        }
        chargeSampledAt = gameTime;
    }

    @Override
    protected boolean canPush(int tank, Direction side) {
        Direction facing = getBlockState().getValue(MachineBlock.FACING);
        return switch (tank) {
            case 1 -> side == facing.getClockWise();          // hydrogen: viewer's left
            case 2 -> side == facing.getCounterClockWise();   // oxygen: viewer's right
            default -> false;
        };
    }
}
