package com.pizzaparker07.spacebreaker.testmod.industry;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.fluids.FluidsModule;
import com.pizzaparker07.spacebreaker.content.machines.MachineEntry;
import com.pizzaparker07.spacebreaker.content.machines.MachinesModule;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlock;
import com.pizzaparker07.spacebreaker.content.machines.base.MachineBlockEntity;
import com.pizzaparker07.spacebreaker.content.machines.machine.RegolithExcavatorBlockEntity;
import com.pizzaparker07.spacebreaker.content.machines.machine.TankBlockEntity;
import com.pizzaparker07.spacebreaker.content.machines.net.ConduitBlock;
import com.pizzaparker07.spacebreaker.content.machines.net.ConduitBlockEntity;
import com.pizzaparker07.spacebreaker.content.machines.net.ConduitSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Mid-game automation: redstone control, filtered pipe ends, and a Moon base that makes LOX on its own. */
@GameTestHolder(Spacebreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IndustryAutomationTests {
    private static MachineBlockEntity machine(GameTestHelper h, MachineEntry<?, ?> m, BlockPos pos, Direction facing) {
        h.setBlock(pos, m.block().get().defaultBlockState().setValue(MachineBlock.FACING, facing));
        MachineBlockEntity be = h.getBlockEntity(pos);
        be.energy().generate(be.energy().getMaxEnergyStored());
        return be;
    }

    private static void pipe(GameTestHelper h, Block pipe, BlockPos pos) {
        BlockPos abs = h.absolutePos(pos);
        h.getLevel().setBlock(abs, Block.updateFromNeighbourShapes(pipe.defaultBlockState(), h.getLevel(), abs), 3);
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "industry_automation")
    public static void redstoneModesGateAMachine(GameTestHelper h) {
        h.assertTrue(MachineBlockEntity.allows(0, false) && MachineBlockEntity.allows(0, true), "ignore: always runs");
        h.assertTrue(MachineBlockEntity.allows(1, true) && !MachineBlockEntity.allows(1, false), "with signal");
        h.assertTrue(MachineBlockEntity.allows(2, false) && !MachineBlockEntity.allows(2, true), "without signal");
        BlockPos pos = new BlockPos(2, 1, 2);
        MachineBlockEntity crusher = machine(h, MachinesModule.CRUSHER, pos, Direction.NORTH);
        crusher.items().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 16));
        crusher.setRedstoneMode(1);
        // no fixed delays: wait until the crusher has ticked and reports that it waits for a signal, then power it
        // and wait until it runs (the timeout bounds both)
        boolean[] powered = {false};
        h.onEachTick(() -> {
            if (!powered[0] && crusher.data.get(6) == 9) {
                h.assertTrue(crusher.progress() == 0, "no signal: the crusher waits, " + diagnose(h, pos, crusher));
                h.setBlock(new BlockPos(3, 1, 2), Blocks.REDSTONE_BLOCK);
                powered[0] = true;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(powered[0], "no signal: the crusher should report status 9, " + diagnose(h, pos, crusher));
            h.assertTrue(crusher.progress() > 0 || !crusher.items().getStackInSlot(1).isEmpty(),
                    "with a signal it runs, " + diagnose(h, pos, crusher));
        });
    }

    /** What a failing redstone check needs to tell: the machine's state, the signal and whether the entity is live. */
    private static String diagnose(GameTestHelper h, BlockPos pos, MachineBlockEntity be) {
        return "status " + be.data.get(6) + ", progress " + be.progress() + ", mode " + be.redstoneMode()
                + ", signal " + h.getLevel().hasNeighborSignal(h.absolutePos(pos))
                + ", same entity " + (h.getBlockEntity(pos) == be) + ", removed " + be.isRemoved()
                + ", tick " + h.getTick();
    }

    /** Contents of a chest at a test position, counted for one item. */
    private static int count(GameTestHelper h, BlockPos pos, net.minecraft.world.item.Item item) {
        var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) h.getBlockEntity(pos);
        int n = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).is(item)) {
                n += chest.getItem(i).getCount();
            }
        }
        return n;
    }

    /**
     * An item duct pulls from one chest and delivers to two others; the end filtered for cobblestone takes only
     * cobblestone, and a hopper pushing into the side of the duct is delivered too.
     */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "industry_automation")
    public static void itemDuctMovesAndSortsItems(GameTestHelper h) {
        BlockPos source = new BlockPos(0, 1, 2);
        BlockPos plain = new BlockPos(4, 1, 2);
        BlockPos sorted = new BlockPos(2, 2, 2);
        for (BlockPos p : new BlockPos[]{source, plain, sorted}) {
            h.setBlock(p, Blocks.CHEST);
        }
        var src = (net.minecraft.world.level.block.entity.ChestBlockEntity) h.getBlockEntity(source);
        src.setItem(0, new ItemStack(Items.IRON_INGOT, 40));
        src.setItem(1, new ItemStack(Items.COBBLESTONE, 20));
        Block duct = MachinesModule.ITEM_DUCT.get();
        for (int x = 1; x <= 3; x++) {
            pipe(h, duct, new BlockPos(x, 1, 2));
        }
        BlockPos first = h.absolutePos(new BlockPos(1, 1, 2));
        h.getLevel().setBlock(first, h.getLevel().getBlockState(first).setValue(ConduitBlock.SIDES.get(Direction.WEST), ConduitSide.EXTRACT), 3);
        ConduitBlockEntity junction = h.getBlockEntity(new BlockPos(2, 1, 2));
        junction.setItemFilter(Direction.UP, Items.COBBLESTONE);
        // a hopper above the last duct pushes down into it
        h.setBlock(new BlockPos(3, 2, 2), Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING, Direction.DOWN));
        ((net.minecraft.world.level.block.entity.HopperBlockEntity) h.getBlockEntity(new BlockPos(3, 2, 2))).setItem(0, new ItemStack(Items.GOLD_INGOT, 3));
        h.succeedWhen(() -> {
            h.assertTrue(count(h, plain, Items.IRON_INGOT) == 40, "plain end gets all the iron: " + count(h, plain, Items.IRON_INGOT));
            h.assertTrue(count(h, sorted, Items.IRON_INGOT) == 0, "the cobblestone end takes no iron");
            h.assertTrue(count(h, sorted, Items.COBBLESTONE) + count(h, plain, Items.COBBLESTONE) == 20, "all cobblestone delivered");
            h.assertTrue(count(h, sorted, Items.COBBLESTONE) > 0, "the sorted end gets cobblestone");
            h.assertTrue(count(h, plain, Items.GOLD_INGOT) == 3, "the hopper's gold went through the duct");
            h.assertTrue(src.isEmpty(), "source emptied");
        });
    }

    /** One pulling end, two tanks: the end filtered for lava gets no water, the plain one fills. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "industry_automation")
    public static void filteredPipeEndOnlyPassesItsFluid(GameTestHelper h) {
        h.setBlock(new BlockPos(0, 1, 2), MachinesModule.FLUID_TANK.get());
        TankBlockEntity source = h.getBlockEntity(new BlockPos(0, 1, 2));
        source.tank().fill(new FluidStack(Fluids.WATER, 8_000), IFluidHandler.FluidAction.EXECUTE);
        h.setBlock(new BlockPos(2, 2, 2), MachinesModule.FLUID_TANK.get());
        h.setBlock(new BlockPos(3, 1, 2), MachinesModule.FLUID_TANK.get());
        TankBlockEntity filtered = h.getBlockEntity(new BlockPos(2, 2, 2));
        TankBlockEntity plain = h.getBlockEntity(new BlockPos(3, 1, 2));
        Block fluidPipe = MachinesModule.FLUID_PIPE.get();
        pipe(h, fluidPipe, new BlockPos(1, 1, 2));
        pipe(h, fluidPipe, new BlockPos(2, 1, 2));
        BlockPos first = h.absolutePos(new BlockPos(1, 1, 2));
        var st = h.getLevel().getBlockState(first);
        h.getLevel().setBlock(first, st.setValue(ConduitBlock.SIDES.get(Direction.WEST), ConduitSide.EXTRACT), 3);
        ConduitBlockEntity junction = h.getBlockEntity(new BlockPos(2, 1, 2));
        junction.setFilter(Direction.UP, Fluids.LAVA);
        h.succeedWhen(() -> {
            h.assertTrue(plain.tank().getFluidAmount() >= 2_000, "plain end fills: " + plain.tank().getFluidAmount());
            h.assertTrue(filtered.tank().isEmpty(), "the lava-only end lets no water through: " + filtered.tank().getFluidAmount());
        });
    }

    /**
     * Fully automatic LOX: regolith under an excavator, which feeds a regolith heater, whose oxygen flows into a
     * cryogenic liquefier, whose LOX flows into a cryogenic tank. Nobody touches anything; power comes in each tick.
     */
    @GameTest(template = "empty", timeoutTicks = 2400, batch = "industry_automation")
    public static void moonBaseMakesLoxOnItsOwn(GameTestHelper h) {
        Block regolith = BuiltInRegistries.BLOCK.get(Spacebreaker.id("lunar_regolith"));
        h.assertTrue(regolith != Blocks.AIR, "lunar regolith missing");
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                for (int y = 1; y <= 3; y++) {
                    h.setBlock(new BlockPos(x, y, z), regolith);
                }
            }
        }
        MachineBlockEntity excavator = machine(h, MachinesModule.REGOLITH_EXCAVATOR, new BlockPos(2, 4, 2), Direction.NORTH);
        MachineBlockEntity heater = machine(h, MachinesModule.REGOLITH_HEATER, new BlockPos(3, 4, 2), Direction.NORTH);
        MachineBlockEntity liquefier = machine(h, MachinesModule.LIQUEFIER, new BlockPos(4, 4, 2), Direction.NORTH);
        h.setBlock(new BlockPos(5, 4, 2), MachinesModule.CRYOGENIC_TANK.get());
        TankBlockEntity tank = h.getBlockEntity(new BlockPos(5, 4, 2));
        h.succeedWhen(() -> {
            for (MachineBlockEntity m : new MachineBlockEntity[]{excavator, heater, liquefier}) {
                m.energy().generate(2_000);
            }
            h.assertTrue(tank.tank().getFluid().is(FluidsModule.TAG_LOX) && tank.tank().getFluidAmount() >= 500,
                    "LOX in the tank: " + tank.tank().getFluid().getFluid() + " " + tank.tank().getFluidAmount() + " (heater " + heater.tank(0).getFluidAmount()
                            + "/" + heater.tank(1).getFluidAmount() + ", liquefier " + liquefier.tank(0).getFluidAmount() + "/" + liquefier.tank(1).getFluidAmount() + ")");
            h.assertTrue(h.getBlockState(new BlockPos(2, 3, 2)).isAir(), "the excavator dug the ground under it");
        });
    }

    @GameTest(template = "empty", batch = "industry_automation")
    public static void excavatorWorksLayerByLayer(GameTestHelper h) {
        BlockPos m = new BlockPos(0, 100, 0);
        h.assertTrue(RegolithExcavatorBlockEntity.target(m, 0).equals(new BlockPos(-2, 99, -2)), "first block: corner of the top layer");
        h.assertTrue(RegolithExcavatorBlockEntity.target(m, 24).equals(new BlockPos(2, 99, 2)), "end of the first layer");
        h.assertTrue(RegolithExcavatorBlockEntity.target(m, 25).equals(new BlockPos(-2, 98, -2)), "then one layer down");
        h.succeed();
    }

    /**
     * Cargo rockets unload only into chests, barrels and shulker boxes near their port, never into machines. No
     * industry block may carry those tags (a heater or RTG would swallow cargo); a vanilla chest beside them still
     * takes items through the block item capability.
     */
    @GameTest(template = "empty", batch = "industry_automation")
    public static void cargoSkipsIndustryMachines(GameTestHelper h) {
        java.util.List<Block> industry = new java.util.ArrayList<>();
        MachinesModule.MACHINES.forEach(m -> industry.add(m.block().get()));
        MachinesModule.TANKS.forEach(t -> industry.add(t.get()));
        industry.add(MachinesModule.SOLAR_PANEL.get());
        industry.add(MachinesModule.SOLAR_ARRAY.get());
        industry.add(MachinesModule.POWER_MONITOR.get());
        for (Block b : industry) {
            var state = b.defaultBlockState();
            h.assertTrue(!state.is(net.neoforged.neoforge.common.Tags.Blocks.CHESTS) && !state.is(net.neoforged.neoforge.common.Tags.Blocks.BARRELS)
                    && !state.is(net.minecraft.tags.BlockTags.SHULKER_BOXES), BuiltInRegistries.BLOCK.getKey(b) + " must not look like cargo storage");
        }
        h.setBlock(new BlockPos(1, 1, 1), Blocks.CHEST);
        var chest = h.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, h.absolutePos(new BlockPos(1, 1, 1)), null);
        h.assertTrue(chest != null && net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(chest,
                new ItemStack(MachinesModule.RTG_FUEL_PELLET.get(), 4), false).isEmpty(), "a chest takes the cargo");
        h.succeed();
    }

    /** The sintering furnace turns Martian (and lunar) regolith into sintered blocks that seal a base. */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "industry_automation")
    public static void sinteringFurnaceMakesAirtightBlocksFromAnyRegolith(GameTestHelper h) {
        MachineBlockEntity furnace = machine(h, MachinesModule.SINTERING_FURNACE, new BlockPos(2, 1, 2), Direction.NORTH);
        furnace.items().setStackInSlot(0, new ItemStack(BuiltInRegistries.ITEM.get(Spacebreaker.id("martian_regolith")), 2));
        var sintered = com.pizzaparker07.spacebreaker.content.moon.MoonModule.SINTERED_REGOLITH.get();
        h.setBlock(new BlockPos(0, 1, 0), sintered);
        h.setBlock(new BlockPos(0, 2, 0), com.pizzaparker07.spacebreaker.content.moon.MoonModule.SINTERED_REGOLITH_BRICKS.base().get());
        h.assertTrue(com.pizzaparker07.spacebreaker.content.suit.block.SealedRoom.airtight(h.getLevel(), h.absolutePos(new BlockPos(0, 1, 0)),
                h.getBlockState(new BlockPos(0, 1, 0))), "sintered regolith seals a room");
        h.assertTrue(com.pizzaparker07.spacebreaker.content.suit.block.SealedRoom.airtight(h.getLevel(), h.absolutePos(new BlockPos(0, 2, 0)),
                h.getBlockState(new BlockPos(0, 2, 0))), "sintered regolith bricks seal a room");
        h.succeedWhen(() -> {
            furnace.energy().generate(1_000);
            h.assertTrue(furnace.items().getStackInSlot(1).is(sintered.asItem()) && furnace.items().getStackInSlot(1).getCount() == 2,
                    "sintered blocks out: " + furnace.items().getStackInSlot(1));
        });
    }

    private IndustryAutomationTests() {
    }
}
