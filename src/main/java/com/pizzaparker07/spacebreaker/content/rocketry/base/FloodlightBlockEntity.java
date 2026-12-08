package com.pizzaparker07.spacebreaker.content.rocketry.base;

import com.pizzaparker07.spacebreaker.content.rocketry.RocketryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds no data: it only gives the client a place to draw the floodlight's beam in hazy, dark air. */
public class FloodlightBlockEntity extends BlockEntity {
    public FloodlightBlockEntity(BlockPos pos, BlockState state) {
        super(RocketryModule.FLOODLIGHT_BE.get(), pos, state);
    }
}
