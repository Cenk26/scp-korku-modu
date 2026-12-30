package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Atılan iksirin bulutu, 10 saniye durur. İçindeki yaratıklar hedefini unutur (Warden'ın öfkesi sıfırlanır), köylüler
 * kötü anılarını, oyuncular iksiri içmiş gibi bildiklerini kaybeder.
 */
public class AmnesticCloud extends AreaEffectCloud {
    static final int COLOR = 0xD9D2B0;
    private static final int DURATION = 200;
    private final Set<UUID> breathed = new HashSet<>();

    public AmnesticCloud(EntityType<? extends AreaEffectCloud> type, Level level) {
        super(type, level);
    }

    static AmnesticCloud at(Level level, Vec3 pos) {
        AmnesticCloud cloud = new AmnesticCloud(ModRegistry.AMNESTIC_CLOUD.get(), level);
        cloud.setPos(pos);
        cloud.setFixedColor(COLOR);
        cloud.setWaitTime(0);
        cloud.setDuration(DURATION);
        cloud.setRadius(3.0F);
        cloud.setRadiusPerTick(-1.0F / DURATION);
        return cloud;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved() || tickCount % 5 != 0) return;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.0, 1.5, 0.0))) {
            double dx = e.getX() - getX(), dz = e.getZ() - getZ();
            if (dx * dx + dz * dz > getRadius() * getRadius() || !e.isAlive()) continue;
            if (e instanceof ServerPlayer p) {
                if (!p.isSpectator() && breathed.add(p.getUUID())) Amnesia.drink(p);
                continue;
            }
            if (e instanceof Villager villager) Amnesia.forgive(villager);
            if (Amnesia.canForget(e)) Amnesia.forgetTarget((Mob) e);
        }
    }
}
