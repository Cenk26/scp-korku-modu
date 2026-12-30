package com.scpkorku.client;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * SCP-469'un bedeni, vanilla yaratıklar gibi düz küplerden: dizlerini karnına çekip oturmuş, solgun ve sıska bir insansı. Koro yükseldikçe başını kaldırır,
 * dizlerinin üstünde doğrulur; tüyler önce omurgasından, sonra omuzlarından, kollarından ve en son yüzünden derisini
 * delerek çıkar ({@link #plumage}). Susunca aynı yoldan geri çekilir.
 *
 * <p>Ölçü birimi meleğin boyutu ({@code AngelEntity.size()}): ayakta 2,6 birim. Bir birim 28 model pikselidir ({@link #P});
 * 1,8 boyutundaki melekte pikseller vanilla yoğunluğundadır. +Z yüzünün baktığı yön, ayaklar y=0'da.
 * Minecraft'a bağlı değildir; {@link Out} köşeleri dörder dörder alır.</p>
 */
final class AngelBody {
    interface Out {
        /** @param bright karanlıkta da görünen parça (gözler) */
        void at(float x, float y, float z, float nx, float ny, float nz, float u, float v, float r, float g, float b, boolean bright);
    }

    // ---------------------------------------------------------------- girdiler
    /** Koro (0-1), tüylenme (0-1), ayağa kalkma, kurbana uzanma, kanatların kapanması, düştükten sonraki dağınıklık. */
    float swell, plumage, stand, reach, close, limp, time, tilt;
    /** Başın gövdeye göre dönüşü (radyan). */
    float headYaw, headPitch;
    /** Uçuş: kanatların havadaki payı, çırpışın açısı, düşüş. */
    float flying, beat, falling;
    /** Sağında, solunda ve üstünde duvara kadar boş yer (birim): kanatlar oraya sığacak kadar açılır. */
    float right = 9, left = 9, above = 9;
    /** Alçak tavan: 1'e kadar topuklarının üstüne çöker, 2'ye kadar öne kapanır. */
    float crouch;

    /** Kafatasının altı ve bakış yönü; çizimden sonra okunur (ışık ve bağ için). */
    final Vector3f face = new Vector3f(), look = new Vector3f(), chest = new Vector3f();
    /** Gözler ne kadar açık. */
    float eyes;

    // ---------------------------------------------------------------- iskelet
    private static final int LOW = 0, MID = 1, HIGH = 2, NECK = 3, CROWN = 4, FACE = 5, UPPER = 6, FORE = 7, HAND = 8, PALM = 9, THIGH = 10, SHIN = 11, FOOT = 12;
    /** Bir model pikseli. */
    private static final float P = 1 / 28.0F;
    /** Kemik boyları, piksel. */
    private static final float[] LENGTH = {7, 7, 7, 4, 0, 0, 14, 13, 3, 0, 19, 18, 6};

    /** Kemik yönleri; kol ve bacaklar +X yanı için, öteki yan aynalanır. */
    private static Vector3f[] pose(double... d) {
        Vector3f[] out = new Vector3f[13];
        for (int i = 0; i < 13; i++) out[i] = new Vector3f((float) d[i * 3], (float) d[i * 3 + 1], (float) d[i * 3 + 2]).normalize();
        return out;
    }

    private static final Vector3f[] FETAL = pose(0, .97, -.22, 0, .84, .54, 0, .52, .85, 0, .20, .98, 0, -.34, .94, 0, -.94, -.34,
            .42, -.70, .55, -.92, .04, .10, -.96, -.16, -.10, 0, 0, -1, .17, .79, .59, -.06, -.95, -.26, .08, -.14, .98);
    /** Yarı yolda: başını dizlerinden kaldırmış, kolları gevşemiş. */
    private static final Vector3f[] WAKING = pose(0, .98, -.10, 0, .95, .30, 0, .88, .47, 0, .72, .69, 0, .93, .36, 0, -.32, .95,
            .42, -.84, .34, -.38, -.34, .86, -.50, -.40, .77, -.4, -.6, -.6, .26, .72, .64, -.08, -.95, -.24, .08, -.14, .98);
    /** Topuklarının üstünde. */
    private static final Vector3f[] SITTING = pose(0, .98, .06, 0, .99, .08, 0, .97, .10, 0, .86, .50, 0, .98, .16, 0, -.18, .98,
            .40, -.90, .16, .05, -.62, .78, .05, -.35, .93, -.4, .5, -.4, .20, -.16, .96, -.02, -.10, -.99, 0, -.06, -.99);
    private static final Vector3f[] KNEEL = pose(0, .98, .12, 0, .99, -.06, 0, .96, -.24, 0, .95, .22, 0, .99, .06, 0, -.08, .99,
            .46, -.86, .02, .44, -.36, .82, .22, -.02, .97, -.15, .88, -.25, .13, -.98, .12, .04, -.06, -.99, 0, -.10, -.99);
    private static final Vector3f[] UPRIGHT = pose(0, .99, .06, 0, .99, -.06, 0, .97, -.20, 0, .94, .32, 0, .95, .30, 0, -.32, .94,
            .60, -.76, -.10, .42, -.86, .26, .20, -.95, .22, -.3, 0, .9, .07, -.99, .08, .01, -.98, -.18, 0, -.86, .50);
    private static final Vector3f[] LUNGE = pose(0, .90, .42, 0, .80, .60, 0, .74, .67, 0, .55, .83, 0, .88, .46, 0, -.34, .94,
            .36, .02, .93, .10, .06, .99, .02, .16, .98, -.7, -.5, 0, .13, -.98, .12, .04, -.06, -.99, 0, -.10, -.99);
    private static final Vector3f[] EMBRACE = pose(0, .97, .22, 0, .90, .43, 0, .72, .70, 0, .50, .86, 0, .50, .86, 0, -.50, .86,
            .52, -.42, .74, -.70, -.16, .68, -.97, -.10, -.20, 0, 0, -1, .13, -.98, .12, .04, -.06, -.99, 0, -.10, -.99);

    private static final Vector3f[] HUNCH = pose(0, .55, .83, 0, .36, .93, 0, .48, .88, 0, .30, .95, 0, .90, .42, 0, -.20, .98,
            .40, -.60, .66, .05, -.30, .95, .05, .10, .99, -.4, .5, -.4, .20, -.16, .96, -.02, -.10, -.99, 0, -.06, -.99);

    private final Vector3f[] now = new Vector3f[13];
    private final Vector3f[] spine = new Vector3f[6];
    private final Vector3f up = new Vector3f(), fwd = new Vector3f(), lat = new Vector3f(1, 0, 0);

    // ---------------------------------------------------------------- küpler
    /** Doku atlasının kenarı; dokuları ve yerlerini {@code tools/scp469_assets.py} çizer. */
    private static final float ATLAS = 128;

    /** Vanilla düzeninde dokulu bir küp. Üst yüzünün ortasından {@link #o} asılır, {@code -up} yönüne {@link #len} piksel uzar. */
    private static final class Box {
        final float w, h, d;
        final int u, v;
        float len;
        final Vector3f o = new Vector3f(), s = new Vector3f(1, 0, 0), up = new Vector3f(0, 1, 0), f = new Vector3f(0, 0, 1);

        Box(float w, float h, float d, int u, int v) {
            this.w = w;
            this.h = len = h;
            this.d = d;
            this.u = u;
            this.v = v;
        }

        /** Üstü {@code from}'da, {@code way} yönüne uzayan küp; yanı {@code side}'a en yakın olacak biçimde döner. */
        Box hang(Vector3f from, Vector3f way, Vector3f side) {
            up.set(way).negate();
            s.set(side).sub(up.x * side.dot(up), up.y * side.dot(up), up.z * side.dot(up)).normalize();
            f.set(s).cross(up).normalize();
            o.set(from);
            return this;
        }

        /** Küpün içindeki yer (piksel); y aşağıya doğru eksi. */
        Vector3f at(float x, float y, float z, Vector3f to) {
            return to.set(o).add((s.x * x + up.x * y + f.x * z) * P, (s.y * x + up.y * y + f.y * z) * P, (s.z * x + up.z * y + f.z * z) * P);
        }

        float lowest() {
            return o.y - P * (Math.abs(s.y) * w / 2 + Math.abs(f.y) * d / 2 + Math.max(0, up.y) * len);
        }
    }

    private final Box head = new Box(8, 8, 8, 0, 0), neck = new Box(3, 5, 3, 32, 0), chestBox = new Box(11, 9, 6, 0, 16), belly = new Box(7, 8, 4, 36, 16), pelvis = new Box(8, 7, 5, 36, 28);
    private final Box[] upper = pair(3, 14, 3, 0, 32), fore = pair(3, 13, 3, 12, 32), palms = pair(5, 3, 2, 28, 60), thigh = pair(4, 19, 4, 0, 50), shin = pair(3, 18, 3, 16, 50), foot = pair(4, 7, 2, 28, 50);
    private final Box[] fingers = new Box[14], ridge = new Box[8];
    private final Box wingBone = new Box(2, 16, 2, 56, 50);
    /** Kanatlar dışındaki bütün küpler. */
    private final List<Box> boxes = new ArrayList<>();

    private static Box[] pair(float w, float h, float d, int u, int v) {
        return new Box[]{new Box(w, h, d, u, v), new Box(w, h, d, u, v)};
    }

    // ---------------------------------------------------------------- tüyler ve kanatlar
    /** Bir tüyün yeri: hangi küpün hangi yüzünde (0 ön, 1 arka, 2 sol, 3 sağ, 4 üst), nerede, tüylenmenin kaçında çıkmaya başlar. */
    private record Plume(Box box, int face, float x, float y, float from, float length, float seed) {}

    private final List<Plume> plumes = new ArrayList<>();
    /** Omurgadaki kanat çiftleri: omurgadaki yeri, boyu, ne zaman filizlenir, açıkken yükselişi, geriye yatışı. */
    private static final float[][] PAIRS = {
            {2.55F, 2.05F, -9.0F, 0.72F, 0.30F}, {2.25F, 1.75F, 0.20F, 0.18F, 0.42F}, {1.90F, 1.45F, 0.34F, -0.32F, 0.50F},
            {2.75F, 1.05F, 0.46F, 1.12F, 0.45F}, {1.45F, 1.10F, 0.56F, 0.42F, 0.95F}, {0.95F, 0.90F, 0.66F, -0.10F, 1.10F}, {0.45F, 0.70F, 0.76F, -0.45F, 1.00F}};
    /** Kanadın kemiği dört parça: payları ve açıkken kanat düzlemindeki kırılmaları (omuz yukarı, uç aşağı). */
    private static final float[] SHARE = {0.26F, 0.28F, 0.25F, 0.21F}, BREAK = {-0.55F, -0.12F, 0.16F, 0.40F};

    AngelBody() {
        for (int i = 0; i < 13; i++) now[i] = new Vector3f();
        for (int i = 0; i < 6; i++) spine[i] = new Vector3f();
        for (int i = 0; i < fingers.length; i++) fingers[i] = new Box(1, 3, 1, 44, 60);
        for (int i = 0; i < ridge.length; i++) ridge[i] = new Box(1, 2, 1, 50, 60);
        boxes.addAll(List.of(head, neck, chestBox, belly, pelvis));
        for (Box[] two : new Box[][]{upper, fore, palms, thigh, shin, foot, fingers, ridge}) boxes.addAll(List.of(two));

        // önce sırt, sonra böğürler, en son göğüs
        Random r = new Random(469);
        for (Box b : new Box[]{chestBox, belly, pelvis}) {
            float late = b == chestBox ? 0 : b == belly ? 0.08F : 0.14F;
            cover(r, b, 1, 0.03F + late, 0.22F, 7);
            cover(r, b, 2, 0.20F + late, 0.24F, 7);
            cover(r, b, 3, 0.20F + late, 0.24F, 7);
            cover(r, b, 0, 0.40F + late, 0.26F, 6);
        }
        for (int side = 0; side < 2; side++) {
            for (int face = 0; face < 4; face++) {
                boolean rear = face == 1;
                cover(r, upper[side], face, rear ? 0.12F : 0.18F, 0.26F, rear ? 8 : 5);
                cover(r, fore[side], face, rear ? 0.26F : 0.34F, 0.28F, rear ? 8 : 5);
                cover(r, thigh[side], face, 0.26F, 0.32F, 6);
                cover(r, shin[side], face, 0.40F, 0.34F, 5);
            }
        }
        // saç yerine tüyler: ensesinden tepesine, sonra şakakları
        cover(r, head, 1, 0.34F, 0.24F, 6);
        cover(r, head, 4, 0.44F, 0.24F, 6);
        cover(r, head, 2, 0.52F, 0.26F, 5);
        cover(r, head, 3, 0.52F, 0.26F, 5);
    }

    /** Bir yüzü kiremit gibi üst üste binen tüylerle örter. */
    private void cover(Random r, Box b, int face, float from, float over, float length) {
        float wide = face < 2 || face == 4 ? b.w : b.d, tall = face == 4 ? b.d : b.h;
        int across = Math.max(1, Math.round(wide / 3.4F)), rows = Math.max(1, Math.round(tall / 3.6F));
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < across; k++) {
                float x = ((k + 0.5F) / across - 0.5F) * wide + (row % 2 == 0 ? 0.5F : -0.5F);
                plumes.add(new Plume(b, face, x, (row + 0.35F) / rows * tall, from + r.nextFloat() * over, length + r.nextInt(2), r.nextFloat()));
            }
        }
    }

    // ---------------------------------------------------------------- kurulum
    private final Vector3f a = new Vector3f(), b = new Vector3f(), d = new Vector3f(), e = new Vector3f(), g = new Vector3f();

    void draw(Out out) {
        settle();
        for (Box b : boxes) box(out, b, 1);
        features(out);
        for (Plume p : plumes) plume(out, p);
        wings(out);
    }

    /** Duruş: kemik yönleri karıştırılır, uzunluklar değişmez; sonra en alttaki nokta yere oturtulur. */
    private void settle() {
        float wake = smooth(clamp(swell / 0.45F)), kneel = smooth(clamp((swell - 0.36F) / 0.30F)), rise = smooth(clamp((swell - 0.66F) / 0.30F));
        // hıçkırık: iki kısa sarsıntı, sonra uzun bir ara
        float beatOfSob = time % 58, sob = (1 - wake) * (1 - stand) * (1 - limp) * (pulse(beatOfSob, 4) + 0.7F * pulse(beatOfSob, 11));
        for (int i = 0; i < 13; i++) {
            now[i].set(FETAL[i]).lerp(WAKING[i], wake).lerp(SITTING[i], kneel).lerp(KNEEL[i], rise);
            if (reach > 0) now[i].lerp(LUNGE[i], smooth(clamp(reach * 1.2F)) * (1 - close)).lerp(EMBRACE[i], smooth(close));
            if (crouch > 0 && (i >= THIGH || reach < 0.01F)) now[i].lerp(SITTING[i], clamp(crouch) * rise * (1 - stand));
            if (crouch > 1 && (i <= NECK || i >= THIGH)) now[i].lerp(HUNCH[i], (crouch - 1) * rise * (1 - stand));
            if (stand > 0) now[i].lerp(UPRIGHT[i], stand);
            now[i].normalize();
        }
        float sway = 0.03F * sin(time * 0.045F) * (0.3F + swell);
        now[MID].add(sway, 0, sob * 0.05F).normalize();
        now[HIGH].add(sway, sob * 0.10F, -sob * 0.04F).normalize();
        now[NECK].add(-sway, 0, sob * 0.05F).normalize();

        // başı oyuncuya döner; boynu dönüşün yarısını alır
        float turn = (1 - stand * 0.6F) * clamp(wake * 1.2F - reach);
        fwd.set(now[FACE]).rotateX(-headPitch * turn).rotateY(headYaw * turn);
        up.set(now[CROWN]).rotateX(-headPitch * turn).rotateY(headYaw * turn).rotateZ(0.16F * turn * sin(time * 0.031F));
        if (tilt > 0) up.rotateAxis(0.42F * smooth(tilt), fwd.x, fwd.y, fwd.z);
        now[NECK].rotateY(headYaw * turn * 0.4F);
        fwd.sub(a.set(up).mul(up.dot(fwd))).normalize();

        float breath = 1 + (0.016F + 0.03F * swell) * sin(time * (0.055F + 0.05F * swell)) + sob * 0.05F;
        spine[0].set(0, 0, 0);
        for (int i = 0; i < 4; i++) spine[i + 1].set(spine[i]).add(a.set(now[i]).mul(LENGTH[i] * P));

        // gövde: her küp kendi omuruna asılır, üst üste biner
        trunk(pelvis, 0, 1.0F, 0);
        trunk(belly, 1, 0.5F, 0);
        trunk(chestBox, 2, 0.5F, breath - 1);
        neck.hang(b.set(spine[4]).add(up.x * P, up.y * P, up.z * P), a.set(now[NECK]).negate(), lat);
        for (int i = 0; i < ridge.length; i++) { // sırtında sayılan omurlar
            Box on = i < 4 ? chestBox : i < 6 ? belly : pelvis;
            ridge[i].hang(on.at(0, -(i < 4 ? 0.6F + i * 2.3F : i < 6 ? 1.2F + (i - 4) * 3 : 1.0F + (i - 6) * 2.6F), -on.d / 2 + 0.1F, b), a.set(on.up).negate(), on.s);
        }
        head.up.set(up);
        head.f.set(fwd);
        head.s.set(up).cross(fwd).normalize();
        head.o.set(spine[4]).add((up.x * 8 + fwd.x) * P, (up.y * 8 + fwd.y) * P, (up.z * 8 + fwd.z) * P);

        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? 1 : -1, odd = side == 0 ? 0 : 1;
            joint(thigh[side], shin[side], b.set(x * 2.1F * P, 0, 0), bone(THIGH, x, 0, 0, d), bone(SHIN, x, 0, 0, e));
            bone(FOOT, x, 0, 0, d);
            foot[side].hang(shin[side].at(0, -17, 0, b).sub(d.x * 2 * P, d.y * 2 * P, d.z * 2 * P), d, lat);
            chestBox.at(x * 6.6F, -1.2F + sob * 0.6F, 0, b);
            joint(upper[side], fore[side], b, bone(UPPER, x, odd * 0.05F, 0, d), bone(FORE, x, odd * 0.16F * (1 - kneel), odd * 0.05F, e));
            hand(side, x, odd, kneel);
        }
        // yere oturt
        float low = 0;
        for (Box t : boxes) low = Math.min(low, t.lowest());
        for (Box t : boxes) t.o.y -= low;
        for (Vector3f s : spine) s.y -= low;
        chestBox.at(0, -4, 0, chest);
        head.at(0, -4, 4, face);
        look.set(fwd);
    }

    private void trunk(Box t, int i, float over, float breath) {
        t.hang(b.set(spine[i + 1]).add(now[i].x * over * P, now[i].y * over * P, now[i].z * over * P), a.set(now[i]).negate(), lat);
        t.o.add(t.f.x * breath * 5 * P, t.f.y * breath * 5 * P, t.f.z * breath * 5 * P);
    }

    /** Uyluk ile baldır ya da üst kol ile ön kol. */
    private void joint(Box first, Box second, Vector3f root, Vector3f d0, Vector3f d1) {
        first.hang(root, d0, lat);
        second.hang(first.at(0, -first.h + 0.5F, 0, g), d1, first.s);
    }

    private void hand(int side, float x, float odd, float kneel) {
        Box arm = fore[side], palm = palms[side];
        Vector3f dir = bone(HAND, x, odd * 0.10F * (1 - kneel), 0, d), in = bone(PALM, x, 0, 0, e);
        in.sub(g.set(dir).mul(dir.dot(in))).normalize();
        // avucun içi f yönüne bakar
        palm.up.set(dir).negate();
        palm.f.set(in);
        palm.s.set(palm.up).cross(in).normalize();
        arm.at(0, -12.5F, 0, palm.o);
        float curl = 0.35F + 0.15F * sin(time * 0.07F + side * 2) * (0.3F + swell) + 0.30F * (1 - swell) + 0.25F * close - 0.35F * reach * (1 - close);
        for (int k = 0; k < 7; k++) {
            boolean thumb = k == 6, second = !thumb && k % 2 == 1;
            Box f = fingers[side * 7 + k];
            float turn = thumb ? 0.5F : curl * (second ? 2.1F : 0.8F), spread = thumb ? 0.9F * x : 0.10F * (k / 2 - 1);
            a.set(dir).mul(cos(turn)).add(in.x * sin(turn) + palm.s.x * spread, in.y * sin(turn) + palm.s.y * spread, in.z * sin(turn) + palm.s.z * spread).normalize();
            if (second) fingers[side * 7 + k - 1].at(0, -2.7F, 0, b);
            else palm.at(thumb ? 2.2F * x : (k / 2 - 1) * 2, thumb ? -0.6F : -2.7F, 0, b);
            f.hang(b, a, palm.s);
        }
    }

    private Vector3f bone(int i, float side, float y, float z, Vector3f to) {
        return to.set(now[i].x * side, now[i].y + y, now[i].z + z).normalize();
    }

    private float mouth() {
        float sing = clamp((swell - 0.50F) / 0.5F);
        return Math.max(stand * 0.5F, Math.max(sing * (0.75F + 0.25F * sin(time * 0.13F)), reach * (1 - close * 0.3F)));
    }

    // ---------------------------------------------------------------- deri
    /** Küpün altı yüzü; dokusu vanilla modellerindeki gibi açılır, kısalan küpün dokusu alttan kesilir. */
    private void box(Out out, Box b, float shade) {
        float x = b.w / 2, z = b.d / 2, l = b.len, u = b.u, v = b.v + b.d;
        side(out, b, -x, -z, -x, z, u, v, b.d, -1, 0, shade);
        side(out, b, -x, z, x, z, u + b.d, v, b.w, 0, 1, shade);
        side(out, b, x, z, x, -z, u + b.d + b.w, v, b.d, 1, 0, shade);
        side(out, b, x, -z, -x, -z, u + b.d * 2 + b.w, v, b.w, 0, -1, shade);
        flat(out, b, 0, 1, u + b.d, b.v, shade);
        flat(out, b, -l, -1, u + b.d + b.w, b.v, shade);
    }

    private void side(Out out, Box b, float x0, float z0, float x1, float z1, float u, float v, float wide, float nx, float nz, float shade) {
        n.set(b.s).mul(nx).add(b.f.x * nz, b.f.y * nz, b.f.z * nz);
        put(out, b.at(x0, 0, z0, q), u, v, shade, false);
        put(out, b.at(x0, -b.len, z0, q), u, v + b.len, shade, false);
        put(out, b.at(x1, -b.len, z1, q), u + wide, v + b.len, shade, false);
        put(out, b.at(x1, 0, z1, q), u + wide, v, shade, false);
    }

    private void flat(Out out, Box b, float y, float ny, float u, float v, float shade) {
        n.set(b.up).mul(ny);
        put(out, b.at(-b.w / 2, y, -b.d / 2, q), u, v, shade, false);
        put(out, b.at(-b.w / 2, y, b.d / 2, q), u, v + b.d, shade, false);
        put(out, b.at(b.w / 2, y, b.d / 2, q), u + b.w, v + b.d, shade, false);
        put(out, b.at(b.w / 2, y, -b.d / 2, q), u + b.w, v, shade, false);
    }

    private final Vector3f n = new Vector3f(), q = new Vector3f();

    private void put(Out out, Vector3f p, float u, float v, float shade, boolean bright) {
        float warm = bright ? 0 : 0.05F * swell; // şarkıyla ısınan renk
        out.at(p.x, p.y, p.z, n.x, n.y, n.z, u / ATLAS, v / ATLAS, Math.min(1, shade * (1 + warm * 0.5F)), shade * (1 - warm * 0.2F), shade * (1 - warm), bright);
    }

    // ---------------------------------------------------------------- yüz
    /** Kapalı gözler dokudadır; koro doluyken açılır ve altın gibi yanarlar. Ağız şarkıyla açılır. Hepsi piksel piksel. */
    private void features(Out out) {
        int gape = Math.round(mouth() * 2);
        if (gape > 0) pixels(out, -1, 1, 6, gape, 112, 20, 0.10F, false);
        eyes = Math.max(clamp((swell - 0.90F) / 0.07F), Math.max(stand, reach));
        if (eyes < 0.3F) return;
        float tall = reach > 0.5F ? 2 : 1; // tutunca faltaşı gibi
        for (int side = -1; side <= 1; side += 2) pixels(out, side > 0 ? 1 : -3, side > 0 ? 3 : -1, 5 - tall, tall, side > 0 ? 110 : 108, 20, 0.12F, true);
    }

    /** Yüzün üstünde, dokunun (u, v) yerinden okunan dikdörtgen; {@code top} başın tepesinden piksel. */
    private void pixels(Out out, float x0, float x1, float top, float tall, float u, float v, float lift, boolean bright) {
        n.set(head.f);
        float z = head.d / 2 + lift, wide = Math.min(2, x1 - x0);
        put(out, head.at(x0, -top, z, q), u, v, 1, bright);
        put(out, head.at(x0, -top - tall, z, q), u, v + Math.min(2, tall), 1, bright);
        put(out, head.at(x1, -top - tall, z, q), u + wide, v + Math.min(2, tall), 1, bright);
        put(out, head.at(x1, -top, z, q), u + wide, v, 1, bright);
    }

    // ---------------------------------------------------------------- tüyler
    private final Vector3f root = new Vector3f(), nrm = new Vector3f(), tan = new Vector3f(), wide = new Vector3f(), dir = new Vector3f(), across = new Vector3f();
    /** Tüy dokuları: ucu üstte. Uzun, orta, küçük; her birinden üç tane. */
    private static final int[][] SHEET = {{64, 0, 7, 8}, {88, 0, 5, 6}, {106, 0, 4, 5}};

    /** Deriyi delen kan lekesi, sonra ucu önde kayarak çıkan ve bedene yatan tüy. */
    private void plume(Out out, Plume p) {
        float grow = clamp((plumage * 1.02F - p.from) / 0.15F);
        if (grow <= 0) return;
        Box t = p.box;
        float x = p.x, y = -p.y;
        switch (p.face) {
            case 0 -> { t.at(x, y, t.d / 2, root); nrm.set(t.f); across.set(t.s); }
            case 1 -> { t.at(x, y, -t.d / 2, root); nrm.set(t.f).negate(); across.set(t.s); }
            case 2 -> { t.at(t.w / 2, y, x, root); nrm.set(t.s); across.set(t.f); }
            case 3 -> { t.at(-t.w / 2, y, x, root); nrm.set(t.s).negate(); across.set(t.f); }
            default -> { t.at(x, 0, p.y - t.d / 2, root); nrm.set(t.up); across.set(t.s); }
        }
        if (grow < 0.9F) { // delinen deri: tek piksel
            n.set(nrm);
            tan.set(nrm).cross(across);
            for (int i = 0; i < 4; i++) {
                float s = i < 2 ? -0.5F : 0.5F, r = i == 0 || i == 3 ? 0.5F : -0.5F;
                q.set(root).add((across.x * s + tan.x * r + nrm.x * 0.08F) * P, (across.y * s + tan.y * r + nrm.y * 0.08F) * P, (across.z * s + tan.z * r + nrm.z * 0.08F) * P);
                put(out, q, 114.2F + i / 2 * 0.5F, 20.2F + (i == 0 || i == 3 ? 0 : 0.5F), 1, false);
            }
        }
        // uca doğru yatar: kolda ele, gövdede aşağıya, kafada enseye
        tan.set(t.up).negate();
        if (t == head) {
            if (p.face == 1) tan.mul(0.8F);
            else tan.set(t.f).mul(-1).add(t.up.x * (p.face == 4 ? 0 : 0.35F), t.up.y * (p.face == 4 ? 0 : 0.35F), t.up.z * (p.face == 4 ? 0 : 0.35F));
        }
        float open = smooth(clamp((grow - 0.35F) / 0.65F)), quiver = (0.04F + 0.06F * swell) * sin(time * (0.7F + p.seed) + p.seed * 40) * (0.3F + swell);
        float lift = lerp(open, 1.25F, (t == head ? p.face == 4 ? 0.62F + 0.35F * p.seed : 0.36F : 0.24F) + 0.16F * p.seed) + quiver * open + limp * 0.35F * p.seed + 0.10F * swell;
        dir.set(tan).normalize().mul(cos(lift)).add(nrm.x * sin(lift), nrm.y * sin(lift), nrm.z * sin(lift)).normalize();
        across.rotateAxis((p.seed - 0.5F) * 0.24F, nrm.x, nrm.y, nrm.z);
        across.sub(tan.set(dir).mul(dir.dot(across))).normalize();
        quill(out, p.length * grow, (int) (p.seed * 3), 0.95F + 0.05F * p.seed);
    }

    private final Box blade = new Box(4, 12, 0.5F, 0, 0);

    /** Bedendeki tüy: yarım piksel kalınlığında bir küp, {@link #root}'tan {@link #dir} yönüne. */
    private void quill(Out out, float length, int variant, float shade) {
        Box b = blade;
        b.len = length;
        b.up.set(dir).negate();
        b.s.set(across);
        b.f.set(b.s).cross(b.up).normalize();
        b.o.set(root);
        float u = SHEET[2][0] + variant % 3 * SHEET[2][3], v = SHEET[2][1], x = b.w / 2, z = b.d / 2;
        for (int i = -1; i <= 1; i += 2) { // geniş yüzleri; ucu dokunun üstünde
            n.set(b.f).mul(i);
            put(out, b.at(-x, 0, z * i, q), u, v + length, shade, false);
            put(out, b.at(-x, -length, z * i, q), u, v, shade, false);
            put(out, b.at(x, -length, z * i, q), u + b.w, v, shade, false);
            put(out, b.at(x, 0, z * i, q), u + b.w, v + length, shade, false);
            n.set(b.s).mul(i); // ince yanları
            put(out, b.at(x * i, 0, -z, q), u + 1, v + length, shade * 0.94F, false);
            put(out, b.at(x * i, -length + 1, -z, q), u + 1, v + 1, shade * 0.94F, false);
            put(out, b.at(x * i, -length + 1, z, q), u + 2, v + 1, shade * 0.94F, false);
            put(out, b.at(x * i, 0, z, q), u + 2, v + length, shade * 0.94F, false);
        }
    }

    /** Kökü {@code from}'da tek yassı tüy; {@code length} piksellik uç kısmı görünür: uzadıkça derinin altından kayarak çıkar. */
    private void feather(Out out, Vector3f from, Vector3f way, Vector3f side, float length, int kind, int variant, float shade) {
        int[] s = SHEET[kind];
        float u = s[0] + variant % 3 * s[3], h = s[2] / 2.0F * P;
        n.set(side).cross(way);
        // ışığı alttan almasın: iki yüzü de aydınlık
        n.set(n.x * 0.6F, Math.abs(n.y) * 0.7F + 0.5F, n.z * 0.6F).normalize();
        for (int i = 0; i < 4; i++) {
            float x = i < 2 ? -h : h, l = i == 1 || i == 2 ? length * P : 0;
            q.set(from).add(side.x * x + way.x * l, side.y * x + way.y * l, side.z * x + way.z * l);
            put(out, q, u + (i < 2 ? 0 : s[2]), l > 0 ? s[1] : s[1] + length, shade, false);
        }
    }

    // ---------------------------------------------------------------- kanatlar
    private void wings(Out out) {
        float wrap = smooth(close);
        for (int k = 0; k < PAIRS.length; k++) {
            float[] w = PAIRS[k];
            float grown = k == 0 ? 0.52F + 0.48F * smooth(plumage) : smooth(clamp((plumage - w[2]) / 0.24F));
            if (k < 3) grown = Math.max(grown, stand);
            if (grown < 0.02F) continue;
            float open = smooth(clamp((swell - 0.30F - k * 0.05F) / 0.42F));
            open = Math.max(open, Math.max(reach, k > 2 ? stand * 0.8F : 0));
            for (int s = 0; s < 2; s++) {
                float side = s == 0 ? 1 : -1, lag = beat - k * 0.35F, idle = 0.045F * sin(time * 0.05F + k * 1.9F + s) + 0.07F * swell * sin(time * (0.16F + k * 0.02F) + k * 2.3F + s * 0.7F);
                spineAt(w[0], side, root);
                // kapalı: sırttan aşağı, pelerin gibi. Açık: yana ve yukarı.
                tan.set(side * (0.34F + 0.05F * k), -0.90F, -0.30F + 0.05F * k).normalize();
                wide.set(-side * 0.34F, -0.10F, -0.93F);
                float rise = w[3] + idle;
                a.set(side * cos(rise), sin(rise), -w[4]).normalize();
                b.set(side * sin(rise), -cos(rise), -0.40F);
                if (limp > 0) { // yere serilmiş
                    a.set(side * 0.80F, -0.58F, -0.25F + 0.40F * sin(k * 2.7F + s)).normalize();
                    b.set(side * 0.2F, -0.30F, -0.92F);
                    open = Math.max(open, limp * (0.55F + 0.35F * sin(k * 1.7F + s * 2)));
                }
                tan.lerp(a, open).normalize();
                wide.lerp(b, open);
                float length = w[1] * grown, flex = 0.35F + 0.25F * (1 - open), curl = 0;
                if (reach > 0) { // kurbanı içine alır: iki yandan öne kapanır
                    a.set(side * 0.95F, lerp(wrap, 0.45F - 0.15F * k, 0.02F - 0.05F * k), lerp(wrap, 0.10F, 0.34F)).normalize();
                    b.set(0, -0.95F, -0.30F * (1 - wrap));
                    tan.lerp(a, reach).normalize();
                    wide.lerp(b, reach);
                    flex = lerp(reach * wrap, flex, 0);
                    curl = reach * wrap * (3.0F - 0.10F * k + 0.12F * s);
                    length *= 1 + 0.22F * wrap;
                }
                if (stand > 0 && k < 3) {
                    float lift = lerp(flying, 0.80F - k * 0.5F, 0.30F - k * 0.28F + 0.80F * cos(lag));
                    lift = lerp(falling, lift, 1.25F - k * 0.2F);
                    a.set(side * cos(lift), sin(lift), -0.22F - k * 0.12F).normalize();
                    b.set(side * sin(lift) * 0.6F * (1 - flying), -0.35F - 0.35F * (1 - flying), -1 + 0.4F * (1 - flying));
                    tan.lerp(a, stand).normalize();
                    wide.lerp(b, stand);
                    flex = lerp(stand, flex, lerp(flying, 0.35F, 0.55F * sin(lag) + 0.15F));
                    length = lerp(stand, length, 3.3F - k * 0.5F);
                }
                if (stand < 1) { // duvara ve tavana sığsın
                    float room = side > 0 ? right : left, fit = 1;
                    float span = Math.abs(tan.x) * length * (1 - 0.6F * wrap * reach);
                    if (span > room) fit = Math.min(fit, room / span);
                    if (tan.y > 0 && root.y + tan.y * length > above) fit = Math.min(fit, Math.max(0.25F, (above - root.y) / (tan.y * length)));
                    length *= lerp(stand, fit, 1);
                }
                wing(out, side, length / P, open, flex, curl, 0.97F - k * 0.035F, stand < 0.5F);
            }
        }
    }

    /** Sırtında, omurganın yanındaki yer; {@code at}: 0 leğenin altı, 3 boynun kökü. */
    private void spineAt(float at, float side, Vector3f to) {
        Box t = at < 1 ? pelvis : at < 2 ? belly : chestBox;
        t.at(side * 1.8F, -(1 - (at - (int) at)) * 7, -t.d / 2 + 0.6F, to);
    }

    private final Vector3f from = new Vector3f(), bw = new Vector3f(), bn = new Vector3f(), bd = new Vector3f();
    private final Vector3f[] joints = vectors(SHARE.length + 1);

    /**
     * Kökü {@link #root}, uzanışı {@link #tan}, uçma tüylerinin yönü {@link #wide} olan kanat: dört küpten kemik, altına
     * dizilmiş yassı tüyler. {@code open}: 0 iken tüyler kemiğe toplanır, 1 iken yelpaze gibi açılır. {@code curl}: boyunca
     * içeri kıvrıldığı açı (sarılırken). Yere değen tüy yerde sürünür.
     */
    private void wing(Out out, float side, float length, float open, float flex, float curl, float shade, boolean floor) {
        wide.sub(d.set(tan).mul(tan.dot(wide))).normalize();
        nrm.set(wide).cross(tan).normalize();
        // dışa bakan yüz: sırttan uzağa
        d.set(root).sub(spine[2]).add(side * 0.05F, 0.05F, 0);
        if (curl > 0.01F ? nrm.z > 0 : nrm.dot(d) < 0) nrm.negate(); // sarılırken hep öne kıvrılır
        float bones = length * 0.58F, flat = open * (1 - clamp(curl / 3) * 0.8F);
        int count = Math.max(4, Math.min(14, Math.round(bones / 3.2F))), next = 0;
        joints[0].set(root);
        for (int i = 0; i < SHARE.length; i++) {
            float turn = curl * (i + 0.6F) / SHARE.length + flex * 0.45F * i / SHARE.length, bend = BREAK[i] * flat, len = bones * SHARE[i];
            // düzlem içinde kırıl, sonra içeri kıvrıl
            a.set(tan).mul(cos(bend)).add(wide.x * sin(bend), wide.y * sin(bend), wide.z * sin(bend));
            bw.set(wide).mul(cos(bend)).sub(tan.x * sin(bend), tan.y * sin(bend), tan.z * sin(bend));
            bd.set(a).mul(cos(turn)).sub(nrm.x * sin(turn), nrm.y * sin(turn), nrm.z * sin(turn)).normalize();
            bn.set(nrm).mul(cos(turn)).add(a.x * sin(turn), a.y * sin(turn), a.z * sin(turn)).normalize();
            if (floor && joints[i].y + bd.y * len * P < 1.2F * P) ground(joints[i], bd, len);
            joints[i + 1].set(joints[i]).add(bd.x * len * P, bd.y * len * P, bd.z * len * P);
            wingBone.up.set(bd).negate();
            wingBone.f.set(bn);
            wingBone.s.set(wingBone.up).cross(bn).normalize();
            wingBone.o.set(joints[i]);
            wingBone.len = Math.min(wingBone.h, len + 0.6F);
            box(out, wingBone, shade);
            float before = i == 0 ? 0 : i == 1 ? SHARE[0] : i == 2 ? SHARE[0] + SHARE[1] : 1 - SHARE[3];
            while (next < count && (next + 0.5F) / count <= before + SHARE[i] + 1e-4F) {
                float s = (next + 0.5F) / count;
                from.set(joints[i]).add(bd.x * (s - before) * bones * P, bd.y * (s - before) * bones * P, bd.z * (s - before) * bones * P);
                float fan = lerp(open, 0.22F, 1) * lerp(smooth(s), 1.70F, 0.22F) + 0.03F * sin(time * 0.09F + next * 1.7F) * (0.4F + swell);
                if (curl > 0) fan = lerp(clamp(curl / 3), fan, 1.50F); // sarılırken perde gibi aşağı sarkar
                float tone = shade * (next % 2 == 0 ? 1 : 0.955F);
                fanned(out, fan, 0, length * lerp(smooth(s), 0.36F, 0.50F), length > 44 ? 0 : 1, next, tone * 0.97F, floor);
                fanned(out, fan * 0.92F, 0.9F, length * lerp(s, 0.17F, 0.24F), length > 44 ? 1 : 2, next + 1, tone, floor);
                fanned(out, fan * 0.92F, -0.9F, length * lerp(s, 0.17F, 0.24F), length > 44 ? 1 : 2, next + 2, tone, floor);
                next++;
            }
        }
    }

    /** Kemiğin {@link #from} noktasından, kemik yönünden {@code angle} kadar geriye açılan tüy. */
    private void fanned(Out out, float angle, float lift, float length, int kind, int variant, float shade, boolean floor) {
        dir.set(bd).mul(cos(angle)).add(bw.x * sin(angle), bw.y * sin(angle), bw.z * sin(angle)).normalize();
        e.set(from).add(bn.x * lift * P, bn.y * lift * P, bn.z * lift * P);
        if (floor && e.y + dir.y * length * P < 0.3F * P) ground(e, dir, length);
        // hafifçe yan yatar: komşusunun üstüne kiremit gibi biner
        across.set(bn).cross(dir).normalize().rotateAxis(0.16F, dir.x, dir.y, dir.z);
        feather(out, e, dir, across, length, kind, variant, shade);
    }

    /** Ucu yerin altına inen parçayı yere yatırır. */
    private void ground(Vector3f at, Vector3f way, float length) {
        at.y = Math.max(at.y, 0.3F * P);
        way.y = Math.max(-1, (0.3F * P - at.y) / (length * P));
        float flat = (float) Math.sqrt(way.x * way.x + way.z * way.z), need = (float) Math.sqrt(Math.max(0, 1 - way.y * way.y));
        if (flat < 1e-4F) way.z = -need;
        else {
            way.x *= need / flat;
            way.z *= need / flat;
        }
    }

    // ---------------------------------------------------------------- hesap
    private static final float PI = (float) Math.PI, TAU = PI * 2;

    private static Vector3f[] vectors(int n) {
        Vector3f[] v = new Vector3f[n];
        for (int i = 0; i < n; i++) v[i] = new Vector3f();
        return v;
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    private static float clamp(float t) {
        return Math.max(0, Math.min(1, t));
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float bell(float x, float wide) {
        return (float) Math.exp(-x * x / (2 * wide * wide));
    }

    private static float pulse(float t, float at) {
        return bell(t - at, 2.2F);
    }
}
