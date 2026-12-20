package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Üst dünyadaki kırmızı buz mağaralarının durumu. Her odanın buzu bir "damar"dır: kap bir bloğa değince bütün damarı
 * içine çeker, geride normal buz kalır. Damar soğutuculu bir odaya konana kadar kurtarılmış sayılmaz; kap kırılır ya da
 * konan buz yok olursa mağarada yeniden büyür. Bütün damarlar aynı anda soğutuculu odadaysa mağara muhafaza altındadır;
 * oda {@link #BREACH_AFTER} boyunca bozuk kalırsa ya da buz yok olursa firar sayılır (bkz. {@link RedIceCase}).
 */
public final class RedIceCaves extends SavedData {
    private static final String NAME = "scpkorku_scp009_caves";
    /** Bir tick'te renk değiştiren blok sayısı: buz gözünün önünde çekilir. */
    private static final int BLOCKS_PER_TICK = 40;
    /** Taşınan kap bu süre hiç görülmezse (yok edildi, unutuldu) kırılmış sayılır. */
    private static final int LOST_AFTER = Scp009.JAR_TICKS + 20 * 60;

    /** Muhafaza altındaki buzun odası bu kadar süre bozuk kalabilir: 60 saniye. */
    private static final int BREACH_AFTER = 60 * 20;

    public enum State { CAVE, CARRIED, PLACED }

    /** Kabın içindeki damarın kimliği. */
    public record Claim(long cave, int vein, int ticksLeft) {}

    private static final class Vein {
        State state = State.CAVE;
        long[] ice = {}, icicles = {};
        /** Buzun konduğu yer ve kapta kalan süre: yere koyup yeniden almak süreyi tazelemez. */
        BlockPos at = BlockPos.ZERO;
        int left = Scp009.JAR_TICKS;
        long seen;
        boolean contained;
        /** Odanın bozulduğu an. */
        long broken;
        @Nullable UUID carrier;
        /** Bloklar duruma uymuyor; {@link #shift} sırayla değiştiriyor. */
        boolean shifting;
        int cursor;
    }

    private static final class Cave {
        long id;
        BlockPos center = BlockPos.ZERO;
        List<RedIceCavePiece.Room> rooms = List.of();
        BoundingBox box;
        List<Vein> veins = new ArrayList<>();
        /** Muhafaza altında. */
        boolean done;

        boolean scanned() {
            return !veins.isEmpty();
        }

        int veinAt(BlockPos p) {
            int best = 0;
            double reach = Double.MAX_VALUE;
            for (int i = 0; i < rooms.size(); i++) {
                double r = rooms.get(i).reach(p.getX(), p.getY(), p.getZ());
                if (r < reach) {
                    reach = r;
                    best = i;
                }
            }
            return best;
        }

        boolean inside(BlockPos p) {
            return rooms.stream().anyMatch(r -> r.reach(p.getX(), p.getY(), p.getZ()) < 1.0);
        }

        int contained() {
            return (int) veins.stream().filter(v -> v.state == State.PLACED && v.contained).count();
        }
    }

    private final List<Cave> caves = new ArrayList<>();
    /** Günlüğü bulunmuş köyler: her köyde ilk açılan sandıkta kesin çıkar. */
    private final Set<Long> diaries = new HashSet<>();

    public static RedIceCaves get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(RedIceCaves::load, RedIceCaves::new, NAME);
    }

    /** Bu köyden ilk kez mi kitap çıkıyor? */
    public boolean firstDiary(long village) {
        if (!diaries.add(village)) return false;
        setDirty();
        return true;
    }

    // ------------------------------------------------------------------ mağarayı tanıma

    public void register(RedIceCavePiece piece) {
        long id = piece.center().asLong();
        if (caves.stream().anyMatch(c -> c.id == id)) return;
        Cave cave = new Cave();
        cave.id = id;
        cave.center = piece.center();
        cave.rooms = piece.rooms();
        cave.box = RedIceCavePiece.roomBounds(cave.rooms);
        caves.add(cave);
        setDirty();
    }

    /** Mağaradaki kırmızı buzu bir kez sayıp damarlara böler. Chunk'ların hepsi yüklü olmalı. */
    private void scan(ServerLevel level, Cave cave) {
        BoundingBox b = cave.box;
        if (cave.scanned() || !level.hasChunksAt(b.minX(), b.minZ(), b.maxX(), b.maxZ())) return;
        int n = cave.rooms.size();
        List<List<Long>> ice = new ArrayList<>(), icicles = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ice.add(new ArrayList<>());
            icicles.add(new ArrayList<>());
        }
        for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            BlockState s = level.getBlockState(p);
            if (s.is(ModRegistry.RED_ICE.get())) ice.get(cave.veinAt(p)).add(p.asLong());
            else if (s.is(ModRegistry.RED_ICE_ICICLE.get())) icicles.get(cave.veinAt(p)).add(p.asLong());
        }
        for (int i = 0; i < n; i++) {
            Vein v = new Vein();
            v.ice = ice.get(i).stream().mapToLong(Long::longValue).toArray();
            v.icicles = icicles.get(i).stream().mapToLong(Long::longValue).toArray();
            cave.veins.add(v);
        }
        setDirty();
    }

    public void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now % 20 == 0) {
            Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(RedIceCaveStructure.KEY);
            for (ServerPlayer player : level.players()) visit(level, player, structure);
        }
        for (Cave cave : caves) {
            for (int i = 0; i < cave.veins.size(); i++) {
                Vein v = cave.veins.get(i);
                if (v.shifting) shift(level, cave, i);
                if (now % 40 == 0) watch(level, cave, v, now);
            }
        }
    }

    private void visit(ServerLevel level, ServerPlayer player, @Nullable Structure structure) {
        BlockPos pos = player.blockPosition();
        if (structure != null) {
            StructureStart start = level.structureManager().getStructureWithPieceAt(pos, structure);
            if (start.isValid()) {
                for (StructurePiece piece : start.getPieces()) if (piece instanceof RedIceCavePiece p) register(p);
            }
        }
        for (Cave cave : caves) {
            if (!cave.box.inflatedBy(16).isInside(pos)) continue;
            scan(level, cave);
            if (!cave.inside(pos) || player.isSpectator()) continue;
            RedIceCase.open(level.getServer());
            if (!level.getEntitiesOfClass(FrozenStatueEntity.class, player.getBoundingBox().inflate(5.0),
                    s -> s.getKind() != FrozenStatueEntity.Kind.PLAYER && player.hasLineOfSight(s)).isEmpty()) RedIceCase.statues(level.getServer());
        }
    }

    // ------------------------------------------------------------------ damarlar

    /**
     * Kap bu bloğa değdi. Blok bir mağaranın parçasıysa bütün damar kaba çekilir.
     * @return damarın kimliği; blok hiçbir mağaraya ait değilse null (yalnız o blok alınır)
     */
    @Nullable
    public Claim take(ServerLevel level, BlockPos pos, @Nullable ServerPlayer player) {
        if (level.dimension() != Level.OVERWORLD) return null;
        for (Cave cave : caves) {
            for (int i = 0; i < cave.veins.size(); i++) {
                Vein v = cave.veins.get(i);
                if (v.state == State.PLACED && v.at.equals(pos)) return carry(level, cave, i, player, v.contained ? Scp009.JAR_TICKS : v.left);
            }
        }
        for (Cave cave : caves) {
            if (!cave.box.isInside(pos)) continue;
            scan(level, cave);
            if (!cave.scanned()) continue;
            int i = cave.veinAt(pos);
            Vein v = cave.veins.get(i);
            if (v.state != State.CAVE) continue;
            // Buz, kabın değdiği yerden başlayıp uzağa doğru çekilir.
            v.ice = nearestFirst(v.ice, pos);
            v.icicles = nearestFirst(v.icicles, pos);
            startShift(v);
            return carry(level, cave, i, player, Scp009.JAR_TICKS);
        }
        return null;
    }

    private Claim carry(ServerLevel level, Cave cave, int vein, @Nullable ServerPlayer player, int left) {
        Vein v = cave.veins.get(vein);
        v.state = State.CARRIED;
        v.contained = false;
        v.seen = level.getServer().overworld().getGameTime();
        v.carrier = player == null ? null : player.getUUID();
        setDirty();
        return new Claim(cave.id, vein, left);
    }

    private static long[] nearestFirst(long[] blocks, BlockPos from) {
        List<Long> list = new ArrayList<>();
        for (long b : blocks) list.add(b);
        list.sort(Comparator.comparingDouble(b -> BlockPos.of(b).distSqr(from)));
        return list.stream().mapToLong(Long::longValue).toArray();
    }

    @Nullable
    private Vein carried(long cave, int vein) {
        for (Cave c : caves) {
            if (c.id == cave && vein >= 0 && vein < c.veins.size()) {
                Vein v = c.veins.get(vein);
                return v.state == State.CARRIED ? v : null;
            }
        }
        return null;
    }

    /** Kap hâlâ birinin elinde. */
    public void keep(ServerLevel level, long cave, int vein) {
        Vein v = carried(cave, vein);
        if (v == null) return;
        v.seen = level.getServer().overworld().getGameTime();
        setDirty();
    }

    /** Kaptaki buz yere kondu. Oda uygunsa damar kontrol altına alınır. */
    public void place(ServerLevel level, long cave, int vein, int left, BlockPos at) {
        Vein v = carried(cave, vein);
        if (v == null) return;
        if (level.dimension() != Level.OVERWORLD) {
            lose(level, cave, vein);
            return;
        }
        v.state = State.PLACED;
        v.at = at.immutable();
        v.left = left;
        v.contained = false;
        setDirty();
        for (Cave c : caves) if (c.id == cave) inspect(level, c, v, true);
    }

    /** Kap kırıldı ya da buz yok oldu: damar mağarada yeniden büyür. */
    public void lose(ServerLevel level, long cave, int vein) {
        Vein v = carried(cave, vein);
        if (v == null) return;
        for (Cave c : caves) if (c.id == cave) regrow(level, c, v);
    }

    private void regrow(ServerLevel level, Cave cave, Vein v) {
        breach(level, cave);
        v.state = State.CAVE;
        v.contained = false;
        startShift(v);
        tell(level, v, Component.translatable("message.scpkorku.regrow").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
        setDirty();
    }

    private void watch(ServerLevel level, Cave cave, Vein v, long now) {
        switch (v.state) {
            case CARRIED -> {
                if (now - v.seen > LOST_AFTER) regrow(level, cave, v);
            }
            case PLACED -> {
                if (!level.isLoaded(v.at)) return;
                if (!level.getBlockState(v.at).is(ModRegistry.RED_ICE.get())) {
                    regrow(level, cave, v);
                    return;
                }
                inspect(level, cave, v, false);
                if (!v.contained && now - v.broken > BREACH_AFTER) breach(level, cave);
            }
            case CAVE -> {
                // Bütün buzu kırılmış damar da geri büyür, yoksa kaba alınacak bir şey kalmazdı.
                if (v.shifting || v.ice.length == 0 || level.getNearestPlayer(cave.center.getX(), cave.center.getY(), cave.center.getZ(), 64.0, false) == null) return;
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (long b : v.ice) if (!level.isLoaded(p.set(b)) || level.getBlockState(p).is(ModRegistry.RED_ICE.get())) return;
                startShift(v);
            }
        }
    }

    private void inspect(ServerLevel level, Cave cave, Vein v, boolean justPlaced) {
        CoolerRoom room = CoolerRoom.check(level, v.at);
        boolean contained = room == CoolerRoom.CONTAINED;
        if (contained == v.contained && !justPlaced) return;
        boolean before = v.contained;
        long now = level.getGameTime();
        // Aynı odadaki damarlar birlikte bozulur; oyuncuya bir kez söylenir.
        boolean told = before && cave.veins.stream().anyMatch(o -> o != v && o.broken == now && Objects.equals(o.carrier, v.carrier));
        v.contained = contained;
        if (before) v.broken = now;
        setDirty();
        if (!contained) {
            if (told) return;
            String key = before ? "broken" : room == CoolerRoom.NO_COOLER ? "no_cooler" : "not_closed";
            tell(level, v, Component.translatable("message.scpkorku.room_" + key).withStyle(ChatFormatting.RED));
            return;
        }
        RedIceCase.glass(level.getServer());
        level.playSound(null, v.at, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.8F, 0.6F);
        int count = cave.contained();
        if (count < cave.veins.size()) {
            tell(level, v, Component.translatable("message.scpkorku.vein_contained", count, cave.veins.size()).withStyle(ChatFormatting.GREEN));
            return;
        }
        if (cave.done) return;
        cave.done = true;
        RedIceCase.contain(level.getServer());
        Set<UUID> team = new HashSet<>();
        for (Vein each : cave.veins) if (each.carrier != null) team.add(each.carrier);
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            if (!team.contains(p.getUUID())) continue;
            p.displayClientMessage(Component.translatable("message.scpkorku.cave_contained").withStyle(ChatFormatting.GREEN), false);
        }
    }

    private void breach(ServerLevel level, Cave cave) {
        if (!cave.done) return;
        cave.done = false;
        RedIceCase.breach(level.getServer());
        setDirty();
    }

    private static void tell(ServerLevel level, Vein v, Component message) {
        ServerPlayer player = v.carrier == null ? null : level.getServer().getPlayerList().getPlayer(v.carrier);
        if (player != null) player.displayClientMessage(message, false);
    }

    // ------------------------------------------------------------------ buzun çekilmesi ve geri büyümesi

    private void startShift(Vein v) {
        v.shifting = true;
        v.cursor = 0;
        setDirty();
    }

    /** Damarın bloklarını durumuna uydurur: alınmışsa normal buza, mağaradaysa kırmızı buza. Yüklü değilse bekler. */
    private void shift(ServerLevel level, Cave cave, int index) {
        BoundingBox b = cave.box;
        if (!level.hasChunksAt(b.minX(), b.minZ(), b.maxX(), b.maxZ())) return;
        Vein v = cave.veins.get(index);
        boolean red = v.state == State.CAVE;
        BlockState ice = ModRegistry.RED_ICE.get().defaultBlockState(), plain = Blocks.PACKED_ICE.defaultBlockState();
        BlockState icicle = ModRegistry.RED_ICE_ICICLE.get().defaultBlockState();
        int total = v.ice.length + v.icicles.length, flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int changed = 0; v.cursor < total && changed < BLOCKS_PER_TICK; v.cursor++) {
            // Çekilirken önce sarkıtlar gider; büyürken en son onlar çıkar (tavanları hazır olsun).
            int n = red ? v.cursor : (v.cursor + v.ice.length) % total;
            boolean hanging = n >= v.ice.length;
            p.set(hanging ? v.icicles[n - v.ice.length] : v.ice[n]);
            BlockState old = level.getBlockState(p), next;
            if (red) {
                if (!(hanging ? old.isAir() : old.isAir() || old.is(plain.getBlock()))) continue;
                next = hanging ? icicle : ice;
                if (hanging && !icicle.canSurvive(level, p)) continue;
                if (old.isAir() && !level.getEntitiesOfClass(ServerPlayer.class, new AABB(p)).isEmpty()) continue;
            } else {
                if (!old.is(hanging ? icicle.getBlock() : ice.getBlock())) continue;
                next = hanging ? Blocks.AIR.defaultBlockState() : plain;
            }
            level.setBlock(p, next, flags);
            if (changed++ == 0) {
                level.sendParticles(Scp009.RED_DUST, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 12, 0.8, 0.8, 0.8, 0.01);
                level.playSound(null, p, red ? SoundEvents.GLASS_PLACE : SoundEvents.POWDER_SNOW_BREAK, SoundSource.BLOCKS, 0.9F, 0.5F + level.random.nextFloat() * 0.2F);
            }
        }
        if (v.cursor < total) return;
        v.shifting = false;
        setDirty();
        for (FrozenStatueEntity statue : level.getEntitiesOfClass(FrozenStatueEntity.class, AABB.of(b))) {
            if (statue.getKind() != FrozenStatueEntity.Kind.PLAYER && cave.veinAt(statue.blockPosition()) == index) statue.setDrained(!red);
        }
    }

    // ------------------------------------------------------------------ kayıt

    private static RedIceCaves load(CompoundTag tag) {
        RedIceCaves data = new RedIceCaves();
        for (long d : tag.getLongArray("Diaries")) data.diaries.add(d);
        for (Tag t : tag.getList("Caves", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Cave cave = new Cave();
            cave.id = c.getLong("Id");
            cave.center = BlockPos.of(cave.id);
            cave.rooms = RedIceCavePiece.readRooms(c);
            if (cave.rooms.isEmpty()) continue;
            cave.box = RedIceCavePiece.roomBounds(cave.rooms);
            cave.done = c.getBoolean("Done");
            for (Tag vt : c.getList("Veins", Tag.TAG_COMPOUND)) {
                CompoundTag n = (CompoundTag) vt;
                Vein v = new Vein();
                v.state = State.values()[Math.floorMod(n.getInt("State"), State.values().length)];
                v.ice = n.getLongArray("Ice");
                v.icicles = n.getLongArray("Icicles");
                v.at = BlockPos.of(n.getLong("At"));
                v.left = n.getInt("Left");
                v.seen = n.getLong("Seen");
                v.contained = n.getBoolean("Contained");
                v.broken = n.getLong("Broken");
                v.shifting = n.getBoolean("Shifting");
                if (n.hasUUID("Carrier")) v.carrier = n.getUUID("Carrier");
                cave.veins.add(v);
            }
            data.caves.add(cave);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLongArray("Diaries", diaries.stream().mapToLong(Long::longValue).toArray());
        ListTag list = new ListTag();
        for (Cave cave : caves) {
            CompoundTag c = new CompoundTag();
            c.putLong("Id", cave.id);
            RedIceCavePiece.writeRooms(c, cave.rooms);
            c.putBoolean("Done", cave.done);
            ListTag veins = new ListTag();
            for (Vein v : cave.veins) {
                CompoundTag n = new CompoundTag();
                n.putInt("State", v.state.ordinal());
                n.putLongArray("Ice", v.ice);
                n.putLongArray("Icicles", v.icicles);
                n.putLong("At", v.at.asLong());
                n.putInt("Left", v.left);
                n.putLong("Seen", v.seen);
                n.putBoolean("Contained", v.contained);
                n.putLong("Broken", v.broken);
                n.putBoolean("Shifting", v.shifting);
                if (v.carrier != null) n.putUUID("Carrier", v.carrier);
                veins.add(n);
            }
            c.put("Veins", veins);
            list.add(c);
        }
        tag.put("Caves", list);
        return tag;
    }
}
