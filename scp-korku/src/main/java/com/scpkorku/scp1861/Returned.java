package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Su dünyasından dönen oyuncu: artık dalgıç odur. Yeni bir kanlı yağmurla kendi kıyısına çıkar; adı görünmez, sesi
 * başlığın içinden gelir, hiçbir şey onu yaralayamaz. Köylüleri ve arkadaşlarını yakalayıp denizaltına götürebilir
 * ya da onları uyarabilir. Yağmur dinince giysinin içinde ayakta duracak bir şey kalmaz ({@link Melting}).
 *
 * <p>Durum sunucuda oyuncunun verisinde, istemcide giysinin üstündeki işarette ({@link #TAG}) durur.</p>
 */
public final class Returned {
    /** Giysideki işaret: ekipmanla birlikte herkese kendiliğinden bildirilir. */
    static final String TAG = "Returned";
    private static final String OPEN = "Open";
    /** Döndüğünden beri geçen süre. */
    private static final String STATE = "scpkorku_returned";
    private static final UUID BURDEN = UUID.fromString("7d1f0f5e-6a1b-4f0e-9d0c-186118611863");
    /** Yağmurun dışında bu kadar dayanır. */
    private static final int DRY_LIMIT = 8 * 20;
    private static final int ESCAPE_HITS = 6;

    /** Oyun açıkken tutulan, kaydedilmeyen durum. */
    private static final class Body {
        @Nullable
        LivingEntity held;
        int heldFor, hits, cooldown, dry, taken;
        Vec3 step = Vec3.ZERO, last = Vec3.ZERO;
    }

    private static final Map<UUID, Body> BODIES = new HashMap<>();

    private Returned() {}

    /** Her iki yanda çalışır. */
    public static boolean is(Entity e) {
        if (!(e instanceof Player p)) return false;
        return p.level().isClientSide ? isMarked(p.getItemBySlot(EquipmentSlot.CHEST)) : p.getPersistentData().contains(STATE);
    }

    static boolean isMarked(ItemStack stack) {
        return stack.is(ModRegistry.DIVING_SUIT.get()) && stack.getTag() != null && stack.getTag().getBoolean(TAG);
    }

    private static void tell(ServerPlayer p, String key, ChatFormatting color) {
        p.displayClientMessage(Component.translatable("message.scpkorku." + key).withStyle(color, ChatFormatting.ITALIC), true);
    }

    // ------------------------------------------------------------------ başlangıç ve bitiş

    static void begin(ServerPlayer p) {
        ItemStack worn = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!worn.is(ModRegistry.DIVING_SUIT.get())) {
            ItemStack suit = new ItemStack(ModRegistry.DIVING_SUIT.get());
            p.setItemSlot(EquipmentSlot.CHEST, suit);
            if (!worn.isEmpty() && !p.getInventory().add(worn)) p.drop(worn, false);
            worn = suit;
        }
        worn.getOrCreateTag().putBoolean(TAG, true);
        p.getPersistentData().putInt(STATE, 0);
        BODIES.put(p.getUUID(), new Body());
        p.setHealth(p.getMaxHealth());
        p.setAirSupply(p.getMaxAirSupply());
        p.clearFire();
    }

    /** Boşalan giysi çıkarılamaz: çıkarılmışsa, başlığı açık olarak yerine döner. */
    static void seal(ServerPlayer p, boolean open) {
        ItemStack worn = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!isMarked(worn)) {
            SubmarineInterior.stripSuit(p);
            worn = p.getItemBySlot(EquipmentSlot.CHEST);
            ItemStack suit = new ItemStack(ModRegistry.DIVING_SUIT.get());
            suit.getOrCreateTag().putBoolean(TAG, true);
            p.setItemSlot(EquipmentSlot.CHEST, suit);
            if (!worn.isEmpty() && !p.getInventory().add(worn)) p.drop(worn, false);
            worn = suit;
        }
        if (open && !isOpen(worn)) worn.getOrCreateTag().putBoolean(OPEN, true);
    }

    private static boolean isOpen(ItemStack suit) {
        return suit.getTag() != null && suit.getTag().getBoolean(OPEN);
    }

    /** Başlığını kendi eliyle açtı. Her iki yanda çalışır. */
    public static boolean isOpen(Player p) {
        return isOpen(p.getItemBySlot(EquipmentSlot.CHEST));
    }

    /** Yalnızca deneme komutu ve yaratıcı mod içindir: oyunda bunun geri dönüşü yoktur. */
    static void end(ServerPlayer p) {
        forget(p);
        p.getPersistentData().remove(STATE);
        SubmarineInterior.stripSuit(p);
    }

    /** Oyundan çıktı ya da öldü: tuttuğunu bırakır. */
    static void forget(ServerPlayer p) {
        release(p);
        BODIES.remove(p.getUUID());
    }

    // ------------------------------------------------------------------ akış

    static void tick(ServerPlayer p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(STATE)) return;
        Body body = BODIES.computeIfAbsent(p.getUUID(), id -> new Body());
        if (!p.isAlive() || p.isSpectator() || Melting.isMelting(p)) {
            release(p);
            return;
        }
        BloodRain rain = BloodRain.get(p.serverLevel());
        if (p.getAbilities().invulnerable) {
            if (!rain.isActive()) {
                end(p);
                return;
            }
        } else if (!DivingSuitItem.isWearing(p)) {
            release(p);
            Melting.start(p, Melting.Cause.OPENED);
            return;
        } else if (!rain.isActive() || body.dry >= DRY_LIMIT) {
            release(p);
            Melting.start(p, Melting.Cause.DRIED);
            return;
        }
        int time = data.getInt(STATE) + 1;
        data.putInt(STATE, time);
        switch (time) {
            case 50 -> tell(p, "returned_ashore", ChatFormatting.DARK_AQUA);
            case 150 -> tell(p, "returned_body", ChatFormatting.DARK_AQUA);
            case 250 -> tell(p, "returned_waiting", ChatFormatting.DARK_AQUA);
            case 330 -> tell(p, "returned_task", ChatFormatting.DARK_AQUA);
            default -> {}
        }
        if (rain.covers(p.level(), p.getX(), p.getZ())) {
            if (body.dry > 0) body.dry--;
        } else if (body.dry++ % 60 == 0) {
            tell(p, "returned_dry", ChatFormatting.DARK_RED);
        }

        // Giysinin içinde acıkan, boğulan, yanan biri yok.
        if (time % 20 == 0) p.getFoodData().setExhaustion(0.0F);
        p.setAirSupply(p.getMaxAirSupply());
        if (p.isOnFire()) p.clearFire();
        if (p.getHealth() < p.getMaxHealth()) p.setHealth(p.getMaxHealth());

        traces(p, body);
        if (time % 5 == 0) frighten(p, body);
        if (body.cooldown > 0) body.cooldown--;
        if (body.held != null) drag(p, body, rain);
    }

    /** Ağır çizmelerin sesi ve giysiden damlayan su. */
    private static void traces(ServerPlayer p, Body body) {
        ServerLevel level = p.serverLevel();
        if (p.onGround() && p.position().distanceToSqr(body.step) > 1.9 * 1.9) {
            body.step = p.position();
            level.playSound(null, p.getX(), p.getY(), p.getZ(), ModRegistry.SCP1861_STEP.get(), SoundSource.PLAYERS, 0.5F, 0.9F + p.getRandom().nextFloat() * 0.2F);
        }
        if (p.tickCount % 4 != 0) return;
        for (ServerPlayer other : level.players()) {
            if (other != p) level.sendParticles(other, ParticleTypes.FALLING_WATER, false, p.getX(), p.getY() + 1.0, p.getZ(), 2, 0.25, 0.5, 0.25, 0.0);
        }
    }

    /** Köylüler onu tanımaz: gördükleri şey kapılarına gelen dalgıçtır. */
    private static void frighten(ServerPlayer p, Body body) {
        for (Villager v : p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(9.0, 4.0, 9.0))) {
            if (v != body.held && !v.isSleeping() && v.hasLineOfSight(p)) v.getBrain().setMemoryWithExpiry(MemoryModuleType.NEAREST_HOSTILE, p, 20L);
        }
    }

    // ------------------------------------------------------------------ yakalama

    /** @return bu canlı tutulup götürülebilir mi */
    private static boolean canTake(Player p, Entity e) {
        if (e instanceof AbstractVillager v) return !v.isBaby() && v.isAlive();
        return e instanceof Player other && other != p && other.isAlive() && !is(other) && !other.isCreative() && !other.isSpectator() && !other.isPassenger();
    }

    private static void take(ServerPlayer p, LivingEntity who) {
        Body body = BODIES.computeIfAbsent(p.getUUID(), id -> new Body());
        if (body.cooldown > 0) return;
        body.cooldown = 8;
        if (body.held != null) {
            boolean same = body.held == who;
            release(p);
            if (same) return;
        }
        // Aynı kişiyi iki dalgıç birden çekiştirmesin.
        if (BODIES.values().stream().anyMatch(b -> b.held == who)) return;
        if (who.isSleeping()) who.stopSleeping();
        who.stopRiding();
        body.held = who;
        body.heldFor = body.hits = 0;
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(BURDEN) == null) {
            speed.addTransientModifier(new AttributeModifier(BURDEN, "Dragging", -0.2, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        p.level().playSound(null, who, ModRegistry.SCP1861_GRAB.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        tell(p, "returned_take", ChatFormatting.GRAY);
        if (who instanceof ServerPlayer other) {
            other.displayClientMessage(Component.translatable("message.scpkorku.diver_grab").withStyle(ChatFormatting.DARK_RED), true);
        }
    }

    private static void release(ServerPlayer p) {
        Body body = BODIES.get(p.getUUID());
        if (body == null || body.held == null) return;
        body.held = null;
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(BURDEN);
    }

    /** Tuttuğu, kolunun ucunda sürüklenir. Denizaltına varınca kapak onu içeri alır. */
    private static void drag(ServerPlayer p, Body body, BloodRain rain) {
        LivingEntity who = body.held;
        Vec3 look = Vec3.directionFromRotation(0.0F, p.getYRot());
        // Sağ kolunda, biraz önünde: yolunu görebilsin. Yürürken geride kalmasın diye gidişin kadar ileri alınır.
        Vec3 going = p.position().subtract(body.last);
        if (going.lengthSqr() > 1.0) going = Vec3.ZERO;
        body.last = p.position();
        Vec3 spot = p.position().add(look.scale(1.2)).add(new Vec3(-look.z, 0.0, look.x).scale(0.85)).add(going.x * 3.0, 0.0, going.z * 3.0);
        AABB box = who.getDimensions(who.getPose()).makeBoundingBox(spot).deflate(0.05);
        if (p.level().getBlockCollisions(who, box).iterator().hasNext()) {
            // Önü kapalı: basamakta bir üste, duvarda yanına alır.
            AABB up = box.move(0.0, 1.0, 0.0);
            spot = p.level().getBlockCollisions(who, up).iterator().hasNext() ? p.position() : spot.add(0.0, 1.0, 0.0);
        }
        if (!who.isAlive() || who.isRemoved() || who.level() != p.level() || who.isPassenger() || is(who)
                || who.distanceToSqr(spot) > 7 * 7) {
            release(p);
            tell(p, "returned_lost", ChatFormatting.GRAY);
            return;
        }
        body.heldFor++;
        who.resetFallDistance();
        who.setAirSupply(who.getMaxAirSupply());
        if (who instanceof ServerPlayer other) {
            // Kendi istemcisi yürütür; yalnızca çekilir.
            Vec3 pull = spot.subtract(other.position());
            if (pull.lengthSqr() > 0.15 * 0.15) {
                other.setDeltaMovement(Mth.clamp(pull.x * 0.4, -0.8, 0.8), Mth.clamp(pull.y * 0.45, -0.5, 0.6), Mth.clamp(pull.z * 0.4, -0.8, 0.8));
                other.hurtMarked = true;
            }
        } else {
            if (who instanceof AbstractVillager v) v.getNavigation().stop();
            who.setDeltaMovement(Vec3.ZERO);
            // Yüzü ona dönük, çırpınarak gelir.
            float yaw = p.getYRot() + 180.0F + Mth.sin(body.heldFor * 0.7F) * 14.0F;
            who.moveTo(spot.x, spot.y, spot.z, yaw, 0.0F);
            who.setYBodyRot(yaw);
            who.setYHeadRot(yaw + Mth.sin(body.heldFor * 0.31F) * 25.0F);
            if (body.heldFor % 45 == 5) who.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.15F + p.getRandom().nextFloat() * 0.15F);
        }
        if (body.heldFor % 5 == 0) {
            for (SubmarineEntity sub : p.level().getEntitiesOfClass(SubmarineEntity.class, p.getBoundingBox().inflate(30.0))) {
                if (sub.isWaiting() && sub.reaches(p)) {
                    deliver(p, body, rain, who);
                    return;
                }
            }
        }
    }

    /** Kapak açılır, biri daha içeri alınır. Karşılığında yağmur biraz daha sürer; dönen de biraz daha yaşar. */
    private static void deliver(ServerPlayer p, Body body, BloodRain rain, LivingEntity who) {
        release(p);
        ServerLevel level = p.serverLevel();
        level.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(), ModRegistry.SCP1861_HATCH.get(), SoundSource.PLAYERS, 1.5F, 1.0F);
        level.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(), ModRegistry.SCP1861_SLAM.get(), SoundSource.PLAYERS, 1.0F, 1.1F);
        if (who instanceof ServerPlayer other) {
            rain.takeAboard(other);
        } else {
            level.sendParticles(ParticleTypes.SPLASH, who.getX(), who.getY() + 1.0, who.getZ(), 50, 0.3, 0.8, 0.3, 0.1);
            who.discard();
            rain.recruit(level);
        }
        rain.extend(level);
        tell(p, body.taken++ == 0 ? "returned_delivered" : "returned_delivered_more", ChatFormatting.DARK_AQUA);
    }

    /** Boş elle kapağa dokundu. */
    static void refuse(ServerPlayer p) {
        p.level().playSound(null, p.getX(), p.getY() + 1.0, p.getZ(), ModRegistry.SCP1861_HATCH.get(), SoundSource.PLAYERS, 1.0F, 1.1F);
        tell(p, "returned_refused", ChatFormatting.DARK_AQUA);
    }

    // ------------------------------------------------------------------ olaylar

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID)
    public static final class ReturnedEvents {
        private ReturnedEvents() {}

        @SubscribeEvent
        public static void onTouchSomeone(PlayerInteractEvent.EntityInteract event) {
            Player p = event.getEntity();
            if (!is(p) || Melting.isMelting(p)) return;
            if (!canTake(p, event.getTarget())) return;
            if (event.getHand() == InteractionHand.MAIN_HAND && p instanceof ServerPlayer sp) take(sp, (LivingEntity) event.getTarget());
            event.setCancellationResult(InteractionResult.sidedSuccess(p.level().isClientSide));
            event.setCanceled(true);
        }

        /** Giysi kırılmaz. Vuruşlar yalnızca bakırı çınlatır; tutulan yeterince vurursa kurtulur. */
        @SubscribeEvent
        public static void onStruck(LivingAttackEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer p) || !is(p) || Melting.isMelting(p)) return;
            DamageSource source = event.getSource();
            if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                    || source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals(ScpKorku.MODID)).orElse(false)) return;
            event.setCanceled(true);
            Entity attacker = source.getEntity();
            Body body = BODIES.get(p.getUUID());
            if (attacker == null || body == null) return;
            p.level().playSound(null, p, ModRegistry.SCP1861_CLANG.get(), SoundSource.PLAYERS, 0.8F, 0.9F + p.getRandom().nextFloat() * 0.2F);
            if (body.held == null || !(attacker instanceof Player)) return;
            body.hits += attacker == body.held ? 1 : 2;
            if (body.hits >= ESCAPE_HITS) {
                release(p);
                body.cooldown = 5 * 20;
                tell(p, "returned_escaped", ChatFormatting.GRAY);
            }
        }

        /** Yaratıklar içinde kimse olmayan bir giysiye saldırmaz. */
        @SubscribeEvent
        public static void onTargeted(LivingChangeTargetEvent event) {
            if (event.getNewTarget() instanceof ServerPlayer p && is(p)) event.setCanceled(true);
        }

        /** Yazdığı, öteki dalgıçların sözleri gibi duyulur: yalnızca yakındakiler, adı olmadan. */
        @SubscribeEvent
        public static void onChat(ServerChatEvent event) {
            ServerPlayer p = event.getPlayer();
            if (!is(p)) return;
            event.setCanceled(true);
            if (Melting.isMelting(p) || !p.isAlive()) return;
            Component line = Component.translatable("diver.scpkorku.format",
                    Component.literal(event.getRawText()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)).withStyle(ChatFormatting.DARK_AQUA);
            for (ServerPlayer other : p.serverLevel().players()) {
                if (other.distanceToSqr(p) < 32 * 32) other.sendSystemMessage(line);
            }
            p.level().playSound(null, p, ModRegistry.SCP1861_SPEAK.get(), SoundSource.PLAYERS, 1.0F, 0.9F + p.getRandom().nextFloat() * 0.15F);
        }

        /** Çıkarılıp atılan giysiden geriye su kalır. */
        @SubscribeEvent
        public static void onToss(ItemTossEvent event) {
            if (!isMarked(event.getEntity().getItem())) return;
            event.setCanceled(true);
            event.getPlayer().level().playSound(null, event.getPlayer(), ModRegistry.SCP1861_VANISH.get(), SoundSource.PLAYERS, 0.7F, 1.0F);
        }
    }
}
