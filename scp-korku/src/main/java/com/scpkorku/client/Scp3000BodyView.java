package com.scpkorku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp3000.Body;
import com.scpkorku.scp3000.HeadEntity;
import com.scpkorku.scp3000.Scp3000Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * SCP-3000'in gövdesi: hendeğin dibinde uzanan kalın boru. Varlık değildir; sunucunun gönderdiği düğümlerden her kare
 * yalnızca kameranın {@link #RANGE} bloğu içindeki kısım kutu bölmelerden örülür. Gömülü kısımları kaya örter.
 * Ağır dalga yalnızca görüntüdedir; çarpışma sabittir (görünmez blok, bkz. {@code scp3000.FleshBlock}).
 * Boyun, başın o anki yerinden yuvanın zeminine kadar çizilir: baş atılınca boyun uzar.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID, value = Dist.CLIENT)
public final class Scp3000BodyView {
    private static final ResourceLocation SKIN = new ResourceLocation(ScpKorku.MODID, "textures/entity/scp3000_skin.png");
    private static final double RANGE = 72.0;

    private record Ring(Vec3 at, float radius, float along) {}

    private Scp3000BodyView() {}

    /** Zifiri karanlıkta da seçilebilsin diye en az bu kadar ışık. */
    static int dim(int packed) {
        return LightTexture.pack(Math.max(LightTexture.block(packed), 3), LightTexture.sky(packed));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Body body = Scp3000Network.Client.body;
        if (level == null || body == null || level.dimension() != Level.OVERWORLD) return;
        Vec3 cam = event.getCamera().getPosition();
        if (body.distance(cam.x, cam.y, cam.z) > RANGE + 20.0 && cam.distanceTo(body.home()) > RANGE + 20.0) return;

        float partial = event.getPartialTick();
        float time = level.getGameTime() + partial;
        List<Ring> rings = rings(level, body, partial);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(SKIN);
        VertexConsumer out = buffers.getBuffer(type);
        tube(level, pose, out, rings, cam, time);
        buffers.endBatch(type);
        pose.popPose();
    }

    /** Boyun (başın arkasından yuvanın zeminine) ve ardından gövdenin düğümleri. */
    private static List<Ring> rings(ClientLevel level, Body body, float partial) {
        List<Ring> rings = new ArrayList<>();
        Vec3 home = body.home();
        HeadEntity head = level.getEntitiesOfClass(HeadEntity.class, new AABB(home, home).inflate(40.0)).stream().findFirst().orElse(null);
        Vec3 center = head != null ? head.getPosition(partial).add(0.0, HeadEntity.CENTER, 0.0) : home.add(0.0, HeadEntity.CENTER, 0.0);
        float yaw = head != null ? Mth.rotLerp(partial, head.yRotO, head.getYRot()) : body.yaw();
        float pitch = head != null ? Mth.lerp(partial, head.xRotO, head.getXRot()) : 0.0F;
        Vec3 fwd = Vec3.directionFromRotation(pitch, yaw);
        Vec3 back = center.subtract(fwd.scale(Scp3000HeadRenderer.BACK));
        Vec3 root = body.root();
        Vec3 next = body.node(1);
        // Başın arkasından geriye, sonra yuvanın zeminine kıvrılan eğri.
        Vec3 c1 = back.subtract(fwd.scale(2.5)), c2 = root.add(root.subtract(next).normalize().scale(3.0));
        int steps = Math.max(6, (int) (back.distanceTo(root) / 1.2));
        for (int i = 0; i < steps; i++) {
            double t = i / (double) steps, u = 1.0 - t;
            Vec3 p = back.scale(u * u * u).add(c1.scale(3 * u * u * t)).add(c2.scale(3 * u * t * t)).add(root.scale(t * t * t));
            rings.add(new Ring(p, Mth.lerp((float) t, 1.9F, body.r()[0]), (float) (i * 1.2)));
        }
        float along = steps * 1.2F;
        for (int i = 0; i < body.size(); i++) {
            if (i > 0) along += (float) body.node(i).distanceTo(body.node(i - 1));
            rings.add(new Ring(body.node(i), body.r()[i], along));
        }
        return rings;
    }

    /**
     * Gövde Minecraft yaratıkları gibi düz yüzlü, dikdörtgen kesitli (yanlardan basık, murana gibi) bir kutu borudur;
     * sırtında boydan boya yüzgeç. Her düğümün kendi kesiti vardır ve komşu düğümlerin kesitleri birbirine bağlanır,
     * böylece kıvrımlarda eklem boşluğu kalmaz.
     */
    private static void tube(ClientLevel level, PoseStack pose, VertexConsumer out, List<Ring> rings, Vec3 cam, float time) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int count = rings.size();
        Vec3[] center = new Vec3[count], side = new Vec3[count], up = new Vec3[count];
        float[] width = new float[count], height = new float[count], fin = new float[count];
        int[] light = new int[count];
        boolean[] near = new boolean[count];
        Vec3 lastSide = new Vec3(1.0, 0.0, 0.0);
        for (int i = 0; i < count; i++) {
            Ring ring = rings.get(i);
            Vec3 tangent = rings.get(Math.min(i + 1, count - 1)).at.subtract(rings.get(Math.max(i - 1, 0)).at);
            Vec3 sd = tangent.cross(new Vec3(0.0, 1.0, 0.0));
            lastSide = sd.lengthSqr() > 1.0E-4 ? sd.normalize() : lastSide;
            side[i] = lastSide;
            up[i] = lastSide.cross(tangent).normalize();
            if (up[i].y < 0.0) up[i] = up[i].reverse();
            float r = ring.radius;
            // Ağır bir dalga gövde boyunca ilerler; yalnızca görüntüde.
            double wave = Math.sin(ring.along * 0.11 - time * 0.035) * 0.35 * Math.min(1.0, r / 3.0);
            center[i] = ring.at.add(side[i].scale(wave));
            width[i] = r * 0.78F;
            height[i] = r;
            fin[i] = r > 1.6F ? Math.min(1.4F, r * 0.3F) : 0.0F;
            // Yüzgeci yer yer kopmuş, yırtık.
            fin[i] *= (i * 7) % 5 == 0 ? 0.1F : (i * 7) % 5 == 3 ? 0.5F : 0.9F;
            near[i] = ring.at.distanceTo(cam) < RANGE + r;
            if (near[i]) light[i] = dim(LevelRenderer.getLightColor(level, BlockPos.containing(center[i].add(up[i].scale(r + 0.8)))));
        }
        for (int i = 0; i + 1 < count; i++) {
            if (!near[i] && !near[i + 1]) continue;
            int a = i, b = i + 1;
            if (!near[a]) light[a] = light[b];
            if (!near[b]) light[b] = light[a];
            float v0 = rings.get(a).along * PX / 64.0F, v1 = rings.get(b).along * PX / 64.0F;
            Vec3 ar = center[a].add(side[a].scale(width[a])), al = center[a].subtract(side[a].scale(width[a]));
            Vec3 br = center[b].add(side[b].scale(width[b])), bl = center[b].subtract(side[b].scale(width[b]));
            Vec3 au = up[a].scale(height[a]), bu = up[b].scale(height[b]);
            Vec3 sideN = side[a].add(side[b]).normalize(), upN = up[a].add(up[b]).normalize();
            // yanlar (u alttan sırta), sırt, karın
            quad(out, m, n, ar.subtract(au), br.subtract(bu), br.add(bu), ar.add(au), sideN, SIDE_U0, v0, SIDE_U1, v1, light[a], light[b]);
            quad(out, m, n, al.subtract(au), bl.subtract(bu), bl.add(bu), al.add(au), sideN.reverse(), SIDE_U0, v0, SIDE_U1, v1, light[a], light[b]);
            quad(out, m, n, al.add(au), bl.add(bu), br.add(bu), ar.add(au), upN, BACK_U0, v0, BACK_U1, v1, light[a], light[b]);
            quad(out, m, n, al.subtract(au), bl.subtract(bu), br.subtract(bu), ar.subtract(au), upN.reverse(), BELLY_U0, v0, BELLY_U1, v1, light[a], light[b]);
            if (fin[a] > 0.0F || fin[b] > 0.0F) {
                // Sırt yüzgeci: ince, gövdeye yapışık bir levha.
                Vec3 fa = center[a].add(up[a].scale(height[a] - 0.1)), fb = center[b].add(up[b].scale(height[b] - 0.1));
                Vec3 ta = fa.add(up[a].scale(fin[a] + 0.1)), tb = fb.add(up[b].scale(fin[b] + 0.1));
                Vec3 sa = side[a].scale(0.2), sb = side[b].scale(0.2);
                quad(out, m, n, fa.add(sa), fb.add(sb), tb.add(sb), ta.add(sa), sideN, FIN_U0, v0, FIN_U1, v1, light[a], light[b]);
                quad(out, m, n, fa.subtract(sa), fb.subtract(sb), tb.subtract(sb), ta.subtract(sa), sideN.reverse(), FIN_U0, v0, FIN_U1, v1, light[a], light[b]);
                quad(out, m, n, ta.subtract(sa), tb.subtract(sb), tb.add(sb), ta.add(sa), upN, FIN_U0, v0, FIN_U1, v1, light[a], light[b]);
            }
        }
        // Kuyruğun ucu
        int last = count - 1;
        if (near[last]) {
            Vec3 c = center[last], sd = side[last].scale(width[last]), u = up[last].scale(height[last]);
            Vec3 t = rings.get(last).at.subtract(rings.get(last - 1).at).normalize();
            quadFlat(out, m, n, c.subtract(sd).subtract(u), c.add(sd).subtract(u), c.add(sd).add(u), c.subtract(sd).add(u), t, light[last]);
        }
    }

    /** Doku: dokunun birim bloğundaki piksel sayısı ve bölgeleri (generate_assets: scp3000_skin, 128 x 64). */
    private static final float PX = 4.0F;
    private static final float SIDE_U0 = 0, SIDE_U1 = 36, BACK_U0 = 36, BACK_U1 = 64, BELLY_U0 = 64, BELLY_U1 = 92,
            FIN_U0 = 92, FIN_U1 = 100, CAP_U0 = 100, CAP_U1 = 128;

    /** a-b-c-d sırayla bir dörtgen: v boyuna (a-b yönü), u enine (a-d yönü) gider; a ile d ön, b ile c arka ışığı alır. */
    private static void quad(VertexConsumer out, Matrix4f m, Matrix3f n, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal,
                             float u0, float v0, float u1, float v1, int lightA, int lightB) {
        float ua = u0 / 128.0F, ub = u1 / 128.0F;
        vertex(out, m, n, a, normal, ua, v0, lightA);
        vertex(out, m, n, b, normal, ua, v1, lightB);
        vertex(out, m, n, c, normal, ub, v1, lightB);
        vertex(out, m, n, d, normal, ub, v0, lightA);
    }

    private static void quadFlat(VertexConsumer out, Matrix4f m, Matrix3f n, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal, int light) {
        float u0 = CAP_U0 / 128.0F, u1 = CAP_U1 / 128.0F, v1 = 36.0F / 64.0F;
        vertex(out, m, n, a, normal, u0, 0.0F, light);
        vertex(out, m, n, b, normal, u1, 0.0F, light);
        vertex(out, m, n, c, normal, u1, v1, light);
        vertex(out, m, n, d, normal, u0, v1, light);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Matrix3f n, Vec3 p, Vec3 normal, float u, float v, int light) {
        out.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }
}
