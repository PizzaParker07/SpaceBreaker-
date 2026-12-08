package com.pizzaparker07.spacebreaker.content.rocketry.pad;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The flame trench grate. Each one carries an (empty) block entity so the client can draw the pad's fittings on the
 * centre of a complete trench: the launch mount the rocket stands in and the painted markings (see
 * client.rocketry.PadFittingsRenderer). Nothing is stored.
 */
public class TrenchBlock extends PadBlock implements EntityBlock {
    public TrenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TrenchBlockEntity(pos, state);
    }
}
