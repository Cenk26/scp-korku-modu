package com.scpkorku.scp009;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Scp009Events {
    private Scp009Events() {}

    /** Kırmızı buz mağaralarının takibi (bkz. {@link RedIceCaves}). */
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            RedIceCaves.get(level).tick(level);
        }
    }

    /** Günlüğü okuyan, köylülerin nereye gittiğini öğrenir. */
    @SubscribeEvent
    public static void onReadDiary(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel() instanceof ServerLevel level && RedIceDiary.is(event.getItemStack())) RedIceCase.diary(level.getServer());
    }

    /** Kırmızı buhar bulutunun içindeki canlılar buharı solur. */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || e.tickCount % 10 != 0 || Scp009.isInfected(e)) return;

        for (AreaEffectCloud cloud : e.level().getEntitiesOfClass(AreaEffectCloud.class, e.getBoundingBox().inflate(5.0),
                c -> c.getTags().contains(Scp009.VAPOR_TAG))) {
            double dx = e.getX() - cloud.getX();
            double dz = e.getZ() - cloud.getZ();
            double dy = e.getY() - cloud.getY();
            float r = cloud.getRadius();
            if (dx * dx + dz * dz <= r * r && dy > -1.5 && dy < 2.5) {
                Scp009.inhale(e);
                return;
            }
        }
    }

    /** Ayakları donan (2. aşama) zıplayamaz. */
    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        LivingEntity e = event.getEntity();
        if (Scp009.stage(e) >= 2) {
            Vec3 v = e.getDeltaMovement();
            e.setDeltaMovement(v.x, 0.0, v.z);
        }
    }

    /**
     * Enfekteyken ölen oyuncunun yerinde, donmaktan kaçmaya çalışırken kalmış haliyle bir buz heykeli belirir.
     * Diğer canlıların yerinde kırmızı buz kalır.
     */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (!(e.level() instanceof ServerLevel level) || !Scp009.isInfected(e)) return;

        level.playSound(null, e.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.2F, 0.4F);
        level.sendParticles(Scp009.RED_DUST, e.getX(), e.getY() + 1.0, e.getZ(), 60, 0.5, 0.8, 0.5, 0.05);

        if (e instanceof Player player) {
            level.addFreshEntity(FrozenStatueEntity.of(level, player));
            return;
        }

        BlockPos pos = e.blockPosition();
        int height = e.getBbHeight() > 1.4F ? 2 : 1;
        BlockState ice = ModRegistry.RED_ICE.get().defaultBlockState();
        for (int i = 0; i < height; i++) {
            BlockPos p = pos.above(i);
            BlockState s = level.getBlockState(p);
            if (s.canBeReplaced() || s.getFluidState().is(FluidTags.WATER)) {
                level.setBlockAndUpdate(p, ice);
            }
        }
    }
}
