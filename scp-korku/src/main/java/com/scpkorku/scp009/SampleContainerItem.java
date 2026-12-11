package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Boş numune kabı: Kırmızı Buz bloğuna sağ tıklayınca onu buhar çıkarmadan güvenle içine alır. */
public class SampleContainerItem extends Item {

    public SampleContainerItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(ModRegistry.RED_ICE.get()) && !state.is(ModRegistry.RED_ICE_ICICLE.get())) return InteractionResult.PASS;

        if (!level.isClientSide) {
            level.removeBlock(pos, false);
            level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 0.6F);
            Player player = ctx.getPlayer();
            if (player != null) {
                ItemStack filled = new ItemStack(ModRegistry.FILLED_SAMPLE_CONTAINER.get());
                player.setItemInHand(ctx.getHand(), ItemUtils.createFilledResult(ctx.getItemInHand(), player, filled));
                player.displayClientMessage(Component.translatable("message.scpkorku.contained").withStyle(ChatFormatting.GREEN), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.scpkorku.sample_container").withStyle(ChatFormatting.GRAY));
    }
}
