package com.scpkorku.casefile;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.common.world.PieceBeardifierModifier;

/**
 * Terk edilmiş tesisin parçalarının ortak araçları: blok koyma, oda açma, merdiven, hücre önü, eşya, malzeme, tabela, ganimet.
 *
 * <p>Chunk'lar ayrı üretildiği için rastgelelik yalnızca konumdan ve tohumdan gelir ({@link #chance}, {@link #patch}).
 * Yön: yerel +z "içeri"dir, StructurePiece bunu NORTH'a göre çevirir; bu yüzden içeri bakan blok NORTH, kapıya bakan
 * SOUTH, +x'e bakan EAST verilir.</p>
 */
abstract class FacilityBuilder extends StructurePiece implements PieceBeardifierModifier {
    /** Önde, merdivenin üstündeki pompa istasyonunun bahçesi için ayrılan pay; planın z=0'ı yapının z=FRONT'udur. */
    static final int FRONT = 10;
    /** Yapının genişliği ve derinliği. */
    static final int W = FacilityPlan.W, D = FRONT + FacilityPlan.D;
    /** Merdivenin bir tam dönüşü bu kadar iner; tesis yüzeyin bunun katları kadar altındadır. */
    static final int TURN = 16;
    /** Yerel eksenler, blok yönü olarak: içeri +z, dışarı -z. */
    protected static final Direction IN = Direction.NORTH, OUT = Direction.SOUTH;
    protected static final String SUPPLIES = "chests/facility_supplies";

    private final long seed;
    /** Tesisin tabanından yüzeye (istasyonun zeminine) kaç blok olduğu; {@link #TURN}'ün katı. */
    protected final int depth;

    /** @param x,z yapının dünyadaki en küçük köşesi; {@code floor} tesisin tabanı */
    protected FacilityBuilder(StructurePieceType type, long seed, int x, int floor, int z, Direction facing, int depth) {
        super(type, 0, makeBoundingBox(x, floor, z, facing, W, depth + 14, D));
        this.seed = seed;
        this.depth = depth;
        setOrientation(facing);
    }

    protected FacilityBuilder(StructurePieceType type, CompoundTag tag) {
        super(type, tag);
        this.seed = tag.getLong("Seed");
        this.depth = tag.getInt("Depth");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putLong("Seed", seed);
        tag.putInt("Depth", depth);
    }

    // ---------------------------------------------------------------- konum
    // Koordinatlar plandakidir (FacilityPlan); yapının önündeki bahçe payı burada eklenir
    @Override
    protected int getWorldX(int x, int z) {
        return super.getWorldX(x, z + FRONT);
    }

    @Override
    protected int getWorldZ(int x, int z) {
        return super.getWorldZ(x, z + FRONT);
    }

    // Araziyi yalnızca istasyonun bahçesi düzler (FacilitySurfacePiece); yer altı dokunmaz
    @Override
    public BoundingBox getBeardifierBox() {
        return getBoundingBox();
    }

    @Override
    public TerrainAdjustment getTerrainAdjustment() {
        return TerrainAdjustment.NONE;
    }

    @Override
    public int getGroundLevelDelta() {
        return 0;
    }

    // ---------------------------------------------------------------- blok koyma
    protected void put(WorldGenLevel level, BoundingBox box, BlockState state, int x, int y, int z) {
        placeBlock(level, state, x, y, z, box);
        // Parmaklık, cam ve duvarlar komşularına dünya üretimi bitince bağlanır
        if (state.getBlock() instanceof CrossCollisionBlock || state.getBlock() instanceof WallBlock) {
            BlockPos pos = getWorldPos(x, y, z);
            if (box.isInside(pos)) level.getChunk(pos).markPosForPostprocessing(pos);
        }
    }

    protected boolean inChunk(BoundingBox box, int x, int z) {
        return box.isInside(getWorldPos(x, 0, z).atY(box.minY()));
    }

    protected void fill(WorldGenLevel level, BoundingBox box, BlockState state, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(level, box, state, x, y, z);
    }

    protected void air(WorldGenLevel level, BoundingBox box, int x0, int y0, int z0, int x1, int y1, int z1) {
        fill(level, box, Blocks.AIR.defaultBlockState(), x0, y0, z0, x1, y1, z1);
    }

    // ---------------------------------------------------------------- odalar
    /** Kat planındaki odaları binanın betonundan oyar ve içlerini kaplar. */
    protected void excavate(WorldGenLevel level, BoundingBox box, FacilityPlan plan) {
        for (int x = 0; x < FacilityPlan.W; x++) {
            for (int z = 0; z < FacilityPlan.D; z++) {
                if (!inChunk(box, x, z)) continue;
                int tallest = 0, h = plan.height(x, z);
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) tallest = Math.max(tallest, plan.height(x + dx, z + dz));
                if (tallest == 0) continue;
                for (int y = 0; y <= tallest + 1; y++) {
                    put(level, box, y >= 1 && y <= h ? Blocks.AIR.defaultBlockState() : lining(plan, x, y, z, h), x, y, z);
                }
            }
        }
    }

    private BlockState lining(FacilityPlan plan, int x, int y, int z, int h) {
        float c = chance(x, y, z), damp = patch(x, y, z);
        if (h > 0 && y == 0) {
            FacilityPlan.Style s = plan.style(x, z);
            if (s == FacilityPlan.Style.DOOR) return stripe(x + z);
            if (damp < 0.16F && c < 0.5F) return (c < 0.2F ? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS).defaultBlockState();
            // İki blokluk döşeme karoları
            return (Math.floorDiv(x, 2) + Math.floorDiv(z, 2) & 1) == 0 ? s.floorA.defaultBlockState() : s.floorB.defaultBlockState();
        }
        if (h > 0 && y == h + 1) {
            if (plan.style(x, z) == FacilityPlan.Style.DOOR) return Blocks.POLISHED_DEEPSLATE.defaultBlockState();
            return (c < 0.12F ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.DEEPSLATE_TILES).defaultBlockState();
        }
        // Duvar: baktığı odanın görünüşünü alır
        FacilityPlan.Style s = null;
        int tall = 0;
        boolean door = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int nx = x + d.getStepX(), nz = z + d.getStepZ(), nh = plan.height(nx, nz);
            if (nh < y || y == 0) continue;
            if (plan.style(nx, nz) == FacilityPlan.Style.DOOR) door = true;
            else if (nh > tall) {
                tall = nh;
                s = plan.style(nx, nz);
            }
        }
        if (door) return Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        if (s == null) return Blocks.STONE_BRICKS.defaultBlockState();
        if (y == 1) return (c < 0.15F ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS).defaultBlockState();
        // Dökülen sıva: altından tuğla görünür
        if (damp < 0.17F) return (c < 0.5F ? Blocks.CRACKED_STONE_BRICKS : c < 0.75F ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
        if (y == 4 && tall > 4) return s.stripe.defaultBlockState();
        if (y == tall && tall > 5) return Blocks.DEEPSLATE_TILES.defaultBlockState();
        return s.wall.defaultBlockState();
    }

    /**
     * Koridorun kemerleri, sönmüş tavan lambaları ve sarkan kabloları. Kapı ve hücre önlerine sütun konmaz.
     *
     * @param alongX koridor x boyunca mı uzanıyor
     */
    protected void corridor(WorldGenLevel level, BoundingBox box, FacilityPlan plan, int x0, int z0, int x1, int z1, boolean alongX) {
        int from = alongX ? x0 : z0, to = alongX ? x1 : z1, a = alongX ? z0 : x0, b = alongX ? z1 : x1, mid = (a + b) / 2;
        for (int i = from; i <= to; i++) {
            int phase = Math.floorMod(i - from - 3, 7), h = plan.height(alongX ? i : mid, alongX ? mid : i);
            if (phase == 0) {
                for (int side = 0; side < 2; side++) {
                    int e = side == 0 ? a : b, n = side == 0 ? a + 1 : b - 1, out = side == 0 ? a - 1 : b + 1;
                    int x = alongX ? i : e, z = alongX ? e : i;
                    if (plan.keepClear(x, z) || plan.height(alongX ? i : out, alongX ? out : i) > 0) continue;
                    for (int y = 1; y <= h; y++) {
                        put(level, box, (y == 1 || y == h ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS).defaultBlockState(), x, y, z);
                    }
                    Direction high = alongX ? side == 0 ? OUT : IN : side == 0 ? Direction.WEST : Direction.EAST;
                    put(level, box, upside(Blocks.DEEPSLATE_BRICK_STAIRS, high), alongX ? i : n, h, alongX ? n : i);
                }
                for (int k = a + 2; k <= b - 2; k++) put(level, box, slab(Blocks.DEEPSLATE_BRICK_SLAB, SlabType.TOP), alongX ? i : k, h, alongX ? k : i);
            } else if (phase == 3 || phase == 4) {
                put(level, box, Blocks.REDSTONE_LAMP.defaultBlockState(), alongX ? i : mid, h + 1, alongX ? mid : i);
            }
            if (phase != 0 && chance(i, 100, a) < 0.8F) {
                put(level, box, Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, alongX ? Direction.Axis.X : Direction.Axis.Z),
                        alongX ? i : a + 1, h, alongX ? a + 1 : i);
            }
        }
    }

    /** Odaya dağılmış kemik, moloz ve ağ. {@code amount} arttıkça kalabalıklaşır. */
    protected void debris(WorldGenLevel level, BoundingBox box, FacilityPlan plan, int x0, int z0, int x1, int z1, float amount) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (!inChunk(box, x, z) || plan.height(x, z) == 0 || !isEmpty(level, x, 1, z)) continue;
                float c = chance(x, 60, z);
                boolean edge = plan.height(x - 1, z) == 0 || plan.height(x + 1, z) == 0 || plan.height(x, z - 1) == 0 || plan.height(x, z + 1) == 0;
                if (c < amount) bones(level, box, 1, new int[][]{{x, z}});
                else if (edge && !plan.keepClear(x, z) && c > 0.96F) put(level, box, rubble(chance(x, 63, z)), x, 1, z);
                int top = plan.height(x, z);
                if (edge && chance(x, 61, z) < 0.04F && isEmpty(level, x, top, z)) cobweb(level, box, x, top, z);
            }
        }
    }

    private boolean isEmpty(WorldGenLevel level, int x, int y, int z) {
        return level.isEmptyBlock(getWorldPos(x, y, z));
    }

    /**
     * Yüzeye çıkan asansör şaftı ve çevresinde dönen merdiven: bir tam dönüşte {@link #TURN} blok iner, her dönüşte aynı
     * köşeye gelir. Çalışmayan asansörün boşluğu ortada, parmaklığın arkasındadır; kabini dibe düşmüştür.
     * Tabandaki odanın (y 0-7) duvarlarını plan yapar; üstünü burası örer.
     *
     * @param x,z 11x11'lik iç boşluğun köşesi. Üst ve alt sahanlık (x, z) köşesindedir.
     */
    protected void shaft(WorldGenLevel level, BoundingBox box, int x, int z) {
        int top = depth;
        for (int dx = -1; dx <= 11; dx++) {
            for (int dz = -1; dz <= 11; dz++) {
                boolean edge = dx < 0 || dz < 0 || dx > 10 || dz > 10;
                boolean core = dx >= 3 && dx <= 7 && dz >= 3 && dz <= 7, rim = core && (dx == 3 || dx == 7 || dz == 3 || dz == 7);
                boolean corner = rim && (dx == 3 || dx == 7) && (dz == 3 || dz == 7);
                for (int y = edge ? 8 : 1; y <= (rim ? top + 4 : top); y++) {
                    BlockState s = edge ? (y % 4 == 0 ? Blocks.DEEPSLATE_BRICKS : patch(x + dx, y, z + dz) < 0.2F ? Blocks.CRACKED_STONE_BRICKS : Blocks.GRAY_CONCRETE).defaultBlockState()
                            : corner ? Blocks.DEEPSLATE_BRICKS.defaultBlockState()
                            : rim ? (y % 4 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.IRON_BARS).defaultBlockState()
                            : dx == 5 && dz == 5 && y > 4 ? Blocks.CHAIN.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    put(level, box, s, x + dx, y, z + dz);
                }
            }
        }
        // Düşmüş kabin
        for (int dx = 4; dx <= 6; dx++) for (int dz = 4; dz <= 6; dz++) put(level, box, Blocks.SMOOTH_STONE.defaultBlockState(), x + dx, 1, z + dz);

        int[][] corners = {{0, 0}, {8, 0}, {8, 8}, {0, 8}};
        for (int turn = 0; turn < depth / TURN; turn++) {
            for (int run = 0; run < 4; run++) {
                int y0 = TURN * (turn + 1) - 4 * run;
                for (int i = 0; i < 5; i++) {
                    for (int w = 0; w < 3; w++) {
                        int dx = run == 0 ? w : run == 1 ? 3 + i : run == 2 ? 8 + w : 7 - i;
                        int dz = 10 - (run == 0 ? 7 - i : run == 1 ? w : run == 2 ? 3 + i : 8 + w);
                        Direction high = run == 0 ? OUT : run == 1 ? Direction.WEST : run == 2 ? IN : Direction.EAST;
                        if (i < 4) {
                            put(level, box, stairs(Blocks.STONE_BRICK_STAIRS, high), x + dx, y0 - i, z + dz);
                            if (y0 - i > 1) put(level, box, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), x + dx, y0 - i - 1, z + dz);
                        } else put(level, box, Blocks.POLISHED_ANDESITE.defaultBlockState(), x + dx, y0 - 4, z + dz);
                    }
                }
                // Sahanlık ve üstünde kırmızı acil durum ışığı
                int cx = corners[run][0], cz = 8 - corners[run][1], cy = y0 - 4;
                fill(level, box, Blocks.POLISHED_ANDESITE.defaultBlockState(), x + cx, cy, z + cz, x + cx + 2, cy, z + cz + 2);
                if (cy > 0 && chance(x + cx, cy, z + cz) < 0.5F) put(level, box, Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(RedstoneWallTorchBlock.FACING,
                        cx == 0 ? Direction.EAST : Direction.WEST), x + (cx == 0 ? 0 : 10), cy + 3, z + cz + 1);
            }
        }
        fill(level, box, Blocks.POLISHED_ANDESITE.defaultBlockState(), x, top, z, x + 2, top, z + 2);
        fill(level, box, Blocks.IRON_BARS.defaultBlockState(), x + 3, top + 1, z, x + 3, top + 1, z + 2); // korkuluk
    }

    /**
     * Hücreyle gözlem odası arasındaki duvar: demir kapı, gözlem camı, lamba ve ikisinin şalterleri (gözlem tarafında),
     * değiştirilebilir tabela. Kapı kapalıyken hücre kapalı bir odadır (SCP-009'un soğutuculu odası olur).
     *
     * @param wall   duvarın sabit koordinatı (alongX ise z, değilse x)
     * @param from   duvar boyunca hücrenin ilk bloğu
     * @param side   duvardan gözlem tarafına: +1 ya da -1
     * @param width  hücrenin duvar boyunca genişliği
     */
    protected void cellFront(WorldGenLevel level, BoundingBox box, int wall, int from, int side, int width, boolean alongX, Component name, boolean ajar) {
        Direction front = alongX ? side > 0 ? IN : OUT : side > 0 ? Direction.EAST : Direction.WEST;
        BlockState lever = Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL)
                .setValue(LeverBlock.FACING, front);
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, front.getOpposite())
                .setValue(DoorBlock.OPEN, ajar).setValue(DoorBlock.POWERED, ajar);
        for (int i = 0; i <= 2; i++) for (int y = 1; y <= 3; y++) along(level, box, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), wall, from + i, 0, y, alongX);
        along(level, box, door, wall, from + 1, 0, 1, alongX);
        along(level, box, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), wall, from + 1, 0, 2, alongX);
        along(level, box, lever.setValue(LeverBlock.POWERED, ajar), wall + side, from + 2, 0, 2, alongX); // kapının şalteri
        for (int i = 3; i <= width - 2; i++) for (int y = 2; y <= 3; y++) along(level, box, Blocks.GLASS.defaultBlockState(), wall, from + i, 0, y, alongX);
        along(level, box, Blocks.REDSTONE_LAMP.defaultBlockState(), wall, from + width - 1, 0, 3, alongX);
        along(level, box, lever, wall + side, from + width - 1, 0, 3, alongX); // lambanın şalteri
        BlockPos sign = alongX ? new BlockPos(from + 1, 3, wall + side) : new BlockPos(wall + side, 3, from + 1);
        signText(level, box, sign.getX(), sign.getY(), sign.getZ(), front, name, Component.translatable("sign.scpkorku.empty"));
        for (int i = 0; i < width; i++) along(level, box, stripe(from + i), wall + side, from + i, 0, 0, alongX);
    }

    /** Duvar boyunca konum: alongX ise (i, y, fixed), değilse (fixed, y, i). {@code unused} hizalamak için. */
    protected void along(WorldGenLevel level, BoundingBox box, BlockState state, int fixed, int i, int unused, int y, boolean alongX) {
        if (alongX) put(level, box, state, i, y, fixed);
        else put(level, box, state, fixed, y, i);
    }

    // ---------------------------------------------------------------- eşya
    protected void cobweb(WorldGenLevel level, BoundingBox box, int x, int y, int z) {
        put(level, box, Blocks.COBWEB.defaultBlockState(), x, y, z);
    }

    protected static BlockState top(Block slab) {
        return slab(slab, SlabType.TOP);
    }

    protected void put(WorldGenLevel level, BoundingBox box, Block block, int x, int y, int z) {
        put(level, box, block.defaultBlockState(), x, y, z);
    }

    /** Çalışma masası (x boyunca üç blok), üstünde ekran ve mum, {@code back} yönünde itilmiş sandalye. */
    protected void desk(WorldGenLevel level, BoundingBox box, int x, int z, int back) {
        for (int i = 0; i < 3; i++) put(level, box, top(Blocks.SPRUCE_SLAB), x + i, 1, z);
        float c = chance(x, 33, z);
        put(level, box, Blocks.DAYLIGHT_DETECTOR, x + 1, 2, z);
        if (c < 0.5F) put(level, box, Blocks.CANDLE, x + 2, 2, z);
        else if (c < 0.75F) put(level, box, Blocks.WHITE_CARPET, x + 2, 2, z);
        else put(level, box, Blocks.POTTED_DEAD_BUSH, x, 2, z);
        put(level, box, stairs(Blocks.SPRUCE_STAIRS, c < 0.2F ? Direction.EAST : back > 0 ? IN : OUT), x + 1, 1, z + back * (c > 0.8F ? 2 : 1));
    }

    /** Duvar boyunca dosya dolabı ya da raf; kimi gözü boş. */
    protected void shelf(WorldGenLevel level, BoundingBox box, int x0, int z0, int x1, int z1, int h) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = 1; y <= h; y++) {
                    if (y > 1 && chance(x, y + 80, z) > 0.75F) break;
                    put(level, box, Blocks.BOOKSHELF, x, y, z);
                }
            }
        }
    }

    /** Metal dolap ya da konsol: iki yüksek gri blok. */
    protected void machine(WorldGenLevel level, BoundingBox box, int x0, int z0, int x1, int z1, int h) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = 1; y <= h; y++) {
                    float c = chance(x, y + 70, z);
                    put(level, box, y == h ? Blocks.POLISHED_DEEPSLATE : c < 0.3F ? Blocks.REDSTONE_LAMP : c < 0.6F ? Blocks.DEEPSLATE_TILES : Blocks.GRAY_CONCRETE, x, y, z);
                }
            }
        }
    }

    /** Yatak; baş ucu duvarda. @param head başın baktığı yön */
    protected void bed(WorldGenLevel level, BoundingBox box, Block color, int x, int z, Direction head) {
        BlockState bed = color.defaultBlockState().setValue(BedBlock.FACING, head);
        int dx = head == Direction.EAST ? 1 : head == Direction.WEST ? -1 : 0, dz = head == IN ? 1 : head == OUT ? -1 : 0;
        put(level, box, bed.setValue(BedBlock.PART, BedPart.FOOT), x, 1, z);
        put(level, box, bed.setValue(BedBlock.PART, BedPart.HEAD), x + dx, 1, z + dz);
    }

    /** Vakıf amblemi: halka ve merkeze bakan üç ok. {@code u, v} merkezden uzaklık (v yukarı), {@code r} yarıçap. 0 dışı, 1 zemin, 2 mürekkep. */
    protected static int emblem(double u, double v, double r) {
        double d = Math.hypot(u, v);
        boolean tab = false;
        for (int i = 0; i < 3; i++) {
            double a = Math.toRadians(90 + 120 * i), along = u * Math.cos(a) + v * Math.sin(a), side = Math.abs(-u * Math.sin(a) + v * Math.cos(a));
            if (along > r * 0.12 && along < r && side < Math.max(r > 8 ? 0.95 : 0.72, along < r * 0.42 ? (along - r * 0.06) * 0.85 : 0)) return 2;
            tab |= along > r - 0.5 && along < r + 1.4 && side < r * 0.24;
        }
        return tab ? 2 : d > r + 0.4 ? 0 : d > r - (r > 8 ? 1.5 : 1.1) ? 2 : 1;
    }

    /** Dış beton: tabanı taş, aralarında derz olan büyük panolar, yağmurun bıraktığı koyu lekeler. @param s cephe boyunca konum */
    protected BlockState facade(int x, int y, int z, int s, int top) {
        float c = chance(x, y, z), damp = patch(x, y, z) * 0.7F + patch(x, 300, z) * 0.3F;
        if (y <= 2) return (damp < 0.4F ? Blocks.MOSSY_STONE_BRICKS : c < 0.15F ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
        if (y == top) return Blocks.SMOOTH_STONE.defaultBlockState();
        if (damp < 0.24F) return (c < 0.5F ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
        if (y % 6 == 2) return Blocks.POLISHED_ANDESITE.defaultBlockState();
        if (damp < 0.34F) return (c < 0.6F ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS).defaultBlockState();
        return (Math.floorMod(s, 8) == 0 ? Blocks.SMOOTH_STONE : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState();
    }

    /** @param at {x, z} çiftleri */
    protected void bones(WorldGenLevel level, BoundingBox box, int y, int[][] at) {
        for (int[] b : at) put(level, box, ModRegistry.BONE_REMAINS.get().defaultBlockState(), b[0], y, b[1]);
    }

    protected void loot(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction facing, String table) {
        BlockPos pos = getWorldPos(x, y, z);
        if (!box.isInside(pos)) return;
        put(level, box, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, facing), x, y, z);
        RandomizableContainerBlockEntity.setLootTable(level, RandomSource.create(seed ^ pos.asLong()), pos, new ResourceLocation(ScpKorku.MODID, table));
    }

    /** Duvar tabelası. Satırlar dil dosyasından gelir ({@code sign.scpkorku.*}); oyuncu tıklayıp değiştirebilir. */
    protected void sign(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction facing, String... lines) {
        Component[] text = new Component[lines.length];
        for (int i = 0; i < lines.length; i++) text[i] = Component.translatable("sign.scpkorku." + lines[i]);
        signText(level, box, x, y, z, facing, text);
    }

    protected void signText(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction facing, Component... lines) {
        BlockPos pos = getWorldPos(x, y, z);
        if (!box.isInside(pos)) return;
        put(level, box, Blocks.BIRCH_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing), x, y, z);
        if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) return;
        // setText dünya üretilirken çalışmaz (tabelanın henüz Level'ı yok); kayıttan yüklenir gibi yazılır
        ListTag messages = new ListTag();
        int first = lines.length < 3 ? 1 : 0;
        for (int i = 0; i < 4; i++) {
            Component line = i >= first && i - first < lines.length ? lines[i - first] : Component.empty();
            messages.add(StringTag.valueOf(Component.Serializer.toJson(line)));
        }
        CompoundTag front = new CompoundTag(), tag = sign.saveWithoutMetadata();
        front.put("messages", messages);
        front.putString("color", "black");
        front.putBoolean("has_glowing_text", false);
        tag.put("front_text", front);
        sign.load(tag);
    }

    // ---------------------------------------------------------------- malzeme
    /** Konuma bağlı, her chunk'ta aynı çıkan 0-1 arası sayı. */
    protected float chance(int x, int y, int z) {
        long h = Mth.getSeed(x, y, z) ^ seed;
        h = h * 0x5DEECE66DL + 0xBL;
        return ((h ^ h >>> 21) >>> 8 & 0xFFFF) / 65536.0F;
    }

    /** {@link #chance} gibi, ama yumuşak: komşu bloklar benzer değer alır. Yosun ve dökük sıva öbek öbek olsun diye. */
    protected float patch(int x, int y, int z) {
        int s = 4, x0 = Math.floorDiv(x, s), y0 = Math.floorDiv(y, s) + 500, z0 = Math.floorDiv(z, s);
        double fx = Math.floorMod(x, s) / (double) s, fy = Math.floorMod(y, s) / (double) s, fz = Math.floorMod(z, s) / (double) s;
        return (float) Mth.lerp3(fx, fy, fz,
                chance(x0, y0, z0), chance(x0 + 1, y0, z0), chance(x0, y0 + 1, z0), chance(x0 + 1, y0 + 1, z0),
                chance(x0, y0, z0 + 1), chance(x0 + 1, y0, z0 + 1), chance(x0, y0 + 1, z0 + 1), chance(x0 + 1, y0 + 1, z0 + 1));
    }

    protected BlockState brick(int x, int y, int z) {
        return (chance(x, y, z) < 0.75F ? Blocks.STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS).defaultBlockState();
    }

    /** Sarı siyah uyarı şeridi. */
    protected static BlockState stripe(int i) {
        return (i % 2 == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE).defaultBlockState();
    }

    protected static BlockState slab(Block block, SlabType type) {
        return block.defaultBlockState().setValue(SlabBlock.TYPE, type);
    }

    /** @param high basamağın yüksek tarafı (sandalyede arkalık) */
    protected static BlockState stairs(Block block, Direction high) {
        return block.defaultBlockState().setValue(StairBlock.FACING, high);
    }

    protected static BlockState upside(Block block, Direction high) {
        return stairs(block, high).setValue(StairBlock.HALF, Half.TOP);
    }

    protected static BlockState rubble(float c) {
        return (c < 0.3F ? Blocks.COBBLESTONE : c < 0.6F ? Blocks.COBBLESTONE_SLAB : c < 0.8F ? Blocks.STONE_BRICK_SLAB : Blocks.GRAVEL).defaultBlockState();
    }
}
