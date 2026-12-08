package com.pizzaparker07.spacebreaker.client.machines;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.machines.base.ProcessingMachineBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/**
 * A flagship machine's GeckoLib model (geo/block/<id>.geo.json, animations and atlas built by
 * tools/models/modules/geo_<id>.py). Animations move the parts; this sets what depends on live values: water in the
 * cells follows the input tank, the bubbles, the falling grit and the cyan lenses show while it runs, the feed
 * while the input slot holds something, and only the light set for the current state is visible (chase while
 * running, amber without power, red with a full outlet). Bones a model does not have are skipped.
 */
public class FlagshipGeoModel extends DefaultedBlockGeoModel<ProcessingMachineBlockEntity> {
    private final String[] waterBones;
    private final int lenses;

    /** The single electrolyzer: two cells, six lenses. */
    public FlagshipGeoModel() {
        this("electrolyzer", new String[]{"water_h2", "water_o2"}, 6);
    }

    /** Another model of the same family (bones as in tools/models/modules/geo_*.py). */
    public FlagshipGeoModel(String name, String[] waterBones, int lenses) {
        super(Spacebreaker.id(name));
        this.waterBones = waterBones;
        this.lenses = lenses;
    }

    /** Translucent: the cells' water and the bubbles are see-through, the glass windows clear. */
    @Override
    public RenderType getRenderType(ProcessingMachineBlockEntity animatable, ResourceLocation texture) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void setCustomAnimations(ProcessingMachineBlockEntity be, long instanceId, AnimationState<ProcessingMachineBlockEntity> state) {
        super.setCustomAnimations(be, instanceId, state);
        float level = be.tankCount() > 0 ? be.tank(0).fraction() : 0F;
        boolean running = be.running();
        int status = be.status();
        for (String cell : waterBones) {
            getBone(cell).ifPresent(b -> {
                b.setHidden(level < 0.02F);
                b.setScaleY(Math.max(0.02F, level));
            });
        }
        getBone("bubbles").ifPresent(b -> b.setHidden(!running || level < 0.08F));
        // item machines: the feed shows while the input slot holds something, the output grit while it runs
        getBone("feed").ifPresent(b -> b.setHidden(be.items().getSlots() == 0 || be.items().getStackInSlot(0).isEmpty()));
        getBone("dust").ifPresent(b -> b.setHidden(!running));
        getBone("arc").ifPresent(b -> b.setHidden(!running));
        getBone("lights_on").ifPresent(b -> b.setHidden(!running));
        for (int k = 0; k < lenses; k++) {
            int lens = k;
            getBone("chase_" + lens).ifPresent(b -> b.setHidden(!(running && status == 0)));
            getBone("warn_" + lens).ifPresent(b -> b.setHidden(status != 1));
            getBone("fault_" + lens).ifPresent(b -> b.setHidden(status != 2));
        }
        getBone("beacon").ifPresent(b -> b.setHidden(be.energy().getEnergyStored() <= 0));
    }
}
