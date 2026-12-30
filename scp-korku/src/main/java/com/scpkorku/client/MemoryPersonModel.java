package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp3000.MemoryPersonEntity;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Anılardaki insanların modeli: Minecraft oranlarında, ama dirsekleri ve dizleri bükülür; saç, şapka, etek, duvak,
 * sakal ve ayakkabı ayrı parçalardır. Kaplama 128 x 64 birim; bölgeler {@code tools/scp3000_people.py} ile aynı.
 */
final class MemoryPersonModel {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(ScpKorku.MODID, "memory_person"), "main");

    private final ModelPart root, body, head, bun, tail, tailLeft, tailRight, back, beard, veil, hat, cap, skirt;
    /** 0 sağ, 1 sol. */
    private final ModelPart[] arm = new ModelPart[2], hand = new ModelPart[2], leg = new ModelPart[2], shin = new ModelPart[2], lap = new ModelPart[2];

    MemoryPersonModel(ModelPart root) {
        this.root = root;
        body = root.getChild("body");
        head = body.getChild("head");
        bun = head.getChild("bun");
        tail = head.getChild("tail");
        tailLeft = head.getChild("tail_left");
        tailRight = head.getChild("tail_right");
        back = head.getChild("back");
        beard = head.getChild("beard");
        veil = head.getChild("veil");
        hat = head.getChild("hat");
        cap = head.getChild("cap");
        skirt = root.getChild("skirt");
        for (int i = 0; i < 2; i++) {
            String side = i == 0 ? "right" : "left";
            arm[i] = body.getChild("arm_" + side);
            hand[i] = arm[i].getChild("hand");
            leg[i] = root.getChild("leg_" + side);
            lap[i] = leg[i].getChild("lap");
            shin[i] = leg[i].getChild("shin");
        }
    }

    static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        // Gövde kalçadan bükülür: eksen (0, 12, 0)
        PartDefinition body = parts.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-4.0F, -12.0F, -2.0F, 8, 12, 4)
                .texOffs(24, 16).addBox(-4.0F, -12.0F, -2.0F, 8, 12, 4, new CubeDeformation(0.3F)), PartPose.offset(0.0F, 12.0F, 0.0F));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8)
                .texOffs(32, 0).addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8, new CubeDeformation(0.42F)), PartPose.offset(0.0F, -12.0F, 0.0F));
        head.addOrReplaceChild("bun", CubeListBuilder.create().texOffs(16, 42).addBox(-2.0F, -7.5F, 4.0F, 4, 4, 3), PartPose.ZERO);
        head.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(16, 49).addBox(-1.5F, 0.0F, 0.0F, 3, 8, 2), PartPose.offsetAndRotation(0.0F, -6.5F, 4.2F, 0.22F, 0.0F, 0.0F));
        head.addOrReplaceChild("tail_left", CubeListBuilder.create().texOffs(16, 49).addBox(-1.5F, 0.0F, -1.0F, 3, 8, 2, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(4.6F, -4.5F, 1.5F, 0.0F, 1.57F, -0.2F));
        head.addOrReplaceChild("tail_right", CubeListBuilder.create().texOffs(16, 49).addBox(-1.5F, 0.0F, -1.0F, 3, 8, 2, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(-4.6F, -4.5F, 1.5F, 0.0F, 1.57F, 0.2F));
        head.addOrReplaceChild("back", CubeListBuilder.create().texOffs(96, 13).addBox(-4.0F, -1.0F, 2.4F, 8, 6, 2, new CubeDeformation(0.3F)), PartPose.ZERO);
        head.addOrReplaceChild("beard", CubeListBuilder.create().texOffs(96, 21).addBox(-4.0F, -2.6F, -4.9F, 8, 4, 1, new CubeDeformation(0.05F)), PartPose.ZERO);
        head.addOrReplaceChild("veil", CubeListBuilder.create().texOffs(96, 29).addBox(-4.5F, 0.0F, 0.0F, 9, 13, 1, new CubeDeformation(0.4F)), PartPose.offsetAndRotation(0.0F, -8.0F, 4.4F, 0.1F, 0.0F, 0.0F));
        head.addOrReplaceChild("hat", CubeListBuilder.create()
                .texOffs(64, 0).addBox(-6.0F, -7.4F, -6.0F, 12, 1, 12)
                .texOffs(64, 13).addBox(-4.0F, -11.2F, -4.0F, 8, 4, 8, new CubeDeformation(0.35F)), PartPose.rotation(-0.05F, 0.0F, 0.0F));
        head.addOrReplaceChild("cap", CubeListBuilder.create()
                .texOffs(64, 13).addBox(-4.0F, -10.0F, -4.0F, 8, 4, 8, new CubeDeformation(0.7F))
                .texOffs(64, 0).addBox(-4.0F, -6.4F, -7.0F, 8, 1, 3), PartPose.rotation(-0.06F, 0.0F, 0.0F));
        for (int i = 0; i < 2; i++) {
            String side = i == 0 ? "right" : "left";
            float s = i == 0 ? -1.0F : 1.0F;
            PartDefinition arm = body.addOrReplaceChild("arm_" + side, CubeListBuilder.create().mirror(i == 1)
                    .texOffs(48, 16).addBox(-2.0F, -2.0F, -2.0F, 4, 6, 4, new CubeDeformation(0.05F)), PartPose.offset(6.0F * s, -10.0F, 0.0F));
            arm.addOrReplaceChild("hand", CubeListBuilder.create().mirror(i == 1)
                    .texOffs(48, 26).addBox(-2.0F, -0.2F, -2.0F, 4, 6, 4, new CubeDeformation(-0.05F)), PartPose.offset(0.0F, 4.0F, 0.0F));
            PartDefinition leg = parts.addOrReplaceChild("leg_" + side, CubeListBuilder.create().mirror(i == 1)
                    .texOffs(0, 32).addBox(-2.0F, 0.0F, -2.0F, 4, 6, 4), PartPose.offset(1.95F * s, 12.0F, 0.0F));
            leg.addOrReplaceChild("lap", CubeListBuilder.create().mirror(i == 1)
                    .texOffs(0, 42).addBox(-2.0F, 0.0F, -2.0F, 4, 6, 4, new CubeDeformation(0.4F)), PartPose.offset(0.15F * s, 0.4F, 0.0F));
            leg.addOrReplaceChild("shin", CubeListBuilder.create().mirror(i == 1)
                    .texOffs(16, 32).addBox(-2.0F, -0.2F, -2.0F, 4, 6, 4, new CubeDeformation(-0.05F))
                    .texOffs(0, 52).addBox(-2.0F, 4.0F, -3.0F, 4, 2, 5, new CubeDeformation(0.12F)), PartPose.offset(0.0F, 6.0F, 0.0F));
        }
        parts.addOrReplaceChild("skirt", CubeListBuilder.create()
                .texOffs(32, 36).addBox(-4.0F, 0.0F, -2.0F, 8, 9, 4, new CubeDeformation(0.75F, 0.2F, 0.85F)), PartPose.offset(0.0F, 11.6F, 0.0F));
        return LayerDefinition.create(mesh, 128, 64);
    }

    private void arm(int i, float x, float out, float in, float elbow) {
        float s = i == 0 ? 1.0F : -1.0F;
        // in: kol içe (gövdenin önüne) döner; out: yana açılır; elbow: dirsek öne bükülür
        arm[i].setRotation(x, -in * s, out * s);
        hand[i].setRotation(-elbow, 0.0F, 0.0F);
    }

    private void legs(float x, float knee, float open) {
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1.0F : -1.0F;
            leg[i].setRotation(x, open * s, 0.0F);
            shin[i].setRotation(knee, 0.0F, 0.0F);
        }
    }

    /**
     * @param t     kişiye özel zaman (tick)
     * @param still 0 işiyle uğraşıyor, 1 donup kalmış sana bakıyor
     */
    void pose(MemoryPersonEntity.Look look, MemoryPersonEntity.Pose p, float t, float still, float headYaw, float headPitch) {
        float breathe = Mth.sin(t * 0.075F), slow = Mth.sin(t * 0.031F), go = 1.0F - still;
        root.setPos(0.0F, 0.0F, 0.0F);
        body.setRotation(0.012F * breathe, 0.0F, 0.0F);
        body.xScale = look.slim ? 0.92F : 1.0F;
        skirt.setRotation(0.0F, 0.0F, 0.0F);
        legs(0.0F, 0.02F, 0.03F);
        float nod = 0.0F, tilt = 0.05F * slow * go;
        arm(0, 0.04F * breathe, 0.07F, 0.0F, 0.16F);
        arm(1, -0.04F * breathe, 0.07F, 0.0F, 0.16F);
        boolean sit = p.seated;
        if (sit) {
            legs(-1.5F, 1.5F, 0.08F);
            // Eller kucakta
            arm(0, -0.55F, 0.05F, 0.25F, 0.55F + 0.03F * breathe);
            arm(1, -0.55F, 0.05F, 0.25F, 0.55F - 0.03F * breathe);
        }
        switch (p) {
            case STAND -> {
                // Ağırlığını bir bacağından ötekine verir.
                body.zRot = 0.025F * slow;
                leg[0].zRot = 0.02F * slow;
            }
            case LIE -> {
                arm(0, -0.62F, 0.0F, 0.42F, 1.15F);
                arm(1, -0.62F, 0.0F, 0.42F, 1.15F);
                nod = 0.0F;
                tilt = 0.0F;
            }
            case LEAN -> {
                // Beşiğin üstüne eğilmiş, bir eli uzanıp geri çekilir.
                float reach = 0.5F + 0.5F * Mth.sin(t * 0.05F);
                body.xRot = 0.55F + 0.03F * breathe;
                arm(0, Mth.lerp(still, -0.9F - 0.35F * reach, -0.6F), 0.1F, 0.15F, 0.35F - 0.2F * reach * go);
                arm(1, -0.7F, 0.1F, 0.2F, 0.75F);
                nod = 0.3F;
            }
            case MOURN -> {
                body.xRot = 0.1F + 0.012F * breathe;
                // Biri elini yüzüne götürüp ağlar, ötekiler ellerini önünde kavuşturur.
                boolean weeps = (look.ordinal() & 1) == 1;
                float shake = weeps ? 0.05F * Mth.sin(t * 0.9F) * Math.max(0.0F, slow) * go : 0.0F;
                body.xRot += shake;
                if (weeps) arm(0, Mth.lerp(still, -1.2F, -0.45F), 0.0F, 0.45F, Mth.lerp(still, 1.75F, 0.55F));
                else arm(0, -0.45F, 0.0F, 0.5F, 0.55F);
                arm(1, -0.42F, 0.0F, 0.5F, 0.6F);
                nod = 0.42F * go;
            }
            case WRITE -> {
                float w = t * 0.24F;
                arm(0, -1.95F + 0.07F * Mth.sin(w * 1.7F) * go, -0.12F + 0.12F * Mth.sin(w * 0.45F) * go, 0.1F, 0.35F + 0.12F * Mth.sin(w) * go);
                arm(1, 0.35F, 0.05F, -0.2F, 0.7F);
                nod = -0.12F * go;
            }
            case EAT -> {
                // Çatalı ağzına götürür, biraz bekler.
                float lift = Mth.clamp(Mth.sin(t * 0.085F) * 1.6F - 0.3F, 0.0F, 1.0F) * go;
                body.xRot = 0.08F + 0.05F * lift;
                arm(0, Mth.lerp(lift, -0.75F, -1.05F), 0.05F, 0.3F, Mth.lerp(lift, 0.75F, 1.85F));
                arm(1, -0.8F, 0.05F, 0.25F, 0.72F);
                nod = 0.22F * go;
            }
            case CLAP -> {
                float c = (0.5F + 0.5F * Mth.sin(t * 0.85F)) * go;
                float in = Mth.lerp(still, 0.62F - 0.34F * c, 0.25F);
                arm(0, Mth.lerp(still, -0.95F, -0.55F), 0.0F, in, Mth.lerp(still, 0.85F, 0.55F));
                arm(1, Mth.lerp(still, -0.95F, -0.55F), 0.0F, in, Mth.lerp(still, 0.85F, 0.55F));
            }
            case OPERATE -> {
                body.xRot = 0.36F + 0.02F * breathe;
                float w = Mth.sin(t * 0.13F) * go, q = Mth.sin(t * 0.21F + 1.0F) * go;
                arm(0, -1.0F + 0.08F * w, 0.02F, 0.25F, 0.72F + 0.1F * q);
                arm(1, -1.0F - 0.08F * q, 0.02F, 0.25F, 0.72F + 0.1F * w);
                nod = 0.32F * go;
            }
            case KNIT -> {
                float w = Mth.sin(t * 0.42F) * go, q = Mth.cos(t * 0.42F) * go;
                arm(0, -0.72F + 0.05F * w, 0.0F, 0.42F, 1.05F + 0.12F * q);
                arm(1, -0.72F + 0.05F * q, 0.0F, 0.42F, 1.05F + 0.12F * w);
                nod = 0.38F * go;
            }
            case DOZE -> {
                body.xRot = 0.1F + 0.03F * breathe;
                nod = (0.55F + 0.06F * breathe) * go;
                tilt = 0.2F * go;
            }
            case DANCE -> {
                // Eşine sarılmış, valsin ağırlığıyla sallanır.
                float w = Mth.sin(t * 0.14F) * go;
                body.zRot = 0.07F * w;
                legs(0.0F, 0.05F, 0.03F);
                leg[0].xRot = 0.22F * w;
                leg[1].xRot = -0.22F * w;
                skirt.zRot = 0.06F * w;
                arm(0, -1.15F, 0.55F, -0.1F, 0.5F);
                arm(1, -1.05F, 0.1F, 0.35F, 0.6F);
            }
            case OFFER -> {
                // Elini sana uzatmış.
                arm(0, -1.25F + 0.04F * breathe, 0.0F, 0.3F, 0.25F);
                arm(1, -0.6F, 0.0F, 0.45F, 0.95F);
                nod = 0.05F;
            }
            default -> {}
        }
        // Donup bakarken baş hafifçe yana yatar.
        head.setRotation(headPitch + nod - body.xRot * 0.8F, headYaw, tilt + 0.16F * still * ((look.ordinal() & 1) == 0 ? 1.0F : -1.0F));
        float hs = look.child ? 1.32F : 1.0F;
        head.xScale = head.yScale = head.zScale = hs;
        for (int i = 0; i < 2; i++) {
            arm[i].xScale = look.slim ? 0.8F : 1.0F;
            arm[i].x = (look.slim ? 5.5F : 6.0F) * (i == 0 ? -1.0F : 1.0F);
            lap[i].visible = look.skirt && sit;
        }
        skirt.visible = look.skirt && !sit;
        bun.visible = look.has('b');
        tail.visible = look.has('t');
        tailLeft.visible = tailRight.visible = look.has('p');
        back.visible = look.has('l');
        beard.visible = look.has('s');
        veil.visible = look.has('v');
        hat.visible = look.has('h');
        cap.visible = look.has('c');
        veil.xRot = 0.1F + Math.max(0.0F, body.xRot);
    }

    void render(PoseStack pose, VertexConsumer out, int light, float tone) {
        root.render(pose, out, light, OverlayTexture.NO_OVERLAY, tone, tone * 0.985F, tone * 0.955F, 1.0F);
    }
}
