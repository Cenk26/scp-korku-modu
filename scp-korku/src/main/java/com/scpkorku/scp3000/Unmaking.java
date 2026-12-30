package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Y-909'u çiğ içmek: insan kendini unutur, geri dönüşü yok. Dokuz saniyede bütün hafıza gider, kendi adının harfleri
 * eksilir; sonra kendi cenazeni hatırlarsın ({@link MemoryScenes.Scene#FUNERAL}) ve anı bitince geriye kimse kalmaz.
 * Süre oyuncu verisinde tutulur: oyundan çıkıp girmek kurtarmaz. Yaratıcı modda anı yaşanır ama ölünmez.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Unmaking {
    private static final String AGE = "scpkorku_unmaking";
    private static final int FADE = 180, REMEMBERED = 10000;

    private Unmaking() {}

    static void start(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (data.getInt(AGE) == 0) data.putInt(AGE, 1);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        CompoundTag data = player.getPersistentData();
        int age = data.getInt(AGE);
        if (age == 0 || !player.isAlive() || MemoryScenes.inScene(player)) return;
        if (player.isSpectator()) {
            data.remove(AGE);
            return;
        }
        data.putInt(AGE, ++age);
        if (age > REMEMBERED) {
            // Anı bitti: geriye kimse kalmadı.
            if (age > REMEMBERED + 12) finish(player);
            return;
        }
        if (age % 10 == 0) Memory.set(player, Math.max(Memory.get(player), (float) age / FADE));
        if (age % 20 == 5) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, Math.min(4, age / 40), false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, false, false, false));
        }
        if (age == 15) tell(player, 1, 0.0F);
        else if (age == 65) tell(player, 2, 0.35F);
        else if (age == 115) tell(player, 3, 0.75F);
        else if (age == 160) tell(player, 4, 1.0F);
        if (age >= FADE) {
            data.putInt(AGE, REMEMBERED);
            // Ağızda, bir şeyin sırtında ya da dalgıçken anı açılmaz; ölüm yine gelir.
            MemoryScenes.enter(player, MemoryScenes.Scene.FUNERAL);
        }
    }

    private static void finish(ServerPlayer player) {
        player.getPersistentData().remove(AGE);
        if (player.getAbilities().instabuild) return;
        player.hurt(Scp3000.rawDamage(player.level()), Float.MAX_VALUE);
    }

    /** Kendi adın; harfleri gittikçe eksilir. */
    private static void tell(ServerPlayer player, int line, float lost) {
        RandomSource random = RandomSource.create(player.getUUID().getLeastSignificantBits());
        StringBuilder name = new StringBuilder();
        for (char c : player.getGameProfile().getName().toCharArray()) name.append(random.nextFloat() < lost ? '_' : c);
        player.displayClientMessage(Component.translatable("message.scpkorku.unmaking." + line, name.toString())
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), false);
        player.playNotifySound(ModRegistry.SCP3000_WHISPER.get(), SoundSource.HOSTILE, 0.8F, 1.0F - line * 0.08F);
    }
}
