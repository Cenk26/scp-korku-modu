package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

import java.util.ArrayList;
import java.util.List;

/**
 * Mağaranın blokları. Şekil yalnızca saklanan sayılardan hesaplanır; chunk'lar ayrı ayrı ve istenen sırayla
 * üretildiği için burada rastgelelik hep konumdan gelmelidir.
 */
public class RedIceCavePiece extends StructurePiece {
    /** Zemin, salonun ortasından bu kadar aşağıda. */
    public static final int FLOOR_DEPTH = 5;
    private static final double TUNNEL_RADIUS = 2.5;
    /** Kırmızı buzun arkasındaki normal buz kabuğu: suyu ve lavı uzak tutar, yoksa buz yayılır ya da buharlaşır. */
    private static final double SHELL = 3.4;

    /** Basık bir küre: yatay yarıçap ve yükseklik. */
    public record Room(int x, int y, int z, int radius, int height) {
        /** 1'in altı içerisi. */
        public double reach(double px, double py, double pz) {
            double dx = (px - x) / radius, dy = (py - y) / height, dz = (pz - z) / radius;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    private final long seed;
    private final BlockPos center;
    private final List<Room> rooms;
    private final List<BlockPos> tunnel;
    private final SimplexNoise noise;

    public RedIceCavePiece(long seed, BlockPos center, List<Room> rooms, List<BlockPos> tunnel) {
        super(ModRegistry.RED_ICE_CAVE_PIECE.get(), 0, bounds(rooms, tunnel));
        this.seed = seed;
        this.center = center;
        this.rooms = rooms;
        this.tunnel = tunnel;
        this.noise = new SimplexNoise(new LegacyRandomSource(seed));
    }

    public RedIceCavePiece(CompoundTag tag) {
        super(ModRegistry.RED_ICE_CAVE_PIECE.get(), tag);
        this.seed = tag.getLong("Seed");
        this.center = BlockPos.of(tag.getLong("Center"));
        this.rooms = readRooms(tag);
        this.tunnel = new ArrayList<>();
        for (long p : tag.getLongArray("Tunnel")) tunnel.add(BlockPos.of(p));
        this.noise = new SimplexNoise(new LegacyRandomSource(seed));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putLong("Seed", seed);
        tag.putLong("Center", center.asLong());
        writeRooms(tag, rooms);
        tag.putLongArray("Tunnel", tunnel.stream().mapToLong(BlockPos::asLong).toArray());
    }

    static void writeRooms(CompoundTag tag, List<Room> rooms) {
        tag.putIntArray("Rooms", rooms.stream().flatMapToInt(r -> java.util.stream.IntStream.of(r.x, r.y, r.z, r.radius, r.height)).toArray());
    }

    static List<Room> readRooms(CompoundTag tag) {
        int[] v = tag.getIntArray("Rooms");
        List<Room> rooms = new ArrayList<>();
        for (int i = 0; i + 4 < v.length; i += 5) rooms.add(new Room(v[i], v[i + 1], v[i + 2], v[i + 3], v[i + 4]));
        return rooms;
    }

    private static BoundingBox bounds(List<Room> rooms, List<BlockPos> tunnel) {
        BoundingBox box = roomBounds(rooms);
        for (BlockPos p : tunnel) box.encapsulate(new BoundingBox(p).inflatedBy(5));
        return box;
    }

    static BoundingBox roomBounds(List<Room> rooms) {
        BoundingBox box = null;
        for (Room r : rooms) {
            int w = r.radius + 6, h = r.height + 6;
            BoundingBox b = new BoundingBox(r.x - w, r.y - h, r.z - w, r.x + w, r.y + h, r.z + w);
            if (box == null) box = b;
            else box.encapsulate(b);
        }
        return box;
    }

    public List<Room> rooms() {
        return rooms;
    }

    public BlockPos center() {
        return center;
    }

    /** Tünelin yüzeydeki ağzı. */
    public BlockPos mouth() {
        return tunnel.get(tunnel.size() - 1);
    }

    // ------------------------------------------------------------------ şekil

    private double floorAt(int x, int z) {
        return center.getY() - FLOOR_DEPTH + noise.getValue(x * 0.07, z * 0.07) * 1.1;
    }

    /** Odaların duvarına yaklaşık uzaklık (blok); eksi içerisi. Zemin düzleştirilmiş, duvarlar girintili. */
    private double roomDistance(int x, int y, int z) {
        double d = Double.MAX_VALUE;
        for (Room r : rooms) d = Math.min(d, (r.reach(x, y, z) - 1.0) * (r.radius + r.height) * 0.5);
        if (d > 8.0) return d;
        d += noise.getValue(x * 0.09, y * 0.12, z * 0.09) * 1.6 + noise.getValue(x * 0.25, y * 0.25, z * 0.25) * 0.5;
        return Math.max(d, floorAt(x, z) - y);
    }

    private double tunnelDistance(List<BlockPos> near, int x, int y, int z) {
        double d = Double.MAX_VALUE;
        BlockPos mouth = mouth();
        for (BlockPos p : near) {
            // Yüzeye yaklaştıkça genişler: ağzı uzaktan görünsün.
            double radius = TUNNEL_RADIUS + Math.max(0.0, 1.5 - Math.sqrt(p.distSqr(mouth)) * 0.12);
            double dx = x - p.getX(), dy = y - p.getY() - 1.3, dz = z - p.getZ();
            d = Math.min(d, Math.max(Math.sqrt(dx * dx + dy * dy + dz * dz) - radius, p.getY() - y));
        }
        return d;
    }

    /** Salondaki kırmızı buz sütunları: ortası ince, zemine ve tavana doğru kalınlaşır. Eksi içerisi. */
    private double pillarDistance(int x, int y, int z) {
        double d = Double.MAX_VALUE;
        double t = (y - center.getY()) / 8.0;
        for (int i = 0; i < 3; i++) {
            Room r = rooms.get(i);
            double a = Math.atan2(r.z - center.getZ(), r.x - center.getX()) + 0.75;
            double px = center.getX() + Math.cos(a) * 9.0, pz = center.getZ() + Math.sin(a) * 9.0;
            d = Math.min(d, Math.sqrt((x - px) * (x - px) + (z - pz) * (z - pz)) - (1.3 + 1.6 * t * t));
        }
        return d;
    }

    // ------------------------------------------------------------------ yerleştirme

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        int x0 = Math.max(box.minX(), boundingBox.minX()), x1 = Math.min(box.maxX(), boundingBox.maxX());
        int z0 = Math.max(box.minZ(), boundingBox.minZ()), z1 = Math.min(box.maxZ(), boundingBox.maxZ());
        int y0 = Math.max(level.getMinBuildHeight() + 5, boundingBox.minY()), y1 = Math.min(level.getMaxBuildHeight() - 1, boundingBox.maxY());
        List<BlockPos> near = tunnel.stream().filter(p -> p.getX() > x0 - 8 && p.getX() < x1 + 8 && p.getZ() > z0 - 8 && p.getZ() < z1 + 8).toList();

        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) carve(level, p.set(x, y, z), near);
                decorate(level, x, z, y0, y1);
            }
        }
        placeStatues(level, x0, z0, x1, z1);

        // "/place structure" ile konduysa yapı kaydı oluşmaz; mağarayı takip edecek kaydı biz açarız.
        if (level instanceof ServerLevel server) RedIceCaves.get(server).register(this);
    }

    private void carve(WorldGenLevel level, BlockPos p, List<BlockPos> near) {
        int x = p.getX(), y = p.getY(), z = p.getZ();
        double room = roomDistance(x, y, z), tube = tunnelDistance(near, x, y, z), d = Math.min(room, tube);
        if (d >= SHELL) return;
        BlockState old = level.getBlockState(p);
        if (old.is(Blocks.BEDROCK)) return;

        boolean pillar = room < 0.0 && pillarDistance(x, y, z) < 0.0 && tube > 0.5;
        if (d < 0.0 && !pillar) {
            if (!old.isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            return;
        }
        boolean floor = room < 2.0 && y < floorAt(x, z) && roomDistance(x, y + 2, z) < 0.5;
        // Duvarın yerinde doğal bir mağara varsa açıklık kalır; zemin ve sütunlar ise hep örülür.
        if (old.isAir() && !floor && !pillar) return;

        double vein = noise.getValue(x * 0.11 + 40.0, y * 0.11, z * 0.11);
        if (pillar || room < 1.5) {
            // Zemindeki normal buz adaları çizmesiz kaçana yol bırakır.
            // Ilık biyoma taşan uç kırmızı olsaydı zamanla buharlaşırdı.
            boolean red = (pillar || vein < (floor ? 0.15 : 0.5)) && level.getBiome(p).value().coldEnoughToSnow(p);
            level.setBlock(p, red ? ModRegistry.RED_ICE.get().defaultBlockState() : plainIce(vein), 2);
        } else if (room < SHELL) {
            level.setBlock(p, plainIce(vein), 2);
        } else if (!old.getFluidState().isEmpty() || (tube < 1.3 && isGround(old))) {
            level.setBlock(p, vein > 0.1 ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState(), 2);
        }
    }

    private static BlockState plainIce(double vein) {
        return (vein > 0.72 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState();
    }

    private static boolean isGround(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SNOW) || s.is(BlockTags.ICE)
                || s.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES);
    }

    /** Sütun sütun gezip tavana sarkıt, zemine dikit koyar. */
    private void decorate(WorldGenLevel level, int x, int z, int y0, int y1) {
        RandomSource random = RandomSource.create(seed ^ Mth.getSeed(x, 0, z));
        BlockState ice = ModRegistry.RED_ICE.get().defaultBlockState(), icicle = ModRegistry.RED_ICE_ICICLE.get().defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int ground = Integer.MIN_VALUE;
        for (int y = y0; y <= y1; y++) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (s.isAir()) continue;
            int gap = y - ground - 1;
            boolean iced = s.is(ice.getBlock()) || s.is(Blocks.PACKED_ICE) || s.is(Blocks.BLUE_ICE);
            if (iced && ground != Integer.MIN_VALUE && gap >= 5 && roomDistance(x, y - 1, z) < 0.0) {
                if (random.nextFloat() < 0.16F) {
                    int length = random.nextInt(3) == 0 && gap >= 7 ? 2 : 1;
                    for (int i = 1; i <= length; i++) level.setBlock(p.set(x, y - i, z), icicle, 2);
                }
                boolean open = tunnel.stream().allMatch(t -> Math.abs(t.getX() - x) > 3 || Math.abs(t.getZ() - z) > 3);
                if (open && gap >= 8 && random.nextFloat() < 0.025F) {
                    int height = 1 + random.nextInt(3);
                    for (int i = 1; i <= height; i++) level.setBlock(p.set(x, ground + i, z), ice, 2);
                }
            }
            ground = y;
        }
    }

    // ------------------------------------------------------------------ heykeller

    /** Köyden gelip dönemeyenler çıkışa doğru kaçarken, hayvanlar oldukları yerde donmuş. */
    private void placeStatues(WorldGenLevel level, int x0, int z0, int x1, int z1) {
        RandomSource random = RandomSource.create(seed + 9L);
        BlockPos exit = tunnel.get(0);
        FrozenStatueEntity.Kind[] animals = FrozenStatueEntity.Kind.ANIMALS;
        for (int i = 0; i < 18; i++) {
            boolean villager = i < 9;
            Room r = rooms.get(i % rooms.size());
            double a = random.nextDouble() * Math.PI * 2.0, far = (0.2 + random.nextDouble() * 0.5) * r.radius;
            int x = r.x + (int) (Math.cos(a) * far), z = r.z + (int) (Math.sin(a) * far);
            float turn = random.nextFloat();
            FrozenStatueEntity.Kind kind = villager ? FrozenStatueEntity.Kind.VILLAGER : animals[random.nextInt(animals.length)];
            float yaw = villager ? facing(x, z, exit) + (turn - 0.5F) * 50.0F : turn * 360.0F;
            if (x >= x0 && x <= x1 && z >= z0 && z <= z1) stand(level, x, (int) floorAt(x, z) + 5, z, kind, yaw);
        }
        // Biri tünele kadar varabilmiş.
        BlockPos last = tunnel.get(Math.min(tunnel.size() - 1, 12)), ahead = tunnel.get(Math.min(tunnel.size() - 1, 16));
        if (last.getX() >= x0 && last.getX() <= x1 && last.getZ() >= z0 && last.getZ() <= z1) {
            stand(level, last.getX(), last.getY() + 1, last.getZ(), FrozenStatueEntity.Kind.VILLAGER, facing(last.getX(), last.getZ(), ahead));
        }
    }

    private static float facing(int x, int z, BlockPos to) {
        return (float) Math.toDegrees(Math.atan2(x - to.getX(), to.getZ() - z));
    }

    private static void stand(WorldGenLevel level, int x, int y, int z, FrozenStatueEntity.Kind kind, float yaw) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 0; i < 12; i++, p.move(0, -1, 0)) {
            if (!level.isEmptyBlock(p) || level.isEmptyBlock(p.below())) continue;
            if (!level.isEmptyBlock(p.above())) return;
            level.addFreshEntity(FrozenStatueEntity.of(level.getLevel(), kind, p.getX() + 0.5, p.getY(), p.getZ() + 0.5, yaw));
            return;
        }
    }
}
