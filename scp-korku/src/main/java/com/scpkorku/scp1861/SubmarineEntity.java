package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/**
 * SCP-1861-A: B sınıfı bir savaş denizaltısına benzeyen gövde. Yağmurla birlikte sudan yükselir, dinerken dalar.
 * Kapağına dokunan içeri alınır; dalarken ve yükselirken kapalıdır.
 *
 * <p>Konumu suyun yüzeyidir ve değişmez; yükselip alçalan yalnızca {@link #rise}'dır. Her zaman ana yönlere
 * paralel durur, böylece üstünde yürünen kutular gövdeye tam oturur.</p>
 */
public class SubmarineEntity extends Entity {
    /** Suyun altındayken ne kadar aşağıda durur. */
    public static final double DEPTH = 8.5;
    private static final float STEP = 1.0F / (9 * 20);

    /** Kapak kulenin üstünde. Gövde boyunca +z baştır. */
    public static final double DECK = 1.15, TOWER_TOP = 4.1;

    private static final EntityDataAccessor<Boolean> ALONG_X = SynchedEntityData.defineId(SubmarineEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DIVING = SynchedEntityData.defineId(SubmarineEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> RISE = SynchedEntityData.defineId(SubmarineEntity.class, EntityDataSerializers.FLOAT);

    private float rise, riseO;

    private final Part[] parts = {
            new Part(this, -2.1, -3.0, -12.0, 2.1, 0.55, 12.0, false),   // gövde
            new Part(this, -1.2, -1.0, -13.5, 1.2, DECK, 13.5, false),   // güverte
            new Part(this, -1.0, 0.5, -1.9, 1.0, TOWER_TOP, 2.1, true),  // kule ve kapak
            new Part(this, -1.0, 0.5, -2.9, 1.0, 2.1, -1.9, false),      // kulenin arkasındaki basamaklar
            new Part(this, -1.0, 0.5, -2.5, 1.0, 3.1, -1.9, false),
            new Part(this, -1.0, 0.5, -3.4, 1.0, 1.65, -2.9, false),
            new Part(this, -1.0, 0.5, -2.7, 1.0, 2.6, -2.5, false),
            new Part(this, -1.0, 0.5, -2.2, 1.0, 3.6, -1.9, false),
    };

    public SubmarineEntity(EntityType<? extends SubmarineEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        blocksBuilding = true;
    }

    void place(Vec3 surface, boolean alongX, float risen) {
        moveTo(surface.x, surface.y, surface.z, alongX ? -90.0F : 0.0F, 0.0F);
        entityData.set(ALONG_X, alongX);
        entityData.set(RISE, risen);
        rise = riseO = risen;
        moveParts();
    }

    /** Yağmur diniyor: kapak kapalı, aşağı iner ve yok olur. */
    void dive() {
        entityData.set(DIVING, true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(ALONG_X, false);
        entityData.define(DIVING, false);
        entityData.define(RISE, 0.0F);
    }

    public boolean isAlongX() {
        return entityData.get(ALONG_X);
    }

    /** Suyun yüzeyine göre gövdenin yüksekliği; yüzeyde 0, sallanması dahil. */
    public double height(float partialTick) {
        return height(Mth.lerp(partialTick, riseO, rise), tickCount + partialTick);
    }

    /** Üst dünyada sudan yükselir; su dünyasında yukarıdaki karanlıktan iner ve oraya çekilir. */
    private double height(float rise, float time) {
        float s = rise * rise * (3 - 2 * rise);
        return (Depths.isDepths(level()) ? (1.0 - s) * 34.0 : (s - 1.0) * DEPTH) + Math.sin(time * 0.035) * 0.05 * s;
    }

    boolean isDiving() {
        return entityData.get(DIVING);
    }

    /** Yerinde duruyor, birini bekliyor. */
    boolean isWaiting() {
        return rise >= 1.0F && !isDiving();
    }

    /** Gövdeye eli değecek kadar yakın ya da altında mı? Ağaçların, damların üstünde asılı kalsa bile altına giren alınır. */
    boolean reaches(Player p) {
        for (Part part : parts) if (part.getBoundingBox().inflate(1.6).expandTowards(0.0, -20.0, 0.0).intersects(p.getBoundingBox())) return true;
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount == 1 && level().isClientSide) rise = entityData.get(RISE);
        riseO = rise;
        boolean diving = entityData.get(DIVING);
        rise = Mth.clamp(rise + (diving ? -STEP : STEP), 0.0F, 1.0F);
        moveParts();
        liftPassersby();

        boolean moving = rise > 0.0F && rise < 1.0F;
        if (level().isClientSide) {
            if (moving) churn();
            return;
        }
        if (tickCount % 10 == 0) entityData.set(RISE, rise);
        if (diving && rise <= 0.0F) {
            discard();
            return;
        }
        if (moving && tickCount % 25 == 1) {
            play(SoundType.CHURN, 3.0F);
        } else if (random.nextInt(260) == 0) {
            play(SoundType.GROAN, 2.5F);
        }
        keepOnBoard();
    }

    private enum SoundType {CHURN, GROAN}

    private void play(SoundType type, float volume) {
        SoundEvent sound = switch (type) {
            case CHURN -> ModRegistry.SCP1861_CHURN.get();
            case GROAN -> ModRegistry.SCP1861_GROAN.get();
        };
        level().playSound(null, getX(), getY() + 1.0, getZ(), sound, SoundSource.HOSTILE, volume, 0.9F + random.nextFloat() * 0.2F);
    }

    /** Yükselirken ve dalarken su köpürür. */
    private void churn() {
        if (Depths.isDepths(level())) {
            for (int i = 0; i < 10; i++) {
                double along = (random.nextDouble() - 0.5) * 26.0, side = (random.nextDouble() - 0.5) * 4.0;
                level().addParticle(ParticleTypes.BUBBLE, getX() + (isAlongX() ? along : side), getY() + height(rise) - 3.0 * random.nextDouble(),
                        getZ() + (isAlongX() ? side : along), 0.0, 0.1, 0.0);
            }
            return;
        }
        for (int i = 0; i < 14; i++) {
            double along = (random.nextDouble() - 0.5) * 28.0;
            double side = (random.nextDouble() - 0.5) * 6.0;
            double x = getX() + (isAlongX() ? along : side), z = getZ() + (isAlongX() ? side : along);
            level().addParticle(i % 3 == 0 ? ModRegistry.BLOOD_SPLASH.get() : ParticleTypes.SPLASH, x, getY() - 0.05, z, 0.0, 0.2, 0.0);
            if (i % 4 == 0) level().addParticle(ParticleTypes.BUBBLE, x, getY() - 0.5, z, 0.0, 0.1, 0.0);
        }
    }

    private void moveParts() {
        double y = getY() + height(rise);
        for (Part p : parts) {
            p.xo = p.xOld = p.getX();
            p.yo = p.yOld = p.getY();
            p.zo = p.zOld = p.getZ();
            p.setPos(getX(), y, getZ());
        }
    }

    /** Yükselen gövdenin içinde kalan, güverteye çıkar. Oyuncuyu kendi istemcisi taşır. */
    private void liftPassersby() {
        for (Part p : parts) {
            AABB box = p.getBoundingBox();
            for (Entity e : level().getEntities(this, box.deflate(0.01), e -> !(e instanceof Part) && !e.noPhysics && !e.isPassenger())) {
                if (!level().isClientSide && e instanceof Player) continue;
                if (!e.isControlledByLocalInstance()) continue;
                double up = box.maxY - e.getY();
                if (up > 0.0 && up < 1.3) {
                    e.setPos(e.getX(), box.maxY, e.getZ());
                    e.setOnGround(true);
                    if (e.getDeltaMovement().y < 0) e.setDeltaMovement(e.getDeltaMovement().multiply(1, 0, 1));
                }
            }
        }
    }

    /** Sunucu yalnız bloklara bakar; güvertede duran oyuncuyu uçuyor sanıp atmasın. */
    private void keepOnBoard() {
        for (Part p : parts) {
            for (ServerPlayer player : level().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(0.0, 0.3, 0.0))) {
                ObfuscationReflectionHelper.setPrivateValue(ServerGamePacketListenerImpl.class, player.connection, 0, "f_9737_"); // aboveGroundTickCount
            }
        }
    }

    private InteractionResult knock(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || rise < 1.0F || Depths.isDepths(level())) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && Returned.is(p)) {
            Returned.refuse(p);
        } else if (player instanceof ServerPlayer p && !SubmarineInterior.isMoving(p)) {
            BloodRain rain = BloodRain.get(p.serverLevel());
            boolean open = rain.isActive() && !entityData.get(DIVING);
            level().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    open ? ModRegistry.SCP1861_SLAM.get() : ModRegistry.SCP1861_HATCH.get(), SoundSource.PLAYERS, 1.0F, 1.1F);
            player.displayClientMessage(Component.translatable(open ? "message.scpkorku.hatch_open" : "message.scpkorku.hatch_locked"), true);
            if (open) rain.takeAboard(p);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // ------------------------------------------------------------------ parçalar

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    /** Sunucu ile istemcide parçaların numaraları aynı olsun ki kapağa dokunulabilsin. */
    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return new AABB(position(), position()).inflate(30.0, 12.0, 30.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean ignoreExplosion() {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    /** Üstünde yürünen, dokunulan görünmez kutu. Ölçüler denizaltının ortasına göredir; z boyunadır. */
    public static final class Part extends PartEntity<SubmarineEntity> {
        private final double x0, y0, z0, x1, y1, z1;
        private final boolean hatch;

        Part(SubmarineEntity parent, double x0, double y0, double z0, double x1, double y1, double z1, boolean hatch) {
            super(parent);
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            this.hatch = hatch;
            noPhysics = true;
        }

        @Override
        protected AABB makeBoundingBox() {
            // Üst sınıfın kurucusu da çağırır; o sırada parent henüz yok.
            if (getParent() == null) return super.makeBoundingBox();
            double x = getX(), y = getY(), z = getZ();
            return getParent().isAlongX()
                    ? new AABB(x + z0, y + y0, z - x1, x + z1, y + y1, z - x0)
                    : new AABB(x + x0, y + y0, z + z0, x + x1, y + y1, z + z1);
        }

        @Override
        public InteractionResult interact(Player player, InteractionHand hand) {
            return hatch ? getParent().knock(player, hand) : InteractionResult.PASS;
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (!level().isClientSide && source.getEntity() instanceof Player) {
                playSound(ModRegistry.SCP1861_CLANG.get(), 0.7F, 0.6F);
            }
            return false;
        }

        @Override
        public boolean isPickable() {
            return true;
        }

        @Override
        public boolean canBeCollidedWith() {
            return true;
        }

        @Override
        public boolean is(Entity other) {
            return this == other || getParent() == other;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        protected void defineSynchedData() {}

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {}

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {}
    }
}
