package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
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

import java.util.Optional;
import java.util.UUID;

/**
 * Hiç yaşamadığın bir anıdaki insanlardan biri: tanımadığın biri, yüzü silik. Kimse bakmıyorken yüzünü sana çevirir;
 * anının son saniyelerinde hepsi aynı anda sana bakar. Kaydedilmez, anı bitince silinir.
 */
public class MemoryPersonEntity extends Entity {
    /** seated: konumu oturduğu yerin üstüdür, bacakları dizden bükülür; bedeni dönmez, yalnız başı döner. */
    public enum Pose {
        STAND(false), SIT(true), LIE(false), LEAN(false), MOURN(false), WRITE(false), EAT(true), CLAP(true), OPERATE(false),
        KNIT(true), DOZE(true), DANCE(false), OFFER(false);

        public final boolean seated;

        Pose(boolean seated) {
            this.seated = seated;
        }

        /** Bedeni olduğu gibi kalır; bakarken yalnız başı döner. */
        boolean fixed() {
            return seated || this == LEAN || this == OPERATE || this == LIE || this == OFFER;
        }
    }

    /**
     * Kılıklar; kaplamaları {@code tools/scp3000_people.py} çizer ({@code textures/entity/memory/<ad>.png}).
     * parts: b topuz, t at kuyruğu, p iki örgü, l uzun saç ya da örtünün arkası, s sakal, v duvak, h şapka, c kasket.
     */
    public enum Look {
        TEACHER("", false, false, false),
        BOY1("", true, false, true), BOY2("", true, false, true), BOY3("", true, false, true),
        GIRL1("l", true, true, true), GIRL2("t", true, true, true), GIRL3("p", true, true, true),
        MOTHER("l", true, true, false), FATHER("", false, false, false),
        MOURNER1("", false, false, false), MOURNER2("h", false, false, false), MOURNER3("b", true, true, false),
        MOURNER4("l", true, true, false), MOURNER5("hl", true, true, false),
        DAD("", false, false, false), MOM("b", true, true, false), GRANDPA("s", false, false, false), GRANDMA("b", true, true, false),
        KID("", false, false, true),
        SHORE1("h", false, false, false), SHORE2("hl", true, true, false), SHORE3("t", true, true, false), SHORE4("", false, false, false),
        SURGEON1("", true, false, false), SURGEON2("", true, false, false), NURSE("cb", true, true, false),
        CONDUCTOR("c", false, false, false), TRAVELLER1("h", true, false, false), TRAVELLER2("l", true, true, false), SOLDIER("c", true, false, false),
        FORMAL1("", false, false, false), FORMAL2("", false, false, false), FORMAL3("", false, false, false),
        GOWN1("l", true, true, false), GOWN2("b", true, true, false), GOWN3("t", true, true, false), BRIDE("lv", true, true, false);

        private final String parts;
        public final boolean skirt, slim, child;

        Look(String parts, boolean skirt, boolean slim, boolean child) {
            this.parts = parts;
            this.skirt = skirt;
            this.slim = slim;
            this.child = child;
        }

        public boolean has(char part) {
            return parts.indexOf(part) >= 0;
        }
    }

    private static final EntityDataAccessor<Byte> LOOK = SynchedEntityData.defineId(MemoryPersonEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(MemoryPersonEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> POSE = SynchedEntityData.defineId(MemoryPersonEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> STARE = SynchedEntityData.defineId(MemoryPersonEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> SELF = SynchedEntityData.defineId(MemoryPersonEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    public MemoryPersonEntity(EntityType<? extends MemoryPersonEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    /** İstemcide: başın bedene göre dönüşü (derece) ve ne zamandır donup baktığı. */
    public float headYaw, headYawO, headPitch, headPitchO;
    public int stareTicks;

    static MemoryPersonEntity spawn(ServerLevel level, Vec3 at, float yaw, Pose pose, Look look) {
        return spawn(level, at, yaw, pose, look, 1.0F);
    }

    static MemoryPersonEntity spawn(ServerLevel level, Vec3 at, float yaw, Pose pose, Look look, float scale) {
        MemoryPersonEntity p = new MemoryPersonEntity(ModRegistry.MEMORY_PERSON.get(), level);
        p.moveTo(at.x, at.y, at.z, yaw, 0.0F);
        p.entityData.set(LOOK, (byte) look.ordinal());
        p.entityData.set(POSE, (byte) pose.ordinal());
        p.entityData.set(SCALE, scale);
        level.addFreshEntity(p);
        return p;
    }

    /** Tabuttaki sensin. */
    MemoryPersonEntity self(Player player) {
        entityData.set(SELF, Optional.of(player.getUUID()));
        return this;
    }

    void stare() {
        entityData.set(STARE, true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(LOOK, (byte) 0);
        entityData.define(SCALE, 1.0F);
        entityData.define(POSE, (byte) 0);
        entityData.define(STARE, false);
        entityData.define(SELF, Optional.empty());
    }

    public Look look() {
        return Look.values()[Mth.clamp(entityData.get(LOOK), 0, Look.values().length - 1)];
    }

    public float scale() {
        return entityData.get(SCALE);
    }

    public Pose pose() {
        return Pose.values()[Mth.clamp(entityData.get(POSE), 0, Pose.values().length - 1)];
    }

    public boolean staring() {
        return entityData.get(STARE);
    }

    public Optional<UUID> owner() {
        return entityData.get(SELF);
    }

    @Override
    public void tick() {
        super.tick();
        Player near = level().getNearestPlayer(this, 48.0);
        if (level().isClientSide) {
            turnHead(near);
            return;
        }
        if (near == null) {
            if (tickCount > 40) discard();
            return;
        }
        if (pose().fixed() || owner().isPresent()) return;
        // Ayaktakiler bakarken bütün bedenleriyle, sen bakmıyorken de yavaşça sana döner.
        if (staring() || pose() != Pose.DANCE && unseen(near)) setYRot(Mth.approachDegrees(getYRot(), yawTo(near), staring() ? 9.0F : 2.0F));
    }

    private float yawTo(Player p) {
        Vec3 to = p.getEyePosition().subtract(getEyePosition());
        return (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F;
    }

    /** Baş önce döner, beden sonra; oturanlarda yalnız baş, gerekirse ta arkaya kadar. */
    private void turnHead(@javax.annotation.Nullable Player near) {
        headYawO = headYaw;
        headPitchO = headPitch;
        if (near == null || pose() == Pose.LIE) return;
        Vec3 to = near.getEyePosition().subtract(position().add(0.0, headHeight(), 0.0));
        float want = Mth.wrapDegrees(yawTo(near) - getYRot());
        float pitch = Mth.clamp((float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * Mth.RAD_TO_DEG), -45.0F, 50.0F);
        if (staring()) {
            stareTicks++;
            // Herkes aynı anda değil, art arda döner.
            if (stareTicks < getId() % 7) return;
            headYaw = Mth.approach(headYaw, want, 13.0F);
            headPitch = Mth.approach(headPitch, pitch, 5.0F);
        } else if (pose().seated && unseen(near)) {
            headYaw = Mth.approach(headYaw, Mth.clamp(want, -65.0F, 65.0F), 1.6F);
        } else {
            // Kendi işinde: arada bir sağa sola bakınır.
            float glance = 16.0F * Mth.sin((tickCount + getId() * 31) * 0.021F);
            headYaw = Mth.approach(headYaw, pose() == Pose.LEAN || pose() == Pose.OPERATE || pose() == Pose.OFFER ? Mth.clamp(want, -40.0F, 40.0F) : glance, 1.8F);
            headPitch = Mth.approach(headPitch, pose() == Pose.LEAN || pose() == Pose.OFFER ? pitch * 0.5F : 0.0F, 1.5F);
        }
    }

    private double headHeight() {
        double h = pose().seated ? 0.95 : 1.55;
        return h * scale() * (look().child ? 0.66 : 1.0);
    }

    private boolean unseen(Player p) {
        Vec3 to = position().add(0.0, getBbHeight() * 0.6, 0.0).subtract(p.getEyePosition());
        double dist = to.length();
        return dist < 1.0E-3 || p.getLookAngle().dot(to.scale(1.0 / dist)) < 0.5;
    }

    @Override
    public float getEyeHeight(net.minecraft.world.entity.Pose pose) {
        return 1.5F * (look().child ? 0.66F : 1.0F) * scale();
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
