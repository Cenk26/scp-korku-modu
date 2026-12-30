package com.scpkorku.scp3000;

import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.Melting;
import com.scpkorku.scp1861.Returned;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


/**
 * Hiç yaşamadığın anılar. Hafızası çok azalan, ekranı kararacağı yerde 10-15 saniyeliğine bir anının içine düşer:
 * birinci şahıstan, yalnızca başını çevirebilir. Okulda, beşikte, kendi cenazende, bir sofrada, kumsalda, ameliyat
 * masasında, gece treninde, sahnede, soba başında ya da kendi düğününde hiç tanımadığın insanlar arasındasın; yüzleri silik. Son saniyelerde hepsi sana döner. Anı bitince hendekte,
 * zaman geçmiş olarak (biraz daha derinde, nefesin azalmış) uyanırsın.
 *
 * <p>Anılar ayrı, boş bir boyutta ({@link #DIMENSION}) kurulur; her anı kendi yerinde bir kez yapılır. Aynı anıya
 * aynı anda iki oyuncu düşerse ikincisine yeni bir kopya kurulur.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class MemoryScenes {
    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(ScpKorku.MODID, "scp3000_memory"));

    /** Anı bu kadar sürer (tick): en çok 15 saniye. */
    static final int MIN_TICKS = 200, MAX_TICKS = 300;
    /** Son bu kadar tickte herkes sana bakar. */
    public static final int STARE_TICKS = 60;
    /** Sahnelerin düzeni değişirse artır: eski kopyalar yeniden kurulur. */
    private static final int VERSION = 3;

    private static final String SCENE = "scpkorku_scene", END = "scpkorku_scene_end", SLOT = "scpkorku_scene_slot",
            STARED = "scpkorku_scene_stared", LAST = "scpkorku_scene_last", RET = "scpkorku_scene_ret";

    /**
     * Anılar. Göz yüksekliği (eye) -1 ise yetişkin boyundasın; yoksa çocuk ya da bebek.
     * Konumlar anının köşesine göre (blok), açı Minecraft'taki gibi (0 güney, 180 kuzey).
     */
    public enum Scene {
        SCHOOL(new Vec3(8.5, 0.1875, 7.45), 180.0F, 0.0F, 0.95F),
        CRIB(new Vec3(4.5, 1.1875, 5.45), 180.0F, -34.0F, 0.4F),
        FUNERAL(new Vec3(5.5, 0.0, 6.4), 180.0F, 14.0F, -1.0F),
        DINNER(new Vec3(4.5, 0.49, 7.45), 180.0F, 8.0F, 0.8F),
        SHORE(new Vec3(0.5, 0.0, 4.5), 0.0F, 0.0F, 0.95F),
        HOSPITAL(new Vec3(4.5, 0.7, 5.6), 180.0F, -14.0F, 0.45F),
        TRAIN(new Vec3(0.6, 0.475, 1.5), -112.0F, 2.0F, 0.85F),
        STAGE(new Vec3(8.5, 1.0, 3.2), 0.0F, 12.0F, -1.0F),
        HEARTH(new Vec3(3.6, 0.03, 5.0), 180.0F, 0.0F, 0.8F),
        WEDDING(new Vec3(8.5, 0.0, 6.5), 180.0F, 0.0F, -1.0F);

        final Vec3 anchor;
        final float yaw, pitch, eye;

        Scene(Vec3 anchor, float yaw, float pitch, float eye) {
            this.anchor = anchor;
            this.yaw = yaw;
            this.pitch = pitch;
            this.eye = eye;
        }

        /** Komutta kullanılan ad (Türkçe adı da olur: okul, besik, cenaze, sofra, kumsal, hastane, tren, sahne, soba, dugun). */
        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        @javax.annotation.Nullable
        public static Scene byId(String id) {
            String s = id.toLowerCase(java.util.Locale.ROOT);
            for (Scene scene : values()) if (scene.id().equals(s)) return scene;
            return switch (s) {
                case "okul" -> SCHOOL;
                case "besik", "beşik", "bebek" -> CRIB;
                case "cenaze" -> FUNERAL;
                case "sofra", "yemek" -> DINNER;
                case "kumsal", "deniz" -> SHORE;
                case "hastane", "ameliyat" -> HOSPITAL;
                case "tren" -> TRAIN;
                case "sahne", "tiyatro" -> STAGE;
                case "soba", "nine" -> HEARTH;
                case "dugun", "düğün" -> WEDDING;
                default -> null;
            };
        }
    }

    private MemoryScenes() {}

    private static BlockPos origin(Scene scene, int slot) {
        return new BlockPos(scene.ordinal() * 256, 64, slot * 160);
    }

    /** İstemci için: oyuncunun durduğu yerden anının köşesi (oyuncu yerinden kımıldayamaz). */
    public static Vec3 origin(Vec3 at, Scene scene) {
        return new Vec3(Math.rint(at.x - scene.anchor.x), Math.rint(at.y - scene.anchor.y), Math.rint(at.z - scene.anchor.z));
    }

    /** İstemci için: oyuncunun anıda durduğu tam yer. */
    public static Vec3 seat(Vec3 at, Scene scene) {
        return origin(at, scene).add(scene.anchor);
    }

    public static boolean inScene(Player player) {
        return player.level().dimension() == DIMENSION;
    }

    // ------------------------------------------------------------------ giriş ve çıkış

    /** Hendekte zaman atlaması yerine: bir anıya düş. */
    static boolean enter(ServerPlayer player) {
        return enter(player, null) == null;
    }

    /** forced: komutla belli bir anı. Olmazsa nedenini döndürür, olursa null. */
    @javax.annotation.Nullable
    static String enter(ServerPlayer player, @javax.annotation.Nullable Scene forced) {
        MinecraftServer server = player.server;
        ServerLevel memory = server.getLevel(DIMENSION);
        CompoundTag data = player.getPersistentData();
        if (memory == null) return "no dimension " + DIMENSION.location();
        if (data.getInt(SCENE) > 0 || inScene(player)) return "already in a memory";
        // Dalgıç yağmurun dışında kurur, eriyen ise zaten gidiyor.
        if (Returned.is(player) || Melting.isMelting(player)) return "a diver has no memories left";
        if (player.isPassenger() || !player.isAlive()) return "riding or dead";
        RandomSource random = player.getRandom();
        int last = data.getInt(LAST) - 1;
        Scene scene = Scene.values()[random.nextInt(Scene.values().length)];
        for (int i = 0; i < 6 && scene.ordinal() == last; i++) scene = Scene.values()[random.nextInt(Scene.values().length)];
        if (forced != null) scene = forced;
        int slot = 0;
        while (slot < 8 && memory.getNearestPlayer(Vec3.atCenterOf(origin(scene, slot)).x, 70, Vec3.atCenterOf(origin(scene, slot)).z, 80.0, false) != null) slot++;
        BlockPos o = origin(scene, slot);
        build(memory, scene, slot, o);

        CompoundTag ret = new CompoundTag();
        ret.putString("Dim", player.level().dimension().location().toString());
        ret.putDouble("X", player.getX());
        ret.putDouble("Y", player.getY());
        ret.putDouble("Z", player.getZ());
        ret.putFloat("Yaw", player.getYRot());
        ret.putFloat("Pitch", player.getXRot());
        ret.putInt("Air", player.getAirSupply());
        data.put(RET, ret);
        int length = MIN_TICKS + random.nextInt(MAX_TICKS - MIN_TICKS + 1);
        data.putInt(SCENE, scene.ordinal() + 1);
        data.putInt(LAST, scene.ordinal() + 1);
        data.putInt(SLOT, slot);
        data.putLong(END, server.getTickCount() + length);
        data.remove(STARED);

        people(memory, scene, o, player, random);
        Vec3 at = Vec3.atLowerCornerOf(o).add(scene.anchor);
        player.stopRiding();
        player.teleportTo(memory, at.x, at.y, at.z, scene.yaw, scene.pitch);
        player.refreshDimensions();
        Scp3000Network.scene(player, scene.ordinal(), length);
        com.mojang.logging.LogUtils.getLogger().info("[scpkorku] SCP-3000 anısı: {} -> {} ({} tick)", player.getGameProfile().getName(), scene.id(), length);
        return null;
    }

    private static void exit(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        CompoundTag ret = data.getCompound(RET);
        int scene = data.getInt(SCENE) - 1;
        int slot = data.getInt(SLOT);
        data.remove(SCENE);
        data.remove(RET);
        data.remove(STARED);
        MinecraftServer server = player.server;
        ServerLevel memory = server.getLevel(DIMENSION);
        if (memory != null && scene >= 0 && scene < Scene.values().length) {
            BlockPos o = origin(Scene.values()[scene], slot);
            memory.getEntitiesOfClass(MemoryPersonEntity.class, new AABB(o).inflate(70.0)).forEach(e -> e.discard());
        }
        Scp3000Network.scene(player, -1, 0);
        ServerLevel back = ret.contains("Dim")
                ? server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(ret.getString("Dim")))) : null;
        if (back == null || back == memory) {
            ServerLevel overworld = server.overworld();
            BlockPos spawn = overworld.getSharedSpawnPos();
            player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), 0.0F);
        } else {
            player.teleportTo(back, ret.getDouble("X"), ret.getDouble("Y"), ret.getDouble("Z"), ret.getFloat("Yaw"), ret.getFloat("Pitch"));
            player.setAirSupply(ret.getInt("Air"));
        }
        player.refreshDimensions();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        CompoundTag data = player.getPersistentData();
        int scene = data.getInt(SCENE) - 1;
        if (scene < 0) {
            // Anının dışında bu boyutta kalmış (ör. anıdayken çıkış): geri gönder.
            if (inScene(player) && player.tickCount > 20) exit(player);
            return;
        }
        if (!inScene(player)) {
            data.remove(SCENE);
            return;
        }
        long now = player.server.getTickCount(), end = data.getLong(END);
        if (now >= end || scene >= Scene.values().length) {
            exit(player);
            return;
        }
        Scene s = Scene.values()[scene];
        if (now >= end - STARE_TICKS && !data.getBoolean(STARED)) {
            data.putBoolean(STARED, true);
            BlockPos o = origin(s, data.getInt(SLOT));
            player.serverLevel().getEntitiesOfClass(MemoryPersonEntity.class, new AABB(o).inflate(70.0)).forEach(MemoryPersonEntity::stare);
        }
        // Yalnız başını çevirebilir. Eşyaların çarpışması yok: düşme hızı her tikte silinmezse birikir, sunucu onu durmadan
        // yerine koyar. Geri koyarken baş açısına dokunma (ROTATION göreli), yoksa çevirdiği baş geri fırlar.
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
        Vec3 at = Vec3.atLowerCornerOf(origin(s, data.getInt(SLOT))).add(s.anchor);
        if (player.position().distanceToSqr(at) > 0.09) {
            player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot(), RelativeMovement.ROTATION);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && (player.getPersistentData().getInt(SCENE) > 0 || inScene(player))) {
            exit(player);
        }
    }

    /** Anıda göz hizası: çocukken sıranda, bebekken beşikte. */
    @SubscribeEvent
    public static void onSize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof Player player) || player.level() == null || !inScene(player)) return;
        int scene = player.level().isClientSide ? Scp3000Network.Client.scene : player.getPersistentData().getInt(SCENE) - 1;
        if (scene < 0 || scene >= Scene.values().length) return;
        float eye = Scene.values()[scene].eye;
        if (eye < 0.0F) return;
        event.setNewSize(EntityDimensions.scalable(0.6F, eye + 0.15F), false);
        event.setNewEyeHeight(eye);
    }

    // Anıda hiçbir şeye dokunulmaz, hiçbir şey incitmez.
    @SubscribeEvent
    public static void onAttacked(LivingAttackEvent event) {
        if (event.getEntity() instanceof Player p && inScene(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (inScene(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (inScene(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (inScene(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUseEntity(PlayerInteractEvent.EntityInteract event) {
        if (inScene(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHit(PlayerInteractEvent.LeftClickBlock event) {
        if (inScene(event.getEntity())) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ insanlar

    private static void people(ServerLevel level, Scene scene, BlockPos o, ServerPlayer player, RandomSource random) {
        level.getEntitiesOfClass(MemoryPersonEntity.class, new AABB(o).inflate(70.0)).forEach(e -> e.discard());
        MemoryDecor.people(level, scene, o, player, random);
    }

    // ------------------------------------------------------------------ yapılar

    /** Kopya yoksa ya da eskiyse kurar. */
    private static void build(ServerLevel level, Scene scene, int slot, BlockPos o) {
        Built built = level.getDataStorage().computeIfAbsent(Built::load, Built::new, "scpkorku_scp3000_memories");
        String key = scene.name() + "_" + slot;
        if (built.tag.getInt(key) == VERSION) return;
        MemoryDecor.build(level, scene, o);
        built.tag.putInt(key, VERSION);
        built.setDirty();
    }

    /** Hangi anının hangi kopyası, hangi sürümle kuruldu. */
    private static final class Built extends SavedData {
        final CompoundTag tag;

        Built() {
            this(new CompoundTag());
        }

        Built(CompoundTag tag) {
            this.tag = tag;
        }

        static Built load(CompoundTag tag) {
            return new Built(tag.getCompound("Built"));
        }

        @Override
        public CompoundTag save(CompoundTag out) {
            out.put("Built", tag);
            return out;
        }
    }
}
