package com.scpkorku.scp469;

import com.scpkorku.ScpKorku;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Scp469Events {
    private static final int EMPTY_AROUND = 40;

    private Scp469Events() {}

    @SubscribeEvent
    public static void onAngelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) Angels.tick(level);
    }

    @SubscribeEvent
    public static void onAngelServerStopped(ServerStoppedEvent event) {
        Angels.clear();
    }

    /** Tüy saplanan eğilerek inemez. */
    @SubscribeEvent
    public static void onAngelLetGo(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof AngelEntity a && !a.level().isClientSide
                && a.phase() == Scene.Phase.SEIZE && event.getEntityMounting() instanceof LivingEntity l && l.isAlive() && l.isShiftKeyDown()) {
            event.setCanceled(true);
        }
    }

    /** İçeri çekilirken başka hiçbir şey öldüremez (duvar, düşme, başka canlılar). */
    @SubscribeEvent
    public static void onAngelHeldAttacked(LivingAttackEvent event) {
        if (event.getEntity().getVehicle() instanceof AngelEntity && !Scp469.killedBy(event.getSource())
                && !event.getSource().is(DamageTypes.GENERIC_KILL) && !event.getSource().is(DamageTypes.FELL_OUT_OF_WORLD)) {
            event.setCanceled(true);
        }
    }

    /** Yakalanmışken oyundan çıkan da kurtulmaz. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAngelVictimLeaves(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity().getVehicle() instanceof AngelEntity a && a.level() instanceof ServerLevel level) a.swallow(level, event.getEntity());
    }

    /** Eşyalar önüne, dokunmadan alınabilecek uzaklığa dökülür; duvarın içine ya da ardına değil. */
    @SubscribeEvent
    public static void onAngelDrops(LivingDropsEvent event) {
        if (!Scp469.killedBy(event.getSource()) || !(event.getEntity().getVehicle() instanceof AngelEntity a)) return;
        Vec3 c = a.position().add(0, 0.7, 0);
        for (ItemEntity item : event.getDrops()) {
            Vec3 at = c;
            for (int k = 0; k < 40; k++) {
                float spread = (item.level().random.nextFloat() - 0.5F) * (60 + k * 8);
                double d = a.size() * 0.65 + 1.5 + item.level().random.nextDouble() * 1.8;
                at = c.add(Vec3.directionFromRotation(0, a.getYRot() + spread).scale(d));
                if (item.level().noCollision(item.getType().getAABB(at.x, at.y, at.z)) && item.level().clip(new ClipContext(c, at,
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, item)).getType() == HitResult.Type.MISS) break;
            }
            item.setPos(at);
            item.setDeltaMovement(0, 0.1, 0);
            item.setUnlimitedLifetime(); // eşyayı almak sessizlik ister; acele ettirmesin
        }
    }

    /** Çevresinde canavar doğmaz: orası sessizdir, tek tehlike odur. */
    @SubscribeEvent
    public static void onAngelSpawnCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL) return;
        if (Angels.nearest(event.getLevel().getLevel(), new Vec3(event.getX(), event.getY(), event.getZ()), EMPTY_AROUND) != null) event.setResult(Event.Result.DENY);
    }
}
