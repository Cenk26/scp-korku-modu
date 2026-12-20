package com.scpkorku.scp575;

import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Kararmış ışığın eşyası: hangi blok olduğunu ve kalan ışığı saklar. Konunca asıl blok gibi yerleşir
 * (fener asılır, liken yüze yapışır) ama kararmış kalır; ancak gün ışığı onu düzeltir.
 */
public class DarkenedLightItem extends BlockItem {
    private static final String TAG = "Darkened";

    public DarkenedLightItem(Block block, Properties properties) {
        super(block, properties);
    }

    public static ItemStack of(Block original, int glow) {
        ItemStack stack = new ItemStack(com.scpkorku.ModRegistry.DARKENED_LIGHT_ITEM.get());
        CompoundTag tag = stack.getOrCreateTagElement(TAG);
        tag.putString("Block", BuiltInRegistries.BLOCK.getKey(original).toString());
        tag.putInt("Glow", glow);
        return stack;
    }

    @Nullable
    public static Block original(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(TAG);
        if (tag == null) return null;
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("Block"));
        Block block = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(id);
        return block == Blocks.AIR ? null : block;
    }

    public static int glow(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(TAG);
        return tag == null ? 0 : Math.max(0, Math.min(7, tag.getInt("Glow")));
    }

    @Nullable
    private static BlockState originalPlacement(BlockPlaceContext ctx) {
        Block o = original(ctx.getItemInHand());
        BlockState s = o == null ? null : o.getStateForPlacement(ctx);
        return s != null && s.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? s : null;
    }

    @Nullable
    @Override
    protected BlockState getPlacementState(BlockPlaceContext ctx) {
        BlockState o = originalPlacement(ctx);
        if (o == null) return null;
        boolean wet = o.hasProperty(DarkenedLightBlock.WATERLOGGED) && o.getValue(DarkenedLightBlock.WATERLOGGED);
        return getBlock().defaultBlockState()
                .setValue(DarkenedLightBlock.GLOW, glow(ctx.getItemInHand()))
                .setValue(DarkenedLightBlock.WATERLOGGED, wet);
    }

    @Override
    public InteractionResult place(BlockPlaceContext ctx) {
        BlockState o = originalPlacement(ctx); // eşya azalmadan önce
        InteractionResult result = super.place(ctx);
        if (o != null && result.consumesAction()
                && ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof DarkenedLightBlockEntity be) {
            be.setOriginal(o);
        }
        return result;
    }

    @Override
    public Component getName(ItemStack stack) {
        Block o = original(stack);
        if (o == null) return super.getName(stack);
        return Component.translatable(glow(stack) > 0 ? "block.scpkorku.darkened_light.dim" : "block.scpkorku.darkened_light.dark",
                o.getName());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.scpkorku.darkened_light").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.scpkorku.client.DarkenedLightRenderer.Item.get();
            }
        });
    }
}
