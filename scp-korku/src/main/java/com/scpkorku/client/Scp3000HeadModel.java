package com.scpkorku.client;

import com.scpkorku.ScpKorku;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * SCP-3000'in başı: Minecraft yaratıkları gibi kutulardan, çok yaşlı bir murana kafası (kullanıcının seçtiği "kadim" tasarım). Alt çene, iki yandaki
 * solungaç kapakları ve boğazdaki ikinci çene (gerçek muranalarda olur) ayrı parçalardır; dişler tek tek kutulardır.
 * Model {@link Scp3000HeadRenderer#SCALE} kat büyütülerek çizilir. Kaplamadaki bölgeler
 * {@code tools/scp3000_skin.py} ile aynıdır (128 x 128).
 *
 * <p>Model uzayı vanilla varlıklar gibidir: y aşağı, ön -z.
 */
final class Scp3000HeadModel {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(ScpKorku.MODID, "scp3000_head"), "main");

    private final ModelPart root, jaw, inner, gillLeft, gillRight;

    Scp3000HeadModel(ModelPart root) {
        this.root = root;
        this.jaw = root.getChild("jaw");
        this.inner = root.getChild("inner");
        this.gillLeft = root.getChild("gill_left");
        this.gillRight = root.getChild("gill_right");
    }

    private static CubeListBuilder cubes() {
        return CubeListBuilder.create();
    }

    /** Alt çene, solungaçlar ve iç çene. */
    private static LayerDefinition finish(CubeListBuilder skull, CubeListBuilder jaw) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        parts.addOrReplaceChild("skull", skull, PartPose.ZERO);
        parts.addOrReplaceChild("jaw", jaw, PartPose.offset(0.0F, 1.0F, 6.0F));
        parts.addOrReplaceChild("gill_left", cubes().texOffs(100, 8).addBox(0.0F, 0.0F, 0.0F, 1, 4, 4), PartPose.offset(8.0F, -2.0F, 6.0F));
        parts.addOrReplaceChild("gill_right", cubes().texOffs(100, 8).addBox(-1.0F, 0.0F, 0.0F, 1, 4, 4), PartPose.offset(-8.0F, -2.0F, 6.0F));
        parts.addOrReplaceChild("inner", cubes()
                .texOffs(70, 18).addBox(-3.0F, -2.0F, -8.0F, 6, 4, 8)
                .texOffs(116, 0).addBox(-2.5F, 2.0F, -8.0F, 1, 2, 1)
                .texOffs(116, 0).addBox(1.5F, 2.0F, -8.0F, 1, 2, 1)
                .texOffs(116, 0).addBox(-0.5F, 2.0F, -6.0F, 1, 2, 1), PartPose.offset(0.0F, -1.0F, 10.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    /** Kalın, çökük kafa; üstünde midye öbekleri ve yosun, kırık dişler, sol gözü kapanmış, tepesinde kırık zıpkın. */
    static LayerDefinition createLayer() {
        CubeListBuilder skull = cubes()
                .texOffs(0, 0).addBox(-8.0F, -6.0F, -6.0F, 16, 7, 18)
                .texOffs(0, 26).addBox(-6.5F, -5.0F, -13.0F, 13, 6, 7)
                .texOffs(70, 0).addBox(-1.0F, -8.0F, 2.0F, 2, 2, 10)
                .texOffs(108, 0).addBox(-7.4F, -4.5F, -10.0F, 2, 2, 2)
                .texOffs(70, 32).addBox(-8.0F, -6.0F, -11.5F, 3, 2, 5)
                .texOffs(70, 32).addBox(5.0F, -5.5F, -11.5F, 3, 2, 5)
                // Kör göz: üstünden geçen yara
                .texOffs(0, 70).addBox(6.6F, -5.0F, -10.0F, 0.2F, 5, 2);
        // Midye öbekleri
        float[][] shells = {{-7, -8, -2, 4}, {-4, -7.5F, 1, 3}, {3, -8, 6, 4}, {5.5F, -7.5F, -4, 3}, {-3, -6.5F, -11, 3}, {1.5F, -6.3F, -9, 2}, {-9.5F, -3, 2, 3}, {-9.3F, -5, 6, 3}, {7.5F, -2.5F, -1, 3}, {7.6F, -5, 3, 2}, {-6, -7.6F, 7, 3}};
        for (float[] b : shells) skull.texOffs(20, 70).addBox(b[0], b[1], b[2], b[3], b[3] > 3 ? 3 : 2, b[3]);
        // Yosun: ince levhalar
        float[][] weeds = {{-8.2F, -1, -3, 9}, {8.1F, -1, 1, 11}, {-8.2F, 0, 5, 7}, {-6.6F, 0, -11, 6}, {6.6F, 0.5F, -8, 5}};
        for (float[] b : weeds) skull.texOffs(44, 68).addBox(b[0], b[1], b[2], 0.1F, b[3], 4);
        // Zıpkın: sapı kırık, ucunda zincir
        skull.texOffs(70, 44).addBox(2.0F, -17.0F, -1.0F, 1, 12, 1).texOffs(76, 44).addBox(1.5F, -13.0F, -1.5F, 2, 1, 2)
                .texOffs(86, 44).addBox(2.45F, -16.0F, 0.0F, 0.1F, 3, 8);
        int[] upper = {5, 2, 0, 4, 1, 3};
        for (int i = 0; i < upper.length; i++) {
            float z = -12.7F + i * 2.1F;
            if (upper[i] > 0) skull.texOffs(100, 0).addBox(-6.0F, 1.0F, z, 2, upper[i], 1);
            int k = upper[(i + 2) % 6];
            if (k > 0) skull.texOffs(100, 0).addBox(4.0F, 1.0F, z + 0.7F, 2, k, 1);
        }
        CubeListBuilder jaw = cubes().texOffs(0, 41).addBox(-7.5F, 0.0F, -19.0F, 15, 5, 19)
                .texOffs(20, 70).addBox(-8.5F, 1.0F, -9.0F, 3, 2, 3).texOffs(20, 70).addBox(5.8F, 2.0F, -14.0F, 3, 2, 3);
        for (float[] b : new float[][]{{-6, 5, -15, 9}, {-2, 5, -17, 13}, {3, 5, -14, 8}, {6, 5, -8, 11}, {-5, 5, -6, 10}})
            jaw.texOffs(44, 68).addBox(b[0], b[1], b[2], 0.1F, b[3], 4);
        int[] lower = {4, 1, 3, 0, 2, 3};
        for (int i = 0; i < lower.length; i++) {
            float z = -18.6F + i * 2.3F;
            if (lower[i] > 0) jaw.texOffs(100, 0).addBox(-6.8F, -lower[i], z, 2, lower[i], 1);
            int k = lower[(i + 2) % 6];
            if (k > 0) jaw.texOffs(100, 0).addBox(4.8F, -k, z + 0.6F, 2, k, 1);
        }
        return finish(skull, jaw);
    }

    /**
     * @param mouth 0 kapalı, 1 sonuna kadar açık
     * @param gills 0 kapalı, 1 açılmış
     * @param reach iç çenenin ağızdan dışarı uzanması, 0-1
     */
    void pose(float mouth, float gills, float reach) {
        jaw.xRot = mouth * 1.0F;
        gillLeft.yRot = gills * 0.9F;
        gillRight.yRot = -gills * 0.9F;
        inner.z = 10.0F - reach * 27.0F;
        inner.y = -1.0F + reach * 1.5F;
        inner.xRot = reach * 0.15F;
    }

    void render(PoseStack pose, VertexConsumer out, int light) {
        root.render(pose, out, light, OverlayTexture.NO_OVERLAY);
    }

    void render(PoseStack pose, VertexConsumer out, int light, float red, float green, float blue, float alpha) {
        root.render(pose, out, light, OverlayTexture.NO_OVERLAY, red, green, blue, alpha);
    }
}
