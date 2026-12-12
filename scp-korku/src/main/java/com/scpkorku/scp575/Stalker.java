package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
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
    private int nextSound = 20;
    private int nextExtinguish;
    private int nextPrey = 100;
    private int nest;
    private boolean wasHoldingLight;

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
        if (++age == Scp575.DARKEN_AFTER) {
            player.displayClientMessage(Component.translatable("message.scpkorku.darkness_falls")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
        }
        if (age == huntAfter) {
            attackCooldown = 40; // ilk darbeden önce iki saniye: hırıltı, hızlanan adımlar
            play(ModRegistry.SCP575_GROWL.get(), 0.9F);
        }
        if (pos.distanceToSqr(player.position()) > 32 * 32) {
            // Oyuncu kaçtı: karanlık onu izler, en yakın gölgede yeniden belirir. Gölge yoksa bekler.
            Vec3 spot = findSpot(level, player, 9.0, rnd);
            if (spot != null) pos = target = spot;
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
        boolean moved = move(level, phase, light, threatened);
        sounds(phase);
        footsteps(level, phase, moved);

        if (phase != Phase.WHISPER && player.tickCount % 10 == 0) {
            // Gizli efekt: istemciye "karanlık çöktü" der; simgesi ve parçacığı yok, süt silmez.
            // Güç: 0 = karanlık çöktü / oyuncu ışıkta, 1 = avlanıyor, 2 = avlanıyor ve çok yakın ya da kızışmış.
            int amp = phase != Phase.HUNT || !threatened ? 0
                    : pos.distanceTo(player.position()) < 4.0 || frenzy() > 0.6 ? 2 : 1;
            player.addEffect(new MobEffectInstance(ModRegistry.PREDATORY_DARKNESS.get(), 60, amp, false, false, false));
        }
        if (player.tickCount % 100 == 0) nest = BoneRemainsBlock.countNear(level, BlockPos.containing(pos), 5, 3);

        if (phase == Phase.HUNT && threatened && !light && retreat == 0 && attackCooldown == 0) strike(level);
        if (phase != Phase.WHISPER && --nextExtinguish <= 0) {
            // Oynarken ışıkları birer birer söndürür; avda ışık tutan oyuncunun çevresini daha hızlı yer.
            nextExtinguish = phase == Phase.PLAY ? 50 + rnd.nextInt(50) : (light ? 100 : 160) + rnd.nextInt(200);
            extinguishNearestLight(level);
        }
        if (phase != Phase.WHISPER && --nextPrey <= 0) {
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

        Vec3 d = target.subtract(pos);
        Vec3 next = d.length() > speed ? pos.add(d.normalize().scale(speed)) : target;
        BlockPos nextBlock = BlockPos.containing(next);
        boolean hereDark = Scp575.isShadow(level, BlockPos.containing(pos));
        if (Scp575.isCalcium(level, nextBlock) || (hereDark && !Scp575.isShadow(level, nextBlock))) {
            retarget = 0; // kalsiyuma ya da ışığa çarptı: başka yol arar
            return false;
        }
        boolean moved = next.distanceToSqr(pos) > 1.0E-4;
        pos = next;
        return moved;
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
        for (int i = 0; i < 12; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = Math.max(0.8, distance + (rnd.nextDouble() * 2 - 1));
            Vec3 t = player.position().add(Math.cos(a) * r, 0.3 + rnd.nextDouble() * 1.3, Math.sin(a) * r);
            if (valid(level, t)) return t;
        }
        return null;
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
        if (screamCooldown > 0 || phase() == Phase.WHISPER) return;
        if (pos.distanceToSqr(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5) > 10 * 10) return;
        screamCooldown = 120;
        retreat = 40 + rnd.nextInt(20);
        retarget = 0;
        level.playSound(null, pos.x, pos.y, pos.z, ModRegistry.SCP575_SCREAM.get(), SoundSource.HOSTILE, 1.6F,
                0.9F + rnd.nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.SQUID_INK, pos.x, pos.y, pos.z, 30, 0.5, 0.6, 0.5, 0.05);
    }

    /** Yakındaki başka canlıları da yer; ölenlerden kemik kalır, yuva büyür. İskeletlerde sindirecek bir şey yok. */
    private void huntOtherPrey(ServerLevel level) {
        List<Mob> prey = level.getEntitiesOfClass(Mob.class, new AABB(pos, pos).inflate(6.0), m -> m.isAlive()
                && !m.getType().is(EntityTypeTags.SKELETONS)
                && Scp575.isDark(level, m.blockPosition())
                && !Scp575.calciumBetween(level, pos, m.position().add(0, m.getBbHeight() * 0.5, 0)));
        if (prey.isEmpty()) return;
        Mob m = prey.get(rnd.nextInt(prey.size()));
        if (m.hurt(Scp575.damageSource(level, pos), 4.0F)) {
            m.knockback(0.5, pos.x - m.getX(), pos.z - m.getZ());
            level.playSound(null, m.getX(), m.getY(), m.getZ(), ModRegistry.SCP575_STRIKE.get(), SoundSource.HOSTILE, 0.8F, 0.9F);
        }
    }

    // ---------------------------------------------------------------- ışığı söndürme

    /**
     * Işığın kenarından yer: noktaya en yakın ışık kaynağı söner. Meşale, mum, kamp ateşi hep söner;
     * fener ve ışıltı taşı gibi güçlü ışıklar her denemede yalnız %25 olasılıkla.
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
        if (s.hasProperty(BlockStateProperties.LIT)) {
            level.setBlockAndUpdate(best, s.setValue(BlockStateProperties.LIT, false));
        } else {
            level.destroyBlock(best, true);
        }
        level.playSound(null, x, y, z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.6F + rnd.nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 8, 0.15, 0.2, 0.15, 0.01);
        retarget = 0;
    }
}
