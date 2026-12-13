package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Giysinin içindeki artık insan değildir: suyun altında başlığını açan sekiz saniyede sıvıya dönüşür. Geri dönüşü
 * yoktur. Bakış yere iner, bacaklar ve eller tutmaz, sonunda geriye yalnızca bulanık su kalır.
 *
 * <p>Sunucu karar verir ve ilerletir; istemci aynı sayacı kendi tarafında yürütüp görüntüyü çizer.</p>
 */
public final class Melting {
    public static final int DURATION = 8 * 20;
    /** Dönen dalgıcın sonu: giysi içeriden suyla dolar, bu anda başlıktan su, iki göz ve dişler boşalır. */
    public static final int SPILL = 60;
    /** Boş giysi bu anda devrilir. */
    public static final int FALL = 122;
    private static final int POUR = 180;
    /** Giysi bu kadar süre giyildikten sonra kilitlenir; daha erken çıkaran bir şey olmadan çıkarır. */
    private static final int SEAL = 3 * 20;
    private static final String SEALED = "scpkorku_sealed", AGE = "scpkorku_melting", CAUSE = "scpkorku_melt_cause";
    private static final UUID SLOW = UUID.fromString("7d1f0f5e-6a1b-4f0e-9d0c-186118611862");
    private static final DustParticleOptions LIQUID = new DustParticleOptions(new Vector3f(0.36F, 0.10F, 0.08F), 1.6F);

    /** İki tarafın sayaçları ayrı tutulur: tek kişilik oyunda ikisi aynı süreçtedir. */
    private static final Map<UUID, Integer> SERVER = new ConcurrentHashMap<>(), CLIENT = new ConcurrentHashMap<>();

    /** İstemcinin bildiği, giysisi boşalanlar. */
    private static final Set<UUID> POURING = ConcurrentHashMap.newKeySet();

    /** Neden: başlığı açtı, çanı kaçırıp camı çatladı ya da kanlı yağmur dindi. */
    enum Cause {
        OPENED("melt", ModRegistry.SCP1861_DISSOLVE_DAMAGE),
        LOST("melt_lost", ModRegistry.SCP1861_LOST_DAMAGE),
        DRIED("melt_dried", ModRegistry.SCP1861_DRIED_DAMAGE);

        final String message;
        final ResourceKey<DamageType> damage;

        Cause(String message, ResourceKey<DamageType> damage) {
            this.message = message;
            this.damage = damage;
        }
    }

    private Melting() {}

    private static Map<UUID, Integer> ages(Player p) {
        return p.level() != null && p.level().isClientSide ? CLIENT : SERVER;
    }

    public static boolean isMelting(Player p) {
        return ages(p).containsKey(p.getUUID());
    }

    /** Su dünyasından dönmüş biri: bedeni sıvıya dönüşmez, giysisinden dökülür. */
    public static boolean isPouring(Player p) {
        return isMelting(p) && (p.level().isClientSide ? POURING.contains(p.getUUID()) : Returned.is(p));
    }

    /** 0 sağlam, 1 bütünüyle sıvı. */
    public static float amount(Player p, float partial) {
        return Mth.clamp(age(p, partial) / (isPouring(p) ? POUR : DURATION), 0.0F, 1.0F);
    }

    /** Başladığından beri geçen süre (tick); erimiyorsa 0. */
    public static float age(Player p, float partial) {
        Integer age = ages(p).get(p.getUUID());
        return age == null ? 0.0F : age + partial;
    }

    // ------------------------------------------------------------------ sunucu

    static void tick(ServerPlayer p) {
        CompoundTag data = p.getPersistentData();
        if (data.contains(AGE)) {
            melt(p, data);
            return;
        }
        if (!Scp1861.isBeyond(p.level())) {
            if (data.contains(SEALED)) data.remove(SEALED);
            return;
        }
        if (!p.isAlive() || p.isSpectator() || SubmarineInterior.isMoving(p)) return;
        if (DivingSuitItem.isWearing(p)) {
            int worn = data.getInt(SEALED);
            if (worn <= SEAL) data.putInt(SEALED, worn + 1);
            if (worn == SEAL) {
                p.displayClientMessage(Component.translatable("message.scpkorku.suit_sealed").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC), true);
                p.playNotifySound(ModRegistry.SCP1861_CLANG.get(), SoundSource.PLAYERS, 0.5F, 0.8F);
            }
        } else if (!p.getAbilities().invulnerable && (data.getInt(SEALED) > SEAL || Depths.isDepths(p.level()))) {
            start(p, Cause.OPENED);
        } else {
            data.remove(SEALED);
        }
    }

    static void start(ServerPlayer p, Cause cause) {
        if (p.getPersistentData().contains(AGE)) return;
        p.getPersistentData().putInt(AGE, 0);
        p.getPersistentData().putInt(CAUSE, cause.ordinal());
        SERVER.put(p.getUUID(), 0);
        p.stopUsingItem();
        p.closeContainer();
        p.level().playSound(null, p, ModRegistry.SCP1861_DISSOLVE.get(), SoundSource.PLAYERS, 1.2F, 1.0F);
        p.stopRiding();
        String message = cause == Cause.OPENED && Returned.is(p) ? "pour_opened" : cause.message;
        p.displayClientMessage(Component.translatable("message.scpkorku." + message)
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
        Scp1861Network.melt(p, 0);
    }

    private static void melt(ServerPlayer p, CompoundTag data) {
        if (!p.isAlive()) {
            stop(p);
            return;
        }
        if (p.getAbilities().invulnerable || p.isSpectator()) {
            stop(p);
            Scp1861Network.melt(p, -1);
            return;
        }
        int age = data.getInt(AGE) + 1;
        data.putInt(AGE, age);
        SERVER.put(p.getUUID(), age);
        if (age % 20 == 0) Scp1861Network.melt(p, age);
        if (Returned.is(p)) {
            pour(p, data, age);
            return;
        }
        float k = (float) age / DURATION;
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && age % 4 == 0) {
            speed.removeModifier(SLOW);
            speed.addTransientModifier(new AttributeModifier(SLOW, "Melting", -Math.min(0.97, k * 1.15), AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        // Can da onunla birlikte akar.
        float left = p.getMaxHealth() * (1.0F - k) + 0.5F;
        if (p.getHealth() > left) p.setHealth(left);
        if (age == DURATION / 2) {
            p.displayClientMessage(Component.translatable("message.scpkorku.melt_half").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
        }
        ServerLevel level = p.serverLevel();
        double top = p.getY() + 1.7 * (1.0 - k * 0.85);
        show(p, LIQUID, (p.getY() + top) / 2, 2 + (int) (k * 7), 0.2 + k * 0.35, (top - p.getY()) / 4, 0.0);
        if (age % 3 == 0) {
            show(p, p.isInWater() ? ParticleTypes.BUBBLE : ParticleTypes.FALLING_WATER, top, 3, 0.2, 0.1, 0.02);
        }
        if (age < DURATION) return;

        show(p, LIQUID, p.getY() + 0.25, 90, 0.8, 0.2, 0.0);
        show(p, p.isInWater() ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH, p.getY() + 0.2, 40, 0.5, 0.1, 0.1);
        level.playSound(null, p.blockPosition(), ModRegistry.SCP1861_VANISH.get(), SoundSource.PLAYERS, 1.0F, 0.7F);
        kill(p, data);
    }

    private static void kill(ServerPlayer p, CompoundTag data) {
        ResourceKey<DamageType> type = Cause.values()[Mth.clamp(data.getInt(CAUSE), 0, Cause.values().length - 1)].damage;
        p.invulnerableTime = 0;
        p.hurt(new DamageSource(p.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type)), Float.MAX_VALUE);
        if (p.isAlive()) {
            stop(p);
            Scp1861Network.melt(p, -1);
        }
    }

    // ------------------------------------------------------------------ giysinin boşalması

    private static void pour(ServerPlayer p, CompoundTag data, int age) {
        ServerLevel level = p.serverLevel();
        boolean open = data.getInt(CAUSE) == Cause.OPENED.ordinal(), wet = p.isInWater();
        Returned.seal(p, open);
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && age % 4 == 0) {
            speed.removeModifier(SLOW);
            speed.addTransientModifier(new AttributeModifier(SLOW, "Melting", -Math.min(1.0, age / (double) SPILL), AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        float fall = Mth.clamp((age - FALL) / 14.0F, 0.0F, 1.0F);
        Vec3 dir = Vec3.directionFromRotation(0.0F, p.yBodyRot);
        Vec3 head = p.position().add(dir.scale(0.3 + fall * 0.9)).add(0.0, Mth.lerp(Mth.clamp(age / 45.0, 0.0, 1.0), 1.5, 0.95) * (1.0 - fall * 0.85), 0.0);
        if (age < SPILL) {
            // Dikişlerden sızar.
            show(p, wet ? ParticleTypes.BUBBLE : ParticleTypes.FALLING_WATER, p.getY() + 0.8, 1 + age / 12, 0.25, 0.4, 0.0);
            if (age % 14 == 0) level.playSound(null, p, ModRegistry.SCP1861_CLANG.get(), SoundSource.PLAYERS, 0.3F, 0.6F);
            return;
        }
        if (age == SPILL) {
            level.playSound(null, head.x, head.y, head.z, ModRegistry.SCP1861_SPILL.get(), SoundSource.PLAYERS, 1.3F, 1.0F);
            level.sendParticles(ModRegistry.BLOOD_SPLASH.get(), head.x, head.y, head.z, 40, 0.15, 0.1, 0.15, 0.1);
            RemainsEntity.spill(level, head, dir, p.getUUID(), 9, RemainsEntity.PLAYER_LIFE);
        }
        double gush = 1.0 - Mth.clamp((age - SPILL) / 75.0, 0.0, 1.0);
        for (int i = 0; i < 7 * gush; i++) {
            double t = level.random.nextDouble(), drop = t * t * (head.y - p.getY());
            level.sendParticles(wet ? ParticleTypes.BUBBLE : ParticleTypes.FALLING_WATER,
                    head.x + dir.x * t * 0.55, head.y - drop, head.z + dir.z * t * 0.55, 2, 0.10, 0.04, 0.10, 0.0);
        }
        if (age % 2 == 0 && gush > 0.05) {
            double x = head.x + dir.x * 0.5, z = head.z + dir.z * 0.5;
            level.sendParticles(ParticleTypes.SPLASH, x, p.getY() + 0.1, z, 1 + (int) (14 * gush), 0.35, 0.02, 0.35, 0.0);
            level.sendParticles(ModRegistry.BLOOD_SPLASH.get(), x, p.getY() + 0.1, z, 1 + (int) (4 * gush), 0.4, 0.02, 0.4, 0.0);
        }
        if (age == SPILL + 14) tell(p, "pour_eyes");
        if (age == FALL + 4) {
            level.playSound(null, p, ModRegistry.SCP1861_COLLAPSE.get(), SoundSource.PLAYERS, 1.0F, 0.9F);
            tell(p, "pour_empty");
        }
        if (age < POUR) return;
        RemainsEntity.leaveSuit(level, p.position(), p.yBodyRot, open);
        BloodRain.get(level).remember(p);
        kill(p, data);
    }

    private static void tell(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable("message.scpkorku." + key).withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
    }

    /** Dışarıdan bakanlar görür; eriyenin kendi gözünün önünü kapatmasın. */
    private static void show(ServerPlayer p, ParticleOptions particle, double y, int count, double wide, double high, double speed) {
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other != p) p.serverLevel().sendParticles(other, particle, false, p.getX(), y, p.getZ(), count, wide, high, wide, speed);
        }
    }

    static void stop(ServerPlayer p) {
        p.getPersistentData().remove(AGE);
        p.getPersistentData().remove(SEALED);
        SERVER.remove(p.getUUID());
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SLOW);
        p.refreshDimensions();
    }

    static void forget(Player p) {
        SERVER.remove(p.getUUID());
    }

    // ------------------------------------------------------------------ istemci

    /** @param age -1 ise durur */
    static void receive(UUID id, int age, boolean pouring) {
        if (age < 0) CLIENT.remove(id);
        else CLIENT.put(id, age);
        if (age >= 0 && pouring) POURING.add(id);
        else POURING.remove(id);
    }

    /** Eriyip ölen yeniden doğunca bedeni geri gelir. */
    public static void clientTick(Level level) {
        CLIENT.replaceAll((id, age) -> age + 1);
        CLIENT.entrySet().removeIf(e -> {
            if (e.getValue() < (POURING.contains(e.getKey()) ? POUR : DURATION) + 8) return false;
            Player p = level.getPlayerByUUID(e.getKey());
            if (p != null && !p.isAlive()) return false;
            POURING.remove(e.getKey());
            return true;
        });
    }

    public static void clientClear() {
        CLIENT.clear();
        POURING.clear();
    }
}
