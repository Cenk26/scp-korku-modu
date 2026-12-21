package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashSet;
import java.util.Set;

/**
 * Büyük kemik yığını (kullanıcı, 2026-12-21): eski SCP-575 dosya fotoğrafındaki gibi, yuvayı belli eder. 3x3 bloğa
 * yayılır; her blok yığının bir parçası ({@link #PART}: 0-8, {@code (dx+1)*3 + (dz+1)}). Biri kırılınca hepsi dağılır.
 * Modeli {@code tools/bone_pile.py} üretir. Kalsiyum sayılmaz: karanlığı durdurmaz.
 *
 * <p>Her yuva yapısında bir kez, yuva parçasının (ev, oda) en karanlık yerine oyuncu görmeden konur ({@link #nest}).
 * Sığmazsa birkaç kemik kalıntısı saçılır (kullanıcı: "yeterince doymasına zaman olmamış").</p>
 */
public class BonePileBlock extends Block {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);
    private static final VoxelShape[] SHAPES = new VoxelShape[9];

    static {
        // tools/bone_pile.py ile aynı biçim (gürültüsüz): 4x4 piksellik basamaklar
        for (int part = 0; part < 9; part++) {
            VoxelShape s = Shapes.empty();
            for (int cx = 0; cx < 4; cx++) {
                for (int cz = 0; cz < 4; cz++) {
                    double gx = (part / 3) * 16 + cx * 4 + 2, gz = (part % 3) * 16 + cz * 4 + 2;
                    double r = Math.hypot(gx - 24, gz - 24), h = r >= 25 ? 0 : 21 * (1 - Math.pow(r / 25, 1.7));
                    if (h > 0.4) s = Shapes.or(s, Block.box(cx * 4, 0, cz * 4, cx * 4 + 4, Math.max(1, Math.round(h)), cz * 4 + 4));
                }
            }
            SHAPES[part] = s.isEmpty() ? Block.box(0, 0, 0, 16, 1, 16) : s.optimize();
        }
    }

    public BonePileBlock() {
        super(Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(0.8F).sound(SoundType.BONE_BLOCK)
                .noOcclusion().pushReaction(PushReaction.DESTROY));
        registerDefaultState(stateDefinition.any().setValue(PART, 4));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(PART)];
    }

    /** Bu parçanın yığının ortasına göre yeri. */
    private static BlockPos center(BlockState state, BlockPos pos) {
        int part = state.getValue(PART);
        return pos.offset(1 - part / 3, 0, 1 - part % 3);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    /** Yığının bir parçası kırılınca ötekiler de dağılır (yalnız kırılan parça ganimet düşürür). */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            BlockPos c = center(state, pos);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = c.offset(dx, 0, dz);
                    if (!p.equals(pos) && level.getBlockState(p).is(this)) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    /** Sağ tıklayan eğilip bakar: geriye yalnız kemik kalmış (kemik kalıntısıyla aynı kanıt). */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && !p.isSpectator()) com.scpkorku.casefile.EvidenceBlock.inspect(p, "scp575", "bones");
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(10) == 0) {
            level.addParticle(ParticleTypes.WHITE_ASH, pos.getX() + random.nextDouble(), pos.getY() + 0.3 + random.nextDouble() * 0.6,
                    pos.getZ() + random.nextDouble(), 0.0, 0.005, 0.0);
        }
    }

    // ---------------------------------------------------------------- yerleştirme

    /** Ortası {@code c} olan 3x3 yığın sığar mı: dokuz tabanı sağlam, üstünde iki blok boşluk. */
    public static boolean fits(Level level, BlockPos c) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos p = c.offset(dx, 0, dz);
                BlockState here = level.getBlockState(p);
                if (!(here.canBeReplaced() || here.is(net.minecraft.tags.BlockTags.WOOL_CARPETS)) || !level.getBlockState(p.above()).isAir()
                        || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) return false;
            }
        }
        return true;
    }

    public static void place(Level level, BlockPos c) {
        BlockState pile = ModRegistry.BONE_PILE.get().defaultBlockState();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) level.setBlock(c.offset(dx, 0, dz), pile.setValue(PART, (dx + 1) * 3 + (dz + 1)), Block.UPDATE_ALL);
        }
    }

    /** Eşya: tıklanan yerin ortasına bütün yığını koyar; sığmazsa konmaz. */
    public static class Item extends net.minecraft.world.item.BlockItem {
        public Item(Block block, Properties props) {
            super(block, props);
        }

        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @org.jetbrains.annotations.Nullable Level level,
                                    java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
            tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.scpkorku.bone_pile").withStyle(net.minecraft.ChatFormatting.GRAY));
        }

        @Override
        protected boolean placeBlock(BlockPlaceContext ctx, BlockState state) {
            if (!fits(ctx.getLevel(), ctx.getClickedPos())) return false;
            BonePileBlock.place(ctx.getLevel(), ctx.getClickedPos());
            return true;
        }
    }

    // ---------------------------------------------------------------- yuva

    /**
     * Oyuncu bir yuva yapısındayken çağrılır: yapının yuva parçasına (bkz. {@link Scp575#nestPiece}) bir kez büyük yığın
     * konur. Yer: gökyüzünü doğrudan görmeyen, en az ışık alan, yığının sığdığı yer; oyuncu oraya bakıyorsa beklenir. Hiçbir yere
     * sığmazsa birkaç kemik kalıntısı saçılır. Yapı başına bir kez (kayıtta).
     */
    public static void nest(ServerLevel level, ServerPlayer player) {
        StructureStart start = level.structureManager().getStructureWithPieceAt(player.blockPosition(), Scp575.HAUNTS);
        if (start.isValid()) nest(level, start, player, player.getBlockY());
    }

    /** @param player gözünden saklanacak oyuncu (yoksa null); {@code nearY} çevresinde de aranır. @return ne oldu */
    public static String nest(ServerLevel level, StructureStart start, @org.jetbrains.annotations.Nullable ServerPlayer player, int nearY) {
        String key = CalciumTrap.hauntKey(level, start);
        Nests nests = Nests.get(level);
        if (nests.done.contains(key) || CalciumTrap.ContainedHaunts.get(level).contains(key)) return "zaten";
        BoundingBox b = Scp575.nestPiece(level, start);
        if (b == null) return "parça yok";
        if (!level.hasChunksAt(b.minX(), b.minZ(), b.maxX(), b.maxZ())) return "yüklü değil";
        // İglonun parça kutusunun y'si yanlış (bkz. IglooTrap): yalnız orada oyuncunun çevresinde de aranır.
        // Ötekilerde kutunun dışına çıkılmaz (köyün altındaki mağaraya yığın konmasın).
        boolean igloo = start.getStructure() == level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .get(net.minecraft.world.level.levelgen.structure.BuiltinStructures.IGLOO);
        int y0 = igloo ? Math.min(b.minY(), nearY - 16) : b.minY(), y1 = igloo ? Math.max(b.maxY(), nearY + 16) : b.maxY();
        int inside = 0, room = 0;
        BlockPos best = null;
        int bestLight = Integer.MAX_VALUE;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = b.minX() + 1; x <= b.maxX() - 1; x++) {
            for (int z = b.minZ() + 1; z <= b.maxZ() - 1; z++) {
                for (int y = y0; y <= y1; y++) {
                    m.set(x, y, z);
                    BlockState here = level.getBlockState(m);
                    if (!(here.isAir() || here.is(net.minecraft.tags.BlockTags.WOOL_CARPETS)) || level.canSeeSky(m)) continue; // içeride: pencereden sızan ışık olur
                    int light = Math.max(level.getBrightness(LightLayer.BLOCK, m), level.getBrightness(LightLayer.SKY, m));
                    inside++;
                    if (!fits(level, m)) continue;
                    room++;
                    if (light >= bestLight) continue;
                    best = m.immutable();
                    bestLight = light;
                }
            }
        }
        if (best != null) {
            if (seen(level, player, best)) return "görüyor"; // oyuncunun gözü önünde belirmesin: sonra yeniden denenir
            place(level, best);
        } else if (igloo) {
            return "iglo: bodrumda yeniden denenecek"; // oyuncu üst odadayken bodrum aranan aralıkta olmayabilir
        } else {
            // Yer yok: yuva yeni, yeterince doymamış (kullanıcı). Birkaç kemik kalıntısı.
            int placed = 0; // dene: en çok 6
            for (int i = 0; i < 200 && placed < 6; i++) {
                BlockPos p = new BlockPos(b.minX() + level.random.nextInt(b.getXSpan()), y0 + level.random.nextInt(y1 - y0 + 1),
                        b.minZ() + level.random.nextInt(b.getZSpan()));
                if (!level.canSeeSky(p) && !seen(level, player, p) && BoneRemainsBlock.place(level, p)) placed++;
            }
        }
        nests.done.add(key);
        nests.setDirty();
        return (best != null ? "yığın " + best.toShortString() + " ışık " + bestLight : "sığmadı, kalıntı saçıldı") + " (içeride " + inside + ", sığan " + room + ")";
    }

    /** Oyuncu bu noktayı görebilir mi (yakın ve arada blok yok). */
    private static boolean seen(ServerLevel level, @org.jetbrains.annotations.Nullable ServerPlayer player, BlockPos p) {
        if (player == null) return false;
        Vec3 eye = player.getEyePosition(), at = Vec3.atCenterOf(p);
        if (eye.distanceToSqr(at) > 24 * 24) return false;
        return level.clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    /** Yığını konmuş yuvalar. Boyut başına kayda geçer. */
    public static final class Nests extends SavedData {
        private static final String NAME = "scpkorku_scp575_nests";
        private final Set<String> done = new HashSet<>();

        public static Nests get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(Nests::load, Nests::new, NAME);
        }

        private static Nests load(CompoundTag tag) {
            Nests data = new Nests();
            ListTag list = tag.getList("nests", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) data.done.add(list.getString(i));
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (String s : done) list.add(StringTag.valueOf(s));
            tag.put("nests", list);
            return tag;
        }
    }
}
