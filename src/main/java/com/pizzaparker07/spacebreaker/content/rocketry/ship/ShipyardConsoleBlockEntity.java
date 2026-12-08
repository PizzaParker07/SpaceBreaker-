package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.content.rocketry.RocketryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The shipyard console: keeps the spacecraft design worked out on it (synced to clients for the screen). */
public class ShipyardConsoleBlockEntity extends BlockEntity {
    private ShipDesign design = ShipDesign.EMPTY;
    /** The garage's design (modules and paint); empty until the garage first saves one. */
    private CraftDesign craft = CraftDesign.EMPTY;

    public ShipyardConsoleBlockEntity(BlockPos pos, BlockState state) {
        super(RocketryModule.SHIPYARD_CONSOLE_BE.get(), pos, state);
    }

    public ShipDesign design() {
        return design;
    }

    public void setDesign(ShipDesign design) {
        this.design = design;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public CraftDesign craft() {
        return craft;
    }

    /**
     * The design the garage opens with: the garage's own, or on a console saved before the garage (only an older
     * section design on it) that design converted to modules, or nothing.
     */
    public CraftDesign garageDesign() {
        if (!craft.parts().isEmpty()) {
            return craft;
        }
        return design.stack().isEmpty() ? CraftDesign.EMPTY : CraftDesign.from(design);
    }

    public void setCraft(CraftDesign craft) {
        this.craft = craft;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        design = tag.contains("design") ? ShipDesign.CODEC.parse(NbtOps.INSTANCE, tag.get("design")).result().orElse(ShipDesign.EMPTY) : ShipDesign.EMPTY;
        craft = tag.contains("craft") ? CraftDesign.CODEC.parse(NbtOps.INSTANCE, tag.get("craft")).result().orElse(CraftDesign.EMPTY) : CraftDesign.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ShipDesign.CODEC.encodeStart(NbtOps.INSTANCE, design).result().ifPresent(t -> tag.put("design", t));
        if (!craft.parts().isEmpty()) {
            CraftDesign.CODEC.encodeStart(NbtOps.INSTANCE, craft).result().ifPresent(t -> tag.put("craft", t));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
