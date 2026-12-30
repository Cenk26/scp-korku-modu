package com.scpkorku.scp469;

import com.scpkorku.ModRegistry;
import com.scpkorku.casefile.CaseFiles;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * SCP-469: dizlerini karnına çekip oturmuş, bütün kanatları omurgasından çıkan dev bir insansı. Sesle beslenir. Kendisi
 * hiç ses çıkarmaz; duyulan koro yuttuklarının sesidir ve ne kadar güzelleşirse tehlike o kadar yakındır. Ölmez,
 * yaralanmaz, itilmez.
 *
 * <p>Uyanıklık ({@link #alert}) her sesle sıçrar, sessizlikte yavaşça söner. {@link #swell} onu sınırlı hızla izler ve
 * istemciye gider: koro, bedenini delen tüyler ve ışık ondan okunur. Doluyken gelen ilk ses bir tüyü sahibine çeker; tüy saplandığı
 * an her şey susar ({@link Scene.Phase#SEIZE}).</p>
 */
public class AngelEntity extends Entity {
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(AngelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SWELL = SynchedEntityData.defineId(AngelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> VOICES = SynchedEntityData.defineId(AngelEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> MUTE = SynchedEntityData.defineId(AngelEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> HOME = SynchedEntityData.defineId(AngelEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<CompoundTag> SCENE = SynchedEntityData.defineId(AngelEntity.class, EntityDataSerializers.COMPOUND_TAG);

    private Scene scene = Scene.rest(0);
    /** İstemcide: sahnenin yaşı. Oyun saatinden kurulur, sonra kendi sayar; saat düzeltmeleri hareketi sıçratmaz. */
    private float age;

    // sunucu
    private float alert, swell;
    private long lastNoise = Long.MIN_VALUE / 2, nextStrike, lastSeen = -1;
    private int armed, quiet, open;
    private boolean contained, tight, loaded;
    @Nullable
    private LongSet room;
    @Nullable
    private BlockPos lamp;
    private double fall;
    private boolean torn;

    // istemci: çizim (AngelRenderer, AngelChoir)
    public float shownSwell, shownSwellO, shownSize = Scp469.SIZE_START, shownSizeO = Scp469.SIZE_START;
    /** Tüylerin ne kadarı çıktı. Koroyla uzar, koro kesilse de bir süre kalır, sessizlikte derisine geri çekilir. */
    public float shownPlumage, shownPlumageO;
    /** Gövdenin yönü (derece), başın gövdeye göre dönüşü (radyan), duvarlara kadar boş yer (blok). */
    /** İstemcide: yüzünün o karedeki yeri, ayak ucuna göre. */
    public Vec3 shownFace;
    public float shownYaw, shownYawO, headYaw, headYawO, headPitch, headPitchO, roomRight = 9, roomLeft = 9, roomAbove = 9;

    public AngelEntity(EntityType<? extends AngelEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(SIZE, Scp469.SIZE_START);
        entityData.define(SWELL, 0.0F);
        entityData.define(VOICES, 1);
        entityData.define(MUTE, false);
        entityData.define(HOME, false);
        entityData.define(SCENE, new CompoundTag());
    }

    // ---------------------------------------------------------------- durum

    /** Bedenin ölçüsü (blok): otururken boyu bu kadar, ayakta 2,6 katı. */
    public float size() {
        return entityData.get(SIZE);
    }

    /** Koronun yüksekliği (0 sessiz, 1 dolu). */
    public float swell() {
        return level().isClientSide ? entityData.get(SWELL) : swell;
    }

    /** Yuttuğu insanların sayısı: korodaki sesler. İlk ses hep vardır; kimin olduğu bilinmez. */
    public int voices() {
        return entityData.get(VOICES);
    }

    /** Oyun kuralı kapalı: ne duyar ne duyulur. */
    public boolean mute() {
        return entityData.get(MUTE);
    }

    /** Hâlâ kulübesinde mi: çevresi gündüz bile karanlıktır (istemcide {@code AngelGloom}). */
    public boolean home() {
        return entityData.get(HOME);
    }

    void waitAtHome() {
        entityData.set(HOME, true);
    }

    public Scene scene() {
        return scene;
    }

    public Scene.Phase phase() {
        return scene.phase();
    }

    /** Sahnenin kaçıncı tick'inde. */
    public float sceneAge(float partial) {
        return age + partial;
    }

    public Vec3 center() {
        return position().add(0, size() * 0.75, 0);
    }

    boolean isContained() {
        return contained;
    }

    float alert() {
        return alert;
    }

    boolean sealed() {
        return room != null;
    }

    int armedFor() {
        return armed;
    }

    void setSize(float size) {
        size = Mth.clamp(size, Scp469.SIZE_MIN, Scp469.SIZE_MAX);
        if (Math.abs(size - size()) < 0.004F) return;
        entityData.set(SIZE, size);
        refreshDimensions();
    }

    void setVoices(int voices) {
        entityData.set(VOICES, Mth.clamp(voices, 1, 99));
    }

    /** Deneme komutu: koroyu doğrudan bir düzeye getirir. */
    void rouse(float level) {
        alert = level;
        swell = Math.min(level, 1.0F);
        lastNoise = level().getGameTime();
        entityData.set(SWELL, swell);
    }

    private void play(Scene next) {
        scene = next;
        age = 0;
        entityData.set(SCENE, next.toTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key)) refreshDimensions();
        if (SCENE.equals(key) && level().isClientSide) {
            Scene next = Scene.of(entityData.get(SCENE));
            if (next.start() != scene.start() || next.phase() != scene.phase()) {
                age = Mth.clamp(level().getGameTime() - next.start(), 0, Math.max(1, next.length()));
            }
            scene = next;
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        float s = size();
        return EntityDimensions.scalable(s * 1.15F, s * 1.1F);
    }

    // ---------------------------------------------------------------- tick

    @Override
    public void tick() {
        if (!level().isClientSide && !loaded) wake();
        baseTick();
        age++;
        if (level().isClientSide) clientTick();
        else serverTick((ServerLevel) level());
    }

    private void clientTick() {
        shownSwellO = shownSwell;
        shownSizeO = shownSize;
        // Tüy saplandığı an koro kesilir: yumuşatma yok
        shownSwell = phase() == Scene.Phase.SEIZE || phase() == Scene.Phase.DOCILE ? 0.0F : Mth.lerp(0.3F, shownSwell, entityData.get(SWELL));
        shownSize = Mth.lerp(0.08F, shownSize, size());
        shownPlumageO = shownPlumage;
        float grown = Math.min(0.30F, (voices() - 1) * 0.04F); // yuttukları arttıkça hiç bütünüyle çıplak kalmaz
        float plumage = switch (phase()) {
            case REST -> Math.max(shownSwell, grown);
            case SEIZE, FLIGHT -> 1.0F;
            case DOCILE -> Math.max(0.35F, grown);
        };
        shownPlumage += Mth.clamp(plumage - shownPlumage, -1.0F / 220, 1.0F / 50);
        shownYawO = shownYaw;
        shownYaw = Mth.rotLerp(phase() == Scene.Phase.SEIZE ? 0.35F : 0.12F, shownYaw, getYRot());
        if (firstTick) {
            shownSizeO = shownSize = size();
            shownYawO = shownYaw = getYRot();
            shownPlumageO = shownPlumage = Math.max(entityData.get(SWELL), grown);
        }
        if (phase() == Scene.Phase.FLIGHT) setPos(scene.flightAt(age));
        lookAround();
    }

    /** Başını en yakındaki oyuncuya çevirir; kanatlarının önünde ne kadar yer olduğunu yoklar. */
    private void lookAround() {
        headYawO = headYaw;
        headPitchO = headPitch;
        float yaw = 0, pitch = 0;
        Player near = level().getNearestPlayer(getX(), getY(), getZ(), 48, false);
        if (near != null) {
            Vec3 d = near.getEyePosition().subtract(position().add(0, size() * (0.95 + shownSwell), 0));
            float to = (float) Math.toDegrees(Mth.atan2(-d.x, d.z));
            yaw = -Mth.clamp(Mth.wrapDegrees(to - shownYaw), -78, 78) * Mth.DEG_TO_RAD;
            pitch = (float) Mth.clamp(Mth.atan2(d.y, d.horizontalDistance()), -0.7, 0.5);
        }
        float quick = 0.03F + 0.05F * shownSwell; // ağır ağır döner, gözleri kapalıyken bile
        headYaw += (yaw - headYaw) * quick;
        headPitch += (pitch - headPitch) * quick;

        if (tickCount % 5 == 0) {
            Vec3 at = position().add(0, size() * (0.6 + 0.7 * shownSwell), 0);
            float r = -shownYaw * Mth.DEG_TO_RAD;
            Vec3 side = new Vec3(Mth.cos(r), 0, -Mth.sin(r));
            float reach = size() * 3;
            roomRight = Mth.lerp(0.25F, roomRight, space(at, side.scale(reach)));
            roomLeft = Mth.lerp(0.25F, roomLeft, space(at, side.scale(-reach)));
            roomAbove = Mth.lerp(0.25F, roomAbove, headroom());
        }
    }

    /** Üstündeki boş yer, ayaklarından tavana. */
    private float headroom() {
        return space(position().add(0, 0.5, 0), new Vec3(0, size() * 3, 0)) + 0.5F;
    }

    /** Alçak tavanın altında ne kadar çömelir; {@code above} boyuna göre. 1: topuklarının üstünde, 2: öne kapanmış. */
    public static float crouch(float above) {
        return above > 1.55F ? Mth.clamp((2.1F - above) / 0.55F, 0, 1) : 1 + Mth.clamp((1.55F - above) / 0.4F, 0, 1);
    }

    private float space(Vec3 at, Vec3 way) {
        HitResult hit = level().clip(new ClipContext(at, at.add(way), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return (float) Math.max(0.6, hit.getLocation().distanceTo(at) - 0.1);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        if (phase() != Scene.Phase.FLIGHT) setPos(x, y, z);
        setYRot(yRot);
    }

    /** Yüklenince: kimse yokken geçen süre de sayılır. */
    private void wake() {
        loaded = true;
        long now = level().getGameTime();
        if (lastSeen >= 0 && now > lastSeen + 40) {
            long gone = now - lastSeen;
            alert = Math.max(0, alert - gone * Scp469.ALERT_DOWN);
            swell = Math.min(swell, alert);
            entityData.set(SWELL, swell);
            if (contained) setSize(size() - gone * 0.00004F);
        }
        if (phase() == Scene.Phase.SEIZE && getPassengers().isEmpty()) play(Scene.rest(now));
        age = Math.max(0, now - scene.start());
        Angels.of((ServerLevel) level()).remember(this);
    }

    private void serverTick(ServerLevel level) {
        long now = level.getGameTime();
        lastSeen = now;
        age = now - scene.start();
        boolean on = Scp469.enabled(level);
        entityData.set(MUTE, !on);
        switch (phase()) {
            case REST -> rest(level, now, on);
            case DOCILE -> {
                settle(level);
                if (on) touch(level);
                if (tickCount % 40 == 0) checkRoom(level);
                if (age >= scene.length() || !on) play(Scene.rest(now));
            }
            case SEIZE -> seizing(level);
            case FLIGHT -> flying(level);
        }
        light(level);
        if (tickCount % 100 == 0) Angels.of(level).remember(this);
    }

    // ---------------------------------------------------------------- dinlenme ve duyma

    private void rest(ServerLevel level, long now, boolean on) {
        if (!on) alert = 0;
        else if (now - lastNoise > Scp469.QUIET_AFTER) alert = Math.max(0, alert - Scp469.ALERT_DOWN);
        float before = swell, target = Math.min(1.0F, alert);
        swell = swell < target ? Math.min(target, swell + Scp469.SWELL_UP) : Math.max(target, swell - Scp469.SWELL_DOWN);
        if (tickCount % 2 == 0 || swell == 0) entityData.set(SWELL, swell);
        if (before < 0.9F && swell >= 0.9F) sound(ModRegistry.SCP469_UNFOLD.get(), center(), 2.5F, 1.0F);
        armed = swell >= Scp469.ARMED_AT ? armed + 1 : 0;

        settle(level);
        if (on) touch(level);
        if (tickCount % 40 == 0) checkRoom(level);
        contain(level);
        if (room != null && armed > 70) {
            breakout(level, null); // kimseyi bulamadı: ses hücresini doldurdu
            return;
        }
        if (on && tickCount % 20 == 0) {
            for (ServerPlayer p : level.players()) {
                if (!p.isSpectator() && p.distanceToSqr(center()) < (swell > 0.3F ? 40 * 40 : 14 * 14)) CaseFiles.open(level.getServer(), Scp469.ID);
            }
        }
    }

    /**
     * Bir ses duydu.
     *
     * @param loud  yanı başındayken uyanıklığa kattığı
     * @param range duyulduğu uzaklık
     * @param maker sesi çıkaran canlı; yoksa null
     */
    void hear(ServerLevel level, Vec3 at, float loud, float range, @Nullable LivingEntity maker) {
        if (phase() != Scene.Phase.REST || !Scp469.enabled(level)) return;
        Vec3 c = center();
        double d = Math.max(0, at.distanceTo(c) - size());
        if (d >= range) return;
        if (room != null) {
            if (!room.contains(BlockPos.containing(at).asLong())) return; // panel oda dışarının sesini geçirmez
        } else if (Scp469.panelBetween(level, at, c)) {
            loud *= 0.2F;
        }
        float near = (float) Mth.clamp(1.2 - d / range, 0.0, 1.0);
        long now = level.getGameTime();
        lastNoise = now;
        alert = Math.min(1.06F, alert + loud * near);
        setSizeSlowly(size() + loud * near * 0.02F * swell); // ses onu besler
        if (armed >= Scp469.ARMED_AFTER && now >= nextStrike && d < Scp469.STRIKE_RANGE) strike(level, at, maker, now);
    }

    private float grown;

    /** Büyüme küçük küçük birikir; her seste boyut paketi gitmesin. */
    private void setSizeSlowly(float to) {
        grown += to - size();
        if (Math.abs(grown) > 0.02F) {
            setSize(size() + grown);
            grown = 0;
        }
    }

    /** Sesin geldiği yere bir tüy. */
    private void strike(ServerLevel level, Vec3 at, @Nullable LivingEntity maker, long now) {
        LivingEntity prey = maker != null && Scp469.isPrey(maker) ? maker : null;
        if (prey == null) {
            double best = 9.0;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(3), Scp469::isPrey)) {
                double dist = e.distanceToSqr(at);
                if (dist < best) {
                    best = dist;
                    prey = e;
                }
            }
        }
        nextStrike = now + Scp469.STRIKE_EVERY;
        Vec3 aim = prey != null ? prey.getBoundingBox().getCenter() : at;
        Vec3 from = muzzle(1.3, aim);
        if (prey != null) { // önü açık bir çıkış yeri arar: kapının eşiği ya da bir dal onu şaşırtmasın
            search:
            for (double part : new double[]{0.5, 0.92, 0.75, 0.2}) {
                for (double high : new double[]{1.3, 0.95, 0.6, 1.6}) {
                    Vec3 to = prey.position().add(0, prey.getBbHeight() * part, 0), start = muzzle(high, to);
                    if (level.clip(new ClipContext(start, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) continue;
                    aim = to;
                    from = start;
                    break search;
                }
            }
        }
        level.addFreshEntity(new FeatherEntity(level, this, from, aim, prey));
        sound(ModRegistry.SCP469_STRIKE.get(), from, 2.0F, 0.95F + random.nextFloat() * 0.1F);
    }

    /** Tüyün bedeninden çıktığı yer. */
    private Vec3 muzzle(double high, Vec3 aim) {
        Vec3 heart = position().add(0, size() * high, 0), way = aim.subtract(heart);
        return heart.add(way.normalize().scale(Math.min(size() * 0.5, way.length() * 0.5)));
    }

    /** Ona değen, sessiz de olsa yakalanır. */
    private void touch(ServerLevel level) {
        double r = size() * (0.55 + 0.1 * swell) + 0.3, tall = size() * (1.0 + swell);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(size() * 0.3 + 0.4, size() * swell, size() * 0.3 + 0.4), Scp469::isPrey)) {
            if (!(e instanceof ServerPlayer) && swell < 0.5F) continue;
            AABB b = e.getBoundingBox();
            double dx = Mth.clamp(getX(), b.minX, b.maxX) - getX(), dz = Mth.clamp(getZ(), b.minZ, b.maxZ) - getZ();
            if (dx * dx + dz * dz < r * r && b.minY < getY() + tall && b.maxY > getY()) {
                seize(level, e);
                return;
            }
        }
    }

    /** Altı boşalırsa ağır ağır değil, düşer. */
    private void settle(ServerLevel level) {
        if (fall == 0 && tickCount % 10 != 0) return;
        double half = Math.min(1.0, size() * 0.45);
        AABB foot = new AABB(getX() - half, getY() - 0.05, getZ() - half, getX() + half, getY() + 0.05, getZ() + half);
        if (!level.isLoaded(blockPosition()) || !level.noCollision(this, foot) || getY() < level.getMinBuildHeight() + 2) {
            fall = 0;
            return;
        }
        fall = Math.min(1.5, fall + 0.06);
        double step = fall;
        while (step > 0 && !level.noCollision(this, foot.move(0, -step, 0).minmax(foot))) step -= 0.05;
        setPos(getX(), getY() - Math.max(0, step), getZ());
    }

    // ---------------------------------------------------------------- yakalama

    /** Tüy saplandı (ya da dokundu): koro o anda kesilir, canlı içeri çekilir. */
    void seize(ServerLevel level, LivingEntity prey) {
        if (phase() == Scene.Phase.SEIZE || phase() == Scene.Phase.FLIGHT || !Scp469.isPrey(prey)) return;
        Vec3 from = prey.position();
        Vec3 way = from.subtract(position()).multiply(1, 0, 1);
        if (way.lengthSqr() > 0.01) face(way);
        // kollarının arasına, yüz yüze gelecek kadar yukarı
        float low = crouch(headroom() / size()), down = Math.min(low, 1), bent = low - down;
        Vec3 face = position().add(0, size() * (1.40 - 0.52 * down - 0.38 * bent), 0), eye = face.add(Vec3.directionFromRotation(0, getYRot()).scale(size() * (0.93 + 0.38 * bent)));
        HitResult wall = level.clip(new ClipContext(face, eye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (wall.getType() != HitResult.Type.MISS) eye = wall.getLocation().lerp(face, 0.25);
        Vec3 into = new Vec3(eye.x, Math.max(getY() + 0.1, eye.y - prey.getEyeHeight()), eye.z);
        if (prey.isSleeping()) prey.stopSleeping();
        if (!(prey instanceof ServerPlayer)) prey.setSilent(true); // artık yalnız çığlığı ve kanatlar duyulur
        play(Scene.seize(level, level.getGameTime(), prey.getId(), from, into, size() * 0.6 + 1));
        alert = swell = 0;
        armed = 0;
        entityData.set(SWELL, 0.0F);
        if (!prey.startRiding(this, true)) {
            play(Scene.rest(level.getGameTime()));
            return;
        }
        Vec3 at = prey.getBoundingBox().getCenter();
        sound(ModRegistry.SCP469_PIERCE.get(), at, 1.6F, 0.95F + random.nextFloat() * 0.1F);
        if (Scp469.hasVoice(prey)) sound(ModRegistry.SCP469_SCREAM.get(), at, 1.8F, 0.96F + random.nextFloat() * 0.08F);
        level.sendParticles(ModRegistry.WHITE_FEATHER.get(), at.x, at.y, at.z, 10, 0.3, 0.4, 0.3, 0.05);
        CaseFiles.open(level.getServer(), Scp469.ID);
    }

    private void face(Vec3 way) {
        setYRot((float) Math.toDegrees(Mth.atan2(-way.x, way.z)));
    }

    private void seizing(ServerLevel level) {
        LivingEntity prey = getFirstPassenger() instanceof LivingEntity l ? l : null;
        if (prey == null || !prey.isAlive()) {
            ejectPassengers();
            play(Scene.rest(level.getGameTime()));
            return;
        }
        int t = (int) age;
        if (t == scene.drag() + Scp469.GAZE - 8) sound(ModRegistry.SCP469_WRAP.get(), center(), 2.0F, 1.0F);
        if (t == scene.drag() + Scp469.JOINED_AT && Scp469.hasVoice(prey)) sound(ModRegistry.SCP469_JOINED.get(), center(), 2.2F, 1.0F);
        if (t >= scene.length()) swallow(level, prey);
    }

    /** İçeride: ölür, sesi koroya katılır. Eşyaları dokunma uzaklığının dışına dökülür (bkz. Scp469Events). */
    void swallow(ServerLevel level, LivingEntity prey) {
        boolean voice = Scp469.hasVoice(prey);
        prey.invulnerableTime = 0;
        prey.hurt(Scp469.damage(level), Float.MAX_VALUE);
        if (prey.isAlive()) prey.kill();
        prey.stopRiding();
        ejectPassengers();
        if (voice) setVoices(voices() + 1);
        setSize(size() + (prey instanceof ServerPlayer ? 0.35F : voice ? 0.25F : 0.1F));
        play(Scene.rest(level.getGameTime()));
        lastNoise = level.getGameTime();
        Angels.of(level).remember(this);
    }

    // ---------------------------------------------------------------- çan ve uçuş

    /** Çan çaldı: ayağa kalkar, uçar ve çanın üstüne düşer. */
    void called(ServerLevel level, BlockPos bell) {
        if (!Scp469.enabled(level) || phase() != Scene.Phase.REST) return;
        BlockPos.MutableBlockPos p = bell.mutable();
        for (int i = 0; i < 6 && level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty(); i++) p.move(0, -1, 0);
        fly(level, new Vec3(bell.getX() + 0.5, p.getY(), bell.getZ() + 0.5));
    }

    /** Kapalı odadan kaçış: tavanı yırtar. {@code bell} doluysa ona uçar, boşsa uzakta bir yere. */
    void breakout(ServerLevel level, @Nullable BlockPos bell) {
        Vec3 to = bell != null ? new Vec3(bell.getX() + 0.5, bell.getY(), bell.getZ() + 0.5) : Angels.farGround(level, position(), random);
        room = null;
        fly(level, to);
    }

    /** Ayağa kalkarken başının ve omuzlarının değdiği her şeyi yırtar: önce tavan, sonra çatı, sonra dallar. */
    private void tear(ServerLevel level, Vec3 at, int t) {
        double r = size() * 0.6 + 0.4, low = at.y + size() * 0.9, high = at.y + size() * (0.9 + 1.8 * scene.standing(t)) + 0.5;
        boolean roof = false;
        for (BlockPos q : BlockPos.betweenClosed(Mth.floor(at.x - r), Mth.floor(low), Mth.floor(at.z - r), Mth.floor(at.x + r), Mth.floor(high), Mth.floor(at.z + r))) {
            if (q.distToCenterSqr(at.x, q.getY() + 0.5, at.z) > r * r) continue;
            BlockState s = level.getBlockState(q);
            boolean solid = !s.isAir() && !s.getCollisionShape(level, q).isEmpty() && !s.is(BlockTags.LEAVES);
            if (smash(level, q, true)) roof |= solid;
        }
        if (roof && !torn) {
            torn = true;
            sound(ModRegistry.SCP469_TEAR.get(), at.add(0, size() * 2, 0), 4.0F, 1.0F);
        }
    }

    private void fly(ServerLevel level, Vec3 to) {
        if (contained) {
            contained = false;
            CaseFiles.breach(level.getServer(), Scp469.ID);
        }
        CaseFiles.open(level.getServer(), Scp469.ID);
        ejectPassengers();
        play(Scene.flight(level.getGameTime(), position(), to));
        face(to.subtract(position()));
        torn = false;
        entityData.set(HOME, false);
        armed = 0;
        sound(ModRegistry.SCP469_SURGE.get(), center(), 5.0F, 1.0F);
    }

    private void flying(ServerLevel level) {
        int t = (int) age;
        Vec3 at = scene.flightAt(t);
        if (t % 10 == 0) {
            Angels.keepLoaded(level, at);
            Angels.keepLoaded(level, scene.flightAt(t + 40));
            Angels.keepLoaded(level, scene.points()[1]);
        }
        setPos(at);
        swell = Math.min(1.0F, swell + 1.0F / 60);
        entityData.set(SWELL, swell);
        int air = t - Scp469.RISE, span = Scp469.FLAPS * Scp469.FLAP;
        if (air < Scp469.FLAP && t % 2 == 0 && Scp469.griefing(level)) tear(level, at, t);
        if (air >= 0 && air < span) {
            if (air % Scp469.FLAP == 4) sound(ModRegistry.SCP469_FLAP.get(), center(), 7.0F, 0.95F + random.nextFloat() * 0.1F);
            if (air % 4 == 0) shed(level, at);
        }
        if (air == span - 2) { // gerçek zemin artık yüklü: tam oraya düşsün
            Vec3 to = scene.points()[1];
            BlockPos under = BlockPos.containing(to);
            if (level.isLoaded(under) && !(level.getBlockState(under).getBlock() instanceof BellBlock) && !bellNear(level, under)) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, under.getX(), under.getZ());
                if (Math.abs(y - to.y) < 24) {
                    scene = scene.landingAt(new Vec3(to.x, y, to.z));
                    entityData.set(SCENE, scene.toTag());
                }
            }
        }
        if (t >= scene.length()) land(level);
    }

    private static boolean bellNear(ServerLevel level, BlockPos p) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(0, -1, 0), p.offset(0, 6, 0))) if (level.getBlockState(q).getBlock() instanceof BellBlock) return true;
        return false;
    }

    /** Uçarken tüy döker: gökyüzünden süzülür, bazıları yerde kalır. */
    private void shed(ServerLevel level, Vec3 at) {
        level.sendParticles(ModRegistry.WHITE_FEATHER.get(), at.x, at.y + size() * 0.6, at.z, 5, size() * 0.8, size() * 0.5, size() * 0.8, 0.12);
        if (random.nextInt(3) != 0) return;
        int x = Mth.floor(at.x + random.nextGaussian() * 4), z = Mth.floor(at.z + random.nextGaussian() * 4);
        BlockPos p = new BlockPos(x, 0, z);
        if (level.isLoaded(p)) AngelFeatherBlock.place(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p));
    }

    private void land(ServerLevel level) {
        Vec3 to = scene.points()[1];
        setPos(to);
        setSize(size() * 0.8F); // tüy döke döke küçülmüş
        alert = swell = 0;
        entityData.set(SWELL, 0.0F);
        play(Scene.docile(level.getGameTime()));
        if (Scp469.griefing(level)) {
            double r = size() * 0.95;
            for (BlockPos q : BlockPos.betweenClosed(Mth.floor(to.x - r), Mth.floor(to.y), Mth.floor(to.z - r),
                    Mth.floor(to.x + r), Mth.floor(to.y) + 34, Mth.floor(to.z + r))) {
                if (q.distToCenterSqr(to.x, q.getY() + 0.5, to.z) <= r * r) smash(level, q, false);
            }
        }
        sound(ModRegistry.SCP469_CRASH.get(), center(), 8.0F, 1.0F);
        BlockState ground = level.getBlockState(BlockPos.containing(to.x, to.y - 0.5, to.z));
        if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), to.x, to.y + 0.3, to.z, 120, size(), 0.3, size(), 0.3);
        level.sendParticles(ParticleTypes.CLOUD, to.x, to.y + 0.4, to.z, 40, size() * 0.9, 0.2, size() * 0.9, 0.12);
        level.sendParticles(ModRegistry.WHITE_FEATHER.get(), to.x, to.y + size(), to.z, 60, size(), size() * 0.6, size(), 0.3);
        for (int i = 0; i < 26; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = size() + 0.8 + random.nextDouble() * 5;
            AngelFeatherBlock.placeNear(level, BlockPos.containing(to.x + Math.cos(a) * d, to.y + 1, to.z + Math.sin(a) * d));
        }
        Angels.of(level).remember(this);
        checkRoom(level);
    }

    /** Yolundaki bloğu ezer. Paneller ancak kaçarken yırtılır; düşerken dayanır. */
    private static boolean smash(ServerLevel level, BlockPos p, boolean panels) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || !s.getFluidState().isEmpty()) return false;
        float hard = s.getDestroySpeed(level, p);
        if (hard < 0 || s.getBlock().getExplosionResistance() > 600 || !panels && Scp469.isPanel(s)) return false;
        return level.destroyBlock(p.immutable(), false);
    }

    // ---------------------------------------------------------------- muhafaza

    private void checkRoom(ServerLevel level) {
        BlockPos c = BlockPos.containing(center());
        LongSet found = QuietRoom.around(level, c);
        tight = found != null && !QuietRoom.fits(found, center(), size() * 0.62);
        room = found;
        if (tight && tickCount % 200 == 0) {
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(center()) < 24 * 24) {
                    p.displayClientMessage(Component.translatable("message.scpkorku.scp469_tight").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
                }
            }
        }
    }

    boolean tight() {
        return tight;
    }

    private void contain(ServerLevel level) {
        if (room != null && !tight) {
            open = 0;
            if (swell > 0.05F) quiet = 0;
            else {
                quiet++;
                setSizeSlowly(size() - 0.00004F); // sessizlikte büzülür
            }
            if (!contained && quiet >= Scp469.SETTLE) {
                contained = true;
                CaseFiles.contain(level.getServer(), Scp469.ID);
                sound(ModRegistry.SCP469_RUSTLE.get(), center(), 1.2F, 0.7F);
            }
        } else {
            quiet = 0;
            if (contained && ++open >= Scp469.OPEN_LIMIT) { // odası açık bırakıldı
                contained = false;
                open = 0;
                CaseFiles.breach(level.getServer(), Scp469.ID);
            }
        }
    }

    /** Bu çanı odasının içinden (ya da dibinden) duydu mu? */
    boolean hearsBell(BlockPos bell) {
        return room == null || room.contains(bell.asLong()) || bell.distToCenterSqr(center()) < Scp469.ROOM_BELL * Scp469.ROOM_BELL;
    }

    @Nullable
    LongSet room() {
        return room;
    }

    // ---------------------------------------------------------------- ışık

    /** Koro yükseldikçe çevresi ağarır: ortasında görünmez bir ışık bloğu durur. */
    private void light(ServerLevel level) {
        if (tickCount % 5 != 0) return;
        boolean still = phase() == Scene.Phase.REST;
        int want = still ? Math.round(swell * 11) : 0;
        BlockPos at = BlockPos.containing(center());
        if (lamp != null && (want == 0 || !lamp.equals(at))) dark(level);
        if (want == 0) return;
        BlockState s = level.getBlockState(at);
        if (!s.isAir() && !s.is(Blocks.LIGHT)) return;
        if (s.is(Blocks.LIGHT) && s.getValue(LightBlock.LEVEL) == want) return;
        level.setBlock(at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, want), 3);
        lamp = at;
    }

    private void dark(ServerLevel level) {
        if (lamp != null && level.getBlockState(lamp).is(Blocks.LIGHT)) level.setBlock(lamp, Blocks.AIR.defaultBlockState(), 3);
        lamp = null;
    }

    private void sound(SoundEvent event, Vec3 at, float volume, float pitch) {
        level().playSound(null, at.x, at.y, at.z, event, SoundSource.HOSTILE, volume, pitch);
    }

    // ---------------------------------------------------------------- varlık

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        Vec3 p = scene.phase() == Scene.Phase.SEIZE ? scene.victimAt(age) : center();
        move.accept(passenger, p.x, p.y, p.z);
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean canRiderInteract() {
        return false;
    }

    /** Vanilla, tek oyuncu taşıyan varlığı oyuncunun atı sanıp onunla birlikte siler. Bu bir at değil. */
    @Override
    public boolean hasExactlyOnePlayerPassenger() {
        return false;
    }

    /** Vurmak yaralamaz; yalnız ses çıkarır ve onu besler. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() == null) return super.hurt(source, amount);
        if (level() instanceof ServerLevel level && phase() == Scene.Phase.REST) {
            Vec3 at = source.getSourcePosition() != null ? source.getSourcePosition() : center();
            hear(level, at, 0.16F, 60, source.getEntity() instanceof LivingEntity l ? l : null);
            setSizeSlowly(size() + 0.02F);
            level.sendParticles(ModRegistry.WHITE_FEATHER.get(), center().x, center().y, center().z, 3, size() * 0.6, size() * 0.5, size() * 0.6, 0.05);
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved() && phase() != Scene.Phase.FLIGHT;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public void move(MoverType type, Vec3 by) {}

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean ignoreExplosion() {
        return true;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public boolean isInWall() {
        return false;
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(size() * (phase() == Scene.Phase.FLIGHT ? 4.0 : 2.2));
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double sqr) {
        return sqr < 224 * 224;
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        if (level() instanceof ServerLevel) Angels.join(this);
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (level() instanceof ServerLevel) Angels.leave(this);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel level && reason.shouldDestroy()) {
            dark(level);
            if (contained) CaseFiles.breach(level.getServer(), Scp469.ID);
            Angels.of(level).forget(getUUID());
        }
        super.remove(reason);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(SIZE, tag.contains("Size") ? tag.getFloat("Size") : Scp469.SIZE_START);
        setVoices(tag.getInt("Voices"));
        alert = tag.getFloat("Alert");
        swell = tag.getFloat("Swell");
        entityData.set(SWELL, swell);
        contained = tag.getBoolean("Contained");
        quiet = tag.getInt("Quiet");
        entityData.set(HOME, tag.getBoolean("Home"));
        lastSeen = tag.contains("Seen") ? tag.getLong("Seen") : -1;
        lamp = tag.contains("Lamp") ? BlockPos.of(tag.getLong("Lamp")) : null;
        if (tag.contains("Scene")) {
            scene = Scene.of(tag.getCompound("Scene"));
            entityData.set(SCENE, tag.getCompound("Scene").copy());
        }
        refreshDimensions();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Size", size());
        tag.putInt("Voices", voices());
        tag.putFloat("Alert", alert);
        tag.putFloat("Swell", swell);
        tag.putBoolean("Contained", contained);
        tag.putInt("Quiet", quiet);
        tag.putBoolean("Home", home());
        tag.putLong("Seen", lastSeen);
        if (lamp != null) tag.putLong("Lamp", lamp.asLong());
        tag.put("Scene", scene.toTag());
    }

    /** {@code /scp469 status} */
    List<String> describe() {
        return List.of(
                String.format(java.util.Locale.ROOT, "phase=%s age=%.0f pos=%.1f %.1f %.1f", phase(), age, getX(), getY(), getZ()),
                String.format(java.util.Locale.ROOT, "alert=%.3f swell=%.3f armed=%d size=%.3f voices=%d", alert, swell, armed, size(), voices()),
                String.format("sealed=%s tight=%s contained=%s quiet=%d cells=%d", room != null, tight, contained, quiet, room == null ? 0 : room.size()));
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
