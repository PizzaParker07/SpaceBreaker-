package com.pizzaparker07.spacebreaker.content.spaceflight;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * One segment of a long hull's collision (like the ender dragon's parts): Minecraft's boxes are square across, so a
 * hull longer than it is wide gets extra boxes along its length. Hits and clicks go to the craft; segments are never
 * saved (the craft rebuilds them) and have no packets of their own (their ids follow the craft's).
 */
public class ShipPart extends PartEntity<ShipEntity> {
    private EntityDimensions size = EntityDimensions.scalable(0F, 0F);

    public ShipPart(ShipEntity parent) {
        super(parent);
        this.noPhysics = true;
    }

    /** Resizes the segment (0 = not in use). */
    void resize(float width, float height) {
        if (size.width() != width || size.height() != height) {
            size = EntityDimensions.scalable(width, height);
            refreshDimensions();
        }
    }

    public boolean active() {
        return size.width() > 0;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size;
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return active() && !getParent().isRemoved();
    }

    @Override
    public boolean canBeCollidedWith() {
        return active();
    }

    @Override
    public ItemStack getPickResult() {
        return getParent().getPickResult();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isInvulnerableTo(source) && getParent().hurt(source, amount);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        return getParent().interact(player, hand);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entity) {
        throw new UnsupportedOperationException();
    }
}
