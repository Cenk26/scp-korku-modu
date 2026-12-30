package com.scpkorku.casefile;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Yerde ya da masada duran bir belge: olay raporu, bakım fişi... Sağ tıklayan okur, okuyunca vaka panosuna not düşer
 * (kullanıcının kararı: kanıtlar kendiliğinden bulunmaz, aranır). Hangi SCP'nin hangi kanıtı olduğu
 * {@link EvidenceBlockEntity}'de; metni {@code evidence.scpkorku.<scp>.<kanıt>}. Kırılmaz: kanıt kaybolmasın.
 */
public class EvidenceBlock extends BaseEntityBlock {
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 1, 15);

    public EvidenceBlock() {
        super(Properties.of().mapColor(MapColor.SNOW).noCollission().noOcclusion().strength(-1.0F, 3600000.0F)
                .noLootTable().sound(SoundType.WOOL).pushReaction(PushReaction.BLOCK));
    }

    /** Kanıtı okut: metni sohbete yazar, panoya işler. Kemik kalıntısı gibi başka bloklar da kullanır. */
    public static void inspect(ServerPlayer player, String scp, String clue) {
        player.sendSystemMessage(Component.translatable("evidence.scpkorku." + scp + "." + clue)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 0.9F);
        CaseFiles.clue(player.server, scp, clue);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!level.isClientSide && player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof EvidenceBlockEntity e && e.scp() != null) {
            inspect(p, e.scp(), e.clue());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EvidenceBlockEntity(pos, state);
    }
}
