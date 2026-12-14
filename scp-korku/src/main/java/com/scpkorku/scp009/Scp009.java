package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

/** SCP-009 (Kırmızı Buz) ortak kuralları. */
public final class Scp009 {
    /** Enfeksiyonun toplam süresi: 1 dakika. Sonunda ölüm; tedavisi yok. */
    public static final int INFECTION_TICKS = 60 * 20;
    /** 2. aşama (ayaklar donar) 20. saniyede, 3. aşama 40. saniyede başlar. */
    public static final int STAGE2_AT = 20 * 20;
    public static final int STAGE3_AT = 40 * 20;

    /** Soğutucunun SCP-009'u sabit tuttuğu yarıçap (blok). */
    public static final int COOLER_RADIUS = 5;

    /** Dolu kabın dayandığı süre: 3 dakika. Sonunda kap çatlar ve taşıyanı enfekte eder. */
    public static final int JAR_TICKS = 3 * 60 * 20;

    /** Buhar bulutlarını işaretleyen etiket (kayıtta korunur). */
    public static final String VAPOR_TAG = "scpkorku_red_ice_vapor";

    public static final DustParticleOptions RED_DUST = new DustParticleOptions(new Vector3f(0.75F, 0.04F, 0.09F), 1.3F);

    private Scp009() {}

    public static boolean isInfected(LivingEntity e) {
        return e.hasEffect(ModRegistry.RED_ICE_INFECTION.get());
    }

    public static int stageForElapsed(int elapsed) {
        return elapsed < STAGE2_AT ? 1 : elapsed < STAGE3_AT ? 2 : 3;
    }

    /** 0 = enfekte değil, 1-3 = aşama. */
    public static int stage(LivingEntity e) {
        MobEffectInstance inst = e.getEffect(ModRegistry.RED_ICE_INFECTION.get());
        if (inst == null) return 0;
        return stageForElapsed(INFECTION_TICKS - inst.getDuration());
    }

    public static boolean hasGasMask(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.HEAD).is(ModRegistry.GAS_MASK.get());
    }

    public static boolean hasHazmatBoots(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.FEET).is(ModRegistry.HAZMAT_BOOTS.get());
    }

    /** İçinde su olmayan ya da soğuğa bağışık canlılar enfekte olmaz. */
    public static boolean canBeInfected(LivingEntity e) {
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        if (e instanceof ArmorStand) return false;
        return !e.getType().is(EntityTypeTags.FREEZE_IMMUNE_ENTITY_TYPES)
                && !e.getType().is(EntityTypeTags.SKELETONS);
    }

    public static void infect(LivingEntity e) {
        if (e.level().isClientSide || !e.isAlive() || isInfected(e) || !canBeInfected(e)) return;
        e.addEffect(new MobEffectInstance(ModRegistry.RED_ICE_INFECTION.get(), INFECTION_TICKS, 0, false, true, true));
        e.level().playSound(null, e.blockPosition(), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.HOSTILE, 1.0F, 0.6F);
        if (e instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.scpkorku.infected").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), false);
        }
    }

    /** Ayakla temas (blok üstünde yürümek). Koruyucu çizme engeller. */
    public static void contact(LivingEntity e) {
        if (!hasHazmatBoots(e)) infect(e);
    }

    /** Buharı solumak. Gaz maskesi engeller. */
    public static void inhale(LivingEntity e) {
        if (!hasGasMask(e)) infect(e);
    }

    /** Bedenle temas (sarkıta ya da donmuş heykele değmek). Hiçbir şey korumaz. */
    public static void touch(LivingEntity e) {
        infect(e);
    }

    /** Yakında çalışan bir soğutucu var mı? */
    public static boolean isContained(Level level, BlockPos pos) {
        int r = COOLER_RADIUS;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-r, -r, -r), pos.offset(r, r, r))) {
            if (level.getBlockState(p).is(ModRegistry.COOLER.get())) return true;
        }
        return false;
    }

    public static DamageSource damageSource(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ModRegistry.RED_ICE_DAMAGE));
    }

    /**
     * Kırmızı buhar bulutu bırakır. Bulutun kendisi etkisiz bir AreaEffectCloud'dur; içindekileri
     * enfekte etme işini {@link Scp009Events} yapar (gaz maskesi kontrolüyle birlikte).
     */
    public static void releaseVapor(ServerLevel level, BlockPos pos, float radius, int durationTicks) {
        AreaEffectCloud cloud = new AreaEffectCloud(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        cloud.setRadius(radius);
        cloud.setRadiusOnUse(0.0F);
        cloud.setWaitTime(0);
        cloud.setDuration(durationTicks);
        cloud.setRadiusPerTick(-radius / durationTicks * 0.5F);
        cloud.setParticle(RED_DUST);
        cloud.addTag(VAPOR_TAG);
        level.addFreshEntity(cloud);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.5F);
        level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.0F, 0.6F);
        level.sendParticles(RED_DUST, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 40, 0.6, 0.4, 0.6, 0.02);
    }
}
