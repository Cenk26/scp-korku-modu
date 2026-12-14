package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Dolu numune kabı: sağ tıklayınca SCP-009'u tıklanan yere bırakır ve boş kabı geri verir.
 * Kap tek başına yetmez (kullanıcının kararı): 3 dakika dayanır, sıcak yerde daha çabuk, ateş ve lav yanında birkaç
 * saniyede çatlar. Kırılınca taşıyanı enfekte eder, buhar bırakır; buz mağaraya geri döner. Soğutucu yanında süre durur.
 */
public class FilledSampleContainerItem extends Item {
    private static final String LEFT = "Left", SEEN = "Seen", CAVE = "Cave", VEIN = "Vein";
    /** Ateş ya da lav yanında en çok bu kadar dayanır. */
    private static final int HOT_TICKS = 5 * 20;
    private static final int STEP = 20;

    public FilledSampleContainerItem(Properties props) {
        super(props);
    }

    public static ItemStack fill(Level level, @Nullable RedIceCaves.Claim claim) {
        ItemStack stack = new ItemStack(ModRegistry.FILLED_SAMPLE_CONTAINER.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(LEFT, claim == null ? Scp009.JAR_TICKS : claim.ticksLeft());
        tag.putLong(SEEN, level.getGameTime());
        if (claim != null) {
            tag.putLong(CAVE, claim.cave());
            tag.putInt(VEIN, claim.vein());
        }
        return stack;
    }

    private static int left(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null || !tag.contains(LEFT) ? Scp009.JAR_TICKS : tag.getInt(LEFT);
    }

    // ------------------------------------------------------------------ süre

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!(level instanceof ServerLevel server) || holder.tickCount % STEP != 0) return;
        int left = warm(server, stack, holder.blockPosition(), holder.isOnFire());
        if (left <= 0) {
            shatter(server, stack, holder.blockPosition());
            stack.shrink(1);
            // Cam elinde dağıldı: maske de çizme de korumaz.
            if (holder instanceof LivingEntity living) Scp009.touch(living);
            if (holder instanceof Player p) {
                p.displayClientMessage(Component.translatable("message.scpkorku.jar_broke").withStyle(ChatFormatting.DARK_RED), true);
            }
            return;
        }
        if (!(holder instanceof Player p)) return;
        boolean urgent = left <= 30 * 20;
        if (selected || p.getOffhandItem() == stack || urgent) {
            ChatFormatting color = urgent ? ChatFormatting.RED : left <= 60 * 20 ? ChatFormatting.GOLD : ChatFormatting.GRAY;
            p.displayClientMessage(Component.translatable("message.scpkorku.jar_left", clock(left)).withStyle(color), true);
        }
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (entity.level() instanceof ServerLevel server && entity.tickCount % STEP == 0
                && warm(server, stack, entity.blockPosition(), entity.isOnFire()) <= 0) {
            shatter(server, stack, entity.blockPosition());
            entity.discard();
            return true;
        }
        return false;
    }

    @Override
    public void onDestroyed(ItemEntity entity, DamageSource source) {
        if (entity.level() instanceof ServerLevel server) shatter(server, entity.getItem(), entity.blockPosition());
    }

    /** Geçen süreyi düşer; sandıkta geçen süre de sayılır. Kalan süreyi döndürür. */
    private static int warm(ServerLevel level, ItemStack stack, BlockPos pos, boolean burning) {
        CompoundTag tag = stack.getOrCreateTag();
        long now = level.getGameTime();
        long passed = tag.contains(SEEN) ? Math.max(0L, now - tag.getLong(SEEN)) : 0L;
        int before = left(stack);
        long after = before;
        if (Scp009.isContained(level, pos)) {
            after -= Math.max(0L, passed - STEP);
        } else if (burning || RedIceBlock.isHot(level, pos)) {
            after = Math.min(after, HOT_TICKS) - passed;
        } else {
            after -= level.getBiome(pos).value().getBaseTemperature() >= 1.0F ? passed * 2L : passed;
        }
        int left = (int) Math.max(0L, after);
        tag.putInt(LEFT, left);
        tag.putLong(SEEN, now);
        if (tag.contains(CAVE)) RedIceCaves.get(level).keep(level, tag.getLong(CAVE), tag.getInt(VEIN));
        if (left > 0 && left < before && (left <= 10 * 20 || crossed(before, left, 60 * 20) || crossed(before, left, 30 * 20))) {
            level.playSound(null, pos, SoundEvents.GLASS_HIT, SoundSource.PLAYERS, 1.0F, 1.4F + level.random.nextFloat() * 0.3F);
        }
        return left;
    }

    private static boolean crossed(int before, int after, int mark) {
        return before > mark && after <= mark;
    }

    private static void shatter(ServerLevel level, ItemStack stack, BlockPos pos) {
        Scp009.releaseVapor(level, pos, 3.0F, 30 * 20);
        RedIceCase.glass(level.getServer());
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(CAVE)) RedIceCaves.get(level).lose(level, tag.getLong(CAVE), tag.getInt(VEIN));
    }

    // ------------------------------------------------------------------ yere bırakma

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos target = ctx.getClickedPos().relative(ctx.getClickedFace());
        if (!level.getBlockState(target).canBeReplaced()) return InteractionResult.FAIL;

        if (level instanceof ServerLevel server) {
            ItemStack stack = ctx.getItemInHand();
            CompoundTag tag = stack.hasTag() ? stack.getTag().copy() : new CompoundTag();
            int left = left(stack);
            level.setBlockAndUpdate(target, ModRegistry.RED_ICE.get().defaultBlockState());
            level.playSound(null, target, SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.0F, 0.6F);
            Player player = ctx.getPlayer();
            if (player != null) {
                ItemStack empty = new ItemStack(ModRegistry.SAMPLE_CONTAINER.get());
                player.setItemInHand(ctx.getHand(), ItemUtils.createFilledResult(stack, player, empty));
                player.displayClientMessage(Component.translatable("message.scpkorku.released").withStyle(ChatFormatting.RED), true);
            }
            if (tag.contains(CAVE)) RedIceCaves.get(server).place(server, tag.getLong(CAVE), tag.getInt(VEIN), left, target);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ------------------------------------------------------------------ görünüş

    private static String clock(int ticks) {
        int s = (ticks + 19) / 20;
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * left(stack) / Scp009.JAR_TICKS);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        int left = left(stack);
        return left <= 30 * 20 ? 0xD01818 : left <= 60 * 20 ? 0xE08A1E : 0x8FD3E8;
    }

    /** Kalan süre her saniye değişir; el her seferinde inip kalkmasın. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.scpkorku.filled_sample_container").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("message.scpkorku.jar_left", clock(left(stack))).withStyle(ChatFormatting.GRAY));
    }
}
