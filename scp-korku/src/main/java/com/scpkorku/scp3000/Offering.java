package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Optional;

/**
 * SCP-3000'e yalnız köylü yedirilir. Köylüye (vanilla'da olmaz) kement takılabilir; kementle götürülen köylü ne
 * olacağını sezer: kaçmaya çalışıp kemendi çeker, yalvarır, hendeğe yaklaştıkça çığlık atar. Başın ağzındayken de
 * bağırır. Sözleri yakındaki oyunculara "Köylü: ..." diye gider ({@code offering.scpkorku.*}).
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Offering {
    /** Söz sayıları: {@code offering.scpkorku.beg.<n>}, {@code .panic.<n>}, {@code .mouth.<n>}. */
    private static final int BEG = 12, PANIC = 10, MOUTH = 6;
    private static final String NEXT_SAY = "scpkorku_offer_say", NEXT_PULL = "scpkorku_offer_pull", LAST = "scpkorku_offer_last";

    private Offering() {}

    @SubscribeEvent
    public static void onLeash(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (!stack.is(Items.LEAD) || !(event.getTarget() instanceof Villager villager)) return;
        if (villager.isBaby() || villager.isLeashed() || !villager.isAlive()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getLevel().isClientSide) return;
        villager.setLeashedTo(player, true);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        villager.playSound(SoundEvents.LEASH_KNOT_PLACE, 1.0F, 1.0F);
        // İlk anda anlar.
        CompoundTag data = villager.getPersistentData();
        data.putLong(NEXT_SAY, 0L);
        data.putLong(NEXT_PULL, villager.level().getGameTime() + 30);
    }

    @SubscribeEvent
    public static void onVillagerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Villager villager) || !(villager.level() instanceof ServerLevel level) || !villager.isAlive()) return;
        boolean inMouth = villager.getVehicle() instanceof HeadEntity;
        if (!inMouth && !villager.isLeashed()) return;
        CompoundTag data = villager.getPersistentData();
        long now = level.getGameTime();
        RandomSource random = villager.getRandom();
        if (inMouth) {
            // Ağızdayken boğulmaz: yutulmadan ölürse besleme boşa giderdi.
            villager.setAirSupply(villager.getMaxAirSupply());
            if (now >= data.getLong(NEXT_SAY)) {
                data.putLong(NEXT_SAY, now + 25 + random.nextInt(25));
                say(villager, data, "mouth", MOUTH, random);
                scream(villager, random, 1.3F);
            } else if (random.nextInt(14) == 0) {
                villager.playSound(SoundEvents.VILLAGER_HURT, 1.6F, 0.8F + random.nextFloat() * 0.5F);
            }
            return;
        }

        Entity holder = villager.getLeashHolder();
        boolean panic = panics(level, villager);
        if (holder != null) villager.getLookControl().setLookAt(holder, 30.0F, 30.0F);
        if (now >= data.getLong(NEXT_SAY)) {
            data.putLong(NEXT_SAY, now + (panic ? 80 + random.nextInt(60) : 180 + random.nextInt(120)));
            say(villager, data, panic ? "panic" : "beg", panic ? PANIC : BEG, random);
            if (panic) scream(villager, random, 1.0F);
            else villager.playSound(ModRegistry.SCP3000_PLEA.get(), 1.0F, 0.9F + random.nextFloat() * 0.2F);
        }
        // Kaçmaya çalışır: kemendin öbür ucundan ters yöne atılır.
        if (holder != null && now >= data.getLong(NEXT_PULL)) {
            data.putLong(NEXT_PULL, now + (panic ? 20 + random.nextInt(25) : 45 + random.nextInt(40)));
            Vec3 away = villager.position().subtract(holder.position()).multiply(1.0, 0.0, 1.0);
            if (away.lengthSqr() < 1.0E-4) away = new Vec3(random.nextDouble() - 0.5, 0.0, random.nextDouble() - 0.5);
            away = away.normalize().scale(panic ? 0.55 : 0.35);
            double up = villager.onGround() ? 0.32 : villager.isInWater() ? 0.12 : 0.0;
            villager.setDeltaMovement(villager.getDeltaMovement().add(away.x, up, away.z));
            villager.hurtMarked = true;
            if (random.nextInt(panic ? 2 : 4) == 0) villager.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.1F + random.nextFloat() * 0.3F);
        }
    }

    /** Hendeğe yakın ya da suya girmiş: ne olacağını anladı. */
    private static boolean panics(ServerLevel level, Villager villager) {
        if (level.dimension() != Level.OVERWORLD) return false;
        Optional<Trench> trench = Trench.of(level);
        if (trench.isEmpty()) return false;
        if (trench.get().near(villager.getX(), villager.getZ(), 64)) return true;
        return villager.isInWater() && villager.position().distanceTo(trench.get().body.home()) < 160.0;
    }

    private static void scream(Villager villager, RandomSource random, float pitch) {
        villager.playSound(ModRegistry.SCP3000_SCREAM.get(), 2.0F, pitch * (0.9F + random.nextFloat() * 0.2F));
    }

    /** Son üç söz tekrarlanmaz. */
    private static void say(Villager villager, CompoundTag data, String kind, int count, RandomSource random) {
        String last = data.getString(LAST);
        String key = kind + "." + (random.nextInt(count) + 1);
        for (int i = 0; i < 8 && last.contains("," + key + ","); i++) key = kind + "." + (random.nextInt(count) + 1);
        String[] parts = ("," + key + last).split(",");
        StringBuilder kept = new StringBuilder(",");
        for (int i = 1; i < Math.min(parts.length, 4); i++) kept.append(parts[i]).append(',');
        data.putString(LAST, kept.toString());
        Component line = Component.translatable("offering.scpkorku.say", villager.getDisplayName(),
                Component.translatable("offering.scpkorku." + key)).withStyle(kind.equals("beg") ? ChatFormatting.GRAY : ChatFormatting.RED);
        for (ServerPlayer p : ((ServerLevel) villager.level()).players()) {
            if (p.distanceToSqr(villager) < 24.0 * 24.0) p.sendSystemMessage(line);
        }
    }
}
