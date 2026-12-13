package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Denizaltının içi: kendi boyutu, süren yolculuklar, biniş ve iniş. */
public final class SubmarineInterior extends SavedData {
    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(ScpKorku.MODID, "scp1861_submarine"));
    private static final String NAME = "scpkorku_submarine";
    /** Ekran kararınca taşınır. */
    private static final int FADE = 25;

    private final List<Voyage> voyages = new ArrayList<>();
    private int nextSlot;

    /** Ekranı kararmakta olan oyuncu. */
    private enum Goal {INSIDE, DEPTHS, RETURN, HOME}

    private record Move(int at, Vec3 back, Goal goal) {}

    private static final Map<UUID, Move> MOVING = new HashMap<>();

    private SubmarineInterior() {}

    private static SubmarineInterior load(CompoundTag tag) {
        SubmarineInterior s = new SubmarineInterior();
        s.nextSlot = tag.getInt("NextSlot");
        for (Tag t : tag.getList("Voyages", Tag.TAG_COMPOUND)) s.voyages.add(Voyage.load((CompoundTag) t));
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("NextSlot", nextSlot);
        ListTag list = new ListTag();
        for (Voyage v : voyages) list.add(v.save());
        tag.put("Voyages", list);
        return tag;
    }

    /** Süren yolculuk varken içeriği her an değişir. */
    @Override
    public boolean isDirty() {
        return super.isDirty() || !voyages.isEmpty();
    }

    public static boolean isInside(Level level) {
        return level.dimension() == DIMENSION;
    }

    static SubmarineInterior get(ServerLevel inside) {
        return inside.getDataStorage().computeIfAbsent(SubmarineInterior::load, SubmarineInterior::new, NAME);
    }

    @Nullable
    Voyage voyageAt(double z) {
        int slot = Voyage.slotAt(z);
        for (Voyage v : voyages) if (v.slot == slot) return v;
        return null;
    }

    // ------------------------------------------------------------------ biniş ve iniş

    static boolean isMoving(ServerPlayer player) {
        return MOVING.containsKey(player.getUUID());
    }

    static void forget(ServerPlayer player) {
        MOVING.remove(player.getUUID());
    }

    /** Kapak açılır, içerisi karanlık: ekran kararır ve oyuncu koridora iner. */
    static void board(ServerPlayer player, Vec3 back) {
        if (isMoving(player) || isInside(player.level()) || Returned.is(player)) return;
        MOVING.put(player.getUUID(), new Move(player.server.getTickCount() + FADE, back, Goal.INSIDE));
        Scp1861Network.fade(player, 18, 45, 40);
    }

    /** Dış kapaktan su dünyasına. */
    static void disembark(ServerPlayer player) {
        if (isMoving(player) || !isInside(player.level())) return;
        Vec3 back = home(player, get(player.serverLevel()).voyageAt(player.getZ()));
        dive(player, back);
    }

    /** Ekran kararır; kopya hazır olunca su dünyasında açılır. */
    static void dive(ServerPlayer player, Vec3 back) {
        if (isMoving(player) || Returned.is(player)) return;
        Depths.prepare(player.server, back);
        MOVING.put(player.getUUID(), new Move(player.server.getTickCount() + FADE, back, Goal.DEPTHS));
        Scp1861Network.fade(player, 18, 60, 80);
    }

    /** Çana yetişti: yeni bir kanlı yağmurla, dalgıç olarak kendi dünyasına döner. */
    static void comeBack(ServerPlayer player, Vec3 back) {
        if (isMoving(player) || Returned.is(player)) return;
        MOVING.put(player.getUUID(), new Move(player.server.getTickCount() + FADE, back, Goal.RETURN));
        Scp1861Network.fade(player, 18, 80, 90);
    }

    /** Çıkacağı yer: kendi kıyısı; yağmur o sırada başka yerde yağıyorsa onun denizaltısının yanı (yağmursuz yerde kurur). */
    private static Vec3 landingNear(ServerLevel overworld, Vec3 back) {
        BloodRain rain = BloodRain.get(overworld);
        return rain.isActive() && !rain.covers(overworld, back.x, back.z) ? rain.submarine() : back;
    }

    /** Yağmurun başlayacağı yerin çevresi; denizaltıya yer aranabilsin diye yüklü olmalı. */
    private static boolean isShoreReady(MinecraftServer server, Vec3 back) {
        ServerLevel overworld = server.overworld();
        ChunkPos c = new ChunkPos(BlockPos.containing(landingNear(overworld, back)));
        overworld.getChunkSource().addRegionTicket(TicketType.PORTAL, c, 8, c.getWorldPosition());
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) if (!overworld.hasChunk(c.x + x, c.z + z)) return false;
        return true;
    }

    /** Yalnızca deneme komutu: yolculuğu bitirir, insan olarak kıyıda uyandırır. */
    static void leave(ServerPlayer player) {
        if (isMoving(player) || !Scp1861.isBeyond(player.level())) return;
        Vec3 back = backOf(player);
        MOVING.put(player.getUUID(), new Move(player.server.getTickCount() + FADE, back, Goal.HOME));
        Scp1861Network.fade(player, 18, 70, 70);
    }

    /** Dönünce çıkacağı kıyı. */
    static Vec3 backOf(ServerPlayer player) {
        if (isInside(player.level())) return home(player, get(player.serverLevel()).voyageAt(player.getZ()));
        return Depths.isDepths(player.level()) ? Depths.get(player.serverLevel()).back(player) : spawn(player.server);
    }

    static Vec3 spawn(MinecraftServer server) {
        return Vec3.atBottomCenterOf(server.overworld().getSharedSpawnPos().above());
    }

    private static Vec3 home(ServerPlayer player, @Nullable Voyage v) {
        Vec3 back = v == null ? null : v.members.get(player.getUUID());
        return back != null ? back : spawn(player.server);
    }

    static void tickMoves(MinecraftServer server) {
        if (MOVING.isEmpty()) return;
        for (UUID id : List.copyOf(MOVING.keySet())) {
            Move move = MOVING.get(id);
            if (server.getTickCount() < move.at) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (move.goal == Goal.DEPTHS && p != null && p.isAlive() && !Depths.isReady(server, move.back)) {
                // Kopya bitene kadar karanlıkta bekler; çok uzarsa beklemeden iner.
                Depths.prepare(server, move.back);
                int late = server.getTickCount() - move.at;
                if (late % 20 == 10) Scp1861Network.fade(p, 0, 50, 80);
                if (late < 20 * 20) continue;
            }
            if (move.goal == Goal.RETURN && p != null && p.isAlive() && !isShoreReady(server, move.back)) {
                int late = server.getTickCount() - move.at;
                if (late % 20 == 10) Scp1861Network.fade(p, 0, 70, 90);
                if (late < 20 * 20) continue;
            }
            MOVING.remove(id);
            if (p == null || !p.isAlive()) continue;
            switch (move.goal) {
                case INSIDE -> enter(p, move.back);
                case DEPTHS -> {
                    forgetVoyage(p);
                    Depths.enter(p, move.back);
                }
                case RETURN -> surface(p, move.back);
                case HOME -> goHome(p, move.back);
            }
        }
    }

    private static void enter(ServerPlayer player, Vec3 back) {
        ServerLevel inside = player.server.getLevel(DIMENSION);
        if (inside == null) return;
        // Tutanlar da onunla birlikte içeri girer ve gözden kaybolur.
        Entity holder = player.getVehicle();
        player.stopRiding();
        if (holder instanceof DiverEntity) {
            for (Entity e : List.copyOf(holder.getPassengers())) e.discard();
            holder.discard();
        }
        SubmarineInterior data = get(inside);
        Voyage voyage = null;
        for (Voyage v : data.voyages) if (v.boarding()) voyage = v;
        if (voyage == null) {
            voyage = new Voyage(data.nextSlot++);
            data.voyages.add(voyage);
            voyage.open(inside);
        }
        voyage.members.put(player.getUUID(), back);
        Vec3 at = voyage.entrance();
        player.teleportTo(inside, at.x, at.y, at.z, -90.0F, 5.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    private static void forgetVoyage(ServerPlayer player) {
        if (!isInside(player.level())) return;
        Voyage v = get(player.serverLevel()).voyageAt(player.getZ());
        if (v != null) v.members.remove(player.getUUID());
    }

    private record Landing(Vec3 water, Vec3 land) {}

    /** Yürüyerek çıkılabilecek en yakın kıyı: sığ su, hemen önünde en çok bir blok yüksek, üstü açık kuru yer. */
    @Nullable
    private static Landing landing(ServerLevel level, BlockPos near, int surface) {
        Landing best = null;
        double bestDist = Double.MAX_VALUE;
        for (int x = near.getX() - 72; x <= near.getX() + 72; x++) {
            for (int z = near.getZ() - 72; z <= near.getZ() + 72; z++) {
                double dist = Mth.square(x - near.getX()) + Mth.square(z - near.getZ());
                if (dist >= bestDist || !level.hasChunk(x >> 4, z >> 4)) continue;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                // Denizaltıyla aynı su olsun; şelale ya da yukarıdaki bir gölet değil.
                if (top != surface || top - floor < 2 || top - floor > 4 || !level.isWaterAt(new BlockPos(x, top - 1, z))) continue;
                if (!BloodRain.get(level).covers(level, x, z)) continue;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    Vec3 land = walkOut(level, x, z, top, d);
                    if (land == null) continue;
                    best = new Landing(new Vec3(x + 0.5, floor, z + 0.5), land);
                    bestDist = dist;
                    break;
                }
            }
        }
        return best;
    }

    /** Bu yöne yürüyen, adım adım en çok bir blok çıkarak sudan karaya varır mı? */
    @Nullable
    private static Vec3 walkOut(ServerLevel level, int x, int z, int surface, Direction d) {
        int from = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), dry = 0;
        for (int i = 1; i <= 9; i++) {
            int px = x + d.getStepX() * i, pz = z + d.getStepZ() * i;
            if (!level.hasChunk(px >> 4, pz >> 4)) return null;
            int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, px, pz);
            if (floor - from > 1 || from - floor > 2) return null;
            from = floor;
            if (floor >= surface && level.getHeight(Heightmap.Types.MOTION_BLOCKING, px, pz) == floor && ++dry == 3) return new Vec3(px + 0.5, floor, pz + 0.5);
        }
        return null;
    }

    /** Kıyının önündeki sudan, yüzü karaya dönük çıkar. */
    private static void surface(ServerPlayer player, Vec3 back) {
        ServerLevel overworld = player.server.overworld();
        forgetVoyage(player);
        if (Depths.isDepths(player.level())) Depths.get(player.serverLevel()).forget(player);
        Melting.stop(player);
        back = landingNear(overworld, back);
        BloodRain rain = BloodRain.get(overworld);
        rain.welcome(overworld, BlockPos.containing(back));
        Vec3 at = back, sub = rain.submarine();
        float yaw = player.getYRot();
        if (rain.hasSubmarine()) {
            Landing landing = landing(overworld, BlockPos.containing(back), Mth.floor(sub.y));
            at = landing != null ? landing.water : shore(overworld, sub, rain.center());
            Vec3 way = (landing != null ? landing.land : back).subtract(at);
            yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90.0F;
        }
        player.stopRiding();
        Returned.begin(player);
        player.teleportTo(overworld, at.x, at.y, at.z, yaw, -8.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    private static void goHome(ServerPlayer player, Vec3 back) {
        ServerLevel overworld = player.server.overworld();
        forgetVoyage(player);
        if (Depths.isDepths(player.level())) Depths.get(player.serverLevel()).forget(player);
        Melting.stop(player);
        stripSuit(player);
        player.stopRiding();
        player.teleportTo(overworld, back.x, back.y, back.z, player.getYRot(), 35.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.setAirSupply(player.getMaxAirSupply());
        overworld.playSound(null, back.x, back.y, back.z, ModRegistry.SCP1861_VANISH.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
        player.displayClientMessage(Component.translatable("message.scpkorku.sub_ashore").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        // Yağmurun altında başka kimse kalmadıysa yağmur da biter.
        BloodRain rain = BloodRain.get(overworld);
        if (rain.isActive() && overworld.getPlayers(p -> p != player && p.isAlive() && rain.covers(overworld, p.getX(), p.getZ())).isEmpty()) {
            rain.stop(overworld);
        }
    }

    /** Giysi denizaltıdan çıkmaz. */
    static void stripSuit(ServerPlayer player) {
        player.getInventory().clearOrCountMatchingItems(s -> s.is(ModRegistry.DIVING_SUIT.get()), -1, player.inventoryMenu.getCraftSlots());
        player.containerMenu.broadcastChanges();
    }

    /** Denizaltıdan karaya doğru ilk kuru yer. */
    static Vec3 shore(ServerLevel level, Vec3 sub, BlockPos inland) {
        Vec3 way = Vec3.atBottomCenterOf(inland).subtract(sub).multiply(1, 0, 1);
        double dist = way.length();
        for (double d = 8; d < dist + 12; d += 1.0) {
            int x = Mth.floor(sub.x + way.x / dist * d), z = Mth.floor(sub.z + way.z / dist * d);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) return new Vec3(x + 0.5, y, z + 0.5);
        }
        return Vec3.atBottomCenterOf(inland);
    }

    // ------------------------------------------------------------------ içeride

    void tick(ServerLevel inside) {
        for (ServerPlayer p : List.copyOf(inside.players())) {
            if (!p.isAlive() || p.isSpectator() || isMoving(p)) continue;
            Voyage v = voyageAt(p.getZ());
            // Yolculuğu kalmamış biri içeride kaldıysa dünyasına döner.
            if (v == null) leave(p);
            else if (!v.members.containsKey(p.getUUID())) v.members.put(p.getUUID(), home(p, null));
        }
        for (Iterator<Voyage> it = voyages.iterator(); it.hasNext(); ) {
            Voyage v = it.next();
            if (v.members.isEmpty()) {
                it.remove();
                setDirty();
            } else {
                v.tick(inside);
            }
        }
    }

    /** @return true: dokunma burada karşılandı */
    boolean touch(ServerPlayer player, BlockPos pos) {
        Voyage v = voyageAt(pos.getZ());
        if (v == null) return false;
        if (v.isExit(pos)) {
            if (!isMoving(player)) player.serverLevel().playSound(null, pos, ModRegistry.SCP1861_SLAM.get(), SoundSource.BLOCKS, 1.5F, 0.8F);
            disembark(player);
            return true;
        }
        if (v.isEntranceHatch(pos)) {
            player.displayClientMessage(Component.translatable("message.scpkorku.sub_no_handle"), true);
            return true;
        }
        return false;
    }

    /** İçeride ölenin eşyaları kaybolmaz: yağmurun yağdığı kıyıya vurur. */
    static void washAshore(ServerPlayer player, Iterable<ItemEntity> drops) {
        Vec3 at;
        if (isInside(player.level())) {
            at = home(player, get(player.serverLevel()).voyageAt(player.getZ()));
            forgetVoyage(player);
        } else {
            Depths depths = Depths.get(player.serverLevel());
            at = depths.back(player);
            depths.forget(player);
        }
        ServerLevel overworld = player.server.overworld();
        ChunkPos chunk = new ChunkPos(BlockPos.containing(at));
        overworld.getChunkSource().addRegionTicket(TicketType.PORTAL, chunk, 3, BlockPos.containing(at));
        overworld.getChunk(chunk.x, chunk.z);
        for (ItemEntity drop : drops) {
            ItemStack stack = drop.getItem();
            if (stack.isEmpty() || stack.is(ModRegistry.DIVING_SUIT.get())) continue;
            ItemEntity item = new ItemEntity(overworld, at.x, at.y + 0.3, at.z, stack.copy());
            item.setUnlimitedLifetime();
            overworld.addFreshEntity(item);
        }
    }
}
