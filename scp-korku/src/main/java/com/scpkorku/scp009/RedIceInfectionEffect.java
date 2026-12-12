package com.scpkorku.scp009;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * SCP-009 enfeksiyonu: 1 dakika, 3 aşama, tedavisi yok.
 * - Yürüme hızı yavaş yavaş sıfıra iner.
 * - 2. aşamada ayaklar donar: zıplanamaz, envanter açılamaz (bkz. Scp009Events, ClientForgeEvents).
 * - Süre bitince canlı içten donarak ölür; oyuncunun yerinde donmuş heykeli kalır.
 */
public class RedIceInfectionEffect extends MobEffect {
    private static final UUID SLOW_ID = UUID.fromString("6f1e0b3a-9c1d-4b55-8f2a-0a9e2d7c0091");

    public RedIceInfectionEffect() {
        super(MobEffectCategory.HARMFUL, 0xB0101A);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (!(entity.level() instanceof ServerLevel level) || !entity.isAlive()) return;
        MobEffectInstance inst = entity.getEffect(this);
        if (inst == null) return;

        int remaining = inst.getDuration();
        int elapsed = Scp009.INFECTION_TICKS - remaining;
        int stage = Scp009.stageForElapsed(elapsed);

        // Ekranda donma buzlanması (vanilla toz kar efekti). 3. aşamada tamamen donmuş sayılır.
        int frost = switch (stage) {
            case 1 -> 60;
            case 2 -> 110;
            default -> entity.getTicksRequiredToFreeze() + 10;
        };
        if (entity.getTicksFrozen() < frost + 2) entity.setTicksFrozen(frost + 2);

        // Yürüme yavaş yavaş gider: hız süre boyunca neredeyse sıfıra iner.
        if (elapsed % 5 == 0) {
            AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                double slow = Math.min(0.95, (double) elapsed / Scp009.INFECTION_TICKS * 1.05);
                speed.removeModifier(SLOW_ID);
                speed.addTransientModifier(new AttributeModifier(SLOW_ID, "SCP-009 donma", -slow, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }

        if (elapsed % 10 == 0) {
            level.sendParticles(Scp009.RED_DUST, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6, entity.getZ(),
                    2 + stage * 2, entity.getBbWidth() * 0.4, entity.getBbHeight() * 0.3, entity.getBbWidth() * 0.4, 0.0);
        }

        if (elapsed == Scp009.STAGE2_AT || elapsed == Scp009.STAGE3_AT) {
            level.playSound(null, entity.blockPosition(), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.HOSTILE, 1.0F, 0.5F);
            if (entity instanceof Player p) {
                String key = elapsed == Scp009.STAGE2_AT ? "message.scpkorku.stage2" : "message.scpkorku.stage3";
                p.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), false);
            }
        }

        // Süre doldu: tamamen kırmızı buza dönüşür.
        if (remaining <= 1) {
            entity.hurt(Scp009.damageSource(level), Float.MAX_VALUE);
        }
    }

    @Override
    public void removeAttributeModifiers(LivingEntity entity, AttributeMap map, int amplifier) {
        super.removeAttributeModifiers(entity, map, amplifier);
        AttributeInstance speed = map.getInstance(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SLOW_ID);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>(); // süt dahil hiçbir şey iyileştirmez
    }
}
