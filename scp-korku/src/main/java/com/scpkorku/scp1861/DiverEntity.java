package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import com.scpkorku.scp3000.Amnesia;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * SCP-1861-B: baştan ayağa dalgıç giysili, havasını nereden aldığı belli olmayan şey.
 * <ul>
 *   <li>Giysisi kırılmaz: hiçbir silah onu öldürmez. Vurmak yalnızca sendeletir ve tuttuğunu bıraktırır.</li>
 *   <li>Kanlı yağmurun dışında hızla yorulur, yığılıp kalır. Yağmur dinince suya dönüşür.</li>
 *   <li>Ne yapacağını huyu belirler ({@link Mood}, {@link DiverGoal}).</li>
 * </ul>
 */
public class DiverEntity extends PathfinderMob {
    public enum Mood {
        /** Sakince ikna etmeye çalışır. */
        CALM(0.305, 26),
        /** Yalvarır, ağlamaklıdır, dibinden ayrılmaz. */
        PLEAD(0.32, 26),
        /** Birkaç kez uyarır, sonra yakalayıp denizaltıya sürükler. Ahşap kapıyı kırar. */
        FORCE(0.335, 22),
        /** Dört ayak üstünde koşar, köpek gibi havlar. */
        DOG(0.36, 14),
        /** Emekler, bebek gibi ağlar; ağlaması zorbaları kızdırır. */
        BABY(0.2, 12);

        final double speed;
        final int weight;

        Mood(double speed, int weight) {
            this.speed = speed;
            this.weight = weight;
        }

        /** Konuşabilenler. Diğerleri artık insan değil. */
        public boolean speaks() {
            return this == CALM || this == PLEAD || this == FORCE;
        }

        public boolean crawls() {
            return this == DOG || this == BABY;
        }

        static Mood random(RandomSource random) {
            int roll = random.nextInt(100);
            for (Mood m : values()) {
                roll -= m.weight;
                if (roll < 0) return m;
            }
            return CALM;
        }
    }

    /** Denizaltının içindeki görevi; dışarıda null. */
    enum Crew {
        /** Giysiyi getirir. */
        GIVER,
        /** Bölmesinde durur, geçene bakar. */
        WATCHER
    }

    /** Tek başına tutan dalgıcın elinden kurtulmak için gereken vuruş. İkinci bir el uzandıysa kurtuluş yoktur. */
    private static final int ESCAPE_HITS = 6;
    /** Yağmursuz kalınca bu kadar sonra yığılır. */
    private static final int DRY_LIMIT = 5 * 20;
    /** Yığıldıktan bu kadar sonra suya dönüşür. */
    private static final int DRY_VANISH = 60 * 20;

    private static final byte EVENT_SPEAK = 100;
    private static final byte EVENT_STAGGER = 101;

    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(DiverEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> INERT = SynchedEntityData.defineId(DiverEntity.class, EntityDataSerializers.BOOLEAN);
    /** Kolunu uzatıyor: yakalamak üzere ya da kucak istiyor. */
    private static final EntityDataAccessor<Boolean> REACHING = SynchedEntityData.defineId(DiverEntity.class, EntityDataSerializers.BOOLEAN);

    /** Suda ne yapıyor: {@link #LAND}, {@link #GLIDE} ya da {@link #TREAD}. */
    private static final EntityDataAccessor<Byte> SWIM = SynchedEntityData.defineId(DiverEntity.class, EntityDataSerializers.BYTE);
    static final byte LAND = 0;
    private static final EntityDataAccessor<Optional<UUID>> FACE = SynchedEntityData.defineId(DiverEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    /** Su altında yatay süzülüyor. */
    static final byte GLIDE = 1;
    /** Suda dimdik duruyor; yalnızca başlığı dışarıda. */
    static final byte TREAD = 2;
    /** Duvara tırmanıyor. */
    static final byte CLIMB = 3;

    private static final EntityDimensions CRAWLING = EntityDimensions.scalable(0.7F, 1.05F);

    /** Aynı oyuncuya aynı anda birkaç dalgıç konuşmasın. */
    private static final Map<UUID, Long> LAST_SPOKEN = new HashMap<>();
    /** Oyuncunun son duyduğu sözler. */
    private static final Map<UUID, Deque<String>> RECENT = new HashMap<>();

    private static boolean heardLately(List<ServerPlayer> players, String line) {
        return players.stream().anyMatch(p -> RECENT.containsKey(p.getUUID()) && RECENT.get(p.getUUID()).contains(line));
    }

    // registerGoals üst sınıfın kurucusunda çağrılır; burada ilk değer verilirse silinir.
    private DiverGoal goal;
    @Nullable
    private Crew crew;
    private int dryTicks;
    private int stagger;
    private int struggle;
    private long lastStruggle;
    private int blows;
    /** Zorbayı durmadan vurarak yerinde tutmak olmaz: bu ana kadar sendelemez. */
    private long steadyUntil;
    @Nullable
    private Vec3 swimDest;
    private double swimSpeed;
    private boolean swimAsked;
    /** Bıraktıktan sonra yeniden yakalayana kadar geçecek süre. */
    int grabCooldown;
    boolean recruit;
    @Nullable
    private BloodRain.Lost identity;

    // İstemcideki duruşlar
    public int speakTicks;
    public int staggerTicks;
    public float inertAnim, inertAnimO;
    public float reachAnim, reachAnimO;
    public float swimAnim, swimAnimO;
    /** Başlığın içindeki solgun ışık; yalnızca sudayken görünür. */
    public float glowAnim, glowAnimO;
    private int pourTicks;
    private boolean wasWet;

    public DiverEntity(EntityType<? extends DiverEntity> type, Level level) {
        super(type, level);
        setMaxUpStep(1.0F);
        setPathfindingMalus(BlockPathTypes.WATER, 0.0F);
        setPathfindingMalus(BlockPathTypes.WATER_BORDER, 0.0F);
        setPathfindingMalus(BlockPathTypes.DOOR_WOOD_CLOSED, 0.0F);
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
            nav.setCanFloat(true);
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(ForgeMod.SWIM_SPEED.get(), 3.5);
    }

    public static DiverEntity spawn(ServerLevel level, Vec3 pos, Mood mood) {
        DiverEntity diver = new DiverEntity(ModRegistry.DIVER.get(), level);
        diver.setMood(mood);
        diver.moveTo(pos.x, pos.y, pos.z, level.random.nextFloat() * 360.0F, 0.0F);
        level.addFreshEntity(diver);
        // Suyun altında sessizce belirir.
        if (!level.isWaterAt(BlockPos.containing(pos).above())) level.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 1.0, pos.z, 30, 0.4, 0.7, 0.4, 0.1);
        return diver;
    }

    /** Bir zamanlar oyuncuydu: adı üstünde, yüzü başlığın camında. */
    void become(BloodRain.Lost who) {
        identity = who;
        entityData.set(FACE, Optional.of(who.id()));
        setCustomName(Component.literal(who.name())); // Yalnızca ona bakınca görünür.
    }

    /** Başlığın camından görünen yüzün sahibi. */
    public Optional<UUID> getFace() {
        return entityData.get(FACE);
    }

    /** Karşısındakine kendi adıyla konuşur; eski kendisine başka şeyler söyler. */
    boolean speakPersonally(Player to) {
        if (!knows(to)) return false;
        return identity.id().equals(to.getUUID()) ? say("self", identity.keepsake() == null ? 7 : 8) : say("friend", 6);
    }

    /** Adını taşıyan dalgıç, hafıza silici iksir içmiş birini tanımaz; ona öteki dalgıçlar gibi davranır. */
    boolean knows(Player to) {
        return identity != null && !Amnesia.isStranger(to);
    }

    boolean hasIdentity() {
        return identity != null;
    }

    /** Az önce denizaltına götürülen köylü: ilk sözü kendisine dairdir. */
    void recruit() {
        recruit = true;
    }

    static void spawnCrew(ServerLevel level, Vec3 pos, Crew crew, Mood mood, float yaw) {
        DiverEntity diver = new DiverEntity(ModRegistry.DIVER.get(), level);
        diver.crew = crew;
        diver.setMood(mood);
        diver.moveTo(pos.x, pos.y, pos.z, yaw, 0.0F);
        diver.yBodyRot = diver.yHeadRot = yaw;
        level.addFreshEntity(diver);
    }

    @Nullable
    Crew getCrew() {
        return crew;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this) {
            @Override
            public boolean canUse() {
                return crew == null && entityData.get(SWIM) == LAND && super.canUse();
            }
        });
        goalSelector.addGoal(1, new BreakDoorGoal(this, 240, d -> true) {
            @Override
            public boolean canUse() {
                return getMood() == Mood.FORCE && !isHolding() && super.canUse();
            }
        });
        goal = new DiverGoal(this);
        goalSelector.addGoal(2, goal);
        goalSelector.addGoal(2, new CrewGoal(this));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(MOOD, (byte) 0);
        entityData.define(INERT, false);
        entityData.define(REACHING, false);
        entityData.define(SWIM, LAND);
        entityData.define(FACE, Optional.empty());
    }

    public Mood getMood() {
        return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)];
    }

    public void setMood(Mood mood) {
        entityData.set(MOOD, (byte) mood.ordinal());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(mood.speed);
        refreshDimensions();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOOD.equals(key) || INERT.equals(key) || SWIM.equals(key)) refreshDimensions();
    }

    public boolean isInert() {
        return entityData.get(INERT);
    }

    public boolean isReaching() {
        return entityData.get(REACHING);
    }

    void setReaching(boolean reaching) {
        entityData.set(REACHING, reaching);
    }

    public boolean isHolding() {
        return !isRemoved() && getFirstPassenger() instanceof Player;
    }

    boolean isStaggered() {
        return stagger > 0;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return isInert() || isGliding() || getMood().crawls() ? CRAWLING : super.getDimensions(pose);
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return size.height * 0.87F;
    }

    // ------------------------------------------------------------------ yağmur, yorulma, yok olma

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) clientTick();
    }

    @Override
    public void aiStep() {
        updateSwingTime(); // Vanilla bunu yalnızca canavarlarda yapar; yoksa kol sallama hareketi oynamaz.
        super.aiStep();
        if (!level().isClientSide && !isRemoved()) serverTick((ServerLevel) level());
    }

    /** customServerAiStep'te olamaz: sendelerken ve yığılmışken ({@link #isImmobile}) o hiç çağrılmaz, sayaçlar donar. */
    private void serverTick(ServerLevel level) {
        if (stagger > 0) {
            stagger--;
            keepSwimming();
        }
        if (grabCooldown > 0) grabCooldown--;
        if (!swimAsked) entityData.set(SWIM, LAND);
        swimAsked = false;
        // Tutulan gittiyse (öldü, oyundan çıktı) yardımcılar da bırakır.
        if (isVehicle() && !isHolding()) ejectPassengers();
        if (crew != null) return;

        if (BloodRain.get(level).covers(level, getX(), getZ())) {
            if (dryTicks > 0) dryTicks -= 2;
            if (isInert() && dryTicks <= 0) entityData.set(INERT, false);
            if (dryTicks > DRY_LIMIT) dryTicks = DRY_LIMIT;
        } else {
            dryTicks++;
            if (dryTicks >= DRY_LIMIT && !isInert()) {
                ejectPassengers();
                getNavigation().stop();
                setReaching(false);
                entityData.set(INERT, true);
                playSound(ModRegistry.SCP1861_COLLAPSE.get(), 1.0F, 1.0F);
            }
            if (dryTicks >= DRY_VANISH) vanish();
        }

        // Kimsenin yakınında olmayan dalgıç sise karışır.
        if (tickCount % 100 == 0 && level.getNearestPlayer(this, 96.0) == null) discard();
    }

    /** Giysi boşalır: su boşanır, geriye bir şey kalmaz. */
    public void vanish() {
        if (!(level() instanceof ServerLevel level) || isRemoved()) return;
        ejectPassengers();
        double h = getBbHeight() * 0.5;
        level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + h, getZ(), 120, 0.35, h, 0.35, 0.2);
        level.sendParticles(ParticleTypes.FALLING_WATER, getX(), getY() + h, getZ(), 60, 0.3, h * 0.8, 0.3, 0.0);
        level.sendParticles(ModRegistry.BLOOD_SPLASH.get(), getX(), getY() + h, getZ(), 40, 0.3, h * 0.8, 0.3, 0.1);
        playSound(ModRegistry.SCP1861_VANISH.get(), 1.0F, 1.0F);
        // Suyla birlikte içindekiler de dökülür.
        if (crew == null) {
            RemainsEntity.spill(level, position().add(0.0, getBbHeight() * 0.8, 0.0), Vec3.directionFromRotation(0.0F, yBodyRot), null, 4, RemainsEntity.DIVER_LIFE);
        }
        discard();
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || isInert() || stagger > 0;
    }

    // ------------------------------------------------------------------ yüzme

    /** @param surface suyun üstündeki ilk boş bloğun yüksekliği */
    record Water(int surface, int depth) {}

    public boolean isGliding() {
        return entityData.get(SWIM) == GLIDE;
    }

    boolean isSwimmingFreely() {
        return isGliding() || entityData.get(SWIM) == TREAD;
    }

    public boolean isClimbing() {
        return entityData.get(SWIM) == CLIMB;
    }

    /** Bulunduğu yerdeki su; suda değilse null. */
    @Nullable
    Water water() {
        BlockPos.MutableBlockPos p = blockPosition().mutable();
        if (!level().getFluidState(p).is(FluidTags.WATER)) return null;
        while (p.getY() < level().getMaxBuildHeight() && level().getFluidState(p).is(FluidTags.WATER)) p.move(0, 1, 0);
        int surface = p.getY(), depth = 0;
        while (depth < 24 && level().getFluidState(p.move(0, -1, 0)).is(FluidTags.WATER)) depth++;
        return new Water(surface, depth);
    }

    /** Bu tick'te yürümek yerine yüzsün. Her tick yeniden istenmezse yürümeye döner. */
    void swim(byte mode, Vec3 dest, double speed) {
        entityData.set(SWIM, mode);
        swimDest = dest;
        swimSpeed = speed;
        swimAsked = true;
        getNavigation().stop();
    }

    void keepSwimming() {
        swimAsked = isSwimmingFreely();
    }

    /** Bu tick'te önündeki duvara tırmansın. */
    void climb(Vec3 dest) {
        entityData.set(SWIM, CLIMB);
        swimDest = dest;
        swimAsked = true;
    }

    private int slideOut;

    private void climbTravel(Vec3 dest) {
        Vec3 to = dest.subtract(position());
        if (to.lengthSqr() < 1.0E-4) {
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            return;
        }
        double flat = to.horizontalDistance(), k = flat < 0.05 ? 0.0 : Math.min(0.12, flat) / flat;
        // Tutunacak bir yüzey yoksa düşer.
        boolean wall = !level().noCollision(this, getBoundingBox().inflate(0.15, 0.0, 0.15));
        double up = !wall ? Math.max(getDeltaMovement().y - 0.08, -0.8) : to.y > -0.05 ? 0.085 : 0.0;
        if (isInWater()) {
            // Suda batmaz, yükselir. Direğin ya da iskelenin altına geldiyse önce yana çıkar.
            up = 0.1;
            if (verticalCollision && !verticalCollisionBelow) slideOut = 30;
            if (slideOut > 0 || flat < 1.0) {
                double a = flat < 0.1 ? getId() * 2.4 : Math.atan2(-to.z, -to.x);
                to = new Vec3(Math.cos(a), to.y, Math.sin(a));
                k = 0.12;
            } else if (flat < 1.25) {
                k = 0.0;
            }
        }
        if (slideOut > 0) slideOut--;
        setDeltaMovement(to.x * k, up, to.z * k);
        move(MoverType.SELF, getDeltaMovement());
        resetFallDistance();
        if (flat > 0.3) {
            setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F, 12.0F));
            yBodyRot = getYRot();
        }
        if (wall && tickCount % 9 == 0) playSound(ModRegistry.SCP1861_STEP.get(), 0.5F, 0.7F + random.nextFloat() * 0.2F);
        calculateEntityAnimation(true);
    }

    private void swimTravel(Vec3 dest) {
        Vec3 to = dest.subtract(position());
        double flat = to.horizontalDistance();
        Vec3 want = Vec3.ZERO;
        if (stagger <= 0) {
            double k = flat < 0.05 ? 0.0 : Math.min(swimSpeed, flat) / flat;
            want = new Vec3(to.x * k, Mth.clamp(to.y * 0.12, -0.12, 0.08), to.z * k);
        }
        setDeltaMovement(getDeltaMovement().lerp(want, 0.14));
        move(MoverType.SELF, getDeltaMovement());
        if (flat > 0.3) {
            setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F, 7.0F));
            yBodyRot = getYRot();
        }
        calculateEntityAnimation(false);
    }

    @Override
    public void travel(Vec3 input) {
        if (!level().isClientSide && isSwimmingFreely() && swimDest != null && isInWater() && !isInert()) {
            swimTravel(swimDest);
            return;
        }
        if (!level().isClientSide && isClimbing() && swimDest != null && stagger <= 0 && !isInert()) {
            climbTravel(swimDest);
            return;
        }
        // Kuruyunca ağırlaşır.
        if (!level().isClientSide && isEffectiveAi()) {
            float slow = 1.0F - 0.7F * Mth.clamp((float) dryTicks / DRY_LIMIT, 0.0F, 1.0F);
            input = input.scale(slow);
        }
        super.travel(input);
    }

    // ------------------------------------------------------------------ konuşma

    private static boolean namedNear(ServerLevel level, Player p) {
        return !level.getEntitiesOfClass(DiverEntity.class, p.getBoundingBox().inflate(14.0), d -> d.hasIdentity() && d.distanceToSqr(p) < 14 * 14).isEmpty();
    }

    /** Yakındaki oyunculara rastgele bir söz söyler. Yakında az önce konuşulduysa susar. */
    boolean say(String group, int lines) {
        // Aynı sözü başka bir dalgıçtan da art arda duymasın.
        ServerLevel level = (ServerLevel) level();
        long now = level.getGameTime();
        boolean heard = false;
        List<ServerPlayer> near = level.getPlayers(p -> p.distanceToSqr(this) < 14 * 14);
        int pick = random.nextInt(lines);
        for (int i = 0; i < lines && heardLately(near, group + pick); i++) pick = (pick + 1) % lines;
        // Olan bitene dair sözler sohbet kadar beklemez.
        int gap = switch (group) {
            case "calm", "plead", "force", "door", "aboard", "answer", "suit", "mate", "self", "friend" -> Scp1861.TALK_EVERY;
            default -> 40;
        };
        Object[] about = identity == null ? new Object[0] : new Object[]{identity.name(), identity.keepsake() == null ? "" : identity.keepsake()};
        Component line = Component.translatable("diver.scpkorku." + group + "." + pick, about)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        for (ServerPlayer p : near) {
            Long last = LAST_SPOKEN.get(p.getUUID());
            // Yanında eski bir oyuncu varken ötekiler sözü ona bırakır; yoksa sesi kalabalıkta hiç duyulmaz.
            int wait = gap == Scp1861.TALK_EVERY && identity == null && namedNear(level, p) ? gap + 40 : gap;
            if (last != null && now >= last && now - last < wait) continue;
            LAST_SPOKEN.put(p.getUUID(), now);
            Deque<String> recent = RECENT.computeIfAbsent(p.getUUID(), id -> new ArrayDeque<>());
            recent.addLast(group + pick);
            while (recent.size() > 14) recent.removeFirst();
            p.sendSystemMessage((identity == null ? Component.translatable("diver.scpkorku.format", line)
                    : Component.translatable("diver.scpkorku.named", identity.name(), line)).withStyle(ChatFormatting.DARK_AQUA));
            heard = true;
        }
        if (heard) {
            level.broadcastEntityEvent(this, EVENT_SPEAK);
            playSound(ModRegistry.SCP1861_SPEAK.get(), 1.0F, 0.9F + random.nextFloat() * 0.15F);
        }
        return heard;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || isInert() || isHolding()) return InteractionResult.PASS;
        if (crew == Crew.GIVER && player instanceof ServerPlayer p) {
            Voyage voyage = SubmarineInterior.get(p.serverLevel()).voyageAt(getZ());
            if (voyage != null && voyage.needsSuit(p)) {
                voyage.markGiven(p);
                ItemStack suit = new ItemStack(ModRegistry.DIVING_SUIT.get());
                if (!p.getInventory().add(suit)) p.drop(suit, false);
                playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 1.0F, 0.6F);
                p.displayClientMessage(Component.translatable("message.scpkorku.sub_suit").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
                LAST_SPOKEN.remove(p.getUUID());
                say("given", 3);
                return InteractionResult.SUCCESS;
            }
        }
        if (Returned.is(player) && getMood().speaks()) {
            if (!level().isClientSide) say("mate", 8);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!level().isClientSide) {
            switch (getMood()) {
                case CALM, PLEAD -> {
                    if (!speakPersonally(player)) say("answer", 6);
                }
                case FORCE -> say("force", 6);
                default -> playAmbientSound();
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // ------------------------------------------------------------------ yakalama

    /** Yakında bir bebek ağlıyor: zorbanın sabrı azalır. */
    void hurry() {
        goal.hurry();
    }

    void grab(Player player) {
        if (player.startRiding(this, true)) {
            struggle = 0;
            setReaching(false);
            playSound(ModRegistry.SCP1861_GRAB.get(), 1.0F, 1.0F);
            say("drag", 5);
        }
    }

    /** Birini tutana yardım eden, ona yapışmış dalgıç sayısı. */
    int helpers() {
        return (int) getPassengers().stream().filter(e -> e instanceof DiverEntity).count();
    }

    /** Bir el daha uzanır: bundan sonra tutulan kendi başına kurtulamaz. */
    void join(DiverEntity helper) {
        if (!isHolding() || helpers() >= 3 || !helper.startRiding(this, true)) return;
        helper.getNavigation().stop();
        helper.setMood(Mood.FORCE);
        helper.setReaching(true);
        playSound(ModRegistry.SCP1861_GRAB.get(), 1.0F, 0.85F);
        if (helpers() == 1 && getFirstPassenger() instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.scpkorku.diver_grab_more").withStyle(ChatFormatting.DARK_RED), true);
        }
    }

    /** Bota, vagona kendiliğinden binmez. */
    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    void release(int cooldown) {
        ejectPassengers();
        grabCooldown = cooldown;
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean canRiderInteract() {
        return true;
    }

    @Override
    public boolean canBeRiddenUnderFluidType(net.minecraftforge.fluids.FluidType type, Entity rider) {
        return true;
    }

    /** Yakaladığını önünde, ayakları yerde sürüklenir halde tutar. */
    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        if (!hasPassenger(rider)) return;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        if (rider instanceof DiverEntity helper) {
            // Yardımcılar tutulanın iki yanına ve önüne geçer, yüzleri ona dönük.
            int n = getPassengers().indexOf(rider);
            double ahead = n == 3 ? 1.55 : 0.95, side = n == 1 ? 0.8 : n == 2 ? -0.8 : 0.0;
            double hx = getX() - Mth.sin(yaw) * ahead + Mth.cos(yaw) * side, hz = getZ() + Mth.cos(yaw) * ahead + Mth.sin(yaw) * side;
            move.accept(helper, hx, getY(), hz);
            double tx = getX() - Mth.sin(yaw) * 0.7 - hx, tz = getZ() + Mth.cos(yaw) * 0.7 - hz;
            float face = (float) (Mth.atan2(tz, tx) * Mth.RAD_TO_DEG) - 90.0F;
            helper.setYRot(face);
            helper.yBodyRot = helper.yHeadRot = face;
            return;
        }
        double x = getX() - Mth.sin(yaw) * 0.7, z = getZ() + Mth.cos(yaw) * 0.7;
        double y = getY() + 0.1;
        AABB box = rider.getDimensions(rider.getPose()).makeBoundingBox(x, y, z).deflate(0.02);
        if (level().getBlockCollisions(rider, box).iterator().hasNext()) {
            x = getX();
            z = getZ();
        }
        move.accept(rider, x, y, z);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(net.minecraft.world.entity.LivingEntity rider) {
        return rider.position();
    }

    // ------------------------------------------------------------------ vurulma

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            vanish();
            return true;
        }
        if (level().isClientSide || isRemoved() || source.getEntity() == null) return false;

        long now = level().getGameTime();
        if (now - lastStruggle < 5) return false;
        lastStruggle = now;
        playSound(ModRegistry.SCP1861_CLANG.get(), 0.9F, 0.9F + random.nextFloat() * 0.2F);
        if (isInert() || crew != null) return false;

        if (getVehicle() instanceof DiverEntity holder) {
            // Yardımcıyı yalnızca dışarıdan biri sökebilir.
            if (source.getEntity() == holder.getFirstPassenger()) holder.tellHopeless();
            else if (++blows % 3 == 0) {
                stopRiding();
                grabCooldown = 5 * 20;
                stagger(3 * 20);
            }
            return false;
        }
        if (isHolding() && helpers() > 0) {
            if (source.getEntity() == getFirstPassenger()) tellHopeless();
            else if (++struggle % 3 == 0 && getPassengers().get(getPassengers().size() - 1) instanceof DiverEntity helper) {
                helper.stopRiding();
                helper.grabCooldown = 5 * 20;
                helper.stagger(3 * 20);
            }
            return false;
        }
        if (isHolding()) {
            struggle += source.getEntity() == getFirstPassenger() ? 1 : 2;
            if (struggle >= ESCAPE_HITS) {
                release(7 * 20);
                stagger(3 * 20);
            }
            return false;
        }

        Entity attacker = source.getEntity();
        if (isClimbing()) {
            // Tutunduğu yerden düşer.
            stagger(22);
        } else if (getMood() != Mood.FORCE || now >= steadyUntil) {
            knockback(0.35, attacker.getX() - getX(), attacker.getZ() - getZ());
            stagger(12);
            steadyUntil = now + 50;
        }
        if (attacker instanceof Player && ++blows >= 3 && (getMood() == Mood.CALM || getMood() == Mood.PLEAD)) {
            LAST_SPOKEN.clear();
            setMood(Mood.FORCE);
            say("turn", 3);
        }
        // Vurulan zorbanın sabrı birkaç saniyede biter.
        if (attacker instanceof Player && getMood() == Mood.FORCE) goal.provoke();
        return false;
    }

    private void tellHopeless() {
        if (getFirstPassenger() instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.scpkorku.diver_hopeless").withStyle(ChatFormatting.DARK_RED), true);
        }
    }

    private void stagger(int ticks) {
        stagger = Math.max(stagger, ticks);
        getNavigation().stop();
        level().broadcastEntityEvent(this, EVENT_STAGGER);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SPEAK) speakTicks = 45;
        else if (id == EVENT_STAGGER) staggerTicks = 14;
        else super.handleEntityEvent(id);
    }

    // ------------------------------------------------------------------ istemci

    private void clientTick() {
        if (speakTicks > 0) speakTicks--;
        if (staggerTicks > 0) staggerTicks--;
        inertAnimO = inertAnim;
        inertAnim = Mth.approach(inertAnim, isInert() ? 1.0F : 0.0F, 0.06F);
        reachAnimO = reachAnim;
        reachAnim = Mth.approach(reachAnim, isReaching() || isHolding() ? 1.0F : 0.0F, 0.12F);

        swimAnimO = swimAnim;
        swimAnim = Mth.approach(swimAnim, isGliding() ? 1.0F : 0.0F, 0.07F);
        glowAnimO = glowAnim;
        glowAnim = Mth.approach(glowAnim, isSwimmingFreely() ? 1.0F : 0.0F, 0.05F);
        if (isGliding()) wake();
        // Sudan çıkınca giysisinden oluk oluk su boşanır.
        boolean wet = isInWater();
        if (wasWet && !wet) pourTicks = 70;
        wasWet = wet;
        if (pourTicks > 0) {
            for (int i = pourTicks-- / 14; i >= 0; i--) {
                level().addParticle(ParticleTypes.FALLING_WATER, getRandomX(0.6), getY() + random.nextDouble() * getBbHeight(), getRandomZ(0.6), 0.0, 0.0, 0.0);
            }
        }

        // Giysisinden hiç durmadan su damlar.
        if (random.nextInt(isInert() ? 12 : 3) == 0) {
            level().addParticle(random.nextInt(3) == 0 ? ModRegistry.BLOOD_SPLASH.get() : ParticleTypes.FALLING_WATER,
                    getRandomX(0.6), getY() + random.nextDouble() * getBbHeight() * 0.8 + 0.2, getRandomZ(0.6), 0.0, 0.0, 0.0);
        }
    }

    /** Su altında ilerlerken yüzeyde bıraktığı iz ve başlığından çıkan kabarcıklar. */
    private void wake() {
        Water water = water();
        if (water == null) return;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw), y = water.surface() - 0.08;
        if (water.surface() - getY() < 3.5) {
            for (int side = -1; side <= 1; side += 2) {
                double back = random.nextDouble() * 1.6, out = side * (0.15 + back * 0.45);
                level().addParticle(ParticleTypes.SPLASH, getX() + fx * (0.9 - back) - fz * out, y, getZ() + fz * (0.9 - back) + fx * out, 0.0, 0.0, 0.0);
            }
        }
        if (random.nextInt(2) == 0) {
            level().addParticle(ParticleTypes.BUBBLE, getX() + fx * 0.9, getY() + 0.5, getZ() + fz * 0.9,
                    (random.nextDouble() - 0.5) * 0.1, 0.12, (random.nextDouble() - 0.5) * 0.1);
        }
    }

    // ------------------------------------------------------------------ sesler

    @Override
    public int getAmbientSoundInterval() {
        return switch (getMood()) {
            case DOG -> 50;
            case BABY -> 110;
            default -> 80;
        };
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        if (isInert()) return null;
        return switch (getMood()) {
            case DOG -> ModRegistry.SCP1861_BARK.get();
            case BABY -> ModRegistry.SCP1861_CRY.get();
            default -> ModRegistry.SCP1861_BREATH.get();
        };
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ModRegistry.SCP1861_STEP.get(), getMood().crawls() ? 0.35F : 0.6F, 0.9F + random.nextFloat() * 0.2F);
    }

    // ------------------------------------------------------------------ genel

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }
}
