package com.scpkorku.scp3000;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/**
 * SCP-3000'in gövdesi: hendeğin dibinde uzanan, yer yer zemine gömülen kalın bir boru. Varlık değildir;
 * istemci düğümlerden boru örer (dalgası yalnız görüntüde), sunucu ve hendek aynı düğümlerle çarpışma bloğu koyar.
 *
 * <p>Düğümler kabaca 2 blokta birdir. 0. düğüm boynun yuvadaki zeminden çıktığı yerdir ({@link #root});
 * başla arasındaki boyun, başın o anki yerine göre istemcide çizilir.
 *
 * @param home başın yuvadaki yeri (ayak hizası)
 * @param yaw  başın yuvada baktığı yön (derece)
 */
public record Body(float[] x, float[] y, float[] z, float[] r, Vec3 home, float yaw, Vec3 root) {
    public int size() {
        return x.length;
    }

    /** Gövdenin yüzeyine uzaklık (blok; eksi içerisi). Gömülü kısımlar da sayılır. */
    public double distance(double px, double py, double pz) {
        return nearest(px, py, pz)[0];
    }

    /** [yüzeye uzaklık, en yakın düğüm]. */
    public double[] nearest(double px, double py, double pz) {
        double best = Double.MAX_VALUE;
        int index = 0;
        for (int i = 0; i < x.length; i++) {
            double dx = px - x[i], dy = py - y[i], dz = pz - z[i];
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz) - r[i];
            if (d < best) {
                best = d;
                index = i;
            }
        }
        return new double[]{best, index};
    }

    public Vec3 node(int i) {
        return new Vec3(x[i], y[i], z[i]);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(x.length);
        for (int i = 0; i < x.length; i++) {
            buf.writeFloat(x[i]);
            buf.writeFloat(y[i]);
            buf.writeFloat(z[i]);
            buf.writeFloat(r[i]);
        }
        buf.writeDouble(home.x).writeDouble(home.y).writeDouble(home.z);
        buf.writeFloat(yaw);
        buf.writeDouble(root.x).writeDouble(root.y).writeDouble(root.z);
    }

    public static Body read(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        float[] x = new float[n], y = new float[n], z = new float[n], r = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = buf.readFloat();
            y[i] = buf.readFloat();
            z[i] = buf.readFloat();
            r[i] = buf.readFloat();
        }
        Vec3 home = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        float yaw = buf.readFloat();
        Vec3 root = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        return new Body(x, y, z, r, home, yaw, root);
    }
}
