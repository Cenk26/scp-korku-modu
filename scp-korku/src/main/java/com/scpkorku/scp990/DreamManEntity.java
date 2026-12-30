package com.scpkorku.scp990;

import com.scpkorku.ModRegistry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** SCP-990'ın kendisi; {@link #isShade} ise arkadaki yolda duran, yüzü olmayan karaltısı. Yalnızca rüyada vardır, kaydedilmez. */
public class DreamManEntity extends Entity {
    private static final EntityDataAccessor<Boolean> SITTING = SynchedEntityData.defineId(DreamManEntity.class, EntityDataSerializers.BOOLEAN);
    /** Başını oyuncuya çevirir. */
    private static final EntityDataAccessor<Boolean> GLANCE = SynchedEntityData.defineId(DreamManEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SHADE = SynchedEntityData.defineId(DreamManEntity.class, EntityDataSerializers.BOOLEAN);

    private static final DustParticleOptions SMOKE = new DustParticleOptions(new Vector3f(0.55F, 0.50F, 0.47F), 0.35F);

    /** İstemcide: başın gövdeye göre dönüşü (derece). */
    public float headYaw, headYawO, headPitch, headPitchO;

    public DreamManEntity(EntityType<? extends DreamManEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    static DreamManEntity spawn(ServerLevel level, Vec3 at, float yaw, boolean shade) {
        DreamManEntity e = new DreamManEntity(ModRegistry.SCP990.get(), level);
        e.moveTo(at.x, at.y, at.z, yaw, 0.0F);
        e.entityData.set(SHADE, shade);
        e.entityData.set(SITTING, !shade);
        e.entityData.set(GLANCE, shade);
        level.addFreshEntity(e);
        return e;
    }

    void place(Vec3 at, boolean sitting) {
        moveTo(at.x, at.y, at.z, getYRot(), 0.0F);
        entityData.set(SITTING, sitting);
        entityData.set(GLANCE, false);
    }

    void glance() {
        entityData.set(GLANCE, true);
    }

    public boolean isSitting() {
        return entityData.get(SITTING);
    }

    public boolean isGlancing() {
        return entityData.get(GLANCE);
    }

    public boolean isShade() {
        return entityData.get(SHADE);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(SITTING, true);
        entityData.define(GLANCE, false);
        entityData.define(SHADE, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            // Rüya yarıda kesildiyse geride kalmasın.
            if (tickCount > 100 && level().getNearestPlayer(this, 96.0) == null) discard();
            return;
        }
        headYawO = headYaw;
        headPitchO = headPitch;
        Player near = level().getNearestPlayer(this, 96.0);
        float yaw = 0.0F, pitch = 0.0F;
        if (near != null && isGlancing()) {
            Vec3 to = near.getEyePosition().subtract(getX(), getEyeY(), getZ());
            yaw = Mth.clamp(Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F - getYRot()), -82.0F, 82.0F);
            pitch = Mth.clamp((float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG), -30.0F, 30.0F);
        }
        // Ağır ağır döner; insan gibi değil, kapı gibi.
        headYaw = Mth.approach(headYaw, yaw, 3.2F);
        headPitch = Mth.approach(headPitch, pitch, 1.5F);
        if (!isShade() && !DreamNetwork.Client.swapped && isSitting() && tickCount % 3 == 0) {
            // Elindeki sigaranın dumanı
            level().addParticle(SMOKE, getX() + 0.30, getY() + 1.02, getZ() - 0.60, 0.0, 0.25, 0.0);
        }
    }

    @Override
    protected float getEyeHeight(net.minecraft.world.entity.Pose pose, net.minecraft.world.entity.EntityDimensions size) {
        return 1.6F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96.0 * 96.0;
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
