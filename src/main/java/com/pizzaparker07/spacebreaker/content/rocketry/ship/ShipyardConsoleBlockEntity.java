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
    /** The docked craft's tanks, 0..1 (-1: no craft docked), and whether the depot has run dry for it; shown in the garage. */
    private float berthFill = -1;
    private boolean depotEmpty;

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

    public float berthFill() {
        return berthFill;
    }

    public boolean depotEmpty() {
        return depotEmpty;
    }

    /** The berth's state from the fuel depot; clients hear of it when it changes by a percent or more. */
    public void setBerthStatus(float fill, boolean empty) {
        if (Math.abs(fill - berthFill) < 0.01F && empty == depotEmpty) {
            return;
        }
        berthFill = fill;
        depotEmpty = empty;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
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
        berthFill = tag.contains("berth_fill") ? tag.getFloat("berth_fill") : -1;
        depotEmpty = tag.getBoolean("depot_empty");
        craft = tag.contains("craft") ? CraftDesign.CODEC.parse(NbtOps.INSTANCE, tag.get("craft")).result().orElse(CraftDesign.EMPTY) : CraftDesign.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ShipDesign.CODEC.encodeStart(NbtOps.INSTANCE, design).result().ifPresent(t -> tag.put("design", t));
        tag.putFloat("berth_fill", berthFill);
        tag.putBoolean("depot_empty", depotEmpty);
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
