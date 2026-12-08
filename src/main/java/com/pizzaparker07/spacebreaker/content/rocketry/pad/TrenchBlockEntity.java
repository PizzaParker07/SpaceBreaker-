package com.pizzaparker07.spacebreaker.content.rocketry.pad;

import com.pizzaparker07.spacebreaker.content.rocketry.RocketryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds no data: a place for the client to draw the launch mount and markings of a pad. */
public class TrenchBlockEntity extends BlockEntity {
    public TrenchBlockEntity(BlockPos pos, BlockState state) {
        super(RocketryModule.TRENCH_BE.get(), pos, state);
    }
}
