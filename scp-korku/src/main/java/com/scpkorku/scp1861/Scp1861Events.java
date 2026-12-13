package com.scpkorku.scp1861;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingDrownEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Scp1861Events {
    private Scp1861Events() {}

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            BloodRain.get(level).tick(level);
            SubmarineInterior.tickMoves(level.getServer());
        } else if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && SubmarineInterior.isInside(level)) {
            SubmarineInterior.get(level).tick(level);
        } else if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && Depths.isDepths(level)) {
            Depths.get(level).tick(level);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) Scp1861Network.sync(p, BloodRain.get(p.serverLevel()));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            SubmarineInterior.forget(p);
            Melting.forget(p);
            Returned.forget(p);
        }
    }

    // ------------------------------------------------------------------ denizaltının içi

    /** Giysi su altında nefes aldırır. Denizaltının suyunda ise iksir de büyü de işe yaramaz. */
    @SubscribeEvent
    public static void onBreathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (DivingSuitItem.isWearing(p)) {
            event.setCanBreathe(true);
            event.setCanRefillAir(true);
        } else if (Scp1861.isBeyond(p.level()) && p.isEyeInFluidType(ForgeMod.WATER_TYPE.get()) && !p.getAbilities().invulnerable) {
            event.setCanBreathe(false);
        }
    }

    /** İçeride boğulan SCP-1861'in kurbanıdır. */
    @SubscribeEvent
    public static void onDrown(LivingDrownEvent event) {
        if (event.isDrowning() && event.getEntity() instanceof ServerPlayer p && SubmarineInterior.isInside(p.level())) {
            event.setDamageAmount(0.0F);
            p.hurt(new DamageSource(p.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(ModRegistry.SCP1861_DROWN_DAMAGE)), 4.0F);
        }
    }

    /** Kurşun çizmeler dibe çeker: giysiyle yüzülmez, dipte yürünür. Her iki yanda çalışır. */
    @SubscribeEvent
    public static void onSuitTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p) || !p.isInWater() || !DivingSuitItem.isWearing(p) || p.getAbilities().flying || Returned.is(p)) return;
        if (p.isUnderWater()) p.setSprinting(false);
        if (!p.onGround()) p.setDeltaMovement(p.getDeltaMovement().add(0.0, -0.03, 0.0));
        // Su dünyasında uzun yol yürünür; dipte adımlar biraz hızlıdır.
        else if (Depths.isDepths(p.level())) p.moveRelative(0.014F, new Vec3(p.xxa, 0.0, p.zza));
    }

    // ------------------------------------------------------------------ sıvıya dönüşme

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player p = event.player;
        if (p instanceof ServerPlayer sp) {
            Melting.tick(sp);
            Returned.tick(sp);
        }
        if (!Melting.isMelting(p)) return;
        p.setSprinting(false);
        if (p.isInWater() && !p.onGround()) p.setDeltaMovement(p.getDeltaMovement().add(0.0, -0.05, 0.0));
        p.refreshDimensions();
    }

    /** Bacakları tutmaz: gözleri ağır ağır yere iner. */
    @SubscribeEvent
    public static void onSize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof Player p)) return;
        float k = Melting.amount(p, 0.0F);
        if (k <= 0.0F) return;
        // Giysisi boşalan diz çöker; öteki yere yayılır.
        if (Melting.isPouring(p)) event.setNewEyeHeight(Mth.lerp(Mth.clamp(Melting.age(p, 0.0F) / 45.0F, 0.0F, 1.0F), event.getNewEyeHeight(), 1.05F));
        else event.setNewEyeHeight(Mth.lerp((float) Math.pow(k, 1.4), event.getNewEyeHeight(), 0.16F));
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof Player p && Melting.isMelting(p)) p.setDeltaMovement(p.getDeltaMovement().multiply(1.0, 0.0, 1.0));
    }

    /** Eriyeni artık başka hiçbir şey öldüremez; sonu bellidir. */
    @SubscribeEvent
    public static void onHurt(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && Melting.isMelting(p) && !event.getSource().is(ModRegistry.SCP1861_DISSOLVE_DAMAGE)
                && !event.getSource().is(ModRegistry.SCP1861_LOST_DAMAGE) && !event.getSource().is(ModRegistry.SCP1861_DRIED_DAMAGE)
                && !event.getSource().is(DamageTypes.GENERIC_KILL)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (Melting.isMelting(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDig(PlayerInteractEvent.LeftClickBlock event) {
        if (Melting.isMelting(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (Scp1861.isBeyond(p.level())) SubmarineInterior.stripSuit(p);
        else if (Returned.is(p)) Returned.end(p); // Topladıkları öldüğü yere düşer.
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && Scp1861.isBeyond(p.level())) {
            SubmarineInterior.washAshore(p, event.getDrops());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTouch(PlayerInteractEvent.RightClickBlock event) {
        if (Melting.isMelting(event.getEntity())) {
            event.setCanceled(true); // Elleri tutmuyor.
            return;
        }
        if (Depths.isDepths(event.getLevel())) {
            InteractionResult r = Depths.use(event.getEntity(), event.getLevel(), event.getPos(), event.getHand());
            if (r != InteractionResult.PASS) {
                event.setCancellationResult(r);
                event.setCanceled(true);
            }
            return;
        }
        if (!SubmarineInterior.isInside(event.getLevel())) return;
        if (event.getEntity() instanceof ServerPlayer p && event.getHand() == InteractionHand.MAIN_HAND
                && SubmarineInterior.get(p.serverLevel()).touch(p, event.getPos())) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    /** İçeriye blok konmaz, kovayla su alınmaz: hava cebi yapılamaz. */
    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player p && !p.isCreative() && Scp1861.isBeyond(p.level())) {
            event.setCanceled(true);
            p.displayClientMessage(Component.translatable("message.scpkorku.sub_no_place"), true);
        }
    }

    @SubscribeEvent
    public static void onBucket(FillBucketEvent event) {
        if (!event.getEntity().isCreative() && Scp1861.isBeyond(event.getLevel())) event.setCanceled(true);
    }

    @Mod.EventBusSubscriber(modid = ScpKorku.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void onAttributes(EntityAttributeCreationEvent event) {
            event.put(ModRegistry.DIVER.get(), DiverEntity.attributes().build());
        }
    }

    /** Dalgıcın elinden çömelerek inilmez; kurtulmak için vurmak gerekir. */
    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof DiverEntity diver
                && event.getEntityMounting() instanceof Player player
                && !player.level().isClientSide && player.isAlive() && !player.isRemoved()
                && player.isShiftKeyDown() && diver.isHolding()) {
            event.setCanceled(true);
        }
    }

    /** Kanlı yağmur altında uyunmaz: uyumak yağmuru dindirmez. */
    @SubscribeEvent
    public static void onSleep(PlayerSleepInBedEvent event) {
        Player p = event.getEntity();
        if (p.level() instanceof ServerLevel level && BloodRain.get(level).covers(level, p.getX(), p.getZ())) {
            event.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
            p.displayClientMessage(Component.translatable("message.scpkorku.blood_rain_no_sleep").withStyle(ChatFormatting.DARK_RED), true);
        }
    }

    /**
     * Denemek için: {@code /scp1861 start} kanlı yağmuru başlatır, {@code /scp1861 stop} bitirir,
     * {@code /scp1861 diver <tür>} önüne bir dalgıç getirir ({@code self}: senin adını taşıyanı). {@code /scp1861 board} doğrudan denizaltının içine
     * alır, {@code /scp1861 depths} su dünyasına indirir, {@code /scp1861 bell} orada çanı hemen çaldırır,
     * {@code /scp1861 return} çana yetişmiş gibi dalgıç olarak döndürür, {@code /scp1861 leave} çıkarır.
     */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> diver = Commands.literal("diver");
        for (DiverEntity.Mood mood : DiverEntity.Mood.values()) {
            diver.then(Commands.literal(mood.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                Vec3 look = Vec3.directionFromRotation(0.0F, p.getYRot()).scale(6.0);
                DiverEntity.spawn(p.serverLevel(), p.position().add(look), mood);
                return 1;
            }));
        }
        // Kendi adını taşıyan dalgıç.
        diver.then(Commands.literal("self").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            Vec3 look = Vec3.directionFromRotation(0.0F, p.getYRot()).scale(6.0);
            DiverEntity.spawn(p.serverLevel(), p.position().add(look), DiverEntity.Mood.CALM).become(BloodRain.Lost.of(p));
            return 1;
        }));
        event.getDispatcher().register(Commands.literal("scp1861").requires(s -> s.hasPermission(2))
                .then(Commands.literal("start").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (p.level().dimension() != Level.OVERWORLD) {
                        ctx.getSource().sendFailure(Component.translatable("command.scpkorku.scp1861.overworld"));
                        return 0;
                    }
                    BloodRain rain = BloodRain.get(p.serverLevel());
                    if (rain.isActive()) {
                        ctx.getSource().sendFailure(Component.translatable("command.scpkorku.scp1861.already"));
                        return 0;
                    }
                    if (!rain.start(p.serverLevel(), p)) {
                        ctx.getSource().sendFailure(Component.translatable("command.scpkorku.scp1861.no_water"));
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> Component.translatable("command.scpkorku.scp1861.started"), true);
                    return 1;
                }))
                .then(Commands.literal("stop").executes(ctx -> {
                    BloodRain.get(ctx.getSource().getLevel()).stop(ctx.getSource().getServer().overworld());
                    ctx.getSource().sendSuccess(() -> Component.translatable("command.scpkorku.scp1861.stopped"), true);
                    return 1;
                }))
                .then(Commands.literal("board").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    SubmarineInterior.board(p, p.level().dimension() == Level.OVERWORLD ? p.position() : SubmarineInterior.backOf(p));
                    return 1;
                }))
                .then(Commands.literal("depths").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (Depths.isDepths(p.level())) return 0;
                    if (SubmarineInterior.isInside(p.level())) {
                        SubmarineInterior.disembark(p);
                    } else {
                        SubmarineInterior.dive(p, p.level().dimension() == Level.OVERWORLD ? p.position() : SubmarineInterior.spawn(p.server));
                    }
                    return 1;
                }))
                .then(Commands.literal("bell").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!Depths.isDepths(p.level())) return 0;
                    Depths.get(p.serverLevel()).ringNow(p);
                    return 1;
                }))
                .then(Commands.literal("return").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (p.level().dimension() == Level.OVERWORLD) {
                        if (!BloodRain.get(p.serverLevel()).isActive() && Scp1861.findWater(p.serverLevel(), p.blockPosition()) == null) {
                            ctx.getSource().sendFailure(Component.translatable("command.scpkorku.scp1861.no_water"));
                            return 0;
                        }
                        SubmarineInterior.comeBack(p, p.position());
                    } else {
                        SubmarineInterior.comeBack(p, SubmarineInterior.backOf(p));
                    }
                    return 1;
                }))
                .then(Commands.literal("leave").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (Returned.is(p)) Returned.end(p);
                    else SubmarineInterior.leave(p);
                    return 1;
                }))
                .then(diver));
    }
}
