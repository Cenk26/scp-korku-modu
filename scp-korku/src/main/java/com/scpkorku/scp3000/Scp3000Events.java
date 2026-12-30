package com.scpkorku.scp3000;

import com.scpkorku.ScpKorku;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

/** SCP-3000'in sunucu tarafı: başı yerine koyar, hafıza kaybını işletir, gövdeyi istemcilere bildirir. */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Scp3000Events {
    /** Dünya başına yaşayan baş. */
    private static final WeakHashMap<ServerLevel, UUID> HEADS = new WeakHashMap<>();

    private Scp3000Events() {}

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        int tick = server.getTickCount();
        if (tick % 10 != 0) return;
        ServerLevel overworld = server.overworld();
        Optional<Trench> plan = Trench.of(overworld);
        // Hendek olmasa da hafıza (ör. iksirden) yavaş yavaş geri gelmeli.
        Trench trench = plan.orElse(null);
        HeadEntity head = trench == null ? null : head(overworld, trench, tick % 40 == 0);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (MemoryScenes.inScene(player)) continue;
            if (player.level() == overworld) Memory.tick(player, trench, head);
            else if (Memory.get(player) > 0.0F) Memory.tick(player, null, null);
        }
    }

    /** Yaşayan baş; yoksa ve yakında oyuncu varsa yuvasına yenisi konur. */
    @Nullable
    private static HeadEntity head(ServerLevel level, Trench trench, boolean respawn) {
        UUID id = HEADS.get(level);
        Entity found = id == null ? null : level.getEntity(id);
        if (found instanceof HeadEntity head && head.isAlive()) return head;
        if (!respawn) return null;
        Body body = trench.body;
        BlockPos home = BlockPos.containing(body.home());
        // İzleyici modundaki oyuncu da sayılır: yoksa yuvaya uçarak bakan başı hiç göremez.
        if (!level.isLoaded(home) || level.players().stream().noneMatch(p -> p.distanceToSqr(body.home()) < 96.0 * 96.0)) return null;
        HeadEntity head = HeadEntity.at(level, body);
        level.addFreshEntity(head);
        HEADS.put(level, head.getUUID());
        return head;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            sendBody(p);
            Amnesia.send(p);
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sendBody(p);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            sendBody(p);
            Scp3000Network.memory(p, Memory.get(p));
        }
    }

    private static void sendBody(ServerPlayer player) {
        Scp3000Network.body(player, Trench.of(player.server.overworld()).map(t -> t.body).orElse(null));
        Scp3000Network.memory(player, Memory.get(player));
    }

    /**
     * Denemek için: {@code /scp3000 locate} yuvanın yerini söyler, {@code /scp3000 tp} hendeğin içine (yuvaya 45 blok)
     * götürür, {@code /scp3000 memory <0-1>} hafıza kaybını ayarlar, {@code /scp3000 recall} bir anıya düşürür,
     * {@code /scp3000 feed} başı doyurur.
     */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("scp3000").requires(s -> s.hasPermission(2))
                .then(Commands.literal("locate").executes(ctx -> {
                    Optional<Trench> trench = Trench.of(ctx.getSource().getServer().overworld());
                    if (trench.isEmpty()) {
                        ctx.getSource().sendFailure(Component.translatable("command.scpkorku.scp3000.none"));
                        return 0;
                    }
                    Vec3 den = trench.get().den();
                    ctx.getSource().sendSuccess(() -> Component.translatable("command.scpkorku.scp3000.locate",
                            (int) den.x, (int) den.y, (int) den.z), false);
                    return 1;
                }))
                .then(Commands.literal("tp").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ServerLevel overworld = p.server.overworld();
                    Optional<Trench> trench = Trench.of(overworld);
                    if (trench.isEmpty()) {
                        ctx.getSource().sendFailure(Component.translatable("command.scpkorku.scp3000.none"));
                        return 0;
                    }
                    Vec3 at = trench.get().lookout(), den = trench.get().den();
                    float yaw = (float) (Mth.atan2(den.z - at.z, den.x - at.x) * Mth.RAD_TO_DEG) - 90.0F;
                    p.teleportTo(overworld, at.x, at.y, at.z, yaw, 20.0F);
                    return 1;
                }))
                .then(Commands.literal("memory").then(Commands.argument("value", FloatArgumentType.floatArg(0.0F, 1.0F)).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    float value = FloatArgumentType.getFloat(ctx, "value");
                    Memory.set(p, value);
                    ctx.getSource().sendSuccess(() -> Component.translatable("command.scpkorku.scp3000.memory", value), false);
                    return 1;
                })))
                // Hiç yaşamadığın bir anıya düş (anının adı verilmezse rastgele).
                .then(Commands.literal("recall").executes(ctx -> recall(ctx.getSource(), null))
                        .then(Commands.argument("scene", StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(MemoryScenes.Scene.values()).map(MemoryScenes.Scene::id), b))
                                .executes(ctx -> {
                                    MemoryScenes.Scene scene = MemoryScenes.Scene.byId(StringArgumentType.getString(ctx, "scene"));
                                    if (scene == null) {
                                        ctx.getSource().sendFailure(Component.translatable("command.scpkorku.scp3000.noscene"));
                                        return 0;
                                    }
                                    return recall(ctx.getSource(), scene);
                                })))
                // Bir köylü yemiş gibi: 2,5 dakika tok kalır, Y-909 sızar.
                .then(Commands.literal("feed").executes(ctx -> {
                    ServerLevel overworld = ctx.getSource().getServer().overworld();
                    UUID id = HEADS.get(overworld);
                    if (!(id != null && overworld.getEntity(id) instanceof HeadEntity head)) {
                        ctx.getSource().sendFailure(Component.translatable("command.scpkorku.scp3000.nohead"));
                        return 0;
                    }
                    head.feed();
                    ctx.getSource().sendSuccess(() -> Component.translatable("command.scpkorku.scp3000.fed"), false);
                    return 1;
                })));
    }

    private static int recall(net.minecraft.commands.CommandSourceStack source, @Nullable MemoryScenes.Scene scene)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String why = MemoryScenes.enter(source.getPlayerOrException(), scene);
        if (why != null) {
            source.sendFailure(Component.translatable("command.scpkorku.scp3000.recall_failed", why));
            return 0;
        }
        return 1;
    }

    /** Ağızdakini çömelmek kurtarmaz. */
    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof HeadEntity head
                && event.getEntityMounting() instanceof Player player && !player.level().isClientSide
                && player.isAlive() && !player.isRemoved() && head.isAlive()
                && (head.state() == HeadEntity.State.DRAG || head.state() == HeadEntity.State.SWALLOW)) {
            event.setCanceled(true);
        }
    }
}
