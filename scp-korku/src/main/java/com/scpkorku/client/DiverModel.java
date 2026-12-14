package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp1861.DiverEntity;
import com.scpkorku.scp1861.Melting;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * Eski usul derin deniz dalgıcı: yuvarlak bakır başlık, göğüs zırhı, kanvas giysi, kurşun ağırlıklar, ağır çizmeler.
 * Hava hortumu kopuktur. Kaplama {@code tools/generate_assets.py} içindeki {@code diver()} ile aynı yerleşimi kullanır.
 */
public class DiverModel extends EntityModel<DiverEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(ScpKorku.MODID, "diver"), "main");

    private final ModelPart root, head, body, rightArm, leftArm, rightLeg, leftLeg;

    public DiverModel(ModelPart root) {
        this.root = root;
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation baggy = new CubeDeformation(0.35F), slight = new CubeDeformation(0.15F);

        root.addOrReplaceChild("head", CubeListBuilder.create()
                // Üç iç içe kutu başlığı yuvarlak gösterir.
                .texOffs(0, 0).addBox(-4.5F, -8.0F, -3.5F, 9, 7, 7)
                .texOffs(32, 0).addBox(-3.5F, -9.0F, -3.5F, 7, 9, 7)
                .texOffs(60, 0).addBox(-3.5F, -8.0F, -4.5F, 7, 7, 9)
                .texOffs(92, 0).addBox(-2.5F, -7.0F, -5.4F, 5, 5, 1)
                .texOffs(104, 0).addBox(-5.4F, -6.5F, -2.0F, 1, 4, 4)
                .texOffs(104, 0).mirror().addBox(4.4F, -6.5F, -2.0F, 1, 4, 4).mirror(false)
                .texOffs(92, 8).addBox(-1.0F, -6.5F, 4.4F, 2, 2, 2)
                .texOffs(100, 8).addBox(-1.0F, -6.0F, 5.6F, 2, 6, 2), PartPose.ZERO);

        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-4.5F, -1.2F, -4.5F, 9, 2, 9)
                .texOffs(36, 16).addBox(-5.0F, 0.0F, -3.5F, 10, 5, 7)
                .texOffs(0, 30).addBox(-4.0F, 4.0F, -2.5F, 8, 9, 5, slight)
                .texOffs(70, 16).addBox(-2.5F, 4.5F, -4.2F, 5, 4, 1)
                .texOffs(70, 16).addBox(-2.5F, 4.5F, 3.2F, 5, 4, 1)
                .texOffs(36, 30).addBox(-4.5F, 10.5F, -3.0F, 9, 2, 6, slight), PartPose.ZERO);

        root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(0, 46).addBox(-3.0F, -2.0F, -2.0F, 4, 9, 4, baggy)
                .texOffs(32, 46).addBox(-3.5F, 6.0F, -2.5F, 5, 1, 5, slight)
                .texOffs(16, 46).addBox(-3.0F, 7.0F, -2.0F, 4, 4, 4, slight), PartPose.offset(-5.6F, 2.6F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror()
                .texOffs(0, 46).addBox(-1.0F, -2.0F, -2.0F, 4, 9, 4, baggy)
                .texOffs(32, 46).addBox(-1.5F, 6.0F, -2.5F, 5, 1, 5, slight)
                .texOffs(16, 46).addBox(-1.0F, 7.0F, -2.0F, 4, 4, 4, slight), PartPose.offset(5.6F, 2.6F, 0.0F));

        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(0, 60).addBox(-2.0F, 0.0F, -2.0F, 4, 9, 4, baggy)
                .texOffs(16, 60).addBox(-2.5F, 9.0F, -3.5F, 5, 3, 6), PartPose.offset(-2.3F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror()
                .texOffs(0, 60).addBox(-2.0F, 0.0F, -2.0F, 4, 9, 4, baggy)
                .texOffs(16, 60).addBox(-2.5F, 9.0F, -3.5F, 5, 3, 6), PartPose.offset(2.3F, 12.0F, 0.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(DiverEntity diver, float swing, float amount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float partial = age - diver.tickCount;
        float reach = Mth.lerp(partial, diver.reachAnimO, diver.reachAnim);
        float inert = Mth.lerp(partial, diver.inertAnimO, diver.inertAnim);
        float walk = Math.min(amount, 1.0F) * (1.0F - inert);
        float step = Mth.cos(swing * 0.6662F);
        DiverEntity.Mood mood = diver.getMood();

        head.yRot = headYaw * Mth.DEG_TO_RAD;
        head.xRot = headPitch * Mth.DEG_TO_RAD + Mth.sin(age * 0.05F) * 0.03F;
        // Konuşurken başlık hafifçe sarsılır.
        if (diver.speakTicks > 0) head.xRot += Mth.sin(age * 0.9F) * 0.05F + Mth.sin(age * 0.37F) * 0.06F;

        float swim = DiverRenderer.swim(diver, partial);
        if (mood.crawls() && inert < 0.5F && swim <= 0.0F) {
            crawl(mood, age, step, walk, reach);
            return;
        }

        // Ağır çizmelerle yürür: bacaklar güçlü, gövde iki yana yalpalar.
        rightLeg.xRot = step * 1.05F * walk;
        leftLeg.xRot = -step * 1.05F * walk;
        float sway = Mth.sin(swing * 0.6662F) * 0.07F * walk;
        body.zRot = sway;
        head.zRot = sway;
        rightArm.xRot = -step * 0.5F * walk;
        leftArm.xRot = step * 0.5F * walk;
        rightArm.zRot = 0.12F + Mth.sin(age * 0.04F) * 0.02F;
        leftArm.zRot = -0.12F - Mth.sin(age * 0.04F) * 0.02F;

        float tremble = Mth.sin(age * 1.4F) * 0.04F;
        switch (mood) {
            // Sakin olan başını yana eğip öylece bakar.
            case CALM -> head.zRot += 0.16F * (diver.getId() % 2 == 0 ? 1 : -1) * (1.0F - walk);
            case PLEAD -> {
                // İki elini öne uzatıp yalvarır.
                rightArm.xRot = Mth.lerp(reach, rightArm.xRot, -1.30F + tremble);
                leftArm.xRot = Mth.lerp(reach, leftArm.xRot, -1.30F - tremble);
                rightArm.yRot = -0.35F * reach;
                leftArm.yRot = 0.35F * reach;
                body.xRot = 0.16F * reach;
                head.xRot -= 0.10F * reach;
            }
            case FORCE -> {
                boolean holding = diver.isHolding();
                rightArm.xRot = Mth.lerp(reach, rightArm.xRot, holding ? -1.15F : -1.55F);
                leftArm.xRot = Mth.lerp(reach, leftArm.xRot, holding ? -1.15F : -0.75F);
                rightArm.yRot = -0.45F * reach;
                leftArm.yRot = 0.45F * reach;
            }
            default -> {
            }
        }
        // Yığılınca kollar gevşer.
        if (inert > 0.0F) {
            rightArm.xRot = Mth.lerp(inert, rightArm.xRot, -2.7F);
            leftArm.xRot = Mth.lerp(inert, leftArm.xRot, -0.4F);
            head.xRot = Mth.lerp(inert, head.xRot, 0.0F);
            head.yRot = Mth.lerp(inert, head.yRot, 0.7F);
        }
        if (swim > 0.0F) glide(diver, age, swim);
        if (diver.isClimbing()) {
            // Duvara tutuna tutuna çıkar.
            float pull = Mth.sin(age * 0.35F);
            rightArm.xRot = -2.5F + pull * 0.55F;
            leftArm.xRot = -2.5F - pull * 0.55F;
            rightLeg.xRot = -0.55F - pull * 0.5F;
            leftLeg.xRot = -0.55F + pull * 0.5F;
            head.xRot = -0.6F;
        }
        if (!diver.getMainHandItem().isEmpty()) {
            // Giysiyi iki eliyle uzatır.
            rightArm.xRot = leftArm.xRot = Mth.lerp(reach, -0.75F, -1.15F);
            rightArm.yRot = -0.30F;
            leftArm.yRot = 0.30F;
        }
        if (diver.swinging) {
            rightArm.xRot = -1.6F - Mth.sin(diver.getAttackAnim(partial) * Mth.PI) * 0.8F;
        }
    }

    /** Giysiyi giyen oyuncu. */
    void wear(LivingEntity wearer, float swing, float amount, float age, float headYaw, float headPitch, float partial) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.visible = true;
        float step = Mth.cos(swing * 0.6662F), sway = Mth.sin(swing * 0.6662F) * 0.07F * amount;
        head.yRot = headYaw * Mth.DEG_TO_RAD;
        head.xRot = headPitch * Mth.DEG_TO_RAD;
        rightLeg.xRot = step * 1.05F * amount;
        leftLeg.xRot = -step * 1.05F * amount;
        body.zRot = head.zRot = sway;
        rightArm.xRot = -step * 0.5F * amount;
        leftArm.xRot = step * 0.5F * amount;
        rightArm.zRot = 0.12F + Mth.sin(age * 0.04F) * 0.02F;
        leftArm.zRot = -rightArm.zRot;
        if (!wearer.getMainHandItem().isEmpty()) rightArm.xRot = rightArm.xRot * 0.5F - 0.35F;
        float attack = wearer.getAttackAnim(partial);
        if (attack > 0.0F) rightArm.xRot = -1.6F - Mth.sin(attack * Mth.PI) * 0.8F;
    }

    /** Sahibi akıp giden giysi: titrer, diz çöker, başı öne düşer, sonunda bir çuval gibi devrilir. */
    void crumple(float age, float kneel, float fall, boolean open) {
        if (age > 900.0F) root.getAllParts().forEach(ModelPart::resetPose);
        float spill = Mth.clamp((age - Melting.SPILL) / 10.0F, 0.0F, 1.0F), still = 1.0F - fall;
        float shake = kneel * (1.0F - spill) * still;
        head.visible = !open;
        head.xRot = Mth.lerp(Math.max(kneel * 0.4F, spill), head.xRot, 0.95F) * still + 0.15F * fall;
        head.yRot = head.yRot * (1.0F - spill) + 0.85F * fall;
        head.zRot = Mth.sin(age * 1.9F) * 0.16F * shake + 0.12F * spill * still;
        body.zRot = Mth.sin(age * 1.3F) * 0.05F * shake;
        rightLeg.xRot = Mth.lerp(kneel, rightLeg.xRot, 1.42F) * still + 0.10F * fall;
        leftLeg.xRot = Mth.lerp(kneel, leftLeg.xRot, 1.36F) * still + 0.04F * fall;
        rightLeg.zRot = 0.22F * fall;
        leftLeg.zRot = -0.10F * fall;
        rightArm.xRot = Mth.lerp(kneel, rightArm.xRot, -0.25F + Mth.sin(age * 1.7F) * 0.12F * shake) * still - 2.45F * fall;
        leftArm.xRot = Mth.lerp(kneel, leftArm.xRot, -0.20F - Mth.sin(age * 1.5F) * 0.12F * shake) * still - 0.30F * fall;
        rightArm.zRot = 0.12F + 0.35F * fall;
        leftArm.zRot = -0.12F - 0.55F * fall;
    }

    ModelPart head() {
        return head;
    }

    ModelPart arm(boolean right) {
        return right ? rightArm : leftArm;
    }

    /** Su altında: kollar önde, ağır kulaçlar; bacaklar makas. Zorba kulaç atmaz, ellerini öne uzatmış gelir. */
    private void glide(DiverEntity diver, float age, float k) {
        DiverEntity.Mood mood = diver.getMood();
        float t = age + diver.getId() * 17;
        float stroke = mood == DiverEntity.Mood.FORCE ? 0.08F + 0.05F * Mth.sin(t * 0.3F) : 0.55F + 0.55F * Mth.sin(t * 0.15F);
        float up = mood == DiverEntity.Mood.DOG ? 0.7F * Mth.sin(t * 0.45F) : 0.0F;
        rightArm.xRot = Mth.lerp(k, rightArm.xRot, -2.95F + up);
        leftArm.xRot = Mth.lerp(k, leftArm.xRot, -2.95F - up);
        rightArm.yRot *= 1.0F - k;
        leftArm.yRot *= 1.0F - k;
        rightArm.zRot = Mth.lerp(k, rightArm.zRot, -stroke);
        leftArm.zRot = Mth.lerp(k, leftArm.zRot, stroke);
        float kick = Mth.sin(t * 0.38F) * 0.38F;
        rightLeg.xRot = Mth.lerp(k, rightLeg.xRot, kick + 0.1F);
        leftLeg.xRot = Mth.lerp(k, leftLeg.xRot, -kick + 0.1F);
        body.zRot = Mth.lerp(k, body.zRot, 0.0F);
        head.xRot = Mth.lerp(k, head.xRot, -1.05F);
        head.yRot *= 1.0F - k;
        head.zRot *= 1.0F - k;
    }

    /** Dört ayak üstünde: gövde yere paralel, kollar ön bacak. Bebek dururken oturur. */
    private void crawl(DiverEntity.Mood mood, float age, float step, float walk, float reach) {
        if (mood == DiverEntity.Mood.BABY && walk < 0.12F) {
            float rock = Mth.sin(age * 0.12F) * 0.06F;
            body.setPos(0.0F, 10.0F, 0.0F);
            head.setPos(0.0F, 10.0F, 0.0F);
            body.xRot = rock;
            head.xRot += rock + 0.1F * Mth.sin(age * 0.5F);
            rightLeg.setPos(-2.6F, 21.0F, -1.0F);
            leftLeg.setPos(2.6F, 21.0F, -1.0F);
            rightLeg.xRot = leftLeg.xRot = -1.45F;
            rightLeg.yRot = 0.30F;
            leftLeg.yRot = -0.30F;
            rightArm.setPos(-5.6F, 12.6F, 0.0F);
            leftArm.setPos(5.6F, 12.6F, 0.0F);
            float grab = Mth.sin(age * 0.35F) * 0.18F;
            rightArm.xRot = Mth.lerp(reach, -0.4F, -1.75F + grab);
            leftArm.xRot = Mth.lerp(reach, -0.4F, -1.75F - grab);
            return;
        }
        body.setPos(0.0F, 12.5F, -6.0F);
        body.xRot = 1.42F;
        head.setPos(0.0F, 12.5F, -6.5F);
        head.xRot -= 0.1F;
        // Köpek başını yana yatırıp oynatır.
        if (mood == DiverEntity.Mood.DOG) head.zRot = Mth.sin(age * 0.11F) * 0.28F;
        rightArm.setPos(-4.4F, 13.0F, -4.0F);
        leftArm.setPos(4.4F, 13.0F, -4.0F);
        rightLeg.setPos(-2.6F, 13.5F, 6.5F);
        leftLeg.setPos(2.6F, 13.5F, 6.5F);
        rightArm.xRot = step * 0.9F * walk;
        leftArm.xRot = -step * 0.9F * walk;
        rightLeg.xRot = 0.15F - step * 0.9F * walk;
        leftLeg.xRot = 0.15F + step * 0.9F * walk;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
        root.render(pose, buffer, light, overlay, r, g, b, a);
    }
}
