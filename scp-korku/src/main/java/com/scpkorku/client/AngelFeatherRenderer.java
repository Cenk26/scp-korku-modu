package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.scpkorku.scp469.FeatherEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Uçan ya da bir yere saplanmış tüy. */
public class AngelFeatherRenderer extends EntityRenderer<FeatherEntity> {
    public AngelFeatherRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(FeatherEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 way = e.way();
        if (way.lengthSqr() < 0.5) return;
        float size = e.stuck() ? 0.62F * e.fade() : 0.62F, tremble = e.stuck() ? 0 : Mth.sin((e.tickCount + partial) * 3) * 0.05F;
        Vector3f d = new Vector3f((float) way.x, (float) way.y + tremble, (float) way.z);
        // ucu önde: kökü geride kalır
        AngelRenderer.blade(pose.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(AngelRenderer.TEXTURE)),
                new Vector3f(d).mul(-size * 1.5F), new Vector3f(d).mul(size * 0.5F), (e.tickCount + partial) * (e.stuck() ? 0 : 0.6F), light, 1.0F);
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(FeatherEntity e) {
        return AngelRenderer.TEXTURE;
    }
}
