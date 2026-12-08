package com.pizzaparker07.spacebreaker.client.machines;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.machines.machine.ElectrolyzerBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/**
 * The electrolyzer's GeckoLib model (geo/block/electrolyzer.geo.json, animations and atlas built by
 * tools/models/modules/geo_electrolyzer.py). Animations move the parts; this sets what depends on live values:
 * the water in both cells follows the input tank, the bubbles and the cyan lenses show while it runs, and only the
 * light set for the current state is visible (chase while running, amber without power, red with a full outlet).
 */
public class ElectrolyzerGeoModel extends DefaultedBlockGeoModel<ElectrolyzerBlockEntity> {
    public ElectrolyzerGeoModel() {
        super(Spacebreaker.id("electrolyzer"));
    }

    /** Translucent: the cells' water and the bubbles are see-through, the glass windows clear. */
    @Override
    public RenderType getRenderType(ElectrolyzerBlockEntity animatable, ResourceLocation texture) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void setCustomAnimations(ElectrolyzerBlockEntity be, long instanceId, AnimationState<ElectrolyzerBlockEntity> state) {
        super.setCustomAnimations(be, instanceId, state);
        float level = be.tank(0).fraction();
        boolean running = be.running();
        int status = be.status();
        for (String cell : new String[]{"water_h2", "water_o2"}) {
            getBone(cell).ifPresent(b -> {
                b.setHidden(level < 0.02F);
                b.setScaleY(Math.max(0.02F, level));
            });
        }
        getBone("bubbles").ifPresent(b -> b.setHidden(!running || level < 0.08F));
        getBone("lights_on").ifPresent(b -> b.setHidden(!running));
        for (int k = 0; k < 6; k++) {
            int lens = k;
            getBone("chase_" + lens).ifPresent(b -> b.setHidden(!(running && status == 0)));
            getBone("warn_" + lens).ifPresent(b -> b.setHidden(status != 1));
            getBone("fault_" + lens).ifPresent(b -> b.setHidden(status != 2));
        }
        getBone("beacon").ifPresent(b -> b.setHidden(be.energy().getEnergyStored() <= 0));
    }
}
