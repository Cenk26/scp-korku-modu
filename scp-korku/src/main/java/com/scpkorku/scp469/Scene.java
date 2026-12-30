package com.scpkorku.scp469;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Meleğin o an ne yaptığı. Hareketli sahnelerde (sürükleme, uçuş) yol baştan bellidir ve sunucu da istemci de
 * aynı işlevle hesaplar; konum paketlerinin gecikmesi harekete titreme katmaz.
 *
 * @param start  başladığı oyun saati
 * @param length kaç tick süreceği (dinlenirken 0)
 * @param drag   sürüklemenin süresi (yalnız {@link Phase#SEIZE})
 * @param victim yakalanan canlının kimliği
 * @param points yol: sürüklemede kurbanın ayak noktaları, uçuşta kalkış ve iniş
 */
public record Scene(Phase phase, long start, int length, int drag, int victim, Vec3[] points) {
    public enum Phase {
        /** Dizlerini karnına çekmiş oturur, dinler; koro sesle yükselir, o da doğrulur. */
        REST,
        /** Tüy saplandı: içine çekiyor. Müzik yok. */
        SEIZE,
        /** Çanın sesine ayağa kalktı, uçuyor, düşecek. */
        FLIGHT,
        /** Düştükten sonra sersem: ses duymaz, ama dokunanı alır. */
        DOCILE
    }

    /** Tüy saplanınca bir an kalakalır. */
    private static final int SHOCK = 9;
    /** Uçuşta en az bu kadar yükselir. */
    private static final double CLIMB = 30;

    public static Scene rest(long now) {
        return new Scene(Phase.REST, now, 0, 0, -1, new Vec3[0]);
    }

    static Scene docile(long now) {
        return new Scene(Phase.DOCILE, now, Scp469.DOCILE, 0, -1, new Vec3[0]);
    }

    static Scene flight(long now, Vec3 from, Vec3 to) {
        return new Scene(Phase.FLIGHT, now, Scp469.FLIGHT, 0, -1, new Vec3[]{from, to});
    }

    /** Yerden sürüklenerek: yol boyunca zemine uyar, sonunda kanatların içine kalkar. */
    static Scene seize(ServerLevel level, long now, int victim, Vec3 from, Vec3 into, double reach) {
        double dist = from.distanceTo(into);
        int drag = Mth.clamp((int) (dist * 2.4) + 16, Scp469.DRAG_MIN, Scp469.DRAG_MAX);
        int n = Math.max(3, Math.min(40, (int) dist + 2));
        Vec3[] path = new Vec3[n];
        double y = from.y;
        for (int i = 0; i < n; i++) {
            double t = (double) i / (n - 1);
            Vec3 p = from.lerp(into, t);
            double left = p.distanceTo(into);
            if (i > 0 && i < n - 1 && left > reach * 0.7) {
                y = ground(level, p.x, Mth.lerp(0.25, y, p.y), p.z);
                p = new Vec3(p.x, y, p.z);
            }
            path[i] = p;
        }
        return new Scene(Phase.SEIZE, now, drag + Scp469.SWALLOW, drag, victim, path);
    }

    /** Verilen yüksekliğin yakınında iki blok boş yer; bulunamazsa olduğu gibi. */
    private static double ground(ServerLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 14; k++) {
            int dy = (k & 1) == 0 ? k / 2 : -(k / 2 + 1);
            p.set(x, y + dy, z);
            if (!free(level, p) || !free(level, p.above()) || free(level, p.below())) continue;
            return p.getY();
        }
        return y;
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty();
    }

    Scene landingAt(Vec3 to) {
        return new Scene(phase, start, length, drag, victim, new Vec3[]{points[0], to});
    }

    // ---------------------------------------------------------------- hareket

    /** Sürüklenen kurbanın ayaklarının yeri. */
    public Vec3 victimAt(float t) {
        if (points.length < 2) return Vec3.ZERO;
        float u = Mth.clamp((t - SHOCK) / (drag - SHOCK), 0.0F, 1.0F);
        u = (float) Math.pow(u, 1.7);
        float f = u * (points.length - 1);
        int i = Math.min((int) f, points.length - 2);
        Vec3 at = points[i].lerp(points[i + 1], f - i);
        float in = Mth.clamp((t - drag - Scp469.GAZE - 28) / 26.0F, 0.0F, 1.0F); // karanlık çökünce kanatların içine gömülür
        return in > 0 ? at.subtract(0, 1.1 * smooth(in), 0) : at;
    }

    /** Kanatlar ne kadar kapandı (0 açık, 1 içeride ve karanlık). Önce kısa bir an yüz yüze durulur. */
    public float closing(float t) {
        return Mth.clamp((t - drag - Scp469.GAZE + 6) / 26.0F, 0.0F, 1.0F);
    }

    /** Yüz yüze: melek başını yana eğer (0 → 1). */
    public float gazing(float t) {
        return Mth.clamp((t - drag + 4) / (Scp469.GAZE + 10.0F), 0.0F, 1.0F);
    }

    /** Uçarken ayaklarının yeri. */
    public Vec3 flightAt(float t) {
        if (points.length < 2) return Vec3.ZERO;
        Vec3 a = points[0], b = points[1];
        double hover = a.y + 5.0, top = Math.max(a.y, b.y) + CLIMB;
        if (t < Scp469.RISE) return new Vec3(a.x, a.y + 5.0 * smooth(t / Scp469.RISE), a.z);
        float air = t - Scp469.RISE;
        int span = Scp469.FLAPS * Scp469.FLAP;
        if (air < span) {
            double u = air / span, s = smooth(u);
            // Her çırpışta yukarı savrulur, arada hafifçe çöker
            double beat = Math.sin(air / Scp469.FLAP * Math.PI * 2 - Math.PI / 2) * 1.3 * Math.sin(u * Math.PI);
            return new Vec3(Mth.lerp(s, a.x, b.x), Mth.lerp(smooth(Math.min(1, u * 1.35)), hover, top) + beat, Mth.lerp(s, a.z, b.z));
        }
        double u = Mth.clamp((air - span) / Scp469.FALL, 0.0F, 1.0F);
        return new Vec3(b.x, Mth.lerp(u * u, top, b.y), b.z);
    }

    /** Ayağa kalkışın ne kadarı oldu (0 oturur, 1 dimdik). Düşerken yeniden kapanır. */
    public float standing(float t) {
        if (phase != Phase.FLIGHT) return 0.0F;
        float up = (float) smooth(Mth.clamp((t - 8) / (Scp469.RISE - 22.0F), 0.0F, 1.0F));
        float down = (float) smooth(Mth.clamp((t - (Scp469.FLIGHT - Scp469.FALL - 8)) / 18.0F, 0.0F, 1.0F));
        return up * (1.0F - down);
    }

    private static double smooth(double t) {
        t = Mth.clamp(t, 0.0, 1.0);
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    // ---------------------------------------------------------------- kayıt

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putByte("phase", (byte) phase.ordinal());
        tag.putLong("start", start);
        tag.putInt("length", length);
        tag.putInt("drag", drag);
        tag.putInt("victim", victim);
        ListTag list = new ListTag();
        for (Vec3 p : points) {
            list.add(DoubleTag.valueOf(p.x));
            list.add(DoubleTag.valueOf(p.y));
            list.add(DoubleTag.valueOf(p.z));
        }
        tag.put("points", list);
        return tag;
    }

    public static Scene of(CompoundTag tag) {
        ListTag list = tag.getList("points", Tag.TAG_DOUBLE);
        Vec3[] points = new Vec3[list.size() / 3];
        for (int i = 0; i < points.length; i++) {
            points[i] = new Vec3(list.getDouble(i * 3), list.getDouble(i * 3 + 1), list.getDouble(i * 3 + 2));
        }
        Phase[] all = Phase.values();
        return new Scene(all[Mth.clamp(tag.getByte("phase"), 0, all.length - 1)], tag.getLong("start"), tag.getInt("length"),
                tag.getInt("drag"), tag.contains("victim") ? tag.getInt("victim") : -1, points);
    }
}
