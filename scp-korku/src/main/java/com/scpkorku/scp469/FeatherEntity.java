package com.scpkorku.scp469;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Optional;

/**
 * Sesin sahibine uçan tüy. Yapraklardan geçer, duvara ve ağaca saplanıp kalır; canlıya saplanırsa onu meleğe çeker.
 * İstemci uçuşu kendi hesaplar (aynı hedef, aynı hız), yalnız saplandığı yeri sunucudan alır.
 */
public class FeatherEntity extends Entity {
    private static final EntityDataAccessor<Integer> PREY = SynchedEntityData.defineId(FeatherEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> AIM = SynchedEntityData.defineId(FeatherEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> STUCK = SynchedEntityData.defineId(FeatherEntity.class, EntityDataSerializers.BOOLEAN);
    private static final double SPEED = 1.55;
    private static final int LIFE = 50, STAY = 400;

    private int angel = -1, stuckFor;
    private Vec3 way = Vec3.ZERO;

    public FeatherEntity(EntityType<? extends FeatherEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    FeatherEntity(ServerLevel level, AngelEntity from, Vec3 at, Vec3 aim, @Nullable LivingEntity prey) {
        this(ModRegistry.WHITE_FEATHER_ENTITY.get(), level);
        angel = from.getId();
        setPos(at);
        entityData.set(PREY, prey == null ? -1 : prey.getId());
        entityData.set(AIM, (prey == null ? aim : aim.subtract(prey.position())).toVector3f());
        face(aim.subtract(at));
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(PREY, -1);
        entityData.define(AIM, new Vector3f());
        entityData.define(STUCK, false);
    }

    public boolean stuck() {
        return entityData.get(STUCK);
    }

    /** Uçtuğu yön. */
    public Vec3 way() {
        return way;
    }

    /** Saplanmış tüyün solması (1 taze, 0 yok). */
    public float fade() {
        return Mth.clamp((STAY - stuckFor) / 40.0F, 0.0F, 1.0F);
    }

    private void face(Vec3 v) {
        if (v.lengthSqr() > 1.0E-6) way = v.normalize();
        setYRot((float) (Mth.atan2(way.x, way.z) * Mth.RAD_TO_DEG));
        setXRot((float) (Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    @Override
    public void tick() {
        super.tick();
        if (stuck()) {
            if (++stuckFor > STAY && !level().isClientSide) discard();
            return;
        }
        Entity prey = entityData.get(PREY) < 0 ? null : level().getEntity(entityData.get(PREY));
        Vec3 aim = new Vec3(entityData.get(AIM));
        if (prey != null) aim = aim.add(prey.position()); // nişan aldığı yerine: göğsü, başı ya da ayağı
        Vec3 at = position(), to = aim.subtract(at);
        if (way.lengthSqr() < 0.5) face(to);
        if (to.lengthSqr() > 0.6) face(way.lerp(to.normalize(), 0.45));
        Vec3 next = at.add(way.scale(SPEED));

        if (level() instanceof ServerLevel level) {
            Vec3 wall = wall(level, at, next);
            if (prey instanceof LivingEntity l && Scp469.isPrey(l)) {
                AABB body = l.getBoundingBox().inflate(0.3);
                Optional<Vec3> hit = body.contains(at) ? Optional.of(at) : body.clip(at, next);
                if (hit.isPresent() && (wall == null || hit.get().distanceToSqr(at) <= wall.distanceToSqr(at))) {
                    setPos(hit.get());
                    if (level.getEntity(angel) instanceof AngelEntity a) a.seize(level, l);
                    discard();
                    return;
                }
            }
            if (wall != null || tickCount > LIFE || prey == null && to.length() < SPEED) {
                setPos(wall != null ? wall : next);
                entityData.set(STUCK, true);
                level.playSound(null, getX(), getY(), getZ(), ModRegistry.SCP469_THUD.get(), SoundSource.HOSTILE, 1.0F, 1.2F + random.nextFloat() * 0.3F);
                return;
            }
        }
        setPos(next);
    }

    /** İki nokta arasındaki ilk katı blok; yapraklar ve otlar sayılmaz. */
    @Nullable
    private static Vec3 wall(ServerLevel level, Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 1; i <= 12; i++) {
            Vec3 q = a.add(d.scale(i / 12.0));
            p.set(q.x, q.y, q.z);
            if (!level.isLoaded(p)) return q;
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.is(BlockTags.LEAVES)) continue;
            VoxelShape shape = s.getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            Vec3 in = q.subtract(p.getX(), p.getY(), p.getZ());
            for (AABB box : shape.toAabbs()) if (box.contains(in)) return a.add(d.scale((i - 1) / 12.0));
        }
        return null;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        if (stuck() || distanceToSqr(x, y, z) > 16) setPos(x, y, z);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STUCK.equals(key) && stuck()) stuckFor = 0;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double sqr) {
        return sqr < 96 * 96;
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
