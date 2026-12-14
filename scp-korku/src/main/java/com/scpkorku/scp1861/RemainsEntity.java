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
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * Giysiden geriye kalanlar: iki göz, birkaç diş ve bomboş giysi. Gözler yuvarlanır, durunca yakındaki oyuncuya döner.
 * Alınmaz, işe yaramaz; bir süre sonra kaybolur.
 */
public class RemainsEntity extends Entity {
    public enum Kind {EYE, TOOTH, SUIT}

    /** Oyuncudan kalanlar, eşyaları kadar durur. */
    static final int PLAYER_LIFE = 6000;
    static final int DIVER_LIFE = 90 * 20;

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(RemainsEntity.class, EntityDataSerializers.BYTE);
    /** Başlığı açılmış giysi. */
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(RemainsEntity.class, EntityDataSerializers.BOOLEAN);
    /** Yalnızca oyuncunun önüne düşen gözde: sahibi son anlarını buradan görür. */
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(RemainsEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private int age, life = PLAYER_LIFE, landed;

    // İstemci: yuvarlanma ve bakış (derece)
    public float roll, rollO, gazeYaw, gazeYawO, gazePitch, gazePitchO;
    /** 0 yuvarlanıyor, 1 durdu ve bakıyor. */
    public float settled, settledO;

    public RemainsEntity(EntityType<? extends RemainsEntity> type, Level level) {
        super(type, level);
    }

    private static RemainsEntity create(ServerLevel level, Kind kind, Vec3 at, Vec3 speed, float yaw, int life) {
        RemainsEntity e = new RemainsEntity(ModRegistry.REMAINS.get(), level);
        e.entityData.set(KIND, (byte) kind.ordinal());
        e.refreshDimensions();
        e.moveTo(at.x, at.y, at.z, yaw, 0.0F);
        e.setDeltaMovement(speed);
        e.life = life;
        return e;
    }

    /**
     * Başlıktan iki göz ve dişler dökülür.
     *
     * @param dir   yüzünün baktığı yön (yatay)
     * @param owner dökülen bir oyuncuysa o; değilse null
     */
    static void spill(ServerLevel level, Vec3 head, Vec3 dir, @Nullable UUID owner, int teeth, int life) {
        RandomSource r = level.random;
        for (int i = 0; i < 2; i++) {
            Vec3 way = dir.yRot(i == 0 ? (r.nextFloat() - 0.5F) * 0.3F : (r.nextBoolean() ? 1 : -1) * (0.5F + r.nextFloat() * 0.4F));
            RemainsEntity eye = create(level, Kind.EYE, head.add(way.scale(0.15)), way.scale(i == 0 ? 0.13 : 0.08).add(0.0, 0.10, 0.0), r.nextFloat() * 360.0F, life);
            if (i == 0 && owner != null) eye.entityData.set(OWNER, Optional.of(owner));
            level.addFreshEntity(eye);
        }
        for (int i = 0; i < teeth; i++) {
            Vec3 way = dir.yRot((r.nextFloat() - 0.5F) * 2.2F).scale(0.04 + r.nextDouble() * 0.10);
            level.addFreshEntity(create(level, Kind.TOOTH, head.add(way), way.add(0.0, 0.04 + r.nextDouble() * 0.10, 0.0), r.nextFloat() * 360.0F, life));
        }
    }

    static void leaveSuit(ServerLevel level, Vec3 at, float yaw, boolean open) {
        RemainsEntity suit = create(level, Kind.SUIT, at, Vec3.ZERO, yaw, PLAYER_LIFE);
        suit.entityData.set(OPEN, open);
        level.addFreshEntity(suit);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, (byte) 0);
        entityData.define(OPEN, false);
        entityData.define(OWNER, Optional.empty());
    }

    public Kind getKind() {
        return Kind.values()[Mth.clamp(entityData.get(KIND), 0, 2)];
    }

    public boolean isOpen() {
        return entityData.get(OPEN);
    }

    public boolean isEyeOf(Player p) {
        return getKind() == Kind.EYE && entityData.get(OWNER).filter(p.getUUID()::equals).isPresent();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return switch (getKind()) {
            case EYE -> EntityDimensions.scalable(0.16F, 0.16F);
            case TOOTH -> EntityDimensions.scalable(0.10F, 0.08F);
            case SUIT -> EntityDimensions.scalable(0.9F, 0.35F);
        };
    }

    @Override
    protected float getEyeHeight(Pose pose, EntityDimensions size) {
        return size.height * 0.75F;
    }

    // ------------------------------------------------------------------ düşme, sekme, yuvarlanma

    @Override
    public void tick() {
        super.tick();
        Kind kind = getKind();
        Vec3 v = getDeltaMovement();
        boolean moving = v.horizontalDistanceSqr() > 1.0E-5;
        if (!onGround() || moving || (tickCount + getId()) % 4 == 0) {
            boolean water = isInWater();
            v = water ? v.multiply(0.86, 0.80, 0.86).add(0.0, -0.008, 0.0) : v.add(0.0, -0.04, 0.0);
            Vec3 before = v;
            setDeltaMovement(v);
            move(MoverType.SELF, v);
            v = getDeltaMovement();
            if (horizontalCollision) v = new Vec3(v.x == 0.0 ? -before.x * 0.3 : v.x, v.y, v.z == 0.0 ? -before.z * 0.3 : v.z);
            if (onGround()) {
                double bounce = before.y < -0.09 && !water && kind != Kind.SUIT ? -before.y * (kind == Kind.TOOTH ? 0.42 : 0.30) : 0.0;
                if (bounce > 0.0 && !level().isClientSide && landed++ < 3) land(kind);
                double k = kind == Kind.SUIT ? 0.0 : kind == Kind.EYE ? 0.86 : 0.62;
                v = new Vec3(v.x * k, bounce, v.z * k);
            }
            setDeltaMovement(v.horizontalDistanceSqr() < 1.0E-5 ? new Vec3(0.0, v.y, 0.0) : v);
        }
        if (level().isClientSide) {
            if (kind != Kind.SUIT) clientTick();
        } else if (++age >= life) {
            discard();
        }
    }

    private void land(Kind kind) {
        playSound((kind == Kind.TOOTH ? ModRegistry.SCP1861_TOOTH : ModRegistry.SCP1861_EYE).get(), kind == Kind.TOOTH ? 0.5F : 0.8F, 0.9F + random.nextFloat() * 0.25F);
    }

    private void clientTick() {
        rollO = roll;
        gazeYawO = gazeYaw;
        gazePitchO = gazePitch;
        settledO = settled;
        double speed = getDeltaMovement().horizontalDistance();
        roll += (float) (speed / 0.08) * Mth.RAD_TO_DEG + (onGround() ? 0.0F : 14.0F);
        boolean still = onGround() && speed < 0.004;
        settled = Mth.approach(settled, still ? 1.0F : 0.0F, 0.05F);
        Player near = still ? level().getNearestPlayer(this, 24.0) : null;
        if (near == null) return;
        Vec3 to = near.getEyePosition().subtract(position());
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F, pitch = (float) (-Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
        // Ağır ağır döner; bakanın fark etmesi için acele etmez.
        gazeYaw = gazeYawO + Mth.clamp(Mth.wrapDegrees(yaw - gazeYawO), -2.5F, 2.5F);
        gazePitch = Mth.approach(gazePitchO, pitch, 2.0F);
    }

    // ------------------------------------------------------------------ dokunma

    @Override
    public boolean isPickable() {
        return getKind() == Kind.SUIT;
    }

    /** Boş giysiye dokunan, içinde kalan son suyu da boşaltır. */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (getKind() != Kind.SUIT) return InteractionResult.PASS;
        burst();
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (getKind() != Kind.SUIT || !(source.getEntity() instanceof Player)) return false;
        burst();
        return true;
    }

    private void burst() {
        if (!(level() instanceof ServerLevel level) || isRemoved()) return;
        level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.2, getZ(), 70, 0.6, 0.1, 0.6, 0.1);
        level.sendParticles(ModRegistry.BLOOD_SPLASH.get(), getX(), getY() + 0.2, getZ(), 30, 0.6, 0.1, 0.6, 0.05);
        playSound(ModRegistry.SCP1861_VANISH.get(), 0.8F, 1.1F);
        discard();
    }

    // ------------------------------------------------------------------ kayıt

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(KIND, tag.getByte("Kind"));
        entityData.set(OPEN, tag.getBoolean("Open"));
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
        age = tag.getInt("Age");
        life = tag.getInt("Life");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putByte("Kind", entityData.get(KIND));
        tag.putBoolean("Open", isOpen());
        entityData.get(OWNER).ifPresent(id -> tag.putUUID("Owner", id));
        tag.putInt("Age", age);
        tag.putInt("Life", life);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
