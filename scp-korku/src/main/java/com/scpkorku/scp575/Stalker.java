package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import com.scpkorku.scp1861.DiverEntity;
import com.scpkorku.casefile.CaseFiles;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bir oyuncunun peşindeki SCP-575. Varlık değil, yalnızca sunucuda tutulan görünmez bir noktadır:
 * karanlıkta süzülür, duvarların içinden geçer (kanonda "yoğunluğunu değiştirip küçük deliklerden geçer"),
 * aydınlık yerlere ve kemik bloklarına giremez. Sesler, darbeler ve geri tepme hep bu noktadan gelir.
 */
public final class Stalker {
    /** Önce fısıltılar, sonra karanlık çöker ve 15-20 sn oyuncuyla oynar, en son avlanır. */
    public enum Phase { WHISPER, PLAY, HUNT }

    private final ServerPlayer player;
    private final RandomSource rnd;
    private Vec3 pos;
    private Vec3 target;

    private int age;
    private final int huntAfter;
    private int feint;
    private int nextFeint;
    private int retreat;
    private int recoil;
    private int screamCooldown;
    private int nextStep = 10;
    private int huntTicks;
    private int attackCooldown = 10;
    private int retarget;
    /** Kalsiyumun etrafından dolanırken izlediği ara noktalar (blok ortaları). */
    private final ArrayDeque<Vec3> path = new ArrayDeque<>();
    @Nullable private BlockPos pathGoal;
    /** Yol bulunamayınca bir süre yeniden aramaz (arama pahalı). */
    private int planWait;
    private int nextSound = 20;
    /** Kalsiyuma çarpma sesinin yinelenmesine kalan süre. */
    private int calciumSound;
    private int nextExtinguish;
    private int nextPrey = 100;
    private int nest;
    private boolean wasHoldingLight;
    /** Kalsiyum tuzağı denetimine kalan süre (saniyede bir; bkz. {@link CalciumTrap}). */
    private int trapCheck = 20;
    /** Kalsiyum odada ışıkla hapsedildi: av biter. */
    private boolean captured;
    /** Yemek için seçtiği canlı: önce kaçar (1), sonra karanlığa sürüklenir (2). */
    @Nullable private Mob prey;
    private int preyStage;
    private int preyTicks;
    @Nullable private Vec3 lair;
    /** Yedikten sonraki sessizlik; bitince oyuncunun hemen arkasında çiğneme sesi. */
    private int silence;

    private Stalker(ServerPlayer player, Vec3 pos) {
        this.player = player;
        this.rnd = player.getRandom();
        this.pos = pos;
        this.target = pos;
        this.huntAfter = Scp575.DARKEN_AFTER + Scp575.PLAY_MIN + rnd.nextInt(Scp575.PLAY_MAX - Scp575.PLAY_MIN + 1);
        this.nextExtinguish = Scp575.DARKEN_AFTER + 40 + rnd.nextInt(40);
        this.nextFeint = Scp575.DARKEN_AFTER + 100 + rnd.nextInt(60);
    }

    /** Oyuncunun 8-10 blok ötesinde karanlık bir noktada oluşur. Uygun yer yoksa oluşmaz. */
    @Nullable
    public static Stalker spawn(ServerPlayer player) {
        Vec3 spot = findSpot(player.serverLevel(), player, 9.0, player.getRandom());
        if (spot == null) return null;
        Stalker s = new Stalker(player, spot);
        s.play(ModRegistry.SCP575_CRUNCH.get(), 0.7F);
        return s;
    }

    /** Hücresinden kaçtı: kaçtığı yerden çıkar, karanlık hemen çöker. */
    static Stalker escaped(ServerPlayer player, Vec3 from) {
        Stalker s = new Stalker(player, from);
        s.age = Scp575.DARKEN_AFTER - 1;
        return s;
    }

    public Phase phase() {
        return age < Scp575.DARKEN_AFTER ? Phase.WHISPER : age < huntAfter ? Phase.PLAY : Phase.HUNT;
    }

    public Vec3 position() {
        return pos;
    }

    /**
     * Gün ışığına çıkana kadar her tick çağrılır (bkz. {@link Scp575Events}).
     * @param threatened oyuncu gölgede mi (aydınlıkta ya da ışık tutarken saldırmaz, yalnız bekler)
     * @return peşini bırakacaksa false
     */
    public boolean tick(ServerLevel level, boolean threatened) {
        if (captured) return false;
        if (--trapCheck <= 0) {
            // Kalsiyum odaya kapandıysa ve içeride bir ışık yanıyorsa (açılan lamba da) hapsolur.
            trapCheck = 20;
            LongSet room = CalciumTrap.enclosure(level, BlockPos.containing(pos));
            if (room != null && CalciumTrap.litInside(level, room)) {
                contain(level);
                return false;
            }
            if (room != null && phase() != Phase.WHISPER) {
                // Kapana kısıldığını anladı: duvarlara çarpıp çırpınır. Oyuncu onu kapattığını sesten anlar.
                play(ModRegistry.SCP575_THRASH.get(), 1.5F);
                if (rnd.nextInt(3) == 0) play(ModRegistry.SCP575_GROWL.get(), 1.2F);
                level.sendParticles(ParticleTypes.SQUID_INK, pos.x, pos.y, pos.z, 4, 0.3, 0.3, 0.3, 0.02);
            }
        }
        if (++age == Scp575.DARKEN_AFTER) {
            player.displayClientMessage(Component.translatable("message.scpkorku.darkness_falls")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            CaseFiles.open(level.getServer(), "scp575");
        }
        if (calciumSound > 0) calciumSound--;
        if (age == huntAfter) {
            attackCooldown = 40; // ilk darbeden önce iki saniye: hırıltı, hızlanan adımlar
            play(ModRegistry.SCP575_GROWL.get(), 0.9F);
        }
        if (pos.distanceToSqr(player.position()) > 32 * 32) {
            // Oyuncu kaçtı: karanlık onu izler, en yakın gölgede yeniden belirir. Gölge yoksa bekler.
            // Kalsiyum bir odaya kapatıldıysa oradan çıkamaz: uzaktaki oyuncunun yanında yeniden belirmez.
            Vec3 spot = findSpot(level, player, 9.0, rnd);
            if (spot != null && CalciumTrap.enclosure(level, BlockPos.containing(pos)) == null) pos = target = spot;
        }
        if (retreat > 0) retreat--;
        if (recoil > 0) recoil--;
        if (screamCooldown > 0) screamCooldown--;
        if (attackCooldown > 0) attackCooldown--;
        if (feint > 0) feint--;

        boolean light = Scp575.holdsLight(player);
        if (wasHoldingLight && !light) attackCooldown = Math.min(attackCooldown, 15); // ışığı bıraktığı an
        wasHoldingLight = light;

        Phase phase = phase();
        if (phase == Phase.HUNT) huntTicks++; // ışıkta beklerken de sabrı tükenir
        if (phase == Phase.PLAY && threatened && --nextFeint <= 0) {
            // Oyun: üstüne koşar gibi gelir, son anda vazgeçer.
            feint = 14;
            nextFeint = 90 + rnd.nextInt(80);
            retarget = 0;
        }
        boolean feeding = prey != null && feed(level, phase);
        boolean quiet = silence > 0;
        if (quiet && --silence == 0) {
            // Sessizlik bitti: tam arkasında, kulağının dibinde çiğneme. Sıra onda.
            Vec3 back = player.getEyePosition().subtract(player.getLookAngle().multiply(1.2, 0, 1.2)).add(0, -0.4, 0);
            level.playSound(null, back.x, back.y, back.z, ModRegistry.SCP575_CRUNCH.get(), SoundSource.HOSTILE, 0.9F, 0.7F);
            nextSound = 30;
        }
        if (!feeding) {
            boolean moved = move(level, phase, light, threatened);
            if (!quiet) {
                sounds(phase);
                footsteps(level, phase, moved);
                // Yakında ama arada kalsiyum var: ulaşamadığı avının duvarını döver
                if (calciumSound == 0 && pos.distanceToSqr(player.position()) < 8 * 8
                        && Scp575.calciumBetween(level, pos, player.position().add(0, 1.0, 0))) hitCalcium(level);
            }
        }

        if (phase != Phase.WHISPER && player.tickCount % 10 == 0) {
            // Gizli efekt: istemciye "karanlık çöktü" der; simgesi ve parçacığı yok, süt silmez.
            // Güç: 0 = karanlık çöktü / oyuncu ışıkta, 1 = avlanıyor, 2 = avlanıyor ve çok yakın ya da kızışmış.
            int amp = phase != Phase.HUNT || !threatened ? 0
                    : pos.distanceTo(player.position()) < 4.0 || frenzy() > 0.6 ? 2 : 1;
            player.addEffect(new MobEffectInstance(ModRegistry.PREDATORY_DARKNESS.get(), 60, amp, false, false, false));
        }
        if (player.tickCount % 100 == 0) nest = BoneRemainsBlock.countNear(level, BlockPos.containing(pos), 5, 3);

        if (phase == Phase.HUNT && threatened && !light && retreat == 0 && attackCooldown == 0 && !feeding && !quiet) {
            strike(level);
        }
        if (phase != Phase.WHISPER && --nextExtinguish <= 0) {
            // Oynarken ışıkları birer birer söndürür; avda ışık tutan oyuncunun çevresini daha hızlı yer.
            nextExtinguish = phase == Phase.PLAY ? 50 + rnd.nextInt(50) : (light ? 100 : 160) + rnd.nextInt(200);
            extinguishNearestLight(level);
        }
        if (phase != Phase.WHISPER && prey == null && !quiet && --nextPrey <= 0) {
            nextPrey = 80 + rnd.nextInt(80);
            huntOtherPrey(level);
        }
        return true;
    }

    /** Av uzadıkça kızışır: 0 (yeni başladı) -> 1 (90 sn sonra). Daha hızlı koşar, daha sık ve sert vurur. */
    private float frenzy() {
        return Math.min(1.0F, huntTicks / (float) Scp575.FRENZY_TICKS);
    }

    // ---------------------------------------------------------------- hareket

    /** @return bu tick yer değiştirdi mi */
    private boolean move(ServerLevel level, Phase phase, boolean light, boolean threatened) {
        float f = frenzy();
        boolean approach = false;
        double desired;
        double speed;
        if (retreat > 0) { desired = 10.0; speed = 0.35; }
        else if (phase == Phase.WHISPER) { desired = 8.0; speed = 0.08; }
        else if (phase == Phase.PLAY) {
            if (feint > 0) { desired = 1.4; approach = true; speed = 0.32; }
            else { desired = 3.0 + rnd.nextDouble() * 3.0; speed = 0.14; } // etrafında dolaşır
        }
        else if (recoil > 0) { desired = 2.5; speed = 0.2; } // vurdu, karanlığa çekilir
        else if (light || !threatened) { desired = 2.5; speed = 0.14; } // ışığın kenarında sabırsızca dolaşır
        else if (attackCooldown <= 20) { desired = 0.8; approach = true; speed = 0.17 + 0.15 * f; }
        else { desired = 3.5 - 1.5 * f; speed = 0.12 + 0.08 * f; }

        if (--retarget <= 0 || pos.distanceToSqr(target) < 0.25) {
            Vec3 t = approach ? approachSpot(level, desired) : findSpot(level, player, desired, rnd);
            if (t != null) target = t;
            retarget = approach ? 4 : 15 + rnd.nextInt(20);
        }

        BlockPos here = BlockPos.containing(pos);
        boolean hereDark = Scp575.isShadow(level, here);
        Vec3 aim = steer(level, here, hereDark);
        Vec3 d = aim.subtract(pos);
        Vec3 next = d.length() > speed ? pos.add(d.normalize().scale(speed)) : aim;
        BlockPos nextBlock = BlockPos.containing(next);
        boolean calcium = calciumStep(level, here, nextBlock);
        if (calcium) hitCalcium(level);
        if (calcium || (hereDark && !Scp575.isShadow(level, nextBlock))) {
            // Kalsiyuma ya da ışığa çarptı: etrafından dolanacak bir yol arar, bulamazsa başka yere yönelir.
            boolean hadPath = !path.isEmpty();
            path.clear();
            if (hadPath || planWait > 0 || !plan(level, here, hereDark)) {
                pathGoal = null;
                planWait = Math.max(planWait, 10);
                retarget = 0;
            }
            return false;
        }
        boolean moved = next.distanceToSqr(pos) > 1.0E-4;
        pos = next;
        return moved;
    }

    /**
     * Bu tick'te nereye yönelsin: önünde kalsiyum yoksa doğrudan hedefe, varsa ara noktalarla etrafından
     * (kapıdan, 1x1 delikten) dolanarak. Duvarlardan geçmeye devam eder; yalnız kalsiyum ve ışık engeldir.
     */
    private Vec3 steer(ServerLevel level, BlockPos here, boolean hereDark) {
        BlockPos goal = BlockPos.containing(target);
        if (pathGoal != null && goal.distManhattan(pathGoal) > 1) {
            path.clear(); // hedef başka yere kaydı: eski yol geçersiz
            pathGoal = null;
        }
        if (planWait > 0) planWait--;
        if (path.isEmpty() && planWait == 0 && Scp575.calciumBetween(level, pos, target) && !plan(level, here, hereDark)) {
            planWait = 20; // ulaşılamıyor: başka bir hedef seçer
            retarget = 0;
        }
        while (!path.isEmpty() && pos.distanceToSqr(path.peekFirst()) < 0.1) path.pollFirst();
        if (path.isEmpty()) {
            pathGoal = null;
            return target;
        }
        return path.peekFirst();
    }

    /**
     * Kalsiyumun etrafından hedefe giden en kısa yolu arar (blok blok, yalnız yüz komşuları; köşeden sızmaz).
     * Duvarlar engel değildir; kalsiyum ve (karanlıktayken) aydınlık bloklar engeldir. Arama sınırlıdır.
     * @return yol bulunduysa true
     */
    private boolean plan(ServerLevel level, BlockPos from, boolean needShadow) {
        BlockPos goal = BlockPos.containing(target);
        if (goal.equals(from) || Math.abs(goal.getX() - from.getX()) > PATH_RANGE
                || Math.abs(goal.getZ() - from.getZ()) > PATH_RANGE || Math.abs(goal.getY() - from.getY()) > PATH_RANGE / 2) {
            return false;
        }
        long start = from.asLong(), end = goal.asLong();
        Long2LongOpenHashMap parent = new Long2LongOpenHashMap();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        parent.put(start, start);
        queue.enqueue(start);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean found = false;
        while (!queue.isEmpty() && parent.size() < PATH_NODES) {
            long cur = queue.dequeueLong();
            if (cur == end) { found = true; break; }
            for (Direction dir : Direction.values()) {
                p.set(cur).move(dir);
                long key = p.asLong();
                if (parent.containsKey(key)) continue;
                if (Math.abs(p.getX() - from.getX()) > PATH_RANGE || Math.abs(p.getZ() - from.getZ()) > PATH_RANGE
                        || Math.abs(p.getY() - from.getY()) > PATH_RANGE / 2) continue;
                if (!level.isLoaded(p) || Scp575.isCalcium(level, p)) continue;
                if (needShadow && key != end && !Scp575.isShadow(level, p)) continue;
                parent.put(key, cur);
                queue.enqueue(key);
            }
        }
        if (!found) return false;
        List<Vec3> steps = new ArrayList<>();
        for (long c = end; c != start; c = parent.get(c)) {
            BlockPos b = BlockPos.of(c);
            steps.add(new Vec3(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5));
        }
        Collections.reverse(steps);
        steps.set(steps.size() - 1, target); // son nokta hedefin kendisi
        path.clear();
        path.addAll(steps);
        pathGoal = goal;
        return true;
    }

    /** Yol aramanın yatay yarıçapı (dikeyde yarısı) ve en çok bakılacak blok sayısı. */
    private static final int PATH_RANGE = 24;
    private static final int PATH_NODES = 6000;

    /**
     * Bu adım kalsiyumdan geçiyor mu? Çapraz adımda köşeden sızmasın diye aradaki bloklara da bakılır
     * (tuzak yalnız yüzleri kalsiyum olan odayı kapalı sayar; bkz. {@link CalciumTrap#enclosure}).
     */
    private static boolean calciumStep(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            if (!p.equals(from) && Scp575.isCalcium(level, p)) return true;
        }
        return false;
    }

    /** Oyuncuya, durduğu taraftan yaklaşır. */
    @Nullable
    private Vec3 approachSpot(ServerLevel level, double distance) {
        Vec3 center = player.position().add(0, 0.9, 0);
        Vec3 from = pos.subtract(center);
        Vec3 dir = from.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : from.normalize();
        Vec3 t = center.add(dir.scale(distance));
        return valid(level, t) ? t : null;
    }

    @Nullable
    static Vec3 findSpot(ServerLevel level, ServerPlayer player, double distance, RandomSource rnd) {
        // Avının bulunduğu yerde kalmak ister: arada kalsiyum olmayan bir yer seçer (kalsiyum odaya giren
        // oyuncunun peşinden içeri girer, duvarın arkasında beklemez). Öyle bir yer yoksa yakın bir yere razı olur.
        Vec3 eye = player.position().add(0, 1.0, 0);
        Vec3 fallback = null;
        for (int i = 0; i < 16; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = Math.max(0.8, (i < 8 ? distance : distance * 0.5) + (rnd.nextDouble() * 2 - 1));
            Vec3 t = player.position().add(Math.cos(a) * r, 0.3 + rnd.nextDouble() * 1.3, Math.sin(a) * r);
            if (!valid(level, t)) continue;
            if (!Scp575.calciumBetween(level, eye, t)) return t;
            if (fallback == null) fallback = t;
        }
        return fallback;
    }

    private static boolean valid(ServerLevel level, Vec3 t) {
        BlockPos p = BlockPos.containing(t);
        return level.isLoaded(p) && Scp575.isShadow(level, p) && !Scp575.isCalcium(level, p);
    }

    // ---------------------------------------------------------------- sesler

    /** Sürüklenme, kemik çatırtısı, ıslak ayak sesi. Mağara uğultusu yalnızca başta ve seyrek. */
    private void sounds(Phase phase) {
        if (--nextSound > 0) return;
        switch (phase) {
            case WHISPER -> {
                nextSound = 50 + rnd.nextInt(60);
                play(rnd.nextInt(8) == 0 ? ModRegistry.SCP575_PRESENCE.get()
                        : pick(ModRegistry.SCP575_CRUNCH.get(), ModRegistry.SCP575_DRAG.get()), 0.6F);
            }
            case PLAY -> {
                nextSound = 40 + rnd.nextInt(40);
                play(pick(ModRegistry.SCP575_STEP.get(), ModRegistry.SCP575_DRAG.get(), ModRegistry.SCP575_CRUNCH.get()), 0.8F);
            }
            case HUNT -> {
                float f = frenzy();
                nextSound = Math.round((45 + rnd.nextInt(40)) * (1.0F - 0.6F * f));
                // Kızıştıkça hırıltı sıklaşır.
                SoundEvent s = rnd.nextFloat() < 0.25F + 0.45F * f ? ModRegistry.SCP575_GROWL.get()
                        : pick(ModRegistry.SCP575_DRAG.get(), ModRegistry.SCP575_STEP.get(), ModRegistry.SCP575_CRUNCH.get());
                play(s, 0.8F + 0.2F * f);
            }
        }
    }

    /**
     * Ayak sesi: hareket ederken, altındaki zeminin kendi basma sesiyle (taş zeminde taş, ahşapta ahşap),
     * normalden kalın. Avlanırken hızlanır; yaklaştıkça adımlar sıklaşır.
     */
    private void footsteps(ServerLevel level, Phase phase, boolean moved) {
        if (!moved || phase == Phase.WHISPER || --nextStep > 0) return;
        if (feint > 0) nextStep = 3 + rnd.nextInt(2); // koşar adım
        else if (phase == Phase.HUNT) nextStep = Math.round(8 - 4 * frenzy()) + rnd.nextInt(3);
        else nextStep = 7 + rnd.nextInt(4);
        BlockPos p = BlockPos.containing(pos);
        for (int i = 0; i < 4 && level.getBlockState(p).isAir(); i++) p = p.below();
        BlockState floor = level.getBlockState(p);
        if (floor.isAir()) return;
        float volume = feint > 0 ? 0.85F : phase == Phase.HUNT ? 0.7F : 0.6F;
        level.playSound(null, pos.x, p.getY() + 1.0, pos.z, floor.getSoundType(level, p, null).getStepSound(),
                SoundSource.HOSTILE, volume, 0.6F + rnd.nextFloat() * 0.15F);
    }

    private SoundEvent pick(SoundEvent... options) {
        return options[rnd.nextInt(options.length)];
    }

    private void play(SoundEvent sound, float volume) {
        player.level().playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.HOSTILE, volume, 0.85F + rnd.nextFloat() * 0.3F);
    }

    // ---------------------------------------------------------------- saldırı

    private void strike(ServerLevel level) {
        Vec3 center = player.position().add(0, player.getBbHeight() * 0.5, 0);
        if (pos.distanceTo(center) > 2.6) return;
        if (Scp575.calciumBetween(level, pos, center)) {
            hitCalcium(level);
            retarget = 0;
            return;
        }
        boolean strong = nest >= Scp575.STRONG_NEST;
        float f = frenzy();
        // Başta 2,5-4,5 sn'de bir; kızıştıkça 1 sn'ye kadar iner (hasar sonrası dokunulmazlık yarım saniye).
        int base = 50 + rnd.nextInt(40);
        attackCooldown = Math.max(12, Math.round(base * (1.0F - 0.7F * f)));
        recoil = 10 + rnd.nextInt(10); // vurup karanlığa çekilir, dolaşıp yeniden gelir
        play(ModRegistry.SCP575_STRIKE.get(), 1.0F);
        // Huzurlu zorlukta da can alır (SCP-009 gibi; "kapana her türlü ölüm var").

        double dx = pos.x - player.getX();
        double dz = pos.z - player.getZ();
        float damage = 3.0F + 2.0F * f + (strong ? 2.0F : 0.0F); // 1,5 kalp -> 2,5 kalp (yuvada +1)
        if (player.hurt(Scp575.damageSource(level, pos), damage)) {
            player.knockback(0.5 + 0.4 * f, dx, dz);
            player.hurtMarked = true;
            player.indicateDamage(dx, dz); // kamera darbenin geldiği yöne sarsılır
        }
    }

    /** Kalsiyuma çarptı: oyuncu duvarın arkasından gelen boğuk darbeyi duyar, onu neyin durdurduğunu anlar. */
    private void hitCalcium(ServerLevel level) {
        if (calciumSound > 0 || phase() == Phase.WHISPER) return;
        calciumSound = 60 + rnd.nextInt(60);
        play(ModRegistry.SCP575_THRASH.get(), 0.8F);
        level.sendParticles(ParticleTypes.WHITE_ASH, pos.x, pos.y, pos.z, 12, 0.3, 0.4, 0.3, 0.01);
    }

    /** Oyuncu karanlığa vurdu. Noktaya isabet ettiyse bir şeye çarpar ve karanlık bir süre geri çekilir. */
    public boolean struck(Vec3 eye, Vec3 look) {
        if (phase() == Phase.WHISPER) return false;
        Vec3 to = pos.subtract(eye);
        double dist = to.length();
        if (dist > 4.5 || dist < 1.0E-3 || to.scale(1.0 / dist).dot(look) < 0.85) return false;
        retreat = 30 + rnd.nextInt(20);
        attackCooldown = Math.max(attackCooldown, 40);
        retarget = 0;
        play(ModRegistry.SCP575_HIT.get(), 1.0F);
        return true;
    }

    /**
     * Yanına ışık kondu: kanondaki gibi ışıkta dağılır. Sönen bir çığlık atar, olduğu yerde kara bir duman
     * savrulur ve bir süre uzaklaşır. Sonra geri gelir; ışığı kenarından yemeye devam eder.
     */
    public void lightPlaced(ServerLevel level, BlockPos at) {
        if (pos.distanceToSqr(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5) <= 24 * 24) {
            // Işık, karanlığın kapatıldığı kalsiyum odanın içine kondu: hapsolur.
            LongSet room = CalciumTrap.enclosure(level, BlockPos.containing(pos));
            if (room != null && room.contains(at.asLong())) {
                contain(level);
                return;
            }
        }
        if (screamCooldown > 0 || phase() == Phase.WHISPER) return;
        if (pos.distanceToSqr(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5) > 10 * 10) return;
        screamCooldown = 120;
        retreat = 40 + rnd.nextInt(20);
        retarget = 0;
        level.playSound(null, pos.x, pos.y, pos.z, ModRegistry.SCP575_SCREAM.get(), SoundSource.HOSTILE, 1.6F,
                0.9F + rnd.nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.SQUID_INK, pos.x, pos.y, pos.z, 30, 0.5, 0.6, 0.5, 0.05);
    }

    /** Kalsiyum tuzağında hapsoldu: bir sonraki tick'te av biter (bkz. {@link Scp575Events}). */
    private void contain(ServerLevel level) {
        if (captured) return;
        captured = true;
        CalciumTrap.capture(level, player, pos);
    }

    /**
     * Yakındaki başka canlıları da yer; ölenlerden kemik kalır, yuva büyür. İskeletlerde sindirecek bir şey yok.
     * SCP-1861'in dalgıçları ölmez, onlara dokunmaz.
     * Bir canlı seçer, öldürmek {@link #feed} ile birkaç saniye sürer: oyuncu yanında olanı duysun.
     */
    private void huntOtherPrey(ServerLevel level) {
        List<Mob> found = level.getEntitiesOfClass(Mob.class, new AABB(pos, pos).inflate(6.0), m -> m.isAlive()
                && !m.getType().is(EntityTypeTags.SKELETONS) && !(m instanceof DiverEntity) && !m.isVehicle() && !m.isInvulnerable()
                && Scp575.isDark(level, m.blockPosition())
                && !Scp575.calciumBetween(level, pos, center(m)));
        if (found.isEmpty()) return;
        prey = found.get(rnd.nextInt(found.size()));
        preyStage = 1;
        preyTicks = 40 + rnd.nextInt(25);
        prey.playAmbientSound();
    }

    private static Vec3 center(Mob m) {
        return m.position().add(0, m.getBbHeight() * 0.5, 0);
    }

    /**
     * Seçilen canlıyı yer: (1) canlı panikle kaçar, karanlık adım adım peşinden gelir; ışığa ulaşırsa kurtulur.
     * (2) Yakalanınca çırpınarak oyuncudan uzağa, en karanlık köşeye sürüklenir, ısırıldıkça bağırır; orada ölür.
     * Ardından her şey susar (bkz. {@link #silence}). Bu sırada oyuncuya saldırmaz.
     * @return hâlâ meşgulse true
     */
    private boolean feed(ServerLevel level, Phase phase) {
        Mob m = prey;
        if (m == null || !m.isAlive() || m.isRemoved() || m.level() != level
                || m.distanceToSqr(player) > 24 * 24 || Scp575.calciumBetween(level, pos, center(m))) {
            boolean died = m != null && !m.isAlive();
            dropPrey();
            if (died) silence = 60 + rnd.nextInt(40);
            return false;
        }
        Vec3 c = center(m);
        preyTicks--;
        if (preyStage == 1) {
            if (!Scp575.isShadow(level, m.blockPosition())) {
                dropPrey(); // ışığa kaçtı: kurtuldu
                return false;
            }
            if (preyTicks % 10 == 0) {
                Vec3 away = m.position().subtract(pos).multiply(1, 0, 1);
                if (away.lengthSqr() < 1.0E-3) away = new Vec3(rnd.nextDouble() - 0.5, 0, rnd.nextDouble() - 0.5);
                Vec3 run = m.position().add(away.normalize().scale(8));
                m.getNavigation().moveTo(run.x, run.y, run.z, 1.8);
            }
            if (preyTicks % 14 == 0) m.playAmbientSound();
            Vec3 d = c.subtract(pos);
            BlockPos here = BlockPos.containing(pos);
            Vec3 next = d.length() > 0.22 ? pos.add(d.normalize().scale(0.22)) : c;
            if (!calciumStep(level, here, BlockPos.containing(next))) pos = next;
            footsteps(level, phase, true); // peşinden gelen adımlar
            if (preyTicks <= 0 || pos.distanceToSqr(c) < 1.5) {
                // Yakaladı.
                preyStage = 2;
                preyTicks = 50 + rnd.nextInt(20);
                lair = darkCorner(level, m);
                m.getNavigation().stop();
                m.hurt(Scp575.damageSource(level, pos), 1.0F);
                level.playSound(null, c.x, c.y, c.z, ModRegistry.SCP575_STRIKE.get(), SoundSource.HOSTILE, 1.0F, 0.8F);
                level.playSound(null, c.x, c.y, c.z, ModRegistry.SCP575_GROWL.get(), SoundSource.HOSTILE, 0.9F, 0.7F);
            }
            return true;
        }
        // Sürükleme: canlının kendi yürümesini her tick bastırır.
        Vec3 to = lair.subtract(m.position());
        Vec3 pull = to.lengthSqr() > 0.04 ? to.multiply(1, 0, 1).normalize().scale(0.13) : Vec3.ZERO;
        m.getNavigation().stop();
        m.setDeltaMovement(pull.x, Math.min(m.getDeltaMovement().y, 0.05), pull.z);
        m.hurtMarked = true;
        pos = c;
        if (preyTicks % 8 == 0) {
            level.playSound(null, c.x, c.y, c.z, ModRegistry.SCP575_DRAG.get(), SoundSource.HOSTILE, 1.0F, 0.6F + rnd.nextFloat() * 0.2F);
            level.sendParticles(ParticleTypes.SQUID_INK, c.x, c.y, c.z, 3, 0.25, 0.2, 0.25, 0.01);
        }
        if (preyTicks % 16 == 0 && m.getHealth() > 2.0F) m.hurt(Scp575.damageSource(level, pos), 1.0F); // ısırık: bağırır
        else if (preyTicks % 11 == 0) m.playAmbientSound();
        if (preyTicks <= 0 || to.multiply(1, 0, 1).lengthSqr() < 0.36) {
            m.hurt(Scp575.damageSource(level, pos), 1000.0F); // kemik ve kalıntıyı ölüm olayı bırakır
            dropPrey();
            silence = 60 + rnd.nextInt(40);
        }
        return true;
    }

    private void dropPrey() {
        prey = null;
        preyStage = 0;
        lair = null;
        retarget = 0;
    }

    /** Canlıyı sürükleyeceği yer: oyuncudan uzakta, gölgede, arada kalsiyum olmayan en karanlık nokta. */
    private Vec3 darkCorner(ServerLevel level, Mob m) {
        Vec3 from = m.position();
        Vec3 away = from.subtract(player.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1.0E-3) away = new Vec3(1, 0, 0);
        away = away.normalize();
        Vec3 best = null;
        double bestScore = -1;
        for (int i = 0; i < 24; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = 4 + rnd.nextDouble() * 3;
            Vec3 t = from.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            if (t.subtract(from).normalize().dot(away) < 0.2) continue; // oyuncudan uzağa
            BlockPos b = BlockPos.containing(t);
            if (!level.isLoaded(b) || !Scp575.isShadow(level, b) || Scp575.isCalcium(level, b)
                    || Scp575.calciumBetween(level, center(m), t.add(0, m.getBbHeight() * 0.5, 0))) continue;
            double score = t.distanceTo(player.position()) - Scp575.light(level, b);
            if (score > bestScore) {
                bestScore = score;
                best = t;
            }
        }
        return best != null ? best : from.add(away.scale(4));
    }

    // ---------------------------------------------------------------- ışığı söndürme

    /**
     * Işığın kenarından yer: noktaya en yakın ışık kaynağı söner. Meşale, mum, kamp ateşi hep söner;
     * fener ve ışıltı taşı gibi güçlü ışıklar her denemede yalnız %25 olasılıkla ve kırılmaz, kararır
     * ({@link DarkenedLightBlock}): yarı yarıya kısmi (ışığın yarısı kalır) ya da tam.
     */
    private void extinguishNearestLight(ServerLevel level) {
        BlockPos center = player.blockPosition();
        BlockPos best = null;
        double bestDist = 14 * 14;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-12, -6, -12), center.offset(12, 6, 12))) {
            BlockState s = level.getBlockState(p);
            if (s.getLightEmission() <= 0 || !(s.is(Scp575.WEAK_LIGHTS) || s.is(Scp575.STRONG_LIGHTS))) continue;
            double d = pos.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
            if (d < bestDist) {
                bestDist = d;
                best = p.immutable();
            }
        }
        if (best == null) return;
        BlockState s = level.getBlockState(best);
        double x = best.getX() + 0.5, y = best.getY() + 0.5, z = best.getZ() + 0.5;
        if (s.is(Scp575.STRONG_LIGHTS) && rnd.nextFloat() >= 0.25F) {
            level.sendParticles(ParticleTypes.SMOKE, x, y, z, 4, 0.2, 0.2, 0.2, 0.0); // titredi ama dayandı
            return;
        }
        if (s.is(Scp575.STRONG_LIGHTS)) {
            // Pahalı ve nadir ışıklar kırılmaz, kararır (kullanıcının kararı): kısmi ya da tam, rastgele.
            DarkenedLightBlock.darken(level, best, rnd.nextBoolean());
            level.playSound(null, x, y, z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.4F + rnd.nextFloat() * 0.2F);
            level.sendParticles(ParticleTypes.SQUID_INK, x, y, z, 10, 0.25, 0.25, 0.25, 0.01);
            retarget = 0;
            return;
        }
        if (s.hasProperty(BlockStateProperties.LIT)) {
            level.setBlockAndUpdate(best, s.setValue(BlockStateProperties.LIT, false));
        } else {
            // Söndürülen meşale ve fener eşya olarak düşmez, yok olur (yeniden konup sonsuza dek kullanılmasın).
            level.removeBlock(best, false);
        }
        level.playSound(null, x, y, z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.6F + rnd.nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 8, 0.15, 0.2, 0.15, 0.01);
        retarget = 0;
    }
}
