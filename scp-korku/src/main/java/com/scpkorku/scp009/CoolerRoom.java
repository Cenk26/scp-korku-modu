package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Soğutuculu oda: SCP-009'un kontrol altında sayıldığı yer. Her yanı kapalı olacak (kapı, cam ve parmaklık duvar
 * sayılır) ve içine, buzun en çok {@link Scp009#COOLER_RADIUS} blok yakınına bir Soğutucu bakacak.
 */
public enum CoolerRoom {
    CONTAINED, NO_COOLER, NOT_CLOSED;

    /** Oda bundan büyükse kapalı sayılmaz; mağaranın kendisi ya da açık hava böylece elenir. */
    private static final int MAX_CELLS = 600;

    public static CoolerRoom check(ServerLevel level, BlockPos ice) {
        LongSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(ice.asLong());
        queue.enqueue(ice.asLong());
        boolean cooler = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty()) {
            long cell = queue.dequeueLong();
            for (Direction d : Direction.values()) {
                p.set(cell).move(d);
                if (seen.contains(p.asLong())) continue;
                if (!level.isLoaded(p)) return NOT_CLOSED;
                BlockState s = level.getBlockState(p);
                if (s.is(ModRegistry.COOLER.get())) {
                    int r = Scp009.COOLER_RADIUS;
                    cooler |= Math.abs(p.getX() - ice.getX()) <= r && Math.abs(p.getY() - ice.getY()) <= r && Math.abs(p.getZ() - ice.getZ()) <= r;
                    continue;
                }
                if (!s.is(ModRegistry.RED_ICE.get()) && !s.getCollisionShape(level, p).isEmpty()) continue;
                if (seen.size() >= MAX_CELLS) return Scp009.isContained(level, ice) ? NOT_CLOSED : NO_COOLER;
                seen.add(p.asLong());
                queue.enqueue(p.asLong());
            }
        }
        return cooler ? CONTAINED : NO_COOLER;
    }
}
