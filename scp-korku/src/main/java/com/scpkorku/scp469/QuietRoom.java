package com.scpkorku.scp469;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Her yanı (zemin, duvarlar, tavan) Yankısız Panel olan kapalı oda. SCP-575'in kalsiyum kapanıyla aynı yöntem:
 * ortadan başlayıp panel olmayan her bloğa yüzlerden yayılır; sınırı aşmadan biterse oda kapalıdır.
 */
public final class QuietRoom {
    /** Önce altı yöne bakılır: bu kadar yakında panel yoksa oda aramaya değmez. */
    private static final int REACH = 26;

    private QuietRoom() {}

    @Nullable
    public static LongSet around(Level level, BlockPos start) {
        if (!level.isLoaded(start) || Scp469.isPanel(level.getBlockState(start))) return null;
        for (Direction d : Direction.values()) if (!panelToward(level, start, d)) return null;
        LongSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(start.asLong());
        queue.enqueue(start.asLong());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty()) {
            long cur = queue.dequeueLong();
            for (Direction d : Direction.values()) {
                p.set(cur).move(d);
                long key = p.asLong();
                if (seen.contains(key)) continue;
                if (!level.isLoaded(p)) return null;
                if (Scp469.isPanel(level.getBlockState(p))) continue;
                if (seen.size() >= Scp469.ROOM_MAX) return null;
                seen.add(key);
                queue.enqueue(key);
            }
        }
        return seen;
    }

    private static boolean panelToward(Level level, BlockPos start, Direction d) {
        BlockPos.MutableBlockPos p = start.mutable();
        for (int i = 0; i < REACH; i++) {
            p.move(d);
            if (!level.isLoaded(p)) return false;
            if (Scp469.isPanel(level.getBlockState(p))) return true;
        }
        return false;
    }

    /** Bu yarıçaptaki beden odaya sığıyor mu (hiçbir yanı duvara girmiyor)? */
    static boolean fits(LongSet room, Vec3 center, double radius) {
        int n = 26;
        for (int i = 0; i < n; i++) {
            double y = 1 - 2 * (i + 0.5) / n, r = Math.sqrt(1 - y * y), a = i * 2.399963;
            if (!room.contains(BlockPos.containing(center.x + Math.cos(a) * r * radius, center.y + y * radius, center.z + Math.sin(a) * r * radius).asLong())) return false;
        }
        return true;
    }
}
