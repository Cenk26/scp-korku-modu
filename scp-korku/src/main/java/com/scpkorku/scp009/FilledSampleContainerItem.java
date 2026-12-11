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
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Dolu numune kabı: sağ tıklayınca SCP-009'u tıklanan yere bırakır ve boş kabı geri verir. */
public class FilledSampleContainerItem extends Item {

    public FilledSampleContainerItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos target = ctx.getClickedPos().relative(ctx.getClickedFace());
        if (!level.getBlockState(target).canBeReplaced()) return InteractionResult.FAIL;

        if (!level.isClientSide) {
            level.setBlockAndUpdate(target, ModRegistry.RED_ICE.get().defaultBlockState());
            level.playSound(null, target, SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.0F, 0.6F);
            Player player = ctx.getPlayer();
            if (player != null) {
                ItemStack empty = new ItemStack(ModRegistry.SAMPLE_CONTAINER.get());
                player.setItemInHand(ctx.getHand(), ItemUtils.createFilledResult(ctx.getItemInHand(), player, empty));
                player.displayClientMessage(Component.translatable("message.scpkorku.released").withStyle(ChatFormatting.RED), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.scpkorku.filled_sample_container").withStyle(ChatFormatting.RED));
    }
}
