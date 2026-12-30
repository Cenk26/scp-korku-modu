package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * SCP-575'in kararttığı pahalı ya da nadir ışık (fener, ışıltı taşı, deniz feneri, kurbağa ışığı...).
 * Blok kırılmaz, yerinde kararır: asıl blok {@link DarkenedLightBlockEntity}'de saklanır ve karanlık çizilir
 * (kullanıcının kararı). Kısmi karartmada ışığın yarısı kalır ({@link #GLOW} 1-7), tam karartmada hiç kalmaz.
 * Kırılınca kararmış haliyle düşer; gündüz gökyüzünü görünce kendine gelir.
 */
public class DarkenedLightBlock extends BaseEntityBlock implements SimpleWaterloggedBlock {
    /** Kalan ışık: 0 tamamen kararmış, 1-7 sönük (asıl ışığın yarısı). */
    public static final IntegerProperty GLOW = IntegerProperty.create("glow", 0, 7);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public DarkenedLightBlock() {
        super(Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.3F).sound(SoundType.GLASS)
                .noOcclusion().randomTicks().noLootTable().pushReaction(PushReaction.DESTROY)
                .lightLevel(s -> s.getValue(GLOW))
                .isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false));
        registerDefaultState(stateDefinition.any().setValue(GLOW, 0).setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GLOW, WATERLOGGED);
    }

    /**
     * Işığı karartır. {@code full} değilse ışığın yarısı kalır. Zaten sönük bir blok yeniden yakalanınca tamamen kararır.
     */
    public static void darken(ServerLevel level, BlockPos pos, boolean full) {
        BlockState current = level.getBlockState(pos);
        if (current.getBlock() instanceof DarkenedLightBlock) {
            level.setBlock(pos, current.setValue(GLOW, 0), Block.UPDATE_ALL);
            return;
        }
        int glow = full ? 0 : Math.max(1, Math.min(7, current.getLightEmission(level, pos) / 2));
        boolean wet = current.hasProperty(WATERLOGGED) && current.getValue(WATERLOGGED);
        BlockState dark = ModRegistry.DARKENED_LIGHT.get().defaultBlockState().setValue(GLOW, glow).setValue(WATERLOGGED, wet);
        level.setBlock(pos, dark, Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof DarkenedLightBlockEntity be) be.setOriginal(current);
    }

    @Nullable
    public static BlockState original(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof DarkenedLightBlockEntity be ? be.original() : null;
    }

    /** Gün ışığı: gündüz ve gökyüzü görünüyor (av da burada biter). */
    private static boolean inDaylight(ServerLevel level, BlockPos pos) {
        return level.isDay() && (level.canSeeSky(pos) || level.canSeeSky(pos.above()));
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!inDaylight(level, pos)) return;
        BlockState o = original(level, pos);
        if (o == null) return;
        if (o.hasProperty(WATERLOGGED)) o = o.setValue(WATERLOGGED, state.getValue(WATERLOGGED));
        level.setBlock(pos, o, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7F, 0.8F + random.nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.WAX_OFF, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.0);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(GLOW) == 0 && random.nextInt(5) == 0) {
            level.addParticle(ParticleTypes.SMOKE, pos.getX() + random.nextDouble(), pos.getY() + 0.3 + random.nextDouble() * 0.6,
                    pos.getZ() + random.nextDouble(), 0.0, 0.01, 0.0);
        }
    }

    // ---------------------------------------------------------------- asıl bloğun biçimi ve davranışı

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        BlockState o = original(level, pos);
        return o != null ? o.getShape(level, pos, ctx) : Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        BlockState o = original(level, pos);
        return o != null ? o.getCollisionShape(level, pos, ctx) : Shapes.block();
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BlockState o = original(level, pos);
        return o != null ? o.getDestroyProgress(player, level, pos) : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        BlockState o = original(level, pos);
        return o != null ? o.getSoundType(level, pos, entity) : super.getSoundType(state, level, pos, entity);
    }

    /** Fener asılı olduğu blok, liken yapıştığı yüz giderse düşer; asıl blok gibi. */
    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        BlockState o = original(level, pos);
        if (o != null && !o.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return state;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    /** Kararmış haliyle düşer (kır-koy ile düzelmesin); hangi aletle kırıldığı önemli değil. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof DarkenedLightBlockEntity d && d.original() != null) return List.of(d.toItem());
        return List.of();
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof DarkenedLightBlockEntity d && d.original() != null
                ? d.toItem() : ItemStack.EMPTY;
    }

    // ---------------------------------------------------------------- çizim

    /** Model chunk'a çizilmez; asıl blok {@code client.DarkenedLightRenderer} ile karanlık çizilir. */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DarkenedLightBlockEntity(pos, state);
    }
}
