package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.EnumSet;

/**
 * Denizaltının içindeki mürettebat. Biri giysiyi getirir, uzatır ve karanlığa döner; ötekiler duvardaki
 * bölmelerinde kıpırdamadan durur, yalnızca başlarını geçene çevirir.
 */
class CrewGoal extends Goal {
    private final DiverEntity diver;
    private int talkIn = 20;
    private boolean spoken;

    CrewGoal(DiverEntity diver) {
        this.diver = diver;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return diver.getCrew() != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) diver.level();
        if (talkIn > 0) talkIn--;
        if (diver.getCrew() == DiverEntity.Crew.WATCHER) {
            watch(level);
            return;
        }
        Voyage voyage = SubmarineInterior.get(level).voyageAt(diver.getZ());
        ServerPlayer target = voyage == null ? null : level.getPlayers(p -> p.isAlive() && !p.isSpectator()
                        && Voyage.slotAt(p.getZ()) == voyage.slot && voyage.needsSuit(p))
                .stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(diver))).orElse(null);
        if (target == null) {
            goAway(level);
            return;
        }
        if (diver.getMainHandItem().isEmpty()) diver.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModRegistry.DIVING_SUIT.get()));
        double dist = diver.distanceTo(target);
        diver.getLookControl().setLookAt(target, 12.0F, 40.0F);
        diver.setReaching(dist < 5.0);
        if (dist > 2.3) diver.getMoveControl().setWantedPosition(target.getX(), diver.getY(), Voyage.laneAt(diver.getZ()), 0.85);
        if (dist < 9.0 && talkIn <= 0 && diver.say("suit", 4)) talkIn = 100;
    }

    /** İşi bitti: sisin içine yürüyüp kaybolur. */
    private void goAway(ServerLevel level) {
        diver.setReaching(false);
        if (!diver.getMainHandItem().isEmpty()) diver.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ServerPlayer near = nearest(level, 48.0);
        double dir = near != null && near.getX() > diver.getX() ? -1 : 1;
        diver.getMoveControl().setWantedPosition(diver.getX() + dir * 4.0, diver.getY(), Voyage.laneAt(diver.getZ()), 1.0);
        if (near == null || near.distanceTo(diver) > 21.0) diver.discard();
    }

    private void watch(ServerLevel level) {
        ServerPlayer p = nearest(level, 9.0);
        if (p == null) return;
        diver.getLookControl().setLookAt(p, 5.0F, 30.0F);
        if (!spoken && diver.distanceTo(p) < 3.5) {
            spoken = true;
            if (diver.getMood().speaks() && diver.getRandom().nextBoolean()) diver.say("aboard", 6);
        }
    }

    private ServerPlayer nearest(ServerLevel level, double range) {
        return level.getPlayers(p -> !p.isSpectator() && p.distanceToSqr(diver) < range * range)
                .stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(diver))).orElse(null);
    }
}
