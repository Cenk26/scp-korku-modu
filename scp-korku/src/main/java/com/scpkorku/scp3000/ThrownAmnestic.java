package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/** Atılan hafıza silici iksir: çarptığı yerde kırılır, {@link AmnesticCloud} bırakır. */
public class ThrownAmnestic extends ThrowableItemProjectile {
    public ThrownAmnestic(EntityType<? extends ThrownAmnestic> type, Level level) {
        super(type, level);
    }

    public ThrownAmnestic(Level level, LivingEntity owner) {
        super(ModRegistry.THROWN_AMNESTIC.get(), owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModRegistry.SPLASH_AMNESTIC.get();
    }

    @Override
    protected float getGravity() {
        return 0.05F;
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level().isClientSide) return;
        level().levelEvent(2002, blockPosition(), AmnesticCloud.COLOR);
        level().addFreshEntity(AmnesticCloud.at(level(), position()));
        discard();
    }
}
