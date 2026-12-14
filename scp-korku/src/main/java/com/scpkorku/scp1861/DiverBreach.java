package com.scpkorku.scp1861;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

import javax.annotation.Nullable;

/**
 * Yürüyerek ulaşamadığı yere dalgıç nasıl varır: yüksektekine tırmanır, kendini gömene kazarak ulaşır.
 * Yol bulunabildiği sürece devreye girmez. Tırmanırken vurulan düşer; sert blok uzun dayanır.
 */
class DiverBreach {
    private final DiverEntity diver;
    private int checkIn, stalled;
    private double best = Double.MAX_VALUE;
    @Nullable
    private BlockPos digging;
    private int progress;

    DiverBreach(DiverEntity diver) {
        this.diver = diver;
    }

    /** @return true: bu tick hareketi buradan yönetildi, ayrıca yürütülmemeli */
    boolean tick(ServerLevel level, Vec3 goal, boolean mayDig) {
        double dx = goal.x - diver.getX(), dy = goal.y - diver.getY(), dz = goal.z - diver.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (--checkIn <= 0) {
            checkIn = 10;
            check(goal, flat, dy);
        }
        if (stalled < 30) {
            stopDigging(level);
            return false;
        }
        diver.getNavigation().stop();

        if (dy > 1.0 || diver.isInWater() && dy > 0.3) {
            // Başının üstü kapalıysa önce orayı açar.
            BlockPos above = diver.isInWater() ? null : blockIn(level, diver.getBoundingBox().expandTowards(0.0, 0.35, 0.0).deflate(0.05, 0.0, 0.05), diver.position().add(0, 3, 0));
            if (above != null) return mayDig && dig(level, above);
            stopDigging(level);
            diver.climb(goal);
            return true;
        }
        if (!mayDig) return false;
        Vec3 dir = new Vec3(dx, dy, dz).normalize();
        BlockPos next = blockIn(level, diver.getBoundingBox().deflate(0.06).move(dir.scale(0.6)), diver.position().add(0, 1, 0));
        if (next != null) return dig(level, next);
        stopDigging(level);
        if (!diver.onGround() && !diver.isInWater() && dy > -0.5) diver.climb(goal); // Duvara asılıyken açtığı delikten girer.
        else diver.getMoveControl().setWantedPosition(goal.x, goal.y, goal.z, 1.0);
        return true;
    }

    /** Yol var mı; yoksa yaklaşabiliyor mu? İkisi de yoksa sayaç dolar. */
    private void check(Vec3 goal, double flat, double dy) {
        if (flat < 1.6 && Math.abs(dy) < 1.0 && digging == null) {
            reset();
            return;
        }
        Path path = diver.getNavigation().createPath(BlockPos.containing(goal), 1);
        if (path != null && path.canReach()) {
            reset();
            return;
        }
        double dist = Math.sqrt(flat * flat + dy * dy);
        if (stalled < 30 && dist < best - 0.4) {
            best = dist;
            stalled = 0;
        } else {
            stalled += 10;
        }
    }

    private void reset() {
        stalled = 0;
        best = Double.MAX_VALUE;
    }

    boolean isActive() {
        return stalled >= 30;
    }

    /** Kutunun içindeki, dalgıca en yakın engel. */
    @Nullable
    private BlockPos blockIn(ServerLevel level, AABB box, Vec3 near) {
        BlockPos found = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState state = level.getBlockState(p);
            if (state.getCollisionShape(level, p).isEmpty()) continue;
            boolean hit = false;
            for (AABB part : state.getCollisionShape(level, p).toAabbs()) hit |= part.move(p).intersects(box);
            double d = Vec3.atCenterOf(p).distanceToSqr(near);
            if (hit && d < bestDist) {
                bestDist = d;
                found = p.immutable();
            }
        }
        return found;
    }

    /** Toprak çabuk, taş birkaç saniyede, obsidyen üç çeyrek dakikada kırılır. */
    private boolean dig(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0.0F || diver.getMood() == DiverEntity.Mood.DOG && hardness > 0.6F
                || !ForgeEventFactory.getMobGriefingEvent(level, diver)) {
            stopDigging(level);
            return false;
        }
        if (!pos.equals(digging)) {
            stopDigging(level);
            digging = pos;
        }
        // Duvara asılıyken kazıyorsa düşmez, tutunur.
        if (!diver.onGround()) diver.climb(diver.position());
        int need = (int) Mth.clamp(hardness * 30.0F, 12.0F, 900.0F);
        progress++;
        diver.getLookControl().setLookAt(Vec3.atCenterOf(pos));
        level.destroyBlockProgress(diver.getId(), pos, Math.min(9, progress * 10 / need));
        if (progress % 8 == 1) {
            diver.swing(InteractionHand.MAIN_HAND);
            SoundType sound = state.getSoundType(level, pos, diver);
            level.playSound(null, pos, sound.getHitSound(), SoundSource.HOSTILE, 1.2F, sound.getPitch() * 0.6F);
        }
        if (progress >= need) {
            stopDigging(level);
            level.destroyBlock(pos, true, diver);
            checkIn = 0;
        }
        return true;
    }

    void stopDigging(ServerLevel level) {
        if (digging != null) level.destroyBlockProgress(diver.getId(), digging, -1);
        digging = null;
        progress = 0;
    }
}
