package com.scpkorku.scp469;

import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Bu boyuttaki bütün melekler ve son görüldükleri yer. Çan uzaktan da duyulur: yakınında kimse olmadığı için
 * yüklenmemiş melek, bulunduğu chunk kısa süre yüklenerek uyandırılır (bkz. {@link #ring}).
 */
public final class Angels extends SavedData {
    private static final String NAME = "scpkorku_scp469_angels";
    private static final TicketType<ChunkPos> TICKET = TicketType.create(ScpKorku.MODID + "_scp469", Comparator.comparingLong(ChunkPos::toLong), 200);
    /** Yüklenmesi beklenen meleğin çanı bu süre içinde hatırlanır. */
    private static final int WAIT = 400;

    private record Call(BlockPos bell, long until) {}

    private static final List<AngelEntity> LOADED = new CopyOnWriteArrayList<>();
    private static final Map<UUID, Call> CALLS = new HashMap<>();

    private final Map<UUID, BlockPos> places = new HashMap<>();

    static Angels of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Angels::load, Angels::new, NAME);
    }

    // ---------------------------------------------------------------- yüklü olanlar

    static void join(AngelEntity angel) {
        if (!LOADED.contains(angel)) LOADED.add(angel);
    }

    static void leave(AngelEntity angel) {
        LOADED.remove(angel);
    }

    static void clear() {
        LOADED.clear();
        CALLS.clear();
    }

    /** Yüklü melekler (bu boyutta). */
    public static List<AngelEntity> loaded(ServerLevel level) {
        if (LOADED.isEmpty()) return List.of();
        return LOADED.stream().filter(a -> a.level() == level && !a.isRemoved()).toList();
    }

    @Nullable
    public static AngelEntity nearest(ServerLevel level, Vec3 at, double range) {
        AngelEntity best = null;
        double d = range * range;
        for (AngelEntity a : LOADED) {
            if (a.level() != level || a.isRemoved()) continue;
            double q = a.distanceToSqr(at);
            if (q < d) {
                d = q;
                best = a;
            }
        }
        return best;
    }

    /** Bir ses çıktı: duyabilecek yakınlıktaki her melek dinler. */
    public static void hear(ServerLevel level, Vec3 at, float loud, float range, @Nullable LivingEntity maker) {
        if (LOADED.isEmpty()) return;
        for (AngelEntity a : LOADED) if (a.level() == level && !a.isRemoved()) a.hear(level, at, loud, range, maker);
    }

    // ---------------------------------------------------------------- çan

    /** Çan çaldı. Yalnız en yakındaki melek kalkar. */
    static void ring(ServerLevel level, BlockPos bell) {
        if (!Scp469.enabled(level)) return;
        Angels data = of(level);
        for (AngelEntity a : loaded(level)) data.places.put(a.getUUID(), a.blockPosition());
        UUID who = null;
        double best = (double) Scp469.BELL_RANGE * Scp469.BELL_RANGE;
        for (Map.Entry<UUID, BlockPos> e : data.places.entrySet()) {
            double dx = e.getValue().getX() - bell.getX(), dz = e.getValue().getZ() - bell.getZ(), d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                who = e.getKey();
            }
        }
        if (who == null) return;
        if (level.getEntity(who) instanceof AngelEntity a) {
            answer(level, a, bell);
        } else {
            CALLS.put(who, new Call(bell.immutable(), level.getGameTime() + WAIT));
            keepLoaded(level, Vec3.atCenterOf(data.places.get(who)));
        }
    }

    private static void answer(ServerLevel level, AngelEntity a, BlockPos bell) {
        if (a.phase() != Scene.Phase.REST) return;
        if (!a.sealed()) {
            a.called(level, bell);
        } else if (a.hearsBell(bell)) { // kapalı odanın içinde ya da dibinde: tavanı yırtar
            a.breakout(level, a.room() != null && a.room().contains(bell.asLong()) ? null : bell);
        }
    }

    /** Yüklenmesi beklenen melekler geldi mi (her tick). */
    static void tick(ServerLevel level) {
        if (CALLS.isEmpty()) return;
        long now = level.getGameTime();
        CALLS.entrySet().removeIf(e -> {
            if (now > e.getValue().until) return true;
            if (!(level.getEntity(e.getKey()) instanceof AngelEntity a) || a.tickCount < 45) return false; // odasını tanısın
            answer(level, a, e.getValue().bell);
            return true;
        });
    }

    /** Uçarken geçtiği yerler yüklü kalsın. */
    static void keepLoaded(ServerLevel level, Vec3 at) {
        ChunkPos c = new ChunkPos(BlockPos.containing(at));
        level.getChunkSource().addRegionTicket(TICKET, c, 3, c);
    }

    /** Kaçarken gideceği yer: 120-250 blok ötede kuru toprak, bulunursa orman. */
    static Vec3 farGround(ServerLevel level, Vec3 from, RandomSource r) {
        var gen = level.getChunkSource().getGenerator();
        RandomState state = level.getChunkSource().randomState();
        Vec3 dry = null;
        for (int i = 0; i < 24; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 120 + r.nextDouble() * 130;
            int x = (int) (from.x + Math.cos(a) * d), z = (int) (from.z + Math.sin(a) * d);
            if (!level.getWorldBorder().isWithinBounds(x, z)) continue;
            int y = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, state);
            if (y != gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, state)) continue; // su
            Vec3 at = new Vec3(x + 0.5, y, z + 0.5);
            var biome = gen.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), state.sampler());
            if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA)) return at;
            if (dry == null) dry = at;
        }
        return dry != null ? dry : from.add(120, 0, 0);
    }

    // ---------------------------------------------------------------- kayıt

    void remember(AngelEntity a) {
        BlockPos p = a.blockPosition();
        if (!p.equals(places.put(a.getUUID(), p))) setDirty();
    }

    void forget(UUID id) {
        if (places.remove(id) != null) setDirty();
    }

    Map<UUID, BlockPos> places() {
        return places;
    }

    private static Angels load(CompoundTag tag) {
        Angels data = new Angels();
        for (Tag t : tag.getList("angels", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            data.places.put(c.getUUID("id"), BlockPos.of(c.getLong("at")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        places.forEach((id, at) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", id);
            c.putLong("at", at.asLong());
            list.add(c);
        });
        tag.put("angels", list);
        return tag;
    }
}
