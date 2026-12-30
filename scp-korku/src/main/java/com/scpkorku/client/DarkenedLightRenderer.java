package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.scpkorku.scp575.DarkenedLightBlock;
import com.scpkorku.scp575.DarkenedLightBlockEntity;
import com.scpkorku.scp575.DarkenedLightItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

/**
 * Kararmış ışığı, asıl bloğun modeliyle ama ışıksız çizer: tam kararmışı simsiyah, sönüğü loş.
 * Çevrenin ışığı bilerek yok sayılır; gün ortasında da karanlık bir madde gibi durur.
 */
public class DarkenedLightRenderer implements BlockEntityRenderer<DarkenedLightBlockEntity> {
    private final BlockRenderDispatcher blocks;

    public DarkenedLightRenderer(BlockEntityRendererProvider.Context ctx) {
        this.blocks = ctx.getBlockRenderDispatcher();
    }

    /** Kalan ışığa göre çizim ışığı: 0 simsiyah, 7 loş. */
    static int light(int glow) {
        return LightTexture.pack(glow, 0);
    }

    @Override
    public void render(DarkenedLightBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        BlockState o = be.original();
        if (o == null || o.getRenderShape() != RenderShape.MODEL) return;
        blocks.renderSingleBlock(o, pose, buffers, light(be.getBlockState().getValue(DarkenedLightBlock.GLOW)),
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    /** Envanterde ve elde: asıl bloğun eşyası, aynı karanlıkla. */
    public static final class Item extends BlockEntityWithoutLevelRenderer {
        private static Item instance;

        private Item() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        public static Item get() {
            if (instance == null) instance = new Item();
            return instance;
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
            Block o = DarkenedLightItem.original(stack);
            if (o == null) return;
            ItemStack shown = new ItemStack(o);
            ItemRenderer items = Minecraft.getInstance().getItemRenderer();
            BakedModel model = items.getModel(shown, null, null, 0);
            boolean left = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            pose.pushPose();
            pose.translate(0.5F, 0.5F, 0.5F); // ItemRenderer bizim için -0.5 kaydırdı; asıl eşya kendi kaydırmasını yapacak
            items.render(shown, ctx, left, pose, buffers, light(DarkenedLightItem.glow(stack)), packedOverlay, model);
            pose.popPose();
        }
    }
}
