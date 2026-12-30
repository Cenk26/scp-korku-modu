package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;

/**
 * SCP-3000'in başı: gerçek, öldürülemeyen bir varlık. Yuvasının ağzında pusuda bekler; suyun içinde
 * {@link Scp3000#STRIKE_RANGE} içine gireni karanlıktan yakalar, yuvaya çeker ve yutar. Vurulursa birkaç saniye
 * yuvanın içine çekilir. Kaydedilmez: {@link Scp3000Events} oyuncu yaklaşınca yeniden koyar.
 */
public class HeadEntity extends Entity {
    /** FED: köylü yedi, {@link Scp3000#FED_TICKS} boyunca tok; avlanmaz, solungaçlarından Y-909 sızar. */
    public enum State { REST, WARN, STRIKE, DRAG, SWALLOW, RETREAT, RETURN, FED }

    /** Kafanın ortasının ayak hizasından yüksekliği ve ağzın ucunun ortadan uzaklığı (model 4,5 kat büyütülür). */
    public static final double CENTER = 1.6, MOUTH = 3.6;

    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(HeadEntity.class, EntityDataSerializers.BYTE);

    private Vec3 home = Vec3.ZERO;
    private float homeYaw;
    /** Durumun başından beri geçen tick; istemcide durum değişince sıfırlanır. */
    private int age;
    private int cooldown;
    /** Bu beslenmede sızan jöle öbeği. */
    private int jelly;
    @Nullable
    private LivingEntity target;

    public HeadEntity(EntityType<? extends HeadEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public static HeadEntity at(Level level, Body body) {
        HeadEntity head = new HeadEntity(ModRegistry.SCP3000_HEAD.get(), level);
        head.home = body.home();
        head.homeYaw = body.yaw();
        head.moveTo(body.home().x, body.home().y, body.home().z, body.yaw(), 0.0F);
        return head;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(STATE, (byte) State.REST.ordinal());
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    public int stateAge() {
        return age;
    }

    private void setState(State state) {
        entityData.set(STATE, (byte) state.ordinal());
        age = 0;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) age = 0;
    }

    // ------------------------------------------------------------------ davranış

    @Override
    public void tick() {
        super.tick();
        age++;
        if (level().isClientSide) {
            if (state() == State.FED) seepParticles();
            return;
        }
        if (cooldown > 0) cooldown--;
        switch (state()) {
            case REST -> rest();
            case WARN -> warn();
            case STRIKE -> strike();
            case DRAG -> drag();
            case SWALLOW -> swallow();
            case RETREAT -> {
                glide(home.subtract(forward(homeYaw, 0).scale(3.5)), 0.35);
                turn(homeYaw, 0.0F, 6.0F);
                if (age > 70 + random.nextInt(40)) setState(State.RETURN);
            }
            case RETURN -> {
                turn(homeYaw, 0.0F, 8.0F);
                if (glide(home, 0.45)) setState(State.REST);
            }
            case FED -> fed();
        }
    }

    /** Pusu: hafifçe sallanır, yaklaşana bakar; menzile ve görüşe gireni seçer. */
    private void rest() {
        double bob = Math.sin(tickCount * 0.035) * 0.15;
        glide(home.add(0.0, bob, 0.0), 0.05);
        Player near = level().getNearestPlayer(this, 26.0);
        float yaw = homeYaw + Mth.sin(tickCount * 0.011F) * 6.0F, pitch = 0.0F;
        if (near != null && !near.isSpectator()) {
            Vec3 to = near.getEyePosition().subtract(mouth());
            yaw = homeYaw + Mth.clamp(Mth.wrapDegrees(yawTo(to) - homeYaw), -55.0F, 55.0F);
            pitch = Mth.clamp(pitchTo(to), -35.0F, 35.0F);
        }
        turn(yaw, pitch, 1.5F);
        if (age % 50 == 0 && random.nextInt(3) == 0) playSound(ModRegistry.SCP3000_GILLS.get(), 1.4F, 0.8F + random.nextFloat() * 0.2F);
        if (age % 160 == 0 && random.nextInt(2) == 0) playSound(ModRegistry.SCP3000_HUM.get(), 3.0F, 0.9F + random.nextFloat() * 0.15F);
        if (cooldown > 0 || age % 5 != 0) return;
        LivingEntity prey = findPrey();
        if (prey != null) {
            target = prey;
            setState(State.WARN);
            playSound(ModRegistry.SCP3000_GILLS.get(), 2.0F, 0.6F);
        }
    }

    /** Suya indirilen köylüyü uzaktan sezer ve önce onu seçer; yoksa yakındaki oyuncu. */
    @Nullable
    private LivingEntity findPrey() {
        LivingEntity offered = level().getEntitiesOfClass(Villager.class, getBoundingBox().inflate(Scp3000.OFFER_RANGE), this::canTake).stream()
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(this))).orElse(null);
        if (offered != null) return offered;
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(Scp3000.STRIKE_RANGE), this::canTake).stream()
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(this))).orElse(null);
    }

    private static double reach(LivingEntity e) {
        return e instanceof Villager ? Scp3000.OFFER_REACH : Scp3000.REACH;
    }

    private boolean canTake(LivingEntity e) {
        if (!e.isAlive() || e.isSpectator() || !e.isInWater() || e.isPassenger()) return false;
        if (e instanceof Player p && p.getAbilities().instabuild) return false;
        if (e instanceof Villager v && v.isBaby()) return false;
        if (e.position().distanceTo(home) > reach(e) + 2.0) return false;
        boolean villager = e instanceof Villager;
        if (e.getEyePosition().distanceTo(mouth()) > (villager ? Scp3000.OFFER_RANGE : Scp3000.STRIKE_RANGE)) return false;
        if (level().clip(new ClipContext(mouth(), e.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.MISS) return true;
        // Hendeğin içine indirilen köylüyü yuvanın tavanı gizlese de sezer.
        return villager && level() instanceof ServerLevel server
                && Trench.of(server).map(t -> t.near(e.getX(), e.getZ(), 2)).orElse(false);
    }

    /** Solungaçlar açılır, baş avına döner; kısa bir an sonra atılır. */
    private void warn() {
        if (target == null || !canTake(target)) {
            setState(State.REST);
            return;
        }
        Vec3 to = target.getEyePosition().subtract(mouth());
        turn(yawTo(to), pitchTo(to), 14.0F);
        if (age >= 10) {
            setState(State.STRIKE);
            playSound(ModRegistry.SCP3000_STRIKE.get(), 3.0F, 0.9F + random.nextFloat() * 0.2F);
        }
    }

    private void strike() {
        boolean offered = target instanceof Villager;
        if (target == null || !target.isAlive() || target.isPassenger() || age > (offered ? 45 : 30)
                || target.position().distanceTo(home) > reach(target) + 3.0) {
            setState(State.RETURN);
            return;
        }
        Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
        Vec3 to = aim.subtract(mouth());
        turn(yawTo(to), pitchTo(to), 25.0F);
        // Baş ileri, ağız ava.
        Vec3 goal = aim.subtract(forward(getYRot(), getXRot()).scale(MOUTH - 0.2)).subtract(0.0, CENTER, 0.0);
        double reach = reach(target);
        if (goal.distanceTo(home) > reach) goal = home.add(goal.subtract(home).normalize().scale(reach));
        glide(goal, 1.15);
        if (mouth().distanceTo(aim) < 2.2) grab(target);
    }

    private void grab(LivingEntity prey) {
        if (prey instanceof Villager v && v.isLeashed()) v.dropLeash(true, true);
        if (!prey.startRiding(this, true)) {
            setState(State.RETURN);
            return;
        }
        prey.hurt(Scp3000.damage(level()), 4.0F);
        playSound(ModRegistry.SCP3000_BITE.get(), 3.0F, 0.85F + random.nextFloat() * 0.2F);
        if (prey instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatable("message.scpkorku.scp3000_grabbed").withStyle(ChatFormatting.DARK_RED), true);
        }
        setState(State.DRAG);
    }

    /** Avı ağzında yuvaya, geri geri çekilir. */
    private void drag() {
        Entity prey = getFirstPassenger();
        if (prey == null || !prey.isAlive()) {
            setState(State.RETURN);
            return;
        }
        turn(homeYaw, 0.0F, 5.0F);
        if (age % 6 == 0) playSound(ModRegistry.SCP3000_GILLS.get(), 1.6F, 0.7F);
        if (glide(home, 0.32) && age > 20) {
            setState(State.SWALLOW);
            playSound(ModRegistry.SCP3000_SWALLOW.get(), 3.0F, 0.8F);
        }
    }

    /** İç çene boğazdan fırlar, avı içeri çeker. Kurtuluşu yok. */
    private void swallow() {
        Entity prey = getFirstPassenger();
        if (prey == null) {
            setState(State.REST);
            cooldown = 100;
            return;
        }
        if (age == 10) playSound(ModRegistry.SCP3000_BITE.get(), 2.5F, 0.6F);
        if (age >= Scp3000.SWALLOW_DEATH) {
            // Önce durum değişir: yoksa ağızdan inmek engellenir (Scp3000Events.onMount).
            boolean fed = prey instanceof Villager;
            setState(fed ? State.FED : State.REST);
            cooldown = 200;
            jelly = 0;
            prey.hurt(Scp3000.damage(level()), Float.MAX_VALUE);
            ejectPassengers();
            if (fed) prey.discard();
        }
    }

    /** Dışarıdan vuran (ya da boşken vurulan) baş birkaç saniye yuvanın içine çekilir. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            discard();
            return true;
        }
        if (level().isClientSide || !(source.getEntity() instanceof Player attacker)) return false;
        State s = state();
        if (s == State.SWALLOW || s == State.RETREAT) return false;
        if (s == State.FED) {
            // Tok: kımıldamaz bile.
            playSound(ModRegistry.SCP3000_GILLS.get(), 1.2F, 0.6F);
            return false;
        }
        // Ağzındaki kendi başına kurtulamaz; başka biri vurursa bırakır.
        if (s == State.DRAG && hasPassenger(attacker)) {
            playSound(ModRegistry.SCP3000_RETREAT.get(), 1.0F, 1.4F);
            return false;
        }
        target = null;
        cooldown = 60;
        setState(State.RETREAT);
        ejectPassengers();
        playSound(ModRegistry.SCP3000_RETREAT.get(), 3.0F, 0.8F + random.nextFloat() * 0.2F);
        return true;
    }

    // ------------------------------------------------------------------ tokluk ve Y-909

    /** Tok: yuvasında ağır ağır nefes alır; solungaçlarından jöle sızar, yuvanın dibine öbek öbek çöker. */
    private void fed() {
        glide(home.add(0.0, Math.sin(tickCount * 0.02) * 0.1 - 0.3, 0.0), 0.05);
        turn(homeYaw, 8.0F, 1.0F);
        if (age % 60 == 0) playSound(ModRegistry.SCP3000_SEEP.get(), 2.0F, 0.7F + random.nextFloat() * 0.2F);
        if (age % Scp3000.JELLY_EVERY == Scp3000.JELLY_EVERY / 2 && jelly < Scp3000.JELLY_MAX) placeJelly();
        if (age >= Scp3000.FED_TICKS) {
            // Yeniden aç.
            setState(State.REST);
            cooldown = 0;
            playSound(ModRegistry.SCP3000_HUM.get(), 4.0F, 0.7F);
        }
    }

    /** Komut için: bir köylü yemiş gibi tok olur. */
    public void feed() {
        ejectPassengers();
        setState(State.FED);
        jelly = 0;
    }

    public boolean seeping() {
        return state() == State.FED;
    }

    /** Yuvanın dibinde, başın çevresinde suyun içinde zemine bir öbek. */
    private void placeJelly() {
        for (int attempt = 0; attempt < 12; attempt++) {
            double a = random.nextDouble() * Math.PI * 2.0, r = 3.0 + random.nextDouble() * 8.0;
            BlockPos column = BlockPos.containing(home.x + Math.cos(a) * r, home.y + 4.0, home.z + Math.sin(a) * r);
            for (int dy = 0; dy < 12; dy++) {
                BlockPos at = column.below(dy);
                BlockState here = level().getBlockState(at);
                if (!here.is(Blocks.WATER) || !level().getFluidState(at).isSource()) continue;
                BlockState jellyState = ModRegistry.Y909_BLOB.get().defaultBlockState();
                if (!jellyState.canSurvive(level(), at)) continue;
                level().setBlockAndUpdate(at, jellyState);
                jelly++;
                level().playSound(null, at, SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.HOSTILE, 1.0F, 0.6F);
                return;
            }
        }
    }

    /** İstemci: solungaç yarıklarından sarımsı bulut. */
    private void seepParticles() {
        Vec3 c = position().add(0.0, CENTER, 0.0);
        Vec3 fwd = forward(getYRot(), 0.0F);
        Vec3 side = new Vec3(-fwd.z, 0.0, fwd.x);
        for (int i = 0; i < 2; i++) {
            double s = random.nextBoolean() ? 2.4 : -2.4;
            Vec3 p = c.add(side.scale(s)).add(fwd.scale(-1.5 + random.nextDouble())).add(0.0, random.nextDouble() - 0.5, 0.0);
            level().addParticle(JellyBlock.DUST, p.x, p.y, p.z, 0.0, 0.0, 0.0);
        }
        if (random.nextInt(4) == 0) {
            Vec3 p = mouth();
            level().addParticle(ParticleTypes.BUBBLE, p.x, p.y, p.z, 0.0, 0.05, 0.0);
        }
    }

    // ------------------------------------------------------------------ hareket

    /** Hedefe doğru en çok speed blok ilerler; vardıysa true. */
    private boolean glide(Vec3 goal, double speed) {
        Vec3 d = goal.subtract(position());
        double len = d.length();
        if (len < 0.05) return true;
        Vec3 step = len <= speed ? d : d.scale(speed / len);
        setPos(position().add(step));
        return len <= speed;
    }

    private void turn(float yaw, float pitch, float max) {
        setYRot(getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -max, max));
        setXRot(getXRot() + Mth.clamp(pitch - getXRot(), -max, max));
    }

    static Vec3 forward(float yaw, float pitch) {
        return Vec3.directionFromRotation(pitch, yaw);
    }

    private static float yawTo(Vec3 d) {
        return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
    }

    private static float pitchTo(Vec3 d) {
        return (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
    }

    /** Ağzın ucu. */
    public Vec3 mouth() {
        return position().add(0.0, CENTER, 0.0).add(forward(getYRot(), getXRot()).scale(MOUTH));
    }

    // ------------------------------------------------------------------ ağızdaki av

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty();
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean canBeRiddenUnderFluidType(net.minecraftforge.fluids.FluidType type, Entity rider) {
        return true;
    }

    /** Av ağzın ucunda tutulur; yutulurken boğaza doğru içeri kayar. */
    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        if (!hasPassenger(rider)) return;
        double reach = MOUTH - 0.6;
        if (state() == State.SWALLOW) reach = Mth.lerp(Mth.clamp((age - 12) / 18.0, 0.0, 1.0), MOUTH - 0.6, -0.6);
        Vec3 at = position().add(0.0, CENTER, 0.0).add(forward(getYRot(), getXRot()).scale(reach));
        move.accept(rider, at.x, at.y - rider.getBbHeight() * 0.55, at.z);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        return rider.position();
    }

    // ------------------------------------------------------------------ varlık

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96.0 * 96.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ"));
        homeYaw = tag.getFloat("HomeYaw");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putDouble("HomeX", home.x);
        tag.putDouble("HomeY", home.y);
        tag.putDouble("HomeZ", home.z);
        tag.putFloat("HomeYaw", homeYaw);
    }
}
