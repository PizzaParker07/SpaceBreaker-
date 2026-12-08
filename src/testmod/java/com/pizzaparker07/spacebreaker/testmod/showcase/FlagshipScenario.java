package com.pizzaparker07.spacebreaker.testmod.showcase;

import com.pizzaparker07.spacebreaker.content.fluids.FluidsModule;
import com.pizzaparker07.spacebreaker.content.machines.MachinesModule;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlockEntity;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The flagship pilot (the electrolyzer in its new look) on a concrete pad: one running, one out of power, one with a
 * full outlet, all facing the camera (south). Close-ups of the running one from the front three-quarter, straight on
 * at two and three blocks (the live screen must be readable), the hydrogen flank, the three states side by side and
 * a short sequence of frames for the animation (impeller, bubbles, light chase, graph).
 */
final class FlagshipScenario implements ShowcaseScenario {
    static final int X0 = 0, Z0 = 0;
    private int gy;

    /** Ground level, read beside the pad's units (their own column reads the top of the machine once built). */
    private static int ground(ServerLevel level) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, X0 - 4, Z0 + 5);
    }

    private BlockPos unit(int i) {
        return new BlockPos(X0 + i * 3, gy, Z0);
    }

    @Override
    public void build(ServerLevel level) {
        gy = ground(level);
        for (int x = X0 - 6; x <= X0 + 17; x++) {
            for (int z = Z0 - 5; z <= Z0 + 8; z++) {
                level.setBlock(new BlockPos(x, gy - 1, z), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), 2);
                for (int y = gy; y < gy + 6; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int i = 0; i < 3; i++) {
            level.setBlock(unit(i), MachinesModule.ELECTROLYZER.block().get().defaultBlockState()
                    .setValue(MachineBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        }
        // the electrolysis plant, facing the camera, its parts reaching one block west and one north
        var plantBlock = MachinesModule.ELECTROLYSIS_PLANT.block().get();
        var ps = plantBlock.defaultBlockState().setValue(MachineBlock.FACING, Direction.SOUTH);
        level.setBlock(plant(), ps, Block.UPDATE_ALL);
        plantBlock.build(level, plant(), ps);
        // the station solar array (GeckoLib) beside a single tracker (block model): both must lean the same way
        level.setBlock(new BlockPos(X0 - 4, gy, Z0), MachinesModule.SOLAR_ARRAY.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(X0 - 4, gy, Z0 + 4), MachinesModule.SOLAR_PANEL.get().defaultBlockState(), Block.UPDATE_ALL);
        // two jaw crushers behind the pad's front row: one running, one out of power
        for (int i = 0; i < 2; i++) {
            level.setBlock(crusher(i), MachinesModule.CRUSHER.block().get().defaultBlockState()
                    .setValue(MachineBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        }
        level.setBlock(arcFurnace(), MachinesModule.ARC_FURNACE.block().get().defaultBlockState()
                .setValue(MachineBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        level.setBlock(press(), MachinesModule.PRESS.block().get().defaultBlockState()
                .setValue(MachineBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        stage(level);
    }

    private BlockPos press() {
        return new BlockPos(X0 + 13, gy, Z0 + 6);
    }

    private BlockPos arcFurnace() {
        return new BlockPos(X0 + 9, gy, Z0 + 6);
    }

    private BlockPos crusher(int i) {
        return new BlockPos(X0 + 3 + i * 3, gy, Z0 + 6);
    }

    private BlockPos plant() {
        return new BlockPos(X0 + 11, gy, Z0);
    }

    /** Puts each unit in its state: 0 running (charged, water in, outlets part full), 1 no power, 2 outlet full. */
    private void stage(ServerLevel level) {
        for (int i = 0; i < 3; i++) {
            if (!(level.getBlockEntity(unit(i)) instanceof MachineBlockEntity be)) {
                continue;
            }
            be.tank(0).setFluid(new FluidStack(Fluids.WATER, i == 1 ? 3_000 : 6_200));
            be.tank(1).setFluid(new FluidStack(FluidsModule.HYDROGEN.get(), i == 2 ? 8_000 : 2_400));
            be.tank(2).setFluid(new FluidStack(FluidsModule.OXYGEN.get(), i == 2 ? 8_000 : 1_200));
            be.energy().setStored(i == 1 ? 0 : 31_000);
            be.setChanged();
        }
        if (level.getBlockEntity(plant()) instanceof MachineBlockEntity be) {
            be.tank(0).setFluid(new FluidStack(Fluids.WATER, 24_000));
            be.tank(1).setFluid(new FluidStack(FluidsModule.HYDROGEN.get(), 9_000));
            be.tank(2).setFluid(new FluidStack(FluidsModule.OXYGEN.get(), 4_500));
            be.energy().setStored(120_000);
            be.setChanged();
        }
        var dust = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                com.pizzaparker07.spacebreaker.Spacebreaker.id("iron_dust"));
        for (int i = 0; i < 2; i++) {
            if (level.getBlockEntity(crusher(i)) instanceof MachineBlockEntity be) {
                be.items().setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RAW_IRON, 48));
                be.items().setStackInSlot(1, new net.minecraft.world.item.ItemStack(dust, 7));
                be.energy().setStored(i == 1 ? 0 : 18_000);
                be.setChanged();
            }
        }
        if (level.getBlockEntity(arcFurnace()) instanceof MachineBlockEntity be) {
            be.items().setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RAW_IRON, 32));
            be.items().setStackInSlot(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 12));
            be.energy().setStored(55_000);
            be.setChanged();
        }
        if (level.getBlockEntity(press()) instanceof MachineBlockEntity be) {
            var reg = net.minecraft.core.registries.BuiltInRegistries.ITEM;
            be.items().setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 24));
            be.items().setStackInSlot(1, new net.minecraft.world.item.ItemStack(reg.get(com.pizzaparker07.spacebreaker.Spacebreaker.id("plate_press_die"))));
            be.items().setStackInSlot(2, new net.minecraft.world.item.ItemStack(reg.get(com.pizzaparker07.spacebreaker.Spacebreaker.id("iron_plate")), 9));
            be.energy().setStored(18_000);
            be.setChanged();
        }
    }

    private Consumer<ServerPlayer> restage() {
        return p -> stage(p.serverLevel());
    }

    @Override
    public List<ShowcaseDriver.Shot> shots() {
        gy = ground(net.minecraft.client.Minecraft.getInstance().getSingleplayerServer().overworld());
        CameraType fp = CameraType.FIRST_PERSON;
        double cx = X0 + 0.5, cz = Z0 + 0.5;
        List<ShowcaseDriver.Shot> s = new ArrayList<>();
        // let it run a while first so the graph and the levels move
        s.add(new ShowcaseDriver.Shot("flagship_01_three_quarter", 6000, cx + 0.95, gy + 1.3, cz + 1.45,
                MoonScenario.yaw(-0.95, -1.45), 30F, true, fp, 120, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_02_front_2m", 6000, cx, gy + 1.62, cz + 2.0, 180F, 32F, true, fp, 60, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_03_front_3m", 6000, cx, gy + 1.62, cz + 3.0, 180F, 20F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_04_hydrogen_flank", 6000, cx - 1.4, gy + 1.15, cz + 0.9,
                MoonScenario.yaw(1.4, -0.9), 24F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_05_states", 6000, X0 + 3.5, gy + 1.9, cz + 4.2, 180F, 15F, true, fp, 60,
                restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_06_close_screen", 6000, cx, gy + 0.8, cz + 1.05, 180F, 8F, true, fp, 40, restage(), null));
        for (int f = 0; f < 8; f++) {
            s.add(new ShowcaseDriver.Shot(String.format("flagship_anim_%02d", f), 6000, cx + 0.8, gy + 0.95, cz + 1.25,
                    MoonScenario.yaw(-0.8, -1.25), 18F, true, fp, 3, f == 0 ? restage() : null, null));
        }
        // the electrolysis plant (controller at x 11; the plant spans x 10..11, z -1..0, two blocks tall)
        double px = X0 + 11.0, pz = Z0 + 0.5;
        s.add(new ShowcaseDriver.Shot("flagship_10_plant_three_quarter", 6000, px + 1.9, gy + 2.3, pz + 2.6,
                MoonScenario.yaw(-2.4, -3.1), 24F, true, fp, 120, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_11_plant_front_3m", 6000, px, gy + 1.7, pz + 3.5, 180F, 8F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_12_plant_hydrogen_flank", 6000, px - 4.0, gy + 2.2, pz + 1.0,
                MoonScenario.yaw(3.0, -1.5), 16F, true, fp, 40, restage(), null));
        for (int f = 0; f < 8; f++) {
            s.add(new ShowcaseDriver.Shot(String.format("flagship_plant_anim_%02d", f), 6000, px + 2.0, gy + 2.3, pz + 3.0,
                    MoonScenario.yaw(-2.0, -3.2), 18F, true, fp, f == 0 ? 60 : 5, f == 0 ? restage() : null, null));
        }
        // the solar array in the morning (sun in the east: the cells face east) and at noon, beside a single tracker
        // from the east, looking west: in the morning both must show their cells
        s.add(new ShowcaseDriver.Shot("flagship_20_solar_morning", 1500, X0 - 3.5 + 5.0, gy + 2.2, Z0 + 2.5, 90F, 14F, true, fp, 80, null, null));
        s.add(new ShowcaseDriver.Shot("flagship_21_solar_close", 1500, X0 - 3.5 + 2.6, gy + 2.2, Z0 + 2.6,
                MoonScenario.yaw(-2.4, -2.0), 26F, true, fp, 40, null, null));
        s.add(new ShowcaseDriver.Shot("flagship_22_solar_noon", 6000, X0 - 3.5 + 2.6, gy + 2.2, Z0 + 2.6,
                MoonScenario.yaw(-2.4, -2.0), 26F, true, fp, 80, null, null));
        // the jaw crusher (running at x 3, out of power at x 6, both at z 6 facing south)
        double kx = X0 + 3.5, kz = Z0 + 6.5;
        s.add(new ShowcaseDriver.Shot("flagship_30_crusher_three_quarter", 6000, kx + 1.0, gy + 1.45, kz + 1.5,
                MoonScenario.yaw(-1.0, -1.5), 30F, true, fp, 100, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_31_crusher_front_2m", 6000, kx, gy + 1.35, kz + 2.0, 180F, 24F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_32_crusher_close_screen", 6000, kx, gy + 0.6, kz + 1.0, 180F, 6F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_33_crusher_top", 6000, kx - 1.1, gy + 2.3, kz + 1.0,
                MoonScenario.yaw(1.1, -1.0), 48F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_34_crusher_pair", 6000, X0 + 5.0, gy + 1.7, kz + 3.2, 180F, 16F, true, fp, 40, restage(), null));
        for (int f = 0; f < 8; f++) {
            s.add(new ShowcaseDriver.Shot(String.format("flagship_crusher_anim_%02d", f), 6000, kx + 0.9, gy + 1.3, kz + 1.4,
                    MoonScenario.yaw(-0.9, -1.4), 24F, true, fp, f == 0 ? 60 : 2, f == 0 ? restage() : null, null));
        }
        s.add(new ShowcaseDriver.Shot("flagship_35_crusher_gui", 6000, kx, gy + 1.62, kz + 2.5, 180F, 20F, false, fp, 50, p -> {
            stage(p.serverLevel());
            if (p.level().getBlockEntity(crusher(0)) instanceof MachineBlockEntity be) {
                p.openMenu(be, buf -> buf.writeBlockPos(crusher(0)));
            }
        }, null));
        // the arc furnace (x 9, z 6, facing south)
        double ax = X0 + 9.5, az = Z0 + 6.5;
        s.add(new ShowcaseDriver.Shot("flagship_40_arc_three_quarter", 6000, ax + 1.1, gy + 1.7, az + 1.7,
                MoonScenario.yaw(-1.1, -1.7), 28F, true, fp, 100, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_41_arc_front_2m", 6000, ax, gy + 1.2, az + 2.0, 180F, 18F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_42_arc_close_screen", 6000, ax, gy + 0.35, az + 0.95, 180F, 4F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_43_arc_roof", 6000, ax - 1.2, gy + 2.4, az + 0.9,
                MoonScenario.yaw(1.2, -0.9), 42F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_44_arc_night", 18000, ax + 1.3, gy + 1.6, az + 1.9,
                MoonScenario.yaw(-1.3, -1.9), 24F, true, fp, 60, restage(), null));
        for (int f = 0; f < 8; f++) {
            s.add(new ShowcaseDriver.Shot(String.format("flagship_arc_anim_%02d", f), 6000, ax + 1.0, gy + 1.6, az + 1.6,
                    MoonScenario.yaw(-1.0, -1.6), 26F, true, fp, f == 0 ? 60 : 2, f == 0 ? restage() : null, null));
        }
        s.add(new ShowcaseDriver.Shot("flagship_45_arc_gui", 6000, ax, gy + 1.62, az + 2.5, 180F, 20F, false, fp, 50, p -> {
            stage(p.serverLevel());
            if (p.level().getBlockEntity(arcFurnace()) instanceof MachineBlockEntity be) {
                p.openMenu(be, buf -> buf.writeBlockPos(arcFurnace()));
            }
        }, null));
        // the hydraulic press (x 13, z 6, facing south)
        double qx = X0 + 13.5, qz = Z0 + 6.5;
        s.add(new ShowcaseDriver.Shot("flagship_50_press_three_quarter", 6000, qx + 1.2, gy + 1.9, qz + 1.9,
                MoonScenario.yaw(-1.2, -1.9), 24F, true, fp, 100, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_51_press_front_2m", 6000, qx, gy + 1.3, qz + 2.2, 180F, 8F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_52_press_close_screen", 6000, qx, gy + 1.0, qz + 1.0, 180F, 0F, true, fp, 40, restage(), null));
        s.add(new ShowcaseDriver.Shot("flagship_53_press_bed", 6000, qx + 0.6, gy + 0.65, qz + 1.1,
                MoonScenario.yaw(-0.6, -1.1), 4F, true, fp, 40, restage(), null));
        for (int f = 0; f < 10; f++) {
            s.add(new ShowcaseDriver.Shot(String.format("flagship_press_anim_%02d", f), 6000, qx + 1.1, gy + 1.5, qz + 1.7,
                    MoonScenario.yaw(-1.1, -1.7), 16F, true, fp, f == 0 ? 60 : 3, f == 0 ? restage() : null, null));
        }
        s.add(new ShowcaseDriver.Shot("flagship_54_press_gui", 6000, qx, gy + 1.62, qz + 2.5, 180F, 20F, false, fp, 50, p -> {
            stage(p.serverLevel());
            if (p.level().getBlockEntity(press()) instanceof MachineBlockEntity be) {
                p.openMenu(be, buf -> buf.writeBlockPos(press()));
            }
        }, null));
        // the screen in its new style, opened on the running unit
        s.add(new ShowcaseDriver.Shot("flagship_07_gui", 6000, cx, gy + 1.62, cz + 2.5, 180F, 20F, false, fp, 50, p -> {
            stage(p.serverLevel());
            if (p.level().getBlockEntity(unit(0)) instanceof MachineBlockEntity be) {
                p.openMenu(be, buf -> buf.writeBlockPos(unit(0)));
            }
        }, null));
        return s;
    }
}
