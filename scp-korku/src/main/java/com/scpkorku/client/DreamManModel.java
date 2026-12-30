package com.scpkorku.client;

import com.scpkorku.ScpKorku;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

/** Rüya Adam: takım elbiseli, fötr şapkalı; dirsekleri ve dizleri bükülür. Dokusu tools/scp990_assets.py (128x64). */
final class DreamManModel {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(ScpKorku.MODID, "scp990"), "main");

    final ModelPart root, body, coat, head, jaw, cigarette;
    final ModelPart[] arm = new ModelPart[2], forearm = new ModelPart[2], leg = new ModelPart[2], shin = new ModelPart[2], shoe = new ModelPart[2];

    DreamManModel(ModelPart root) {
        this.root = root;
        body = root.getChild("body");
        coat = body.getChild("coat");
        head = body.getChild("head");
        jaw = head.getChild("mouth");
        for (int i = 0; i < 2; i++) {
            arm[i] = body.getChild("arm" + i);
            forearm[i] = arm[i].getChild("forearm");
            leg[i] = root.getChild("leg" + i);
            shin[i] = leg[i].getChild("shin");
            shoe[i] = shin[i].getChild("shoe");
        }
        cigarette = forearm[0].getChild("cigarette");
    }

    static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // Gövde belden döner
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(64, 0).addBox(-4, -12, -2, 8, 12, 4), PartPose.offset(0, 12, 0));
        body.addOrReplaceChild("coat", CubeListBuilder.create().texOffs(64, 16).addBox(-4, 0, -2, 8, 6, 4, new CubeDeformation(0.28F)), PartPose.offset(0, -0.6F, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8), PartPose.offset(0, -12, 0));
        head.addOrReplaceChild("hat", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-6.5F, -7.0F, -6.5F, 13, 1, 13)
                .texOffs(0, 30).addBox(-4.5F, -12.0F, -4.5F, 9, 5, 9), PartPose.rotation(0.045F, 0, 0));
        head.addOrReplaceChild("mouth", CubeListBuilder.create().texOffs(36, 38).addBox(-2, 0, -0.04F, 4, 1, 1), PartPose.offset(0, -2.0F, -4.0F));
        for (int i = 0; i < 2; i++) {
            int side = i == 0 ? -1 : 1;
            PartDefinition arm = body.addOrReplaceChild("arm" + i, CubeListBuilder.create().texOffs(96, 0).mirror(i == 1).addBox(-2, -2, -2, 4, 6, 4), PartPose.offset(side * 6, -10, 0));
            PartDefinition fore = arm.addOrReplaceChild("forearm", CubeListBuilder.create().texOffs(112, 0).mirror(i == 1).addBox(-2, 0, -2, 4, 6, 4, new CubeDeformation(-0.02F)), PartPose.offset(0, 3.6F, 0));
            if (i == 0) fore.addOrReplaceChild("cigarette", CubeListBuilder.create().texOffs(36, 32).addBox(-0.5F, 0, -2.5F, 1, 1, 3, new CubeDeformation(-0.2F)), PartPose.offset(0.6F, 5.0F, -2.0F));
            PartDefinition leg = root.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(96, 12).mirror(i == 1).addBox(-2, 0, -2, 4, 6, 4), PartPose.offset(side * 1.95F, 12, 0));
            PartDefinition shin = leg.addOrReplaceChild("shin", CubeListBuilder.create().texOffs(112, 12).mirror(i == 1).addBox(-2, 0, -2, 4, 6, 4, new CubeDeformation(-0.03F)), PartPose.offset(0, 5.8F, 0));
            shin.addOrReplaceChild("shoe", CubeListBuilder.create().texOffs(96, 24).mirror(i == 1).addBox(-2, 0, -4, 4, 2, 6, new CubeDeformation(0.06F)), PartPose.offset(0, 4, 0));
        }
        return LayerDefinition.create(mesh, 128, 64);
    }
}
