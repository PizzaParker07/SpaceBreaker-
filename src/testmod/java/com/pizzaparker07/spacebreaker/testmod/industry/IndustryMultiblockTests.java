package com.pizzaparker07.spacebreaker.testmod.industry;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.machines.MachinesModule;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.multiblock.MultiblockMachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.multiblock.PartBlock;
import com.pizzaparker07.spacebreaker.core.multiblock.Multiblocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;

/** Pumpjack and refinery are defined by data/spacebreaker/spacebreaker/multiblock/*.json (one source for build, check and hologram). */
@GameTestHolder(Spacebreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IndustryMultiblockTests {
    private static void check(GameTestHelper h, MultiblockMachineBlock block, Direction facing) {
        var def = block.definition(h.getLevel()).orElseThrow(() -> new AssertionError("no multiblock JSON for " + block));
        BlockPos pos = new BlockPos(3, 1, 3);
        BlockState state = block.defaultBlockState().setValue(MachineBlock.FACING, facing);
        h.setBlock(pos, state);
        BlockPos abs = h.absolutePos(pos);
        // the JSON layout matches the built-in fallback layout
        var json = new HashSet<>(block.partPositions(h.getLevel(), abs, facing));
        var builtin = new HashSet<>(block.partPositions(abs, facing));
        h.assertTrue(json.equals(builtin), "JSON layout differs from the built-in one for " + facing + ": " + json + " vs " + builtin);
        h.assertFalse(Multiblocks.validate(h.getLevel(), def, abs, facing).complete(), "an unbuilt structure must not validate");
        block.build(h.getLevel(), abs, h.getBlockState(pos));
        var v = Multiblocks.validate(h.getLevel(), def, abs, facing);
        h.assertTrue(v.complete(), "built " + block + " facing " + facing + " fails its JSON: " + v.problems());
        h.assertTrue(block.isComplete(h.getLevel(), abs, h.getBlockState(pos)), "machine does not see itself complete");
        // knock out one part: the machine notices
        BlockPos part = block.partPositions(h.getLevel(), abs, facing).get(0);
        h.getLevel().setBlock(part, Blocks.STONE.defaultBlockState(), 3);
        h.assertFalse(block.isComplete(h.getLevel(), abs, h.getBlockState(pos)), "a missing part must be noticed");
        h.assertTrue(Multiblocks.controlledBy(h.getLevel().registryAccess(), h.getBlockState(pos)).stream()
                .anyMatch(e -> e.getKey().getPath().equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath())),
                "hologram lookup by controller");
    }

    @GameTest(template = "empty")
    public static void pumpjackFollowsItsJsonEveryFacing(GameTestHelper h) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            check(h, MachinesModule.PUMPJACK.block().get(), d);
            for (int x = 0; x < 7; x++) {
                for (int y = 1; y < 5; y++) {
                    for (int z = 0; z < 7; z++) {
                        h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                    }
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void refineryFollowsItsJson(GameTestHelper h) {
        check(h, MachinesModule.REFINERY.block().get(), Direction.EAST);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void electrolysisPlantFollowsItsJsonEveryFacing(GameTestHelper h) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            check(h, MachinesModule.ELECTROLYSIS_PLANT.block().get(), d);
            for (int x = 0; x < 7; x++) {
                for (int y = 1; y < 5; y++) {
                    for (int z = 0; z < 7; z++) {
                        h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                    }
                }
            }
        }
        h.succeed();
    }

    /**
     * The plant splits water four times as fast as an electrolyzer for the same energy per millibucket, and only
     * once all its parts stand: incomplete, it reports so and does nothing.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void electrolysisPlantRunsFourStacks(GameTestHelper h) {
        var plantBlock = MachinesModule.ELECTROLYSIS_PLANT.block().get();
        BlockPos pp = new BlockPos(1, 1, 1), ep = new BlockPos(5, 1, 1);
        BlockState ps = plantBlock.defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH);
        h.setBlock(pp, ps);
        h.setBlock(ep, MachinesModule.ELECTROLYZER.block().get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        var plant = (com.pizzaparker07.spacebreaker.content.machines.base.MachineBlockEntity) h.getBlockEntity(pp);
        var single = (com.pizzaparker07.spacebreaker.content.machines.base.MachineBlockEntity) h.getBlockEntity(ep);
        for (var be : new com.pizzaparker07.spacebreaker.content.machines.base.MachineBlockEntity[]{plant, single}) {
            be.energy().generate(120_000);
            be.tank(0).fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 8_000),
                    net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        }
        int[] e0 = new int[2];
        h.runAfterDelay(5, () -> {
            h.assertTrue(plant.status() == 6 && plant.tank(1).isEmpty(), "unbuilt plant waits, status " + plant.status());
            plantBlock.build(h.getLevel(), h.absolutePos(pp), h.getBlockState(pp));
            plant.energy().setStored(120_000);
            single.energy().setStored(40_000);
            e0[0] = plant.energy().getEnergyStored();
            e0[1] = single.energy().getEnergyStored();
            single.tank(1).setFluid(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
            single.tank(2).setFluid(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
            single.tank(0).setFluid(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 8_000));
        });
        h.runAfterDelay(6 + 80, () -> {
            int h2Plant = plant.tank(1).getFluidAmount(), h2Single = single.tank(1).getFluidAmount();
            h.assertTrue(h2Single > 0 && h2Plant >= h2Single * 3, "plant H2 " + h2Plant + " vs electrolyzer " + h2Single);
            // same energy per millibucket of water split
            double plantPerMb = (e0[0] - plant.energy().getEnergyStored()) / (double) (8_000 - plant.tank(0).getFluidAmount() + 1e-9);
            double singlePerMb = (e0[1] - single.energy().getEnergyStored()) / (double) (8_000 - single.tank(0).getFluidAmount() + 1e-9);
            // in-progress batches are paid for but not yet drained, so compare loosely
            h.assertTrue(Math.abs(plantPerMb - singlePerMb) / singlePerMb < 0.35,
                    "FE per mB of water: plant " + plantPerMb + ", electrolyzer " + singlePerMb);
            h.succeed();
        });
    }

    private IndustryMultiblockTests() {
    }
}
