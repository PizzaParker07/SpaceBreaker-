package com.pizzaparker07.spacebreaker.content.rocketry.pad;

import com.pizzaparker07.spacebreaker.content.rocketry.RocketryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * One block of a service tower. Holds no data: it works out, on the client, whether it draws a segment of the tower's
 * GeckoLib model (client/rocketry/TowerGeoRenderer) and which one. A tower is drawn from the corner block of each
 * column group (a 2 x 2 tower from its north-west column, a single column on its own), every second block up: the
 * base at the foot, middles, the top with the mast and its blinking lamps.
 */
public class ServiceTowerBlockEntity extends BlockEntity implements GeoBlockEntity {
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private long checked = -1000;
    @Nullable
    private String segment;

    public ServiceTowerBlockEntity(BlockPos pos, BlockState state) {
        super(RocketryModule.SERVICE_TOWER_BE.get(), pos, state);
    }

    /** The model this block draws ("base", "middle", "middle_1" or "top", with "_narrow" for a single column), or null. */
    @Nullable
    public String segment() {
        Level level = getLevel();
        if (level == null) {
            return null;
        }
        long now = level.getGameTime();
        if (now - checked >= 20 || now < checked) {   // (checked starts low enough for the first call)
            checked = now;
            segment = work(level, getBlockPos());
        }
        return segment;
    }

    private static boolean tower(Level level, BlockPos p) {
        return level.getBlockState(p).is(RocketryModule.SERVICE_TOWER.get());
    }

    @Nullable
    private static String work(Level level, BlockPos p) {
        // only the north-west corner column of a group draws
        if (tower(level, p.west()) || tower(level, p.north())) {
            return null;
        }
        boolean wide = tower(level, p.east()) && tower(level, p.south()) && tower(level, p.south().east());
        int bottom = 0, top = 0;
        while (bottom < 64 && tower(level, p.below(bottom + 1))) {
            bottom++;
        }
        while (top < 64 && tower(level, p.above(top + 1))) {
            top++;
        }
        int i = bottom, h = bottom + top + 1;
        String kind = null;
        if (h == 1) {
            kind = i == 0 ? "middle_1" : null;
        } else if (h == 2 || h == 3) {
            kind = i == 0 ? "base" : (h == 3 && i == 2 ? "middle_1" : null);
        } else if (i == 0) {
            kind = "base";
        } else if (i == h - 2) {
            kind = "top";
        } else if (i >= 2 && i < h - 2 && i % 2 == 0) {
            kind = i + 1 < h - 2 ? "middle" : "middle_1";
        }
        return kind == null ? null : kind + (wide ? "" : "_narrow");
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation beacon = RawAnimation.begin().thenLoop("beacon");
        controllers.add(new AnimationController<>(this, "lamps", 0, s -> {
            String seg = segment();
            return seg != null && seg.startsWith("top") ? s.setAndContinue(beacon) : software.bernie.geckolib.animation.PlayState.STOP;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
