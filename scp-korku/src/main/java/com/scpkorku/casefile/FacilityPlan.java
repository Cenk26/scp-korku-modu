package com.scpkorku.casefile;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Yer altındaki tesisin kat planı (kullanıcının kararı: gizli, keşfedilecek bir yer; SCP: Containment Breach gibi
 * bölgelere ayrılmış). Tek kattır; odaların dışında kalan yer toprak ve taştır. Odaları {@link FacilityBuilder#excavate}
 * açar ve kaplar, eşyaları {@link FacilityMainPiece} koyar.
 *
 * <ul>
 *   <li><b>Giriş bölgesi</b> (önde): yüzeye çıkan merdiven, kontrol holü, ofisler, vaka odası (pano), güvenlik, revir.</li>
 *   <li><b>Kontrol noktası</b>: holün arkasında; solu hafif, sağı ağır muhafaza bölgesine açılır.</li>
 *   <li><b>Hafif muhafaza</b> (sol, sarı): yedi muhafaza birimi, D sınıfı koğuşu, test odası, depo.</li>
 *   <li><b>Ağır muhafaza</b> (sağ, kırmızı): yedi büyük birim (biri SCP-575'in), jeneratör, elektrik, atık yakma, nöbet yeri.</li>
 * </ul>
 * SCP'ler hapishane hücresinde yan yana tutulmaz (kullanıcının uyarısı): her birim koridordan ayrı bir kapıyla girilen
 * bir gözlem odası ve onun arkasındaki hücreden oluşur. Arka uçta iki bölgeyi dar bir bakım tüneli birleştirir.
 *
 * <p>Koordinat: x 0-154, z 0-129; z=0 merdivenin tarafıdır. Verilen sınırlar odanın içidir, duvarlar aradaki boşluktur.</p>
 */
final class FacilityPlan {
    static final int W = 155, D = 130;

    /** Odanın görünüşü. Duvardaki renkli şerit hangi bölümde olunduğunu söyler. */
    enum Style {
        ADMIN(Blocks.LIGHT_GRAY_CONCRETE, Blocks.CYAN_TERRACOTTA, Blocks.SMOOTH_STONE, Blocks.POLISHED_ANDESITE),
        LIGHT(Blocks.LIGHT_GRAY_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.SMOOTH_STONE, Blocks.POLISHED_ANDESITE),
        CLEAN(Blocks.WHITE_CONCRETE, Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.POLISHED_DIORITE, Blocks.SMOOTH_QUARTZ),
        TECH(Blocks.GRAY_CONCRETE, Blocks.ORANGE_TERRACOTTA, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES),
        HEAVY(Blocks.GRAY_CONCRETE, Blocks.RED_CONCRETE, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_DEEPSLATE),
        CELL(Blocks.LIGHT_GRAY_CONCRETE, Blocks.LIGHT_GRAY_CONCRETE, Blocks.SMOOTH_STONE, Blocks.SMOOTH_STONE),
        /** Kapı: eşiği sarı siyah, çerçevesi koyu. */
        DOOR(Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE, Blocks.YELLOW_CONCRETE, Blocks.BLACK_CONCRETE);

        final Block wall, stripe, floorA, floorB;

        Style(Block wall, Block stripe, Block floorA, Block floorB) {
            this.wall = wall;
            this.stripe = stripe;
            this.floorA = floorA;
            this.floorB = floorB;
        }
    }

    /** Merdiven boşluğunun köşesi (iç 11x11). */
    static final int SHAFT_X = 69, SHAFT_Z = 1;

    /**
     * Hafif muhafaza birimleri: {x, z, yön}. Hücre (içi 7x7x5) x..x+6, z..z+6; yön gözlem odasının hücreye göre
     * tarafı (+1 doğuda, -1 batıda). Gözlem odası 5 blok, ortadaki duvarda kapı ve cam.
     */
    static final int[][] LIGHT = {{8, 52, 1}, {8, 68, 1}, {8, 108, 1}, {59, 54, -1}, {59, 70, -1}, {59, 86, -1}, {59, 102, -1}};
    /** Ağır muhafaza birimleri: {x, z, yön}; hücre 9x9x6, kontrol odası 6 blok ve yükseltilmiş. */
    static final int[][] HEAVY = {{83, 54, 1}, {83, 72, 1}, {145, 54, -1}, {145, 72, -1}, {145, 90, -1}, {145, 108, -1}};
    /** SCP-575'in birimi: ağırdaki sıradan bir birim, hücresi kalsiyumdan ve daha küçük (içi 7x7x5, kapan sınırı). */
    static final int[] SCP575 = {85, 91, 1};

    static final FacilityPlan PLAN = plan();

    private final int[][] height = new int[W][D];
    private final Style[][] style = new Style[W][D];
    private final boolean[][] keep = new boolean[W][D];

    private static boolean outside(int x, int z) {
        return x < 0 || z < 0 || x >= W || z >= D;
    }

    /** Döşemenin üstündeki boş blok sayısı; oda değilse 0. */
    int height(int x, int z) {
        return outside(x, z) ? 0 : height[x][z];
    }

    Style style(int x, int z) {
        return style[x][z];
    }

    /** Buraya sütun ya da moloz konmasın: hücre önü, kapı ağzı. */
    boolean keepClear(int x, int z) {
        return outside(x, z) || keep[x][z];
    }

    private void room(int x0, int z0, int x1, int z1, int h, Style s) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (height[x][z] >= h) continue;
                height[x][z] = h;
                style[x][z] = s;
            }
        }
    }

    private void door(int x0, int z0, int x1, int z1, int h) {
        room(x0, z0, x1, z1, h, Style.DOOR);
        keep(x0 - 1, z0 - 2, x1 + 1, z1 + 2);
        keep(x0 - 2, z0 - 1, x1 + 2, z1 + 1);
    }

    private void keep(int x0, int z0, int x1, int z1) {
        for (int x = Math.max(0, x0); x <= Math.min(W - 1, x1); x++) {
            for (int z = Math.max(0, z0); z <= Math.min(D - 1, z1); z++) keep[x][z] = true;
        }
    }

    private static FacilityPlan plan() {
        FacilityPlan p = new FacilityPlan();
        Style A = Style.ADMIN, L = Style.LIGHT, H = Style.HEAVY, T = Style.TECH, C = Style.CLEAN;
        // ---- Giriş bölgesi
        p.room(SHAFT_X, SHAFT_Z, SHAFT_X + 10, SHAFT_Z + 10, 6, A); // merdivenin dibi
        p.door(73, 12, 75, 13, 4);
        p.room(58, 14, 90, 30, 9, A); // kontrol holü
        p.door(56, 20, 57, 24, 4);
        p.room(8, 20, 55, 24, 5, A); // batı koridoru
        p.room(10, 6, 22, 18, 5, A); // müdür
        p.door(15, 19, 16, 19, 3);
        p.room(25, 6, 37, 18, 5, A); // arşiv
        p.door(30, 19, 31, 19, 3);
        p.room(40, 6, 53, 18, 5, A); // vaka odası: pano burada
        p.door(46, 19, 47, 19, 3);
        p.room(10, 26, 31, 38, 5, A); // yatakhane
        p.door(20, 25, 21, 25, 3);
        p.room(34, 26, 55, 38, 5, A); // yemekhane
        p.door(44, 25, 45, 25, 3);
        p.door(91, 20, 92, 24, 4);
        p.room(93, 20, 141, 24, 5, A); // doğu koridoru
        p.room(95, 6, 108, 18, 5, H); // güvenlik
        p.door(101, 19, 102, 19, 3);
        p.room(111, 6, 124, 18, 5, C); // revir
        p.door(117, 19, 118, 19, 3);
        p.room(127, 6, 140, 18, 5, T); // telsiz
        p.door(133, 19, 134, 19, 3);
        p.room(95, 26, 112, 38, 5, T); // sunucular
        p.door(103, 25, 104, 25, 3);
        p.room(115, 26, 140, 38, 7, T); // ambar
        p.door(127, 25, 128, 25, 3);

        // ---- Kontrol noktası
        p.door(72, 31, 76, 32, 5);
        p.room(72, 33, 76, 38, 6, A);
        p.door(72, 39, 76, 39, 5);
        p.room(62, 40, 86, 52, 7, A);
        p.door(60, 44, 61, 48, 5);
        p.door(87, 44, 88, 48, 5);

        // ---- Hafif muhafaza
        p.room(4, 44, 59, 48, 5, L);
        p.room(22, 49, 25, 123, 5, L); // A kolu
        p.room(48, 49, 51, 123, 5, L); // B kolu
        p.room(4, 124, 51, 127, 5, L); // arka koridor
        for (int[] u : LIGHT) light(p, u[0], u[1], u[2]);
        p.room(3, 80, 20, 100, 5, L); // D sınıfı koğuşu
        p.door(21, 88, 21, 90, 3);
        p.room(27, 52, 46, 72, 8, C); // test odası
        p.door(26, 60, 26, 62, 3);
        p.room(27, 74, 46, 80, 5, C); // gözlem kabini, test odasına camla bakar
        p.door(47, 76, 47, 78, 3);
        p.room(27, 86, 46, 120, 7, T); // depo
        p.door(26, 100, 26, 102, 3);
        p.door(47, 110, 47, 112, 3);
        p.room(52, 125, 99, 127, 3, T); // bakım tüneli

        // ---- Ağır muhafaza
        p.room(89, 44, 150, 48, 6, H);
        p.room(100, 49, 104, 121, 6, H); // C kolu
        p.room(132, 49, 136, 121, 6, H); // D kolu
        p.room(100, 122, 136, 126, 6, H); // arka koridor
        for (int[] u : HEAVY) heavy(p, u[0], u[1], u[2]);
        p.room(SCP575[0], SCP575[1], SCP575[0] + 6, SCP575[1] + 6, 5, Style.CELL);
        p.room(93, 90, 98, 98, 9, H); // 575'in kontrol odası
        p.door(99, 96, 99, 97, 3);
        p.room(106, 54, 130, 80, 12, T); // jeneratör
        p.door(105, 66, 105, 68, 4);
        p.door(131, 60, 131, 62, 4);
        p.room(106, 86, 117, 100, 5, T); // elektrik
        p.door(105, 92, 105, 93, 3);
        p.room(120, 86, 130, 100, 6, H); // atık yakma
        p.door(131, 92, 131, 93, 3);
        p.room(106, 106, 130, 118, 5, H); // nöbet yeri
        p.door(105, 110, 105, 111, 3);
        p.door(131, 112, 131, 113, 3);
        return p;
    }

    /**
     * Yeni küçük tesisin taslağı (kullanıcı, 2026-12-21: beş hücre, 575 en zoru olarak koridorun sonunda). Merdivenin
     * dibinden tek koridor; iki yanında ikişer birim; sonunda 575'in kontrol odası ve hücresi. Eşyaları
     * {@link TesisTaslak} koyar.
     */
    static FacilityPlan small() {
        FacilityPlan p = new FacilityPlan();
        p.room(SHAFT_X, SHAFT_Z, SHAFT_X + 10, SHAFT_Z + 10, 6, Style.ADMIN); // merdivenin dibi
        p.door(73, 12, 75, 13, 4);
        p.room(72, 14, 76, 33, 5, Style.LIGHT); // koridor
        for (int z : new int[]{15, 24}) {
            light(p, 58, z, 1);
            light(p, 84, z, -1);
        }
        p.door(73, 34, 75, 34, 3);
        p.room(69, 35, 79, 38, 5, Style.HEAVY); // 575'in kontrol odası
        p.room(71, 40, 77, 46, 5, Style.CELL); // 575'in hücresi
        return p;
    }

    /** Hafif birim: hücre, ortak duvar, gözlem odası, koridora açılan kapı. */
    private static void light(FacilityPlan p, int x, int z, int side) {
        p.room(x, z, x + 6, z + 6, 5, Style.CELL);
        int ox = side > 0 ? x + 8 : x - 6; // gözlem odasının ilk x'i (5 blok)
        p.room(ox, z, ox + 4, z + 6, 4, Style.LIGHT);
        int door = side > 0 ? ox + 5 : ox - 1;
        p.door(door, z + 2, door, z + 4, 3);
    }

    /** Ağır birim: hücre, ortak duvar (cam ve kapı), yükseltilmiş kontrol odası, koridora açılan kapı. */
    private static void heavy(FacilityPlan p, int x, int z, int side) {
        p.room(x, z, x + 8, z + 8, 6, Style.CELL);
        int ox = side > 0 ? x + 10 : x - 7; // kontrol odasının ilk x'i (6 blok)
        p.room(ox, z, ox + 5, z + 8, 9, Style.HEAVY);
        int door = side > 0 ? ox + 6 : ox - 1;
        p.door(door, z + 6, door, z + 7, 3);
    }
}
