package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * SCP-009'dan ölen oyuncunun donmuş heykeli: oyuncunun şeklinde, bir kolu ileri uzanmış,
 * donmaktan kaçmaya çalışırken kalakalmış. Dokunan enfekte olur; vurulursa parçalanıp buhar bırakır.
 * Kırmızı buz mağarasındakiler ölü köylü ve hayvan şeklindedir ({@link Kind}); bulundukları odanın buzu kaba
 * alınınca onlar da normal buza döner ve zararsızlaşır.
 */
public class FrozenStatueEntity extends Entity {
    /** Heykelin şekli ve boyutları. */
    public enum Kind {
        PLAYER(0.6F, 1.8F), VILLAGER(0.6F, 1.9F), COW(0.9F, 1.4F), SHEEP(0.9F, 1.3F), PIG(0.9F, 0.9F), WOLF(0.6F, 0.85F), CHICKEN(0.4F, 0.7F);

        public static final Kind[] ANIMALS = {COW, SHEEP, SHEEP, PIG, WOLF, CHICKEN};
        final EntityDimensions size;

        Kind(float width, float height) {
            this.size = EntityDimensions.fixed(width, height);
        }

        static Kind byName(String name) {
            for (Kind k : values()) if (k.name().equals(name)) return k;
            return PLAYER;
        }
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(FrozenStatueEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DRAINED = SynchedEntityData.defineId(FrozenStatueEntity.class, EntityDataSerializers.BOOLEAN);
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

    public static FrozenStatueEntity of(Level level, Kind kind, double x, double y, double z, float yaw) {
        FrozenStatueEntity statue = new FrozenStatueEntity(ModRegistry.FROZEN_STATUE.get(), level);
        statue.entityData.set(KIND, kind.ordinal());
        statue.refreshDimensions();
        statue.moveTo(x, y, z, yaw, 0.0F);
        return statue;
    }

    public Kind getKind() {
        return Kind.values()[Math.floorMod(entityData.get(KIND), Kind.values().length)];
    }

    /** SCP-009'u alınmış: yalnızca buz. */
    public boolean isDrained() {
        return entityData.get(DRAINED);
    }

    public void setDrained(boolean drained) {
        entityData.set(DRAINED, drained);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return getKind().size;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) refreshDimensions();
    }

    /** Heykelin şeklini (skin) aldığı oyuncu. */
    public Optional<UUID> getOwner() {
        return entityData.get(OWNER);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(OWNER, Optional.empty());
        entityData.define(KIND, 0);
        entityData.define(DRAINED, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        entityData.set(KIND, Kind.byName(tag.getString("Kind")).ordinal());
        setDrained(tag.getBoolean("Drained"));
        refreshDimensions();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        getOwner().ifPresent(id -> tag.putUUID("Owner", id));
        tag.putString("Kind", getKind().name());
        tag.putBoolean("Drained", isDrained());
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

        if (!level().isClientSide && !isDrained() && tickCount % 10 == 0) {
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.1))) {
                Scp009.touch(e);
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source)) return false;
        if (level() instanceof ServerLevel server && !isRemoved()) {
            if (isDrained()) {
                server.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.0F, 0.7F);
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                        getX(), getY(0.5), getZ(), 40, 0.3, getBbHeight() * 0.3, 0.3, 0.05);
            } else {
                Scp009.releaseVapor(server, blockPosition(), 3.0F, 30 * 20);
            }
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
