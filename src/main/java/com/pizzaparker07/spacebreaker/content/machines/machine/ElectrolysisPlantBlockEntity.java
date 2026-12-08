package com.pizzaparker07.spacebreaker.content.machines.machine;

import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineSpec;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineTank;
import com.pizzaparker07.spacebreaker.content.machines.multiblock.MultiblockMachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.multiblock.PartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * The electrolysis plant: a 2 x 2 x 2 multiblock (controller at the front right, bottom) running four cell stacks,
 * so it splits water four times as fast as a single electrolyzer for the same energy per millibucket (each tick
 * runs the recipe step four times, drawing four steps' energy). The gases leave on the plant's outer flanks:
 * hydrogen on the viewer's left, oxygen on the right, from both levels of the flank, front and back.
 */
public class ElectrolysisPlantBlockEntity extends ElectrolyzerBlockEntity {
    /** Cell stacks working in parallel. */
    public static final int STACKS = 4;

    public ElectrolysisPlantBlockEntity(MachineSpec spec, BlockPos pos, BlockState state) {
        super(spec, pos, state);
    }

    @Override
    protected String modelName() {
        return "electrolysis_plant";
    }

    @Override
    protected boolean tickServer(Level level, BlockPos pos, BlockState state) {
        boolean worked = false;
        for (int i = 0; i < STACKS; i++) {
            worked |= super.tickServer(level, pos, state);
            if (status != 0) {
                break;
            }
        }
        return worked;
    }

    @Override
    protected int extraCheck(Level level, BlockPos pos) {
        // all seven parts in place, or the plant reports itself incomplete
        if (!(getBlockState().getBlock() instanceof MultiblockMachineBlock mb)) {
            return 0;
        }
        Direction facing = getBlockState().getValue(MachineBlock.FACING);
        for (BlockPos p : mb.partPositions(level, pos, facing)) {
            if (!pos.equals(PartBlock.controller(level, p))) {
                return 6;
            }
        }
        return 0;
    }

    /**
     * Pushes hydrogen out of the left flank (the parts one block to the viewer's left of the controller) and oxygen
     * out of the right flank (the controller's column), each through the outward face, front and back, both levels.
     */
    @Override
    protected void pushFluids(Level level, BlockPos pos, int maxPerTank) {
        Direction facing = getBlockState().getValue(MachineBlock.FACING);
        Direction left = facing.getClockWise(), right = facing.getCounterClockWise(), back = facing.getOpposite();
        for (int t = 1; t <= 2; t++) {
            MachineTank tank = tanks.get(t);
            Direction out = t == 1 ? left : right;
            BlockPos column = t == 1 ? pos.relative(left) : pos;
            for (int dy = 0; dy < 2; dy++) {
                for (int dz = 0; dz < 2; dz++) {
                    if (tank.isEmpty()) {
                        break;
                    }
                    BlockPos from = column.above(dy).relative(back, dz);
                    IFluidHandler target = level.getCapability(Capabilities.FluidHandler.BLOCK, from.relative(out), out.getOpposite());
                    if (target == null || pos.equals(PartBlock.controller(level, from.relative(out)))) {
                        continue;
                    }
                    FluidStack offer = tank.drain(maxPerTank, IFluidHandler.FluidAction.SIMULATE);
                    int filled = target.fill(offer, IFluidHandler.FluidAction.EXECUTE);
                    if (filled > 0) {
                        tank.drain(filled, IFluidHandler.FluidAction.EXECUTE);
                    }
                }
            }
        }
    }
}
