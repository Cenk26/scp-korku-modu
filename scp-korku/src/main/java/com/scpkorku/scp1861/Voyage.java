package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Denizaltıyla tek bir yolculuk: aynı anda binenlerin paylaştığı koridor. Koridor x ekseni boyunca uzar ve
 * oyuncular yürüdükçe önlerine yeni bölmeler eklenir, bu yüzden sonu gelmez. Uzaklaşınca girilen kapak da kaybolur.
 *
 * <p>Akış: kapak kapanır, bir dalgıç giysi getirir, su yükselir, giysisini giyen yaşar. Denizaltı varınca
 * koridorun iki ucunda dış kapak belirir.</p>
 */
final class Voyage {
    /** Bir bölmenin boyu. */
    static final int LENGTH = 8;
    static final int FLOOR = 20;
    /** Yolculuklar arasındaki uzaklık; birbirlerini ne görür ne duyarlar. */
    private static final int SPACING = 64;
    /** Suyun tavana varması için gereken adım: 3 blok, blok başına 8. */
    private static final int FULL = 24;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private enum Kind {HALL, ENTRY, SEALED, EXIT_WEST, EXIT_EAST}

    final int slot;
    /** Binenler ve dönecekleri yer (üst dünyada). */
    final Map<UUID, Vec3> members = new HashMap<>();
    private final Set<UUID> given = new HashSet<>();
    private int time, water, fullFor, arrivedFor;
    private int min = -1, max = -2;
    private boolean sealed = true, arrived;
    private int exitLow, exitHigh;
    /** Bölmelerin o anki su seviyesi; uzaktakiler yaklaşılınca yenilenir. */
    private final Map<Integer, Integer> filled = new HashMap<>();

    Voyage(int slot) {
        this.slot = slot;
    }

    // ------------------------------------------------------------------ kayıt

    static Voyage load(CompoundTag tag) {
        Voyage v = new Voyage(tag.getInt("Slot"));
        v.time = tag.getInt("Time");
        v.water = tag.getInt("Water");
        v.fullFor = tag.getInt("FullFor");
        v.arrivedFor = tag.getInt("ArrivedFor");
        v.min = tag.getInt("Min");
        v.max = tag.getInt("Max");
        v.sealed = tag.getBoolean("Sealed");
        v.arrived = tag.getBoolean("Arrived");
        v.exitLow = tag.getInt("ExitLow");
        v.exitHigh = tag.getInt("ExitHigh");
        for (Tag t : tag.getList("Members", Tag.TAG_COMPOUND)) {
            CompoundTag m = (CompoundTag) t;
            v.members.put(m.getUUID("Id"), new Vec3(m.getDouble("X"), m.getDouble("Y"), m.getDouble("Z")));
            if (m.getBoolean("Given")) v.given.add(m.getUUID("Id"));
        }
        return v;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Slot", slot);
        tag.putInt("Time", time);
        tag.putInt("Water", water);
        tag.putInt("FullFor", fullFor);
        tag.putInt("ArrivedFor", arrivedFor);
        tag.putInt("Min", min);
        tag.putInt("Max", max);
        tag.putBoolean("Sealed", sealed);
        tag.putBoolean("Arrived", arrived);
        tag.putInt("ExitLow", exitLow);
        tag.putInt("ExitHigh", exitHigh);
        ListTag list = new ListTag();
        members.forEach((id, pos) -> {
            CompoundTag m = new CompoundTag();
            m.putUUID("Id", id);
            m.putDouble("X", pos.x);
            m.putDouble("Y", pos.y);
            m.putDouble("Z", pos.z);
            m.putBoolean("Given", given.contains(id));
            list.add(m);
        });
        tag.put("Members", list);
        return tag;
    }

    // ------------------------------------------------------------------ yer

    private int z() {
        return slot * SPACING + 8;
    }

    Vec3 entrance() {
        return new Vec3(4.5, FLOOR + 1, z() + 0.5);
    }

    static int slotAt(double z) {
        return Math.floorDiv(Mth.floor(z) - 8 + SPACING / 2, SPACING);
    }

    /** Koridorun ortası. */
    static double laneAt(double z) {
        return slotAt(z) * SPACING + 8.5;
    }

    private static int segment(double x) {
        return Math.floorDiv(Mth.floor(x), LENGTH);
    }

    /** Kapak kapanmadan gelen aynı yolculuğa katılır. */
    boolean boarding() {
        return time < Scp1861.BOARDING;
    }

    // ------------------------------------------------------------------ akış

    void tick(ServerLevel level) {
        List<ServerPlayer> aboard = level.getPlayers(p -> p.isAlive() && !p.isSpectator() && slotAt(p.getZ()) == slot);
        if (aboard.isEmpty()) return;
        time++;
        if (time % 5 == 0) extend(level, aboard);
        if (time % 10 == 0) aboard.forEach(this::keepInside);
        if (time == 30) {
            level.playSound(null, 4.5, FLOOR + 3.5, z() + 0.5, ModRegistry.SCP1861_SLAM.get(), SoundSource.BLOCKS, 2.0F, 1.0F);
            tell(aboard, "message.scpkorku.sub_shut");
        }
        if (time == Scp1861.CAST_OFF) {
            play(aboard, ModRegistry.SCP1861_CHURN.get(), 1.4F, 0.6F);
            play(aboard, ModRegistry.SCP1861_GROAN.get(), 1.4F, 0.8F);
        }
        if (time % 20 == 0) giver(level, aboard);
        lamps(level, aboard);

        if (time >= Scp1861.FLOOD_AT && water < FULL && (time - Scp1861.FLOOD_AT) % Scp1861.FLOOD_STEP == 0) {
            water++;
            if (water == 1) tell(aboard, "message.scpkorku.sub_flood");
            if (water == FULL) tell(aboard, "message.scpkorku.sub_full");
            if (water % 2 == 1) play(aboard, ModRegistry.SCP1861_CHURN.get(), 0.7F, 0.8F + water * 0.01F);
            refresh(level, aboard);
        } else if (time % 10 == 0) {
            refresh(level, aboard);
        }
        if (level.random.nextInt(500) == 0) play(aboard, ModRegistry.SCP1861_GROAN.get(), 1.0F, 0.9F + level.random.nextFloat() * 0.2F);

        if (water == FULL && !arrived && aboard.stream().anyMatch(DivingSuitItem::isWearing) && ++fullFor >= Scp1861.TRAVEL) arrive(level, aboard);
        if (arrived) {
            if (time % 120 == 0) ringBell(level);
            pull(level, aboard);
        }
        // Varınca çıkacakları yer önceden hazırlanır.
        if (water >= FULL / 2 && time % 10 == 0) {
            for (ServerPlayer p : aboard) if (members.containsKey(p.getUUID())) Depths.prepare(level.getServer(), members.get(p.getUUID()));
        }
    }

    /** Beklemek işe yaramaz: bir süre sonra kapak kendi açılır ve su herkesi dışarı çeker. */
    private void pull(ServerLevel level, List<ServerPlayer> aboard) {
        arrivedFor++;
        if (arrivedFor == Scp1861.PULL / 2) tell(aboard, "message.scpkorku.sub_waiting");
        if (arrivedFor < Scp1861.PULL) return;
        if (arrivedFor == Scp1861.PULL) {
            tell(aboard, "message.scpkorku.sub_pull");
            play(aboard, ModRegistry.SCP1861_SLAM.get(), 1.2F, 0.7F);
        }
        if (arrivedFor % 30 == 0) play(aboard, ModRegistry.SCP1861_CHURN.get(), 1.2F, 0.9F);
        for (ServerPlayer p : aboard) {
            if (p.isCreative() || SubmarineInterior.isMoving(p)) continue;
            double west = exitLow * LENGTH + 5.5, east = exitHigh * LENGTH + 2.5;
            double to = p.getX() - west < east - p.getX() ? west : east;
            if (Math.abs(to - p.getX()) < 1.6 || arrivedFor > Scp1861.PULL + 160) {
                SubmarineInterior.disembark(p);
            } else if (arrivedFor % 4 == 0) {
                p.setDeltaMovement(Math.signum(to - p.getX()) * 0.55, 0.02, (z() + 0.5 - p.getZ()) * 0.2);
                p.hurtMarked = true;
            }
        }
    }

    /** Koridorun dışına düşen (ışınlanma, hata) koridora döner. */
    private void keepInside(ServerPlayer p) {
        if (p.isCreative() || p.isPassenger()) return;
        if (Math.abs(p.getZ() - z() - 0.5) < 3.5 && p.getY() > FLOOR + 0.5 && p.getY() < FLOOR + 4.0) return;
        p.teleportTo(segment(p.getX()) * LENGTH + 4.5, FLOOR + 1, z() + 0.5);
        p.resetFallDistance();
    }

    private static void tell(List<ServerPlayer> aboard, String key) {
        for (ServerPlayer p : aboard) {
            p.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
        }
    }

    /** Ses gövdenin her yanından gelir: herkes kendi yanında duyar. */
    private static void play(List<ServerPlayer> aboard, SoundEvent sound, float volume, float pitch) {
        for (ServerPlayer p : aboard) p.playNotifySound(sound, SoundSource.BLOCKS, volume, pitch);
    }

    // ------------------------------------------------------------------ giysi getiren

    private void giver(ServerLevel level, List<ServerPlayer> aboard) {
        if (time < Scp1861.GIVER_AT || aboard.stream().noneMatch(this::needsSuit)) return;
        DiverEntity giver = null;
        for (DiverEntity d : divers(level, min, max)) if (d.getCrew() == DiverEntity.Crew.GIVER) giver = d;
        if (time >= Scp1861.FLOOD_AT + Scp1861.LEAVE_SUIT) {
            // Almayana zorla giydirmez; ayağının dibine bırakıp gider.
            for (ServerPlayer p : aboard) {
                if (!needsSuit(p)) continue;
                given.add(p.getUUID());
                ItemEntity item = new ItemEntity(level, p.getX(), p.getY() + 0.5, p.getZ(), new ItemStack(ModRegistry.DIVING_SUIT.get()), 0, 0, 0);
                item.setUnlimitedLifetime();
                item.setPickUpDelay(20);
                level.addFreshEntity(item);
                p.displayClientMessage(Component.translatable("message.scpkorku.sub_suit_left").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            }
            if (giver != null) giver.say("left", 2);
            return;
        }
        if (giver != null) return;
        double far = aboard.stream().mapToDouble(ServerPlayer::getX).max().orElse(4.5);
        DiverEntity.spawnCrew(level, new Vec3(far + 18.5, FLOOR + 1, z() + 0.5), DiverEntity.Crew.GIVER, DiverEntity.Mood.CALM, 90.0F);
    }

    boolean needsSuit(ServerPlayer p) {
        return members.containsKey(p.getUUID()) && !given.contains(p.getUUID());
    }

    void markGiven(ServerPlayer p) {
        given.add(p.getUUID());
    }

    private List<DiverEntity> divers(ServerLevel level, int from, int to) {
        return level.getEntitiesOfClass(DiverEntity.class,
                new AABB(from * LENGTH, FLOOR, z() - 4, (to + 1) * LENGTH, FLOOR + 5, z() + 5), d -> !d.isRemoved());
    }

    // ------------------------------------------------------------------ koridor

    void open(ServerLevel level) {
        if (max >= min) return;
        build(level, -1, Kind.SEALED);
        build(level, 0, Kind.ENTRY);
        max = 0;
        while (max < 5) build(level, ++max, Kind.HALL);
    }

    private void extend(ServerLevel level, List<ServerPlayer> aboard) {
        if (arrived) return;
        int low = aboard.stream().mapToInt(p -> segment(p.getX())).min().orElse(0);
        int high = aboard.stream().mapToInt(p -> segment(p.getX())).max().orElse(0);
        while (max < high + 5) build(level, ++max, Kind.HALL);
        if (sealed && low >= 4) {
            // Geri dönen olursa kapağı bulamaz: koridor o yana da uzar.
            sealed = false;
            build(level, 0, Kind.HALL);
            build(level, -1, Kind.HALL);
        }
        if (!sealed) while (min > low - 5) build(level, --min, Kind.HALL);
    }

    private static int hash(int slot, int segment) {
        return Mth.murmurHash3Mixer(slot * 31 + segment * 7919 + 1861) & 0x7fffffff;
    }

    private static boolean deadLamp(int hash) {
        return hash / 7 % 4 == 0;
    }

    private void build(ServerLevel level, int segment, Kind kind) {
        filled.remove(segment);
        for (DiverEntity d : divers(level, segment, segment)) if (d.getCrew() == DiverEntity.Crew.WATCHER) d.discard();
        int x0 = segment * LENGTH, zc = z(), hash = hash(slot, segment);
        BlockState wall = ModRegistry.SUB_WALL.get().defaultBlockState(), floor = ModRegistry.SUB_FLOOR.get().defaultBlockState();
        BlockState bulkhead = ModRegistry.SUB_BULKHEAD.get().defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = 0; x < LENGTH; x++) {
            boolean solid = kind == Kind.SEALED || kind == Kind.EXIT_EAST && x >= 4 || kind == Kind.EXIT_WEST && x <= 3;
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = 0; dy <= 4; dy++) {
                    boolean inside = Math.abs(dz) <= 1 && dy >= 1 && dy <= 3;
                    BlockState s = inside ? air : dy == 0 ? floor : wall;
                    // Bölme kapısı: ancak bir kişinin geçeceği kadar.
                    if (inside && (solid || x == 0 && (dz != 0 || dy == 3))) s = bulkhead;
                    level.setBlock(p.set(x0 + x, FLOOR + dy, zc + dz), s, FLAGS);
                }
            }
        }
        BlockState lamp = ModRegistry.SUB_LAMP.get().defaultBlockState();
        BlockState hatch = ModRegistry.SUB_HATCH.get().defaultBlockState();
        switch (kind) {
            case SEALED -> {
                return;
            }
            case EXIT_EAST -> {
                level.setBlock(p.set(x0 + 3, FLOOR + 2, zc), hatch.setValue(InteriorBlock.Fitting.FACING, Direction.WEST), FLAGS);
                level.setBlock(p.set(x0 + 1, FLOOR + 3, zc), lamp, FLAGS);
                return;
            }
            case EXIT_WEST -> {
                level.setBlock(p.set(x0 + 4, FLOOR + 2, zc), hatch.setValue(InteriorBlock.Fitting.FACING, Direction.EAST), FLAGS);
                level.setBlock(p.set(x0 + 6, FLOOR + 3, zc), lamp, FLAGS);
                return;
            }
            case ENTRY -> {
                level.setBlock(p.set(x0 + 4, FLOOR + 3, zc), hatch.setValue(InteriorBlock.Fitting.FACING, Direction.DOWN), FLAGS);
                for (int dy = 1; dy <= 2; dy++) {
                    level.setBlock(p.set(x0 + 4, FLOOR + dy, zc + 1), ModRegistry.SUB_LADDER.get().defaultBlockState()
                            .setValue(InteriorBlock.Fitting.FACING, Direction.NORTH), FLAGS);
                }
                level.setBlock(p.set(x0 + 7, FLOOR + 3, zc), lamp, FLAGS);
                return;
            }
            default -> {
            }
        }
        // Lambaların kimi çoktan ölmüş.
        level.setBlock(p.set(x0 + 4, FLOOR + 3, zc), lamp.setValue(InteriorBlock.Lamp.LIT, water < FULL && !deadLamp(hash)), FLAGS);
        for (int x = 1; x < LENGTH; x++) {
            for (int side = -1; side <= 1; side += 2) {
                level.setBlock(p.set(x0 + x, FLOOR + 3, zc + side), ModRegistry.SUB_PIPES.get().defaultBlockState()
                        .setValue(InteriorBlock.Fitting.FACING, side < 0 ? Direction.SOUTH : Direction.NORTH), FLAGS);
            }
        }
        int side = hash / 31 % 2 == 0 ? 1 : -1;
        switch (hash % 5) {
            case 0, 1 -> alcoves(level, x0, zc, hash);
            case 2 -> {
                for (int x = 2; x <= 5; x++) {
                    for (int dy = 1; dy <= 2; dy++) {
                        level.setBlock(p.set(x0 + x, FLOOR + dy, zc + side * 2), ModRegistry.SUB_BUNK.get().defaultBlockState()
                                .setValue(InteriorBlock.Fitting.FACING, side < 0 ? Direction.SOUTH : Direction.NORTH), FLAGS);
                    }
                }
            }
            case 3 -> {
                for (int x : new int[]{2, 5}) {
                    for (int s = -1; s <= 1; s += 2) {
                        level.setBlock(p.set(x0 + x, FLOOR + 2, zc + s * 2), ModRegistry.SUB_PORTHOLE.get().defaultBlockState(), FLAGS);
                    }
                }
            }
            default -> level.setBlock(p.set(x0 + 3, FLOOR + 2, zc + side * 2), ModRegistry.SUB_GAUGES.get().defaultBlockState(), FLAGS);
        }
    }

    /** Duvara oyulmuş, tabut kadar bölmeler. Kiminde biri ayakta bekler. */
    private void alcoves(ServerLevel level, int x0, int zc, int hash) {
        for (int i = 0; i < 4; i++) {
            int x = i < 2 ? 2 : 5, side = i % 2 == 0 ? 1 : -1;
            if ((hash >> (8 + i) & 1) != 0) continue;
            for (int dy = 1; dy <= 2; dy++) {
                level.setBlock(new BlockPos(x0 + x, FLOOR + dy, zc + side * 2), Blocks.AIR.defaultBlockState(), FLAGS);
            }
            int who = hash >> (12 + i * 3) & 7;
            if (who >= 5) continue;
            DiverEntity.Mood mood = who == 4 ? DiverEntity.Mood.BABY : who == 3 ? DiverEntity.Mood.PLEAD : DiverEntity.Mood.CALM;
            DiverEntity.spawnCrew(level, new Vec3(x0 + x + 0.5, FLOOR + 1, zc + side * 1.9 + 0.5), DiverEntity.Crew.WATCHER, mood,
                    side > 0 ? 180.0F : 0.0F);
        }
    }

    // ------------------------------------------------------------------ su ve ışık

    private void refresh(ServerLevel level, List<ServerPlayer> aboard) {
        Set<Integer> near = new HashSet<>();
        for (ServerPlayer p : aboard) {
            int s = segment(p.getX());
            for (int i = Math.max(min, s - 6); i <= Math.min(max, s + 6); i++) near.add(i);
        }
        for (int s : near) {
            if (filled.getOrDefault(s, 0) == water) continue;
            filled.put(s, water);
            fill(level, s);
        }
    }

    private void fill(ServerLevel level, int segment) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < 3; dy++) {
            int f = Mth.clamp(water - dy * 8, 0, 8);
            for (int x = 0; x < LENGTH; x++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockState s = level.getBlockState(p.set(segment * LENGTH + x, FLOOR + 1 + dy, z() + dz));
                    if (s.isAir()) {
                        if (f > 0) level.setBlock(p, ModRegistry.SUB_FLOOD.get().defaultBlockState().setValue(InteriorBlock.FLOOD, f), FLAGS);
                    } else if (s.hasProperty(InteriorBlock.FLOOD) && s.getValue(InteriorBlock.FLOOD) != f) {
                        s = s.setValue(InteriorBlock.FLOOD, f);
                        if (f > 5 && !arrived && s.hasProperty(InteriorBlock.Lamp.LIT) && s.getValue(InteriorBlock.Lamp.LIT)) {
                            s = s.setValue(InteriorBlock.Lamp.LIT, false);
                            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5, 12, 0.15, 0.1, 0.15, 0.4);
                            level.playSound(null, p, ModRegistry.SCP1861_SPARK.get(), SoundSource.BLOCKS, 0.9F, 0.8F + level.random.nextFloat() * 0.4F);
                        }
                        level.setBlock(p, s, FLAGS);
                    }
                }
            }
        }
    }

    /** Yakındaki lambalar arada bir kırpışır. */
    private void lamps(ServerLevel level, List<ServerPlayer> aboard) {
        if (time % 4 != 0 || water > 20) return;
        for (ServerPlayer p : aboard) {
            for (int s = segment(p.getX()) - 2; s <= segment(p.getX()) + 2; s++) {
                if (s < min || s > max || deadLamp(hash(slot, s))) continue;
                BlockPos pos = new BlockPos(s * LENGTH + 4, FLOOR + 3, z());
                BlockState state = level.getBlockState(pos);
                if (!state.is(ModRegistry.SUB_LAMP.get())) continue;
                boolean lit = state.getValue(InteriorBlock.Lamp.LIT);
                if (level.random.nextInt(lit ? 60 : 3) == 0) level.setBlock(pos, state.setValue(InteriorBlock.Lamp.LIT, !lit), FLAGS);
            }
        }
    }

    // ------------------------------------------------------------------ varış

    /** Koridor ilk kez biter: iki yanda, sisin ötesinde dış kapak belirir. */
    private void arrive(ServerLevel level, List<ServerPlayer> aboard) {
        arrived = true;
        exitLow = aboard.stream().mapToInt(p -> segment(p.getX())).min().orElse(0) - 2;
        exitHigh = aboard.stream().mapToInt(p -> segment(p.getX())).max().orElse(0) + 2;
        min = Math.min(min, exitLow);
        max = Math.max(max, exitHigh);
        // Giriş kapağı hâlâ duruyorsa o da kaybolur.
        if (sealed) for (int s = exitLow + 1; s < 1; s++) build(level, s, Kind.HALL);
        sealed = false;
        build(level, exitLow, Kind.EXIT_WEST);
        build(level, exitHigh, Kind.EXIT_EAST);
        tell(aboard, "message.scpkorku.sub_arrived");
        play(aboard, ModRegistry.SCP1861_GROAN.get(), 1.6F, 0.7F);
        refresh(level, aboard);
        ringBell(level);
    }

    private void ringBell(ServerLevel level) {
        for (int x : new int[]{exitLow * LENGTH + 4, exitHigh * LENGTH + 3}) {
            level.playSound(null, x + 0.5, FLOOR + 2.5, z() + 0.5, ModRegistry.SCP1861_BELL.get(), SoundSource.BLOCKS, 3.0F, 1.0F);
        }
    }

    /** Dış kapağa ya da çevresindeki duvara mı dokunuldu? */
    boolean isExit(BlockPos pos) {
        return arrived && (pos.getX() >= exitHigh * LENGTH + 3 || pos.getX() <= exitLow * LENGTH + 4);
    }

    boolean isEntranceHatch(BlockPos pos) {
        return sealed && Math.abs(pos.getX() - 4) <= 1 && pos.getY() >= FLOOR + 3 && Math.abs(pos.getZ() - z()) <= 1;
    }
}
