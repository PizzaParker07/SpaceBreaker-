package com.pizzaparker07.spacebreaker.content.machines.base;

import com.pizzaparker07.spacebreaker.content.machines.recipe.MachineInput;
import com.pizzaparker07.spacebreaker.content.machines.recipe.ProcessingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A machine that runs {@link ProcessingRecipe}s: picks the recipe matching its input slots / tool slot /
 * input tank, draws FE every tick while working and delivers items to output slots and fluids to output tanks.
 */
public class ProcessingMachineBlockEntity extends MachineBlockEntity implements software.bernie.geckolib.animatable.GeoBlockEntity {
    protected final MachineSpec spec;
    @Nullable protected ProcessingRecipe current;

    public ProcessingMachineBlockEntity(MachineSpec spec, BlockPos pos, BlockState state) {
        super(spec.type().get(), pos, state, spec.layout(), spec.energyCapacity(), spec.maxReceive(), 0, spec.tanks());
        this.spec = spec;
    }

    // ------------------------------------------------------------------ flagship look (GeckoLib model, live screen)

    /** This machine's id; its GeckoLib model, if it has one, is geo/block/&lt;id&gt;.geo.json. */
    public String modelName() {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()).getPath();
    }

    /** Drawn as a GeckoLib model with a live screen (listed in MachinesModule.ANIMATED_MODELS). */
    public boolean flagship() {
        return com.pizzaparker07.spacebreaker.content.machines.MachinesModule.ANIMATED_MODELS.contains(modelName());
    }

    @Override
    protected boolean liveScreen() {
        return flagship();
    }

    public boolean running() {
        return getBlockState().hasProperty(MachineBlock.LIT) && getBlockState().getValue(MachineBlock.LIT);
    }

    private software.bernie.geckolib.animation.RawAnimation anim(String name) {
        return software.bernie.geckolib.animation.RawAnimation.begin().thenLoop("animation." + modelName() + "." + name);
    }

    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache geoCache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    /**
     * Three controllers, used only when the machine is drawn as a GeckoLib model: the machine (its working
     * animation or idle, blended over 8 ticks so moving parts run down), the light rail by state (chase while
     * running, amber blink without power, red blink with a full output) and the beacon. Every flagship model has
     * these animations (tools/models/sbgeo: parts.flagship_animations).
     */
    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
        var working = anim("working");
        var idle = anim("idle");
        var lightsWorking = anim("lights_working");
        var lightsNoPower = anim("lights_no_power");
        var lightsFault = anim("lights_fault");
        var lightsOff = anim("lights_off");
        var beacon = anim("beacon");
        controllers.add(new software.bernie.geckolib.animation.AnimationController<>(this, "machine", 8,
                s -> s.setAndContinue(running() ? working : idle)));
        controllers.add(new software.bernie.geckolib.animation.AnimationController<>(this, "lights", 0, s -> s.setAndContinue(switch (status) {
            case 1 -> lightsNoPower;
            case 2 -> lightsFault;
            default -> running() ? lightsWorking : lightsOff;
        })));
        controllers.add(new software.bernie.geckolib.animation.AnimationController<>(this, "beacon", 0, s -> s.setAndContinue(beacon)));
    }

    @Override
    public software.bernie.geckolib.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    /** Client only: the charge graph on the live screen, one sample per half second, newest last (0..1). */
    public final float[] chargeHistory = new float[40];
    /** Client only: game time of the last graph sample, -1 before the first. */
    public long chargeSampledAt = -1;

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

    public @Nullable ProcessingRecipe currentRecipe() {
        return current;
    }

    protected MachineInput input() {
        List<ItemStack> in = new ArrayList<>();
        for (int s : slots(MachineLayout.Role.INPUT)) {
            in.add(items.getStackInSlot(s));
        }
        int toolSlot = slotIndex(MachineLayout.Role.TOOL, 0);
        ItemStack tool = toolSlot >= 0 ? items.getStackInSlot(toolSlot) : ItemStack.EMPTY;
        FluidStack fluid = FluidStack.EMPTY;
        FluidStack fluid2 = FluidStack.EMPTY;
        int n = 0;
        for (MachineTank t : tanks) {
            if (t.input) {
                if (n++ == 0) {
                    fluid = t.getFluid();
                } else {
                    fluid2 = t.getFluid();
                    break;
                }
            }
        }
        return new MachineInput(in, tool, fluid, fluid2);
    }

    protected @Nullable ProcessingRecipe findRecipe(Level level, MachineInput input) {
        if (input.isEmpty()) {
            return null;
        }
        // highest priority wins; ties keep a stable order by recipe id
        return level.getRecipeManager().getRecipesFor(spec.recipe().get().type().get(), input, level).stream()
                .sorted(java.util.Comparator.<RecipeHolder<ProcessingRecipe>>comparingInt(h -> -h.value().priority)
                        .thenComparing(h -> h.id().toString()))
                .map(RecipeHolder::value).findFirst().orElse(null);
    }

    /** Extra condition checked every tick (e.g. a multiblock being complete). Return a status code or 0. */
    protected int extraCheck(Level level, BlockPos pos) {
        return 0;
    }

    @Override
    protected boolean tickServer(Level level, BlockPos pos, BlockState state) {
        if (consumeContentsChanged()) {
            ProcessingRecipe found = findRecipe(level, input());
            if (found != current) {
                current = found;
                progress = 0;
            }
        }
        if (!tanks.isEmpty() && level.getGameTime() % 2 == 0) {
            pushFluids(level, pos, 200);
        }
        if (current == null) {
            progress = 0;
            maxProgress = 0;
            status = 0;
            return false;
        }
        ProcessingRecipe r = current;
        maxProgress = r.time;
        int extra = extraCheck(level, pos);
        if (extra != 0) {
            status = extra;
            return false;
        }
        if (!canOutput(r)) {
            status = 2;
            return false;
        }
        if (!energy.consume(r.energy)) {
            status = 1;
            return false;
        }
        status = 0;
        if (++progress >= r.time) {
            craft(level, r);
            progress = 0;
            markContentsChanged();
        }
        return true;
    }

    protected boolean canOutput(ProcessingRecipe r) {
        List<Integer> outs = slots(MachineLayout.Role.OUTPUT);
        for (int k = 0; k < r.results.size(); k++) {
            if (k >= outs.size()) {
                return false;
            }
            ItemStack rest = items.insertItem(outs.get(k), r.results.get(k).copy(), true);
            if (!rest.isEmpty()) {
                return false;
            }
        }
        int t = 0;
        for (FluidStack f : r.fluidResults) {
            MachineTank tank = outputTank(t++);
            if (tank == null || tank.fillInternal(f.copy(), IFluidHandler.FluidAction.SIMULATE) < f.getAmount()) {
                return false;
            }
        }
        return true;
    }

    protected @Nullable MachineTank outputTank(int n) {
        int k = 0;
        for (MachineTank tank : tanks) {
            if (!tank.input && k++ == n) {
                return tank;
            }
        }
        return null;
    }

    protected void craft(Level level, ProcessingRecipe r) {
        MachineInput in = input();
        int[] assignment = r.assign(in.items());
        List<Integer> inSlots = slots(MachineLayout.Role.INPUT);
        if (assignment != null) {
            for (int i = 0; i < assignment.length; i++) {
                items.extractItem(inSlots.get(assignment[i]), r.ingredients.get(i).count(), false);
            }
        }
        for (var ing : new java.util.ArrayList<>(java.util.List.of(r.fluidInput, r.fluidInput2))) {
            ing.ifPresent(f -> {
                for (MachineTank t : tanks) {
                    if (t.input && f.test(t.getFluid())) {
                        t.drain(f.amount(), IFluidHandler.FluidAction.EXECUTE);
                        break;
                    }
                }
            });
        }
        List<Integer> outs = slots(MachineLayout.Role.OUTPUT);
        for (int k = 0; k < r.results.size(); k++) {
            items.insertItem(outs.get(k), r.results.get(k).copy(), false);
        }
        if (r.bonus.isPresent() && level.random.nextFloat() < r.bonusChance) {
            ItemStack bonus = r.bonus.get().copy();
            for (int s : outs) {
                bonus = items.insertItem(s, bonus, false);
                if (bonus.isEmpty()) {
                    break;
                }
            }
        }
        int t = 0;
        for (FluidStack f : r.fluidResults) {
            MachineTank tank = outputTank(t++);
            if (tank != null) {
                tank.fillInternal(f.copy(), IFluidHandler.FluidAction.EXECUTE);
            }
        }
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return true;
    }

    /** Inserts into any output slot (used by subclasses). */
    protected ItemStack insertOutput(ItemStack stack, boolean simulate) {
        for (int s : slots(MachineLayout.Role.OUTPUT)) {
            stack = items.insertItem(s, stack, simulate);
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
        }
        return stack;
    }

}
