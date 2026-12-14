package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.EnumSet;

/**
 * Dalgıcın bütün davranışı: oyuncuyu bulur, huyuna göre davranır.
 * Son düdükten sonra konuşabilenlerin yarısı denizaltıya döner, yarısının sabrı taşar.
 */
class DiverGoal extends Goal {
    private final DiverEntity diver;
    @Nullable
    private ServerPlayer target;
    private int talkIn = 30;
    private int repath;
    /** Zorbanın uyarı süresi, sakinin sabrı. */
    private int patience = -1;
    private int knockIn;
    private int holdTicks;
    private int atHatch;
    private boolean started, decided, goingHome;
    /** Kıyıya dayandı: bu kadar tick yürümeye çalışır. Çıkamadıkça süre uzar. */
    private int shoreTicks, blocked, dryTicks;
    /** Kıyıya varmadan önce bir kez başlığını sudan çıkarıp bakar. */
    private int peekTicks;
    private boolean peeked;
    private final DiverBreach breach;
    /** Birini tutan ve yardım edilebilecek dalgıç. */
    @Nullable
    private DiverEntity helping;

    DiverGoal(DiverEntity diver) {
        this.diver = diver;
        this.breach = new DiverBreach(diver);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return !diver.isInert() && diver.getCrew() == null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (patience < 0 && !started) patience = (diver.getMood() == DiverEntity.Mood.FORCE ? 5 : 60) * 20 + diver.getRandom().nextInt(60);
        started = true;
        if (diver.isStaggered()) {
            diver.keepSwimming();
            return;
        }
        ServerLevel level = (ServerLevel) diver.level();
        BloodRain rain = BloodRain.get(level);
        if (talkIn > 0) talkIn--;
        if (repath > 0) repath--;
        if (knockIn > 0) knockIn--;

        if (diver.getVehicle() instanceof DiverEntity) {
            diver.setReaching(true);
            return;
        }
        if (diver.isHolding()) {
            drag(level, rain);
            return;
        }
        holdTicks = atHatch = 0;

        if (rain.lastCall() && !decided && diver.getMood().speaks()) {
            decided = true;
            if (findTarget(level) == null && findMate(level) != null) {
                // Burada yalnızca kendilerinden biri var: onu bırakıp dönerler.
                goingHome = true;
                diver.say("mate_leave", 3);
            } else if (diver.getMood() == DiverEntity.Mood.FORCE || diver.getRandom().nextBoolean()) {
                becomeForceful();
                patience = 0;
            } else {
                goingHome = true;
                diver.say("leave", 3);
            }
        }
        if (goingHome) {
            goHome(rain);
            return;
        }

        if (diver.getMood().speaks()) {
            if (diver.tickCount % 10 == 0) helping = findHolder(level);
            if (helping != null && help(helping)) return;
        }

        if (target == null || diver.tickCount % 20 == 0) target = findTarget(level);
        if (target == null) {
            diver.setReaching(false);
            target = findMate(level);
            if (target != null) accompany(level);
            target = null;
            return;
        }
        diver.getLookControl().setLookAt(target, 12.0F, 40.0F);
        switch (diver.getMood()) {
            case CALM -> talk(4.0, "calm");
            case PLEAD -> talk(2.2, "plead");
            case FORCE -> force();
            case DOG -> dog();
            case BABY -> baby(level);
        }
    }

    @Nullable
    private ServerPlayer findTarget(ServerLevel level) {
        return level.getPlayers(p -> !p.isSpectator() && p.isAlive() && p.distanceToSqr(diver) < 72 * 72 && !Returned.is(p)
                        && !(p.getVehicle() instanceof DiverEntity))
                .stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(diver))).orElse(null);
    }

    // ------------------------------------------------------------------ dönenin yanında

    /** Su dünyasından dönen bir oyuncu: artık mürettebattan biri. */
    @Nullable
    private ServerPlayer findMate(ServerLevel level) {
        return level.getPlayers(p -> !p.isSpectator() && p.isAlive() && Returned.is(p) && p.distanceToSqr(diver) < 72 * 72)
                .stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(diver))).orElse(null);
    }

    /** Götürecek başka kimse yoksa ona eşlik eder, aceleye getirir. */
    private void accompany(ServerLevel level) {
        diver.getLookControl().setLookAt(target, 12.0F, 40.0F);
        switch (diver.getMood()) {
            case DOG -> dog();
            case BABY -> approach(3.5, 1.0);
            default -> {
                approach(4.5, 1.0);
                if (talkIn > 0 || diver.isGliding() || diver.distanceTo(target) > 14.0) return;
                if (diver.recruit ? diver.say("recruit", 4) : diver.say("mate", 8)) {
                    diver.recruit = false;
                    talkIn = 160 + diver.getRandom().nextInt(160);
                }
            }
        }
    }

    // ------------------------------------------------------------------ yardım

    @Nullable
    private DiverEntity findHolder(ServerLevel level) {
        if (diver.grabCooldown > 0) return null;
        return level.getEntitiesOfClass(DiverEntity.class, diver.getBoundingBox().inflate(28.0), d -> d != diver && d.isHolding() && d.helpers() < 3)
                .stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(diver))).orElse(null);
    }

    /** Biri yakalandı: konuşabilenler koşup o da tutar. */
    private boolean help(DiverEntity holder) {
        if (!holder.isAlive() || !holder.isHolding() || holder.helpers() >= 3) {
            helping = null;
            return false;
        }
        double dist = diver.distanceTo(holder);
        diver.setReaching(dist < 7.0);
        diver.getLookControl().setLookAt(holder, 12.0F, 40.0F);
        if (dist < 2.4) {
            holder.join(diver);
        } else if (!swim(holder.position(), null, 0.0, 1.7) && repath <= 0) {
            repath = 5;
            diver.getNavigation().moveTo(holder, 1.3);
        }
        return true;
    }

    // ------------------------------------------------------------------ konuşanlar

    private void talk(double stop, String group) {
        approach(stop, 1.0);
        double dist = diver.distanceTo(target);
        diver.setReaching(diver.getMood() == DiverEntity.Mood.PLEAD && dist < 5.0);
        if (dist < 12.0 && !diver.isGliding()) {
            if (talkIn <= 0 && (diver.hasIdentity() ? diver.speakPersonally(target) : diver.say(group, 8))) talkIn = 110 + diver.getRandom().nextInt(90);
            if (--patience <= 0) {
                patience = 30 * 20;
                if (diver.getRandom().nextInt(3) == 0) becomeForceful();
            }
        }
        knockOnDoor(false);
    }

    private void becomeForceful() {
        if (diver.getMood() != DiverEntity.Mood.FORCE) {
            diver.setMood(DiverEntity.Mood.FORCE);
            diver.say("turn", 3);
            talkIn = 60;
        }
        patience = 3 * 20;
    }

    /** Vuruldu: iki üç saniye içinde üstüne yürür. */
    void provoke() {
        patience = Math.min(patience, 40 + diver.getRandom().nextInt(20));
    }

    /** Önce uyarır; sabrı bitince üstüne yürüyüp yakalar. */
    private void force() {
        double dist = diver.distanceTo(target);
        boolean canGrab = !target.isCreative() && diver.grabCooldown <= 0;
        if (patience > 0 || !canGrab) {
            if (dist < 14.0 && patience > 0) patience--;
            approach(3.0, 1.0);
            diver.setReaching(false);
            if (dist < 12.0 && talkIn <= 0 && !diver.isGliding() && diver.say("force", 6)) talkIn = 90 + diver.getRandom().nextInt(60);
            return;
        }
        approach(0.0, dist < 6.0 ? 1.07 : 1.0);
        diver.setReaching(dist < 7.0);
        if (dist < 2.0 && Math.abs(target.getY() - diver.getY()) < 1.3 && diver.hasLineOfSight(target)) {
            diver.grab(target);
            repath = 0;
        }
    }

    // ------------------------------------------------------------------ sürükleme

    /** Yakaladığını denizaltının kapağına götürür ve birlikte içeri girerler. */
    private void drag(ServerLevel level, BloodRain rain) {
        holdTicks++;
        if (holdTicks == 3 && diver.getFirstPassenger() instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatable("message.scpkorku.diver_grab"), true);
        }
        if (!rain.isActive()) {
            diver.release(100);
            return;
        }
        Vec3 sub = rain.submarine();
        double dx = sub.x - diver.getX(), dz = sub.z - diver.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < 5.0) {
            diver.getNavigation().stop();
            diver.getLookControl().setLookAt(sub.x, sub.y + 1.5, sub.z);
            atHatch++;
            if (atHatch % 25 == 5) {
                diver.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, diver.getX(), diver.getY() + 1.0, diver.getZ(), ModRegistry.SCP1861_HATCH.get(),
                        SoundSource.HOSTILE, 1.5F, 1.0F);
            }
            if (atHatch == 10) diver.say("hatch", 3);
            if (atHatch == 50) {
                if (diver.getFirstPassenger() instanceof ServerPlayer p) rain.takeAboard(p);
            } else if (atHatch > 100) {
                diver.release(10 * 20); // Kapak kapandı, denizaltı gidiyor.
            }
            return;
        }
        tow(level, sub);
        if (holdTicks % 120 == 100) diver.say("drag", 5);
        // Bir yere takılıp kaldıysa bırakır.
        if (holdTicks > 90 * 20) diver.release(10 * 20);
    }

    /** Yakaladığını hızla götürür: suda başları dışarıda yüzer, çukurdan tırmanarak çıkar. */
    private void tow(ServerLevel level, Vec3 sub) {
        if (shoreTicks > 0) shoreTicks--;
        DiverEntity.Water water = diver.isInWater() && shoreTicks <= 0 ? diver.water() : null;
        if (water != null && water.depth() >= 2) {
            if (diver.isSwimmingFreely() && diver.horizontalCollision) {
                shoreTicks = 40;
            } else {
                diver.swim(DiverEntity.TREAD, new Vec3(sub.x, water.surface() - 1.35, sub.z), 0.32);
                return;
            }
        }
        Vec3 step = stepTowards(sub);
        if (!breach.tick(level, step, true)) moveTowards(sub, 1.2);
    }

    private void goHome(BloodRain rain) {
        diver.setReaching(false);
        Vec3 sub = rain.submarine();
        if (!swim(sub, null, 0.0, 1.0)) moveTowards(sub, 0.85);
        if (diver.distanceToSqr(sub) < 6 * 6) diver.discard();
    }

    // ------------------------------------------------------------------ insanlığını yitirenler

    /** Etrafında koşturur, arada üstüne atılıp geri kaçar. */
    private void dog() {
        double dist = diver.distanceTo(target);
        if (swim(target.position(), target, 3.0, 1.0)) return;
        if (breach.tick((ServerLevel) diver.level(), target.position(), !Returned.is(target))) return;
        if (dist > 12.0) {
            approach(0.0, 1.0);
        } else if (repath <= 0) {
            repath = 18 + diver.getRandom().nextInt(22);
            if (diver.getRandom().nextInt(4) == 0) {
                diver.getNavigation().moveTo(target, 1.1);
                diver.playAmbientSound();
            } else {
                double a = diver.getRandom().nextDouble() * Mth.TWO_PI, r = 3.0 + diver.getRandom().nextDouble() * 4.0;
                diver.getNavigation().moveTo(target.getX() + Math.cos(a) * r, target.getY(), target.getZ() + Math.sin(a) * r, 1.0);
            }
        }
        if (dist < 1.6 && diver.grabCooldown <= 0 && !Returned.is(target)) {
            diver.grabCooldown = 60;
            target.push((target.getX() - diver.getX()) * 0.4, 0.15, (target.getZ() - diver.getZ()) * 0.4);
            target.hurtMarked = true;
        }
        knockOnDoor(true);
    }

    /** Yaklaşıp oturur, kucak ister gibi kollarını uzatıp ağlar. Ağlaması yakındaki zorbaların sabrını tüketir. */
    private void baby(ServerLevel level) {
        approach(3.5, 1.0);
        diver.setReaching(diver.distanceTo(target) < 7.0);
        if (diver.tickCount % 100 == 0) {
            for (DiverEntity other : level.getEntitiesOfClass(DiverEntity.class, diver.getBoundingBox().inflate(20.0),
                    d -> d.getMood() == DiverEntity.Mood.FORCE)) {
                other.hurry();
            }
        }
    }

    void hurry() {
        patience -= 60;
    }

    // ------------------------------------------------------------------ yürüme ve kapı

    /**
     * Derin suda yürümez: yüzeyin altından süzülerek gelir. Yaklaşınca başlığını sudan çıkarıp bir süre bakar,
     * yeniden dalar, kıyıya dayanınca yürüyerek çıkar.
     *
     * @param prey peşinde olduğu oyuncu; denizaltıya dönüyorsa null
     * @param stop oyuncu da sudaysa bu kadar yaklaşınca durur
     * @return false: burada yüzülmez, yürümeli
     */
    private boolean swim(Vec3 to, @Nullable ServerPlayer prey, double stop, double speed) {
        if (!diver.isInWater()) {
            if (++dryTicks > 60) {
                blocked = peekTicks = 0;
                peeked = false;
            }
            return false;
        }
        dryTicks = 0;
        if (shoreTicks > 0) {
            shoreTicks--;
            return false;
        }
        DiverEntity.Water water = diver.water();
        if (water == null || water.depth() < 2) return false;

        double flat = Math.sqrt(Mth.square(to.x - diver.getX()) + Mth.square(to.z - diver.getZ()));
        // Sudaki bir direğin ya da köprünün üstündeyse dibinden tırmanır.
        if (prey != null && prey.getY() > water.surface() + 1.5 && flat < 3.0) return false;
        boolean preyInWater = prey != null && (prey.isInWater() || prey.getVehicle() != null && prey.getVehicle().isInWater());
        // Su üstündeki kapalı bir yere saklanmış: altında beklemez, çıkıp duvarını kazar.
        if (prey != null && !preyInWater && prey.getY() > water.surface() - 0.5
                && (flat < 1.2 || breach.isActive() && flat < 10.0)) return false;
        Vec3 upright = new Vec3(to.x, water.surface() - 1.6, to.z);
        if (prey != null && !peeked && flat < 17.0 && flat > 5.0) {
            peeked = true;
            peekTicks = 50 + diver.getRandom().nextInt(30);
        }
        if (peekTicks > 0) {
            if (--peekTicks == 25) diver.playSound(ModRegistry.SCP1861_BREATH.get(), 1.4F, 0.85F);
            diver.swim(DiverEntity.TREAD, upright, 0.0);
            return true;
        }
        if (prey != null && flat < (preyInWater ? Math.max(stop, 0.4) : 0.8)) {
            diver.swim(DiverEntity.TREAD, upright, 0.0);
            return true;
        }
        double y = Math.max(water.surface() - water.depth() + 0.15, water.surface() - 1.8);
        // Yüzen oyuncunun altından yükselir.
        if (preyInWater && flat < 4.0) y = Mth.clamp(prey.getY() - 0.3, water.surface() - water.depth() + 0.15, water.surface() - 1.2);
        if (diver.isGliding() && diver.horizontalCollision) {
            shoreTicks = 60 << Math.min(blocked++, 3);
            return false;
        }
        diver.swim(DiverEntity.GLIDE, new Vec3(to.x, y, to.z), diver.getMood().speed * 0.62 * speed);
        return true;
    }

    private void approach(double stop, double speed) {
        if (swim(target.position(), target, stop, stop <= 0.0 ? 1.25 : 1.0)) return;
        DiverEntity.Mood mood = diver.getMood();
        if (mood != DiverEntity.Mood.BABY && breach.tick((ServerLevel) diver.level(), target.position(),
                (mood == DiverEntity.Mood.FORCE || mood == DiverEntity.Mood.DOG) && !Returned.is(target))) return;
        double dist = diver.distanceTo(target);
        // Son adımlarda yol aramaz, dosdoğru üstüne yürür.
        if (stop <= 0.0 && dist < 3.5 && Math.abs(target.getY() - diver.getY()) < 1.1 && diver.hasLineOfSight(target)) {
            diver.getNavigation().stop();
            repath = 0;
            diver.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), speed);
            return;
        }
        if (dist <= stop && diver.hasLineOfSight(target)) {
            diver.getNavigation().stop();
            repath = 0;
        } else if (repath <= 0) {
            repath = dist > 20 ? 20 : 8;
            diver.getNavigation().moveTo(target, speed);
        }
    }

    /** Uzak hedefe parça parça gider. */
    private void moveTowards(Vec3 goal, double speed) {
        if (repath > 0 && !diver.getNavigation().isDone()) return;
        repath = 30;
        Vec3 step = stepTowards(goal);
        diver.getNavigation().moveTo(step.x, step.y, step.z, speed);
        if (diver.getNavigation().isDone()) diver.getMoveControl().setWantedPosition(goal.x, goal.y, goal.z, speed);
    }

    /** Hedefe doğru en çok 24 blok ötedeki, yerin üstündeki nokta. */
    private Vec3 stepTowards(Vec3 goal) {
        Vec3 from = diver.position(), way = goal.subtract(from).multiply(1, 0, 1);
        double dist = way.length();
        Vec3 step = dist > 24 ? from.add(way.scale(24 / dist)) : goal;
        int x = Mth.floor(step.x), z = Mth.floor(step.z);
        return new Vec3(x + 0.5, diver.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
    }

    /** Oyuncu içeri saklandıysa kapıyı çalar (köpek gibi olan tırmalar), ama kırmaz. */
    private void knockOnDoor(boolean scratch) {
        if (knockIn > 0 || target == null || diver.distanceToSqr(target) > 20 * 20) return;
        knockIn = 10;
        for (BlockPos p : BlockPos.betweenClosed(diver.blockPosition().offset(-1, 0, -1), diver.blockPosition().offset(1, 1, 1))) {
            if (!DoorBlock.isWoodenDoor(diver.level(), p) || diver.level().getBlockState(p).getValue(DoorBlock.OPEN)) continue;
            // Kapı, oyuncuyla arasında mı?
            Vec3 door = Vec3.atCenterOf(p);
            if (door.subtract(diver.position()).dot(target.position().subtract(diver.position())) < 0) continue;
            knockIn = 90 + diver.getRandom().nextInt(80);
            diver.swing(InteractionHand.MAIN_HAND);
            diver.level().playSound(null, p, scratch ? ModRegistry.SCP1861_SCRATCH.get() : ModRegistry.SCP1861_KNOCK.get(),
                    SoundSource.HOSTILE, 1.3F, 0.9F + diver.getRandom().nextFloat() * 0.15F);
            if (!scratch && talkIn < 60 && diver.say("door", 5)) talkIn = 120;
            return;
        }
    }
}
