package com.pizzaparker07.spacebreaker.content.machines.machine;

import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineSpec;
import com.pizzaparker07.spacebreaker.content.machines.base.ProcessingMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Electrolyzer with separate outlet manifolds, so the two gases never mix:
 * hydrogen leaves on the left side and oxygen on the right side (as seen standing in front of it).
 * Its front carries a live screen (tank levels, progress, a charge graph), so clients get its charge, progress and
 * status too ({@link #liveScreen()}).
 */
public class ElectrolyzerBlockEntity extends ProcessingMachineBlockEntity {
    /** Client only: the charge graph on the screen, one sample per half second, newest last (fraction 0..1). */
    public final float[] chargeHistory = new float[40];
    /** Client only: game time of the last graph sample, -1 before the first. */
    public long chargeSampledAt = -1;

    public ElectrolyzerBlockEntity(MachineSpec spec, BlockPos pos, BlockState state) {
        super(spec, pos, state);
    }

    private float pumpAngle, pumpSpeed, pumpTime = Float.NaN;

    /**
     * Client: the pump impeller's angle (radians) for this frame. It spins up while the machine runs and coasts
     * down when it stops, instead of jumping.
     */
    public float pumpAngle(boolean running, float partialTick) {
        if (level == null) {
            return 0F;
        }
        float now = level.getGameTime() + partialTick;
        float dt = Float.isNaN(pumpTime) ? 0F : Math.max(0F, Math.min(5F, now - pumpTime));
        pumpTime = now;
        float target = running ? 0.55F : 0F;
        pumpSpeed += (target - pumpSpeed) * Math.min(1F, dt * 0.06F);
        pumpAngle = (pumpAngle + pumpSpeed * dt) % (float) (Math.PI * 2);
        return pumpAngle;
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
