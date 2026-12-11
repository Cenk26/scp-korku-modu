package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * SCP-009'dan ölen oyuncunun donmuş heykeli: oyuncunun şeklinde, bir kolu ileri uzanmış,
 * donmaktan kaçmaya çalışırken kalakalmış. Dokunan enfekte olur; vurulursa parçalanıp buhar bırakır.
 */
public class FrozenStatueEntity extends Entity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(FrozenStatueEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    public FrozenStatueEntity(EntityType<? extends FrozenStatueEntity> type, Level level) {
        super(type, level);
    }

    public static FrozenStatueEntity of(Level level, Player player) {
        FrozenStatueEntity statue = new FrozenStatueEntity(ModRegistry.FROZEN_STATUE.get(), level);
        statue.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
        statue.entityData.set(OWNER, Optional.of(player.getUUID()));
        return statue;
    }

    /** Heykelin şeklini (skin) aldığı oyuncu. */
    public Optional<UUID> getOwner() {
        return entityData.get(OWNER);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(OWNER, Optional.empty());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        getOwner().ifPresent(id -> tag.putUUID("Owner", id));
    }

    @Override
    public void tick() {
        super.tick();
        // Havada öldüyse yere düşer.
        if (!onGround()) {
            setDeltaMovement(getDeltaMovement().add(0.0, -0.04, 0.0));
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.98));
        } else {
            setDeltaMovement(Vec3.ZERO);
        }

        if (!level().isClientSide && tickCount % 10 == 0) {
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.1))) {
                Scp009.touch(e);
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source)) return false;
        if (level() instanceof ServerLevel server && !isRemoved()) {
            Scp009.releaseVapor(server, blockPosition(), 3.0F, 30 * 20);
            discard();
        }
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
