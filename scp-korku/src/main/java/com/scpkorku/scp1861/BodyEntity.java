package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * Su dünyasındaki bedenlerden biri: gözü ve ağzı yoktur, ayakları yere değmeden suda asılı durur. Zarar vermez,
 * peşinden gelmez; yalnızca kimse bakmıyorken yüzünü yaşayana çevirir.
 */
public class BodyEntity extends Entity {
    public enum Kind {SAILOR, VILLAGER, SELF}

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(BodyEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> LYING = SynchedEntityData.defineId(BodyEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SINKING = SynchedEntityData.defineId(BodyEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(BodyEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private int quiet;

    public BodyEntity(EntityType<? extends BodyEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    static BodyEntity spawn(ServerLevel level, Vec3 at, Kind kind, float yaw, @Nullable Player owner) {
        BodyEntity body = new BodyEntity(ModRegistry.BODY.get(), level);
        body.moveTo(at.x, at.y, at.z, yaw, 0.0F);
        body.entityData.set(KIND, (byte) kind.ordinal());
        if (kind == Kind.SELF && owner != null) body.entityData.set(OWNER, Optional.of(owner.getUUID()));
        level.addFreshEntity(body);
        return body;
    }

    void lieDown() {
        entityData.set(LYING, true);
    }

    /** Yukarıdan ağır ağır dibe iner. */
    void sink() {
        entityData.set(SINKING, true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, (byte) 0);
        entityData.define(LYING, false);
        entityData.define(SINKING, false);
        entityData.define(OWNER, Optional.empty());
    }

    public Kind getKind() {
        return Kind.values()[Mth.clamp(entityData.get(KIND), 0, 2)];
    }

    public boolean isLying() {
        return entityData.get(LYING);
    }

    public Optional<UUID> getOwner() {
        return entityData.get(OWNER);
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 v = getDeltaMovement();
        if (entityData.get(SINKING)) v = new Vec3(v.x, -0.07, v.z);
        if (v.lengthSqr() > 1.0E-5) {
            move(MoverType.SELF, v);
            setDeltaMovement(v.scale(0.9));
        }
        if (!(level() instanceof ServerLevel level)) return;
        if (entityData.get(SINKING) && verticalCollisionBelow) entityData.set(SINKING, false);
        Player near = level.getNearestPlayer(this, 64.0);
        if (near == null) {
            if (tickCount > 100) discard();
            return;
        }
        if (quiet > 0) quiet--;
        if (quiet == 0 && near.distanceToSqr(this) < 2.6 * 2.6) {
            quiet = 260;
            level.playSound(null, getX(), getY() + 1.6, getZ(), ModRegistry.SCP1861_WHISPER.get(), SoundSource.HOSTILE, 0.7F, 0.85F + random.nextFloat() * 0.2F);
        }
        if (!isLying() && near.distanceToSqr(this) < 34 * 34 && unseen(level)) {
            float want = (float) (Mth.atan2(near.getZ() - getZ(), near.getX() - getX()) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(Mth.approachDegrees(getYRot(), want, 14.0F));
        }
    }

    private boolean unseen(ServerLevel level) {
        for (Player p : level.players()) {
            Vec3 to = position().add(0.0, 1.0, 0.0).subtract(p.getEyePosition());
            double dist = to.length();
            if (dist < 34.0 && p.getLookAngle().dot(to.scale(1.0 / dist)) > 0.35) return false;
        }
        return true;
    }

    /** Vurulunca suda ağırca itilir. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player p && level() instanceof ServerLevel level) {
            if (!isLying()) {
                setDeltaMovement(position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.14));
                hasImpulse = true;
                hurtMarked = true;
            }
            level.sendParticles(ParticleTypes.BUBBLE, getX(), getY() + 1.1, getZ(), 14, 0.25, 0.4, 0.25, 0.02);
            playSound(ModRegistry.SCP1861_GRAB.get(), 0.5F, 0.6F);
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
