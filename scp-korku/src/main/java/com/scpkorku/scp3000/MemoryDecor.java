package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import com.scpkorku.scp3000.MemoryPersonEntity.Look;
import com.scpkorku.scp3000.MemoryPersonEntity.Pose;
import com.scpkorku.scp3000.MemoryPropBlock.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/**
 * Anıların dekoru ({@link MemoryScenes}): odalar {@link MemoryWallBlock}, eşyalar {@link MemoryPropBlock}, pencerelerin
 * dışında bahçe ya da gece; ve içindeki insanlar. Konumlar anının köşesine göre. Eşyanın yönü önünün baktığı taraftır:
 * kuzey duvarına asılan güneye bakar.
 */
final class MemoryDecor {
    private MemoryDecor() {}

    // ------------------------------------------------------------------ insanlar

    static void people(ServerLevel level, MemoryScenes.Scene scene, BlockPos o, ServerPlayer player, RandomSource random) {
        Cast c = new Cast(level, Vec3.atLowerCornerOf(o));
        switch (scene) {
            case SCHOOL -> {
                c.add(4.6, 0.0, 0.85, 180.0F, Pose.WRITE, Look.TEACHER);
                Look[] pupils = {Look.BOY1, Look.GIRL1, Look.BOY2, Look.GIRL2, Look.BOY3, Look.GIRL3};
                int i = random.nextInt(6);
                for (int row : new int[]{4, 6, 8}) {
                    for (int col : new int[]{2, 5, 8, 11}) {
                        if (col == 8 && row == 6) continue;
                        c.add(col + 0.5, 0.375, row + 1.45, 180.0F, i % 5 == 0 ? Pose.DOZE : Pose.EAT, pupils[i++ % 6]);
                    }
                }
            }
            case CRIB -> {
                // Beşiğin ayak ucunda, iki köşede iki dev: üstüne eğilmişler (başını çevirmeden de görünürler).
                c.add(2.4, 0.0, 2.3, -40.0F, Pose.LEAN, Look.MOTHER, 2.0F);
                c.add(6.7, 0.0, 2.3, 42.0F, Pose.LEAN, Look.FATHER, 2.1F);
            }
            case FUNERAL -> {
                MemoryPersonEntity.spawn(level, c.o.add(5.5, 0.57, 2.5), 180.0F, Pose.LIE, Look.FORMAL1).self(player);
                c.add(3.3, 0.0, 3.6, 215.0F, Pose.MOURN, Look.MOURNER3);
                c.add(7.7, 0.0, 3.5, 145.0F, Pose.MOURN, Look.MOURNER2);
                c.add(3.0, 0.0, 5.2, 200.0F, Pose.MOURN, Look.MOURNER1);
                c.add(8.2, 0.0, 5.0, 160.0F, Pose.MOURN, Look.MOURNER5);
                Look[] looks = {Look.MOURNER4, Look.MOURNER1, Look.MOURNER5, Look.MOURNER2, Look.MOURNER3};
                double[][] at = {{1.5, 7}, {3.4, 7}, {7.6, 7}, {9.4, 9}, {2.5, 9}, {8.4, 11}, {1.6, 11}, {3.4, 13}, {7.7, 15}};
                for (int i = 0; i < at.length; i++) c.add(at[i][0], 0.47, at[i][1] + 0.45, 180.0F, i % 3 == 1 ? Pose.SIT : Pose.DOZE, looks[i % 5]);
            }
            case DINNER -> {
                c.add(4.5, 0.49, 1.5, 0.0F, Pose.SIT, Look.GRANDPA);
                c.add(3.45, 0.49, 3.5, -90.0F, Pose.EAT, Look.DAD);
                c.add(3.45, 0.49, 5.5, -90.0F, Pose.EAT, Look.MOM);
                c.add(5.55, 0.49, 3.5, 90.0F, Pose.EAT, Look.GRANDMA);
                c.add(5.5, 0.6, 5.5, 90.0F, Pose.EAT, Look.KID);
            }
            case SHORE -> {
                c.add(-6.6, 0.0, 11.2, 12.0F, Pose.STAND, Look.SHORE2);
                c.add(-4.9, 0.0, 11.6, -8.0F, Pose.STAND, Look.SHORE1);
                c.add(4.4, 0.0, 11.3, 5.0F, Pose.STAND, Look.SHORE3);
                c.add(-3.5, 0.03, 6.4, 0.0F, Pose.SIT, Look.SHORE4);
                c.add(13.5, 0.55, 30.5, 0.0F, Pose.STAND, Look.SHORE1);
                // Biri göğsüne kadar suda.
                c.add(1.5, -1.6, 21.5, 0.0F, Pose.STAND, Look.SHORE4);
            }
            case HOSPITAL -> {
                c.add(2.7, 0.0, 3.5, -78.0F, Pose.OPERATE, Look.SURGEON1);
                c.add(6.3, 0.0, 3.7, 80.0F, Pose.OPERATE, Look.SURGEON2);
                c.add(4.6, 0.0, 1.9, 0.0F, Pose.STAND, Look.NURSE);
                c.add(7.4, 0.0, 1.8, 40.0F, Pose.STAND, Look.SURGEON2);
            }
            case TRAIN -> {
                c.add(3.45, 0.475, 0.5, 90.0F, Pose.DOZE, Look.TRAVELLER1);
                c.add(3.45, 0.475, 1.5, 90.0F, Pose.KNIT, Look.TRAVELLER2);
                c.add(3.45, 0.475, 2.5, 90.0F, Pose.SIT, Look.SOLDIER);
                c.add(0.55, 0.475, 2.5, -90.0F, Pose.DOZE, Look.MOURNER4);
                c.add(1.7, 0.0, 3.45, 180.0F, Pose.STAND, Look.CONDUCTOR);
            }
            case STAGE -> {
                Look[] looks = {Look.FORMAL1, Look.GOWN1, Look.FORMAL2, Look.GOWN2, Look.FORMAL3, Look.GOWN3, Look.MOURNER2, Look.DAD, Look.MOURNER5, Look.GRANDPA};
                int i = random.nextInt(10);
                for (int row = 0; row < 5; row++) {
                    for (int x = 1; x <= 15; x++) {
                        if (x == 8 || random.nextInt(9) == 0) continue;
                        c.add(x + 0.5, 0.43 + (row > 2 ? 1 : 0), 8.45 + row * 2, 180.0F, Pose.CLAP, looks[(i += 1 + random.nextInt(2)) % 10]);
                    }
                }
            }
            case HEARTH -> {
                c.add(0.6, 0.47, 2.5, -90.0F, Pose.KNIT, Look.GRANDMA);
                c.add(6.4, 0.47, 2.5, 90.0F, Pose.DOZE, Look.GRANDPA);
                c.add(2.1, 0.03, 3.3, -150.0F, Pose.SIT, Look.KID);
                c.add(5.1, 0.0, 1.0, 60.0F, Pose.STAND, Look.MOM);
            }
            case WEDDING -> {
                c.add(8.5, 0.0, 4.75, 0.0F, Pose.OFFER, Look.BRIDE);
                Look[][] pairs = {{Look.FORMAL1, Look.GOWN1}, {Look.FORMAL3, Look.GOWN3}, {Look.FORMAL2, Look.GOWN2}, {Look.DAD, Look.MOM}};
                double[][] at = {{4.2, 6.2}, {12.9, 6.6}, {5.2, 10.4}, {11.8, 10.8}};
                for (int i = 0; i < 4; i++) {
                    float yaw = random.nextInt(4) * 90 + 20;
                    double dx = -Math.sin(Math.toRadians(yaw)) * 0.36, dz = Math.cos(Math.toRadians(yaw)) * 0.36;
                    c.add(at[i][0] - dx, 0.0, at[i][1] - dz, yaw, Pose.DANCE, pairs[i][0]);
                    c.add(at[i][0] + dx, 0.0, at[i][1] + dz, yaw + 180.0F, Pose.DANCE, pairs[i][1]);
                }
                c.add(2.5, 0.0, 2.6, -60.0F, Pose.STAND, Look.GRANDPA);
                c.add(1.7, 0.0, 3.6, -70.0F, Pose.STAND, Look.GRANDMA);
                c.add(14.6, 0.0, 3.2, 60.0F, Pose.STAND, Look.FORMAL2);
                c.add(13.4, 0.0, 2.2, 50.0F, Pose.STAND, Look.KID);
            }
        }
    }

    private record Cast(ServerLevel level, Vec3 o) {
        void add(double x, double y, double z, float yaw, Pose pose, Look look) {
            add(x, y, z, yaw, pose, look, 1.0F);
        }

        void add(double x, double y, double z, float yaw, Pose pose, Look look, float scale) {
            MemoryPersonEntity.spawn(level, o.add(x, y, z), yaw, pose, look, scale);
        }
    }

    // ------------------------------------------------------------------ yapılar

    static void build(ServerLevel level, MemoryScenes.Scene scene, BlockPos o) {
        Builder b = new Builder(level, o);
        b.fill(-34, -4, -14, 34, 13, 64, Blocks.AIR.defaultBlockState());
        switch (scene) {
            case SCHOOL -> school(b);
            case CRIB -> crib(b);
            case FUNERAL -> funeral(b);
            case DINNER -> dinner(b);
            case SHORE -> shore(b);
            case HOSPITAL -> hospital(b);
            case TRAIN -> train(b);
            case STAGE -> stage(b);
            case HEARTH -> hearth(b);
            case WEDDING -> wedding(b);
        }
    }

    private static final MemoryWallBlock.Kind FLOOR_DARK = MemoryWallBlock.Kind.FLOOR_DARK, CEILING = MemoryWallBlock.Kind.CEILING;

    private static BlockState wall(MemoryWallBlock.Kind kind) {
        return ModRegistry.MEMORY_WALL.get().defaultBlockState().setValue(MemoryWallBlock.KIND, kind);
    }

    private static void school(Builder b) {
        b.garden(14, 34, -10, 22);
        b.room(0, 0, 12, 10, 5, MemoryWallBlock.Kind.FLOOR_LIGHT, MemoryWallBlock.Kind.PLASTER_WHITE, CEILING);
        b.walls(0, 0, 12, 10, 0, 0, wall(MemoryWallBlock.Kind.SCHOOL_BASE));
        b.walls(0, 0, 12, 10, 1, 1, wall(MemoryWallBlock.Kind.SCHOOL_PAINT));
        for (int z : new int[]{1, 2, 4, 5, 7, 8}) {
            for (int y = 1; y <= 3; y++) b.prop(13, y, z, Kind.WINDOW_DAY, WEST);
            b.prop(12, 0, z, Kind.RADIATOR, WEST);
        }
        for (int z : new int[]{0, 3, 6, 9}) for (int y = 1; y <= 3; y++) b.prop(12, y, z, Kind.CURTAIN, WEST);
        b.prop(6, 1, 0, Kind.BOARD, SOUTH);
        b.prop(6, 3, 0, Kind.PORTRAIT, SOUTH);
        b.prop(9, 3, 0, Kind.CLOCK, SOUTH);
        b.prop(2, 1, 0, Kind.MAP, SOUTH);
        b.prop(10, 0, 2, Kind.TEACHER_DESK, SOUTH);
        b.set(0, 0, 1, wall(MemoryWallBlock.Kind.BOOKCASE));
        b.prop(0, 1, 1, Kind.GLOBE, EAST);
        b.fill(0, 0, 10, 12, 1, 10, wall(MemoryWallBlock.Kind.BOOKCASE));
        b.prop(3, 2, 10, Kind.GLOBE, NORTH);
        b.prop(8, 2, 10, Kind.BOUQUET, NORTH);
        b.prop(0, 2, 4, Kind.PORTRAIT, EAST);
        b.prop(0, 2, 7, Kind.PORTRAIT, EAST);
        for (int col : new int[]{2, 5, 8, 11}) {
            for (int row : new int[]{4, 6, 8}) {
                b.prop(col, 0, row, Kind.DESK, NORTH);
                b.prop(col, 0, row + 1, Kind.BENCH, NORTH);
            }
        }
        b.lights(0, 0, 12, 10, 4, 12);
    }

    private static void crib(Builder b) {
        b.garden(-10, 20, -14, -3);
        b.room(0, 0, 8, 8, 6, MemoryWallBlock.Kind.FLOOR_LIGHT, MemoryWallBlock.Kind.WALLPAPER_BLUE, CEILING);
        b.walls(0, 0, 8, 8, 0, 0, wall(MemoryWallBlock.Kind.WAINSCOT));
        for (int x = 3; x <= 5; x++) for (int y = 2; y <= 4; y++) b.prop(x, y, -1, Kind.WINDOW_DAY, SOUTH);
        for (int y = 1; y <= 4; y++) {
            b.prop(2, y, 0, Kind.CURTAIN_ROSE, SOUTH);
            b.prop(6, y, 0, Kind.CURTAIN_ROSE, SOUTH);
        }
        b.prop(4, -1, 5, Kind.RUG_BLUE, NORTH);
        // Beşik: beyaz bir kasa, üstünde yatak, dört yanı ince parmaklık.
        for (int z : new int[]{4, 5}) {
            b.set(4, 0, z, wall(MemoryWallBlock.Kind.WAINSCOT));
            b.prop(3, 1, z, Kind.CRIB_SIDE, EAST);
            b.prop(5, 1, z, Kind.CRIB_SIDE, WEST);
        }
        b.prop(4, 1, 3, Kind.CRIB_SIDE, SOUTH);
        b.prop(4, 1, 6, Kind.CRIB_SIDE, NORTH);
        b.prop(4, 1, 4, Kind.QUILT, NORTH);
        b.prop(4, 1, 5, Kind.MATTRESS, NORTH);
        b.set(4, 5, 3, Blocks.CHAIN.defaultBlockState());
        b.prop(4, 4, 3, Kind.MOBILE, NORTH);
        b.prop(8, 0, 4, Kind.DRESSER, WEST);
        b.prop(8, 0, 7, Kind.ROCKING_HORSE, WEST);
        b.prop(0, 0, 6, Kind.TEDDY, EAST);
        b.prop(0, 2, 4, Kind.PORTRAIT, EAST);
        b.prop(8, 3, 3, Kind.CLOCK, WEST);
        b.lights(0, 0, 8, 8, 5, 11);
    }

    private static void funeral(Builder b) {
        b.room(0, 0, 10, 18, 7, FLOOR_DARK, MemoryWallBlock.Kind.STONE, MemoryWallBlock.Kind.BEAMS);
        b.walls(0, 0, 10, 18, 0, 0, wall(MemoryWallBlock.Kind.WAINSCOT_DARK));
        b.fill(4, -1, 5, 6, -1, 18, wall(MemoryWallBlock.Kind.RED_CARPET));
        // Vitray: ince, uzun, üç renkli; arkasında gün ışığı
        Block[] glass = {Blocks.RED_STAINED_GLASS, Blocks.BLUE_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS, Blocks.PURPLE_STAINED_GLASS, Blocks.ORANGE_STAINED_GLASS};
        for (int side : new int[]{-1, 11}) {
            int i = side + 2;
            for (int z : new int[]{2, 5, 8, 11, 14, 17}) {
                for (int y = 2; y <= 5; y++) b.set(side, y, z, glass[(i++ * 2 + y) % 5].defaultBlockState());
            }
        }
        for (int y = 2; y <= 5; y++) for (int x = 4; x <= 6; x++) b.set(x, y, -1, glass[(x * 3 + y * 2) % 5].defaultBlockState());
        for (int y = 1; y <= 6; y++) {
            b.prop(2, y, 0, Kind.CURTAIN_STAGE, SOUTH);
            b.prop(8, y, 0, Kind.CURTAIN_STAGE, SOUTH);
        }
        b.prop(5, 0, 2, Kind.COFFIN, NORTH);
        b.prop(9, 0, 0, Kind.COFFIN_LID, SOUTH);
        b.prop(2, 0, 1, Kind.WREATH, SOUTH);
        b.prop(8, 0, 1, Kind.WREATH, SOUTH);
        b.prop(1, 0, 2, Kind.WREATH, SOUTH);
        for (int[] p : new int[][]{{3, 1}, {7, 1}, {4, 4}, {6, 4}}) b.prop(p[0], 0, p[1], Kind.CANDELABRA, SOUTH);
        b.prop(4, 0, 0, Kind.BOUQUET, SOUTH);
        b.prop(6, 0, 0, Kind.BOUQUET, SOUTH);
        for (int z : new int[]{7, 9, 11, 13, 15}) {
            for (int x = 1; x <= 3; x++) b.prop(x, 0, z, x == 1 ? Kind.PEW_END : Kind.PEW, NORTH);
            for (int x = 7; x <= 9; x++) b.prop(x, 0, z, x == 7 ? Kind.PEW_END : Kind.PEW, NORTH);
        }
        b.prop(5, 4, 9, Kind.CHANDELIER, NORTH);
        b.lights(0, 0, 10, 18, 6, 6);
    }

    private static void dinner(Builder b) {
        b.garden(10, 30, -8, 18);
        b.room(0, 0, 8, 8, 4, FLOOR_DARK, MemoryWallBlock.Kind.WALLPAPER_OCHRE, CEILING);
        b.walls(0, 0, 8, 8, 0, 0, wall(MemoryWallBlock.Kind.WAINSCOT_DARK));
        for (int z = 3; z <= 5; z++) for (int y = 1; y <= 2; y++) b.prop(9, y, z, Kind.WINDOW_DAY, WEST);
        for (int y = 1; y <= 2; y++) {
            b.prop(8, y, 2, Kind.CURTAIN_ROSE, WEST);
            b.prop(8, y, 6, Kind.CURTAIN_ROSE, WEST);
        }
        b.prop(4, -1, 4, Kind.RUG_RED, EAST);
        b.prop(4, 0, 2, Kind.TABLE_END, NORTH);
        b.prop(4, 0, 3, Kind.TABLE_SET, NORTH);
        b.prop(4, 0, 4, Kind.TABLE_ROAST, NORTH);
        b.prop(4, 0, 5, Kind.TABLE_SET, NORTH);
        b.prop(4, 0, 6, Kind.TABLE_END, SOUTH);
        for (int z : new int[]{3, 5}) {
            b.prop(3, 0, z, Kind.CHAIR, EAST);
            b.prop(5, 0, z, Kind.CHAIR, WEST);
        }
        b.prop(4, 0, 1, Kind.CHAIR, SOUTH);
        b.prop(4, 0, 7, Kind.CHAIR, NORTH);
        b.prop(4, 3, 4, Kind.PENDANT, NORTH);
        b.prop(2, 0, 0, Kind.CABINET, SOUTH);
        b.prop(6, 0, 0, Kind.RADIO, SOUTH);
        b.prop(4, 2, 0, Kind.PORTRAIT, SOUTH);
        b.prop(6, 2, 0, Kind.CLOCK, SOUTH);
        b.prop(0, 1, 3, Kind.PORTRAIT, EAST);
        b.prop(0, 1, 5, Kind.MAP, EAST);
        b.prop(8, 0, 8, Kind.BOUQUET, WEST);
        b.prop(0, 1, 7, Kind.SHELF_LAMP, EAST);
        b.lights(0, 0, 8, 8, 3, 6);
    }

    private static void shore(Builder b) {
        BlockState sand = Blocks.SAND.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        for (int x = -33; x <= 33; x++) {
            // Kıyı çizgisi kıvrılır; arkada kumullar, iki yanda burunlar yükselir.
            double wave = 1.6 * Math.sin(x * 0.21) + 0.8 * Math.sin(x * 0.53 + 2.0);
            for (int z = -14; z <= 63; z++) {
                double shoreLine = 13.5 + wave;
                double h;
                if (z < shoreLine) {
                    double back = Math.max(0.0, -2.0 - z), side = Math.max(0.0, Math.abs(x) - 13.0);
                    h = -1.0 + back * 0.34 + side * 0.18 + 0.5 * Math.sin(x * 0.4 + z * 0.3) * Math.min(1.0, (back + side) * 0.2);
                } else {
                    h = -1.0 - Math.min(3.0, (z - shoreLine) * 0.24 + 0.6);
                }
                boolean cape = Math.abs(x) > 21 && z > 4 && z < 44 && Math.abs(x) - 21 > Math.abs(z - 22) * 0.45;
                int top = (int) Math.round(h);
                if (cape) top = (int) Math.round(1.0 + (Math.abs(x) - 21) * 0.55 + 1.6 * Math.sin(x * 0.7 + z * 0.5));
                boolean edge = Math.abs(x) == 33 || z == 63;
                for (int y = -4; y <= Math.max(top, -1); y++) {
                    BlockState s = y > top ? (edge ? Blocks.SANDSTONE.defaultBlockState() : water)
                            : cape ? (y == top && y > 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : ((x * 7 + y * 5 + z * 3) & 7) < 3 ? Blocks.ANDESITE.defaultBlockState() : Blocks.STONE.defaultBlockState())
                            : y == top && y > -4 ? sand : Blocks.SANDSTONE.defaultBlockState();
                    b.set(x, y, z, s);
                }
                int g = (x * 73 + z * 151 & 0x7FFFFFFF) % 100;
                if (!cape && top >= 0 && g < 16) b.set(x, top + 1, z, g < 4 ? Blocks.DEAD_BUSH.defaultBlockState() : Blocks.AIR.defaultBlockState());
                if (cape && top > 1 && g < 45) b.set(x, top + 1, z, Blocks.GRASS.defaultBlockState());
            }
        }
        // İskele
        BlockState plank = Blocks.SPRUCE_SLAB.defaultBlockState();
        for (int z = 9; z <= 32; z++) {
            b.set(13, 0, z, plank);
            b.set(14, 0, z, plank);
            if (z % 4 == 1) {
                b.fill(12, -3, z, 12, 1, z, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
                b.fill(15, -3, z, 15, 1, z, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
            }
        }
        b.prop(12, 2, 29, Kind.SHELF_LAMP, SOUTH);
        b.prop(-3, 0, 8, Kind.UMBRELLA, NORTH);
        b.prop(-4, 0, 6, Kind.TOWEL, SOUTH);
        b.prop(-2, 0, 7, Kind.BASKET, WEST);
        b.prop(5, 0, 8, Kind.UMBRELLA, EAST);
        b.prop(6, 0, 7, Kind.TOWEL, SOUTH);
        b.prop(3, 0, 7, Kind.SANDCASTLE, NORTH);
        b.prop(-10, 0, 9, Kind.BOAT, EAST);
        b.fill(9, 0, 4, 11, 0, 4, Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
    }

    private static void hospital(Builder b) {
        b.room(0, 0, 8, 8, 5, MemoryWallBlock.Kind.CLINIC_FLOOR, MemoryWallBlock.Kind.CLINIC_TILE, CEILING);
        b.walls(0, 0, 8, 8, 3, 4, wall(MemoryWallBlock.Kind.PLASTER_WHITE));
        b.prop(4, 0, 4, Kind.HOSPITAL_BED, NORTH);
        b.prop(4, 3, 4, Kind.SURGICAL_LAMP, NORTH);
        // Yattığın yer boş hava olmasın: sunucu havada durana "uçuyor" diye bakar.
        b.set(4, 0, 5, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 8));
        b.prop(4, 4, 4, Kind.STOVE_PIPE, NORTH);
        b.prop(2, 0, 2, Kind.IV_STAND, SOUTH);
        b.prop(6, 0, 1, Kind.MONITOR, SOUTH);
        b.prop(6, 0, 3, Kind.TRAY, WEST);
        b.prop(2, 0, 6, Kind.TRAY, EAST);
        for (int y = 0; y <= 2; y++) {
            for (int x : new int[]{0, 1, 2, 7, 8}) b.prop(x, y, 0, Kind.CURTAIN_CLINIC, SOUTH);
            for (int z : new int[]{5, 6, 7}) {
                b.prop(0, y, z, Kind.CURTAIN_CLINIC, EAST);
                b.prop(8, y, z, Kind.CURTAIN_CLINIC, WEST);
            }
        }
        b.prop(4, 0, 0, Kind.TRAIN_DOOR, SOUTH);
        b.prop(5, 3, 0, Kind.CLOCK, SOUTH);
        b.prop(8, 1, 3, Kind.PORTRAIT, WEST);
        b.lights(0, 0, 8, 8, 4, 8);
    }

    private static void train(Builder b) {
        // Dışarısı: gece; önünden geçenleri istemci çizer (MemoryLight).
        BlockState night = wall(MemoryWallBlock.Kind.NIGHT);
        b.fill(-20, -4, -14, 24, 9, -14, night);
        b.fill(-20, 9, -14, 24, 9, -2, night);
        b.fill(-20, -4, -14, 24, -4, -2, night);
        b.fill(-20, -4, -14, -20, 9, -2, night);
        b.fill(24, -4, -14, 24, 9, -2, night);
        b.fill(-20, -4, -2, 24, 9, -2, night);
        b.fill(0, 0, -2, 3, 3, -2, Blocks.AIR.defaultBlockState());
        b.room(0, 0, 3, 3, 3, MemoryWallBlock.Kind.RED_CARPET, MemoryWallBlock.Kind.TRAIN_PANEL, CEILING);
        for (int x = 1; x <= 2; x++) {
            b.prop(x, 1, -1, Kind.TRAIN_WINDOW, SOUTH);
            b.prop(x, 2, -1, x == 1 ? Kind.TRAIN_WINDOW_TOP : Kind.TRAIN_WINDOW_TOP_R, SOUTH);
        }
        for (int z = 0; z <= 2; z++) {
            b.prop(0, 0, z, Kind.TRAIN_SEAT, EAST);
            b.prop(3, 0, z, Kind.TRAIN_SEAT, WEST);
            b.prop(0, 2, z, Kind.LUGGAGE_RACK, EAST);
            b.prop(3, 2, z, Kind.LUGGAGE_RACK, WEST);
        }
        b.prop(2, 0, 0, Kind.TRAIN_TABLE, SOUTH);
        b.prop(1, 0, 3, Kind.TRAIN_DOOR, NORTH);
        b.prop(3, 1, 3, Kind.PORTRAIT, WEST);
        b.prop(0, 1, 3, Kind.SHELF_LAMP, EAST);
        b.set(1, 2, 1, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 7));
    }

    private static void stage(Builder b) {
        b.room(0, 0, 16, 20, 10, MemoryWallBlock.Kind.RED_CARPET, MemoryWallBlock.Kind.WALLPAPER_ROSE, MemoryWallBlock.Kind.PLASTER);
        b.walls(0, 0, 16, 20, 0, 1, wall(MemoryWallBlock.Kind.WAINSCOT_DARK));
        b.fill(0, 0, 0, 16, 0, 5, wall(MemoryWallBlock.Kind.STAGE_FLOOR));
        b.fill(0, 0, 5, 16, 0, 5, wall(MemoryWallBlock.Kind.WAINSCOT_DARK));
        for (int x = 0; x <= 16; x++) {
            for (int y = 1; y <= 9; y++) b.prop(x, y, 0, Kind.CURTAIN_STAGE, SOUTH);
            b.prop(x, 8, 5, Kind.VALANCE, SOUTH);
            b.prop(x, 9, 5, Kind.CURTAIN_STAGE, SOUTH);
        }
        for (int y = 1; y <= 8; y++) for (int x : new int[]{0, 1, 2, 14, 15, 16}) b.prop(x, y, 4, Kind.CURTAIN_STAGE, SOUTH);
        for (int x = 3; x <= 13; x += 2) b.prop(x, 1, 5, Kind.FOOTLIGHT, NORTH);
        b.prop(8, 1, 4, Kind.MICROPHONE, NORTH);
        for (int row = 0; row < 5; row++) {
            int z = 8 + row * 2;
            // Arka iki sıra bir basamak yukarıda.
            if (row > 2) b.fill(0, 0, z - 1, 16, 0, z + 1, wall(MemoryWallBlock.Kind.RED_CARPET));
            for (int x = 1; x <= 15; x++) {
                if (x == 8) continue;
                b.prop(x, row > 2 ? 1 : 0, z, Kind.THEATRE_SEAT, NORTH);
            }
        }
        for (int z : new int[]{7, 11, 15, 19}) {
            b.fill(-1, 0, z, -1, 9, z, Blocks.QUARTZ_PILLAR.defaultBlockState());
            b.fill(17, 0, z, 17, 9, z, Blocks.QUARTZ_PILLAR.defaultBlockState());
            b.prop(0, 3, z, Kind.SHELF_LAMP, EAST);
            b.prop(16, 3, z, Kind.SHELF_LAMP, WEST);
        }
        // Balkon
        b.fill(0, 5, 17, 16, 5, 20, wall(MemoryWallBlock.Kind.PLASTER));
        b.fill(0, 5, 17, 16, 5, 17, wall(MemoryWallBlock.Kind.WAINSCOT));
        b.prop(8, 7, 12, Kind.CHANDELIER, NORTH);
        b.lights(0, 6, 16, 20, 4, 3);
        b.lights(0, 0, 16, 4, 7, 11);
    }

    private static void hearth(Builder b) {
        b.room(0, 0, 7, 6, 4, FLOOR_DARK, MemoryWallBlock.Kind.PLASTER, MemoryWallBlock.Kind.BEAMS);
        b.walls(0, 0, 7, 6, 0, 0, wall(MemoryWallBlock.Kind.WAINSCOT_DARK));
        b.prop(3, -1, 3, Kind.RUG_RED, NORTH);
        b.prop(3, 0, 1, Kind.STOVE, SOUTH);
        for (int y = 1; y <= 3; y++) b.prop(3, y, 1, Kind.STOVE_PIPE, SOUTH);
        for (int x : new int[]{1, 5}) {
            for (int y = 1; y <= 2; y++) b.prop(x, y, -1, Kind.WINDOW_NIGHT, SOUTH);
            for (int y = 1; y <= 2; y++) {
                b.prop(x - 1, y, 0, Kind.CURTAIN, SOUTH);
                b.prop(x + 1, y, 0, Kind.CURTAIN, SOUTH);
            }
        }
        for (int z = 1; z <= 4; z++) {
            b.prop(0, 0, z, Kind.DIVAN, EAST);
            b.prop(7, 0, z, Kind.DIVAN, WEST);
        }
        b.prop(0, 1, 3, Kind.TAPESTRY, EAST);
        b.prop(7, 1, 2, Kind.TAPESTRY, WEST);
        b.prop(6, 0, 0, Kind.RADIO, SOUTH);
        b.prop(3, 2, 0, Kind.CLOCK, SOUTH);
        b.prop(7, 1, 5, Kind.SHELF_LAMP, WEST);
        b.prop(0, 1, 5, Kind.PORTRAIT, EAST);
        b.prop(4, 1, 6, Kind.PORTRAIT, NORTH);
        b.prop(2, 1, 6, Kind.PORTRAIT, NORTH);
        b.lights(0, 0, 7, 6, 3, 4);
    }

    private static void wedding(Builder b) {
        b.garden(-20, 36, -14, 34);
        b.fill(3, -1, 4, 13, -1, 13, wall(MemoryWallBlock.Kind.PARQUET));
        b.fill(8, -1, 2, 8, -1, 3, wall(MemoryWallBlock.Kind.RED_CARPET));
        b.prop(8, 0, 3, Kind.ARCH, SOUTH);
        b.prop(5, 0, 2, Kind.BOUQUET, SOUTH);
        b.prop(11, 0, 2, Kind.BOUQUET, SOUTH);
        b.prop(13, 0, 4, Kind.GRAMOPHONE, WEST);
        b.prop(3, 0, 4, Kind.CAKE, EAST);
        for (int[] t : new int[][]{{1, 6}, {1, 10}, {15, 7}, {15, 11}, {5, 14}, {11, 14}}) {
            b.prop(t[0], 0, t[1], Kind.PARTY_TABLE, NORTH);
            b.prop(t[0] - 1, 0, t[1], Kind.CHAIR, EAST);
            b.prop(t[0], 0, t[1] + 1, Kind.CHAIR, NORTH);
        }
        // Direklerin arasında ışık dizileri
        for (int z : new int[]{3, 8, 13}) {
            for (int x : new int[]{2, 14}) b.fill(x, 0, z, x, 3, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
            for (int x = 2; x <= 14; x++) b.prop(x, 4, z, Kind.STRING_LIGHTS, NORTH);
        }
        for (int z = 3; z <= 13; z++) {
            b.prop(2, 4, z, Kind.STRING_LIGHTS, EAST);
            b.prop(14, 4, z, Kind.STRING_LIGHTS, EAST);
        }
        // Arkada eski bir taş ev, pencereleri yanık
        b.fill(0, 0, -9, 16, 6, -9, wall(MemoryWallBlock.Kind.STONE));
        b.fill(0, 7, -9, 16, 7, -8, Blocks.DARK_OAK_SLAB.defaultBlockState());
        for (int x : new int[]{2, 5, 11, 14}) {
            for (int y : new int[]{1, 2, 4, 5}) {
                b.set(x, y, -9, wall(MemoryWallBlock.Kind.PLASTER));
                b.prop(x, y, -8, Kind.WINDOW_LIT, SOUTH);
            }
        }
        b.prop(8, 0, -8, Kind.TRAIN_DOOR, SOUTH);
        b.set(8, 1, 6, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13));
        for (int[] v : new int[][]{{0, 5}, {16, 6}, {4, 3}, {12, 4}}) {
            for (int y = 0; y < v[1]; y++) b.set(v[0], y, -8, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        }
    }

    private record Builder(ServerLevel level, BlockPos o) {
        void set(int x, int y, int z, BlockState s) {
            level.setBlock(o.offset(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        void prop(int x, int y, int z, Kind kind, Direction front) {
            set(x, y, z, ((MemoryPropBlock) ModRegistry.MEMORY_PROP.get()).of(kind, front));
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                    for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, y, z, s);
        }

        /** İç kısmı x0..x1, z0..z1, 0..h-1 olan oda: zemin, dört duvar ve tavan. */
        void room(int x0, int z0, int x1, int z1, int h, MemoryWallBlock.Kind floor, MemoryWallBlock.Kind wall, MemoryWallBlock.Kind ceiling) {
            fill(x0 - 1, -1, z0 - 1, x1 + 1, -1, z1 + 1, wall(floor));
            fill(x0 - 1, h, z0 - 1, x1 + 1, h, z1 + 1, wall(ceiling));
            walls(x0, z0, x1, z1, 0, h - 1, wall(wall));
        }

        void walls(int x0, int z0, int x1, int z1, int y0, int y1, BlockState s) {
            fill(x0 - 1, y0, z0 - 1, x1 + 1, y1, z0 - 1, s);
            fill(x0 - 1, y0, z1 + 1, x1 + 1, y1, z1 + 1, s);
            fill(x0 - 1, y0, z0, x0 - 1, y1, z1, s);
            fill(x1 + 1, y0, z0, x1 + 1, y1, z1, s);
        }

        /** Çimen, çiçekler, çit ve ağaçlar: pencereden görünen bahçe. */
        void garden(int x0, int x1, int z0, int z1) {
            for (int x = Math.max(-34, x0); x <= Math.min(34, x1); x++) {
                for (int z = z0; z <= z1; z++) {
                    set(x, -2, z, Blocks.DIRT.defaultBlockState());
                    set(x, -1, z, Blocks.GRASS_BLOCK.defaultBlockState());
                    int g = (x * 73 + z * 151 + x * z * 7 & 0x7FFFFFFF) % 100;
                    // Evin ve dans pistinin çevresi biçilmiş.
                    boolean lawn = x > -3 && x < 20 && z > -8 && z < 18;
                    if (g < 30 && !(lawn && (g < 24 || x > 1 && x < 15 && z > 0 && z < 15))) set(x, 0, z, g < 24 ? Blocks.GRASS.defaultBlockState() : g < 27 ? Blocks.OXEYE_DAISY.defaultBlockState() : Blocks.CORNFLOWER.defaultBlockState());
                    if (x == Math.max(-34, x0) || x == Math.min(34, x1) || z == z0 || z == z1)
                        fill(x, 0, z, x, 1 + (g % 3 == 0 ? 1 : 0), z, leaves(Blocks.OAK_LEAVES));
                }
            }
            for (int i = 0; i < 40; i++) {
                int x = x0 + 3 + (i * 37 + 11) % Math.max(1, x1 - x0 - 5), z = z0 + 3 + (i * 53 + 5) % Math.max(1, z1 - z0 - 5);
                // Odanın ve dans pistinin yakınına ağaç dikilmez.
                if (x > -5 && x < 21 && z > -14 && z < 18 || (i * 7) % 3 == 0) continue;
                tree(x, z, 3 + i % 2, i % 4 == 0);
            }
        }

        private BlockState leaves(Block block) {
            return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        }

        void tree(int x, int z, int trunk, boolean birch) {
            BlockState leaf = leaves(birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    for (int dy = 0; dy <= 3; dy++)
                        if (dx * dx + dz * dz + (dy - 1) * (dy - 1) * 1.4 < 6.2 + ((dx * 3 + dz * 5 + dy) & 1)) set(x + dx, trunk + dy, z + dz, leaf);
            fill(x, 0, z, x, trunk + 1, z, (birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG).defaultBlockState());
        }

        /** Görünmez ışık blokları, tavanın hemen altında. */
        void lights(int x0, int z0, int x1, int z1, int y, int level) {
            for (int x = x0 + 1; x <= x1; x += 3)
                for (int z = z0 + 1; z <= z1; z += 3)
                    if (this.level.getBlockState(o.offset(x, y, z)).isAir())
                        set(x, y, z, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level));
        }
    }
}
