package com.scpkorku.scp469;

import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.Set;

/**
 * SCP-469'un kulakları. Oyunun kendi titreşim olaylarını dinler: adım, kapı, sandık, blok, hasar, patlama, çan...
 * Sohbete yazmak da konuşmaktır. Eğilerek yürümek ses çıkarmaz; yün, halı ve Yankısız Panel adımı yutar.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Hearing {
    /**
     * @param loud  yanı başındayken uyanıklığa kattığı (1 = tek başına doldurur)
     * @param range duyulduğu uzaklık (blok)
     */
    private record Noise(float loud, float range) {}

    private static final Noise SPRINT = new Noise(0.032F, 40);

    private static final Map<GameEvent, Noise> NOISES = Map.ofEntries(
            Map.entry(GameEvent.STEP, new Noise(0.014F, 30)),
            Map.entry(GameEvent.HIT_GROUND, new Noise(0.03F, 34)),
            Map.entry(GameEvent.SWIM, new Noise(0.02F, 28)),
            Map.entry(GameEvent.SPLASH, new Noise(0.06F, 40)),
            Map.entry(GameEvent.BLOCK_PLACE, new Noise(0.05F, 40)),
            Map.entry(GameEvent.BLOCK_DESTROY, new Noise(0.07F, 44)),
            Map.entry(GameEvent.BLOCK_OPEN, new Noise(0.09F, 44)),
            Map.entry(GameEvent.BLOCK_CLOSE, new Noise(0.09F, 44)),
            Map.entry(GameEvent.BLOCK_ACTIVATE, new Noise(0.05F, 36)),
            Map.entry(GameEvent.BLOCK_DEACTIVATE, new Noise(0.04F, 36)),
            Map.entry(GameEvent.CONTAINER_OPEN, new Noise(0.08F, 40)),
            Map.entry(GameEvent.CONTAINER_CLOSE, new Noise(0.08F, 40)),
            Map.entry(GameEvent.ITEM_INTERACT_FINISH, new Noise(0.03F, 30)),
            Map.entry(GameEvent.EAT, new Noise(0.05F, 30)),
            Map.entry(GameEvent.DRINK, new Noise(0.04F, 30)),
            Map.entry(GameEvent.EQUIP, new Noise(0.04F, 30)),
            Map.entry(GameEvent.PROJECTILE_SHOOT, new Noise(0.06F, 44)),
            Map.entry(GameEvent.PROJECTILE_LAND, new Noise(0.07F, 44)),
            Map.entry(GameEvent.FLUID_PLACE, new Noise(0.05F, 36)),
            Map.entry(GameEvent.FLUID_PICKUP, new Noise(0.05F, 36)),
            Map.entry(GameEvent.PRIME_FUSE, new Noise(0.10F, 48)),
            Map.entry(GameEvent.ENTITY_PLACE, new Noise(0.05F, 36)),
            Map.entry(GameEvent.ENTITY_DAMAGE, new Noise(0.16F, 60)),
            Map.entry(GameEvent.ENTITY_DIE, new Noise(0.20F, 64)),
            Map.entry(GameEvent.NOTE_BLOCK_PLAY, new Noise(0.12F, 60)),
            Map.entry(GameEvent.JUKEBOX_PLAY, new Noise(0.10F, 60)),
            Map.entry(GameEvent.INSTRUMENT_PLAY, new Noise(0.60F, 140)),
            Map.entry(GameEvent.LIGHTNING_STRIKE, new Noise(0.55F, 120)),
            Map.entry(GameEvent.EXPLODE, new Noise(1.00F, 120)));

    /** Oyuncu olmayan canlıların yalnız bunları duyulur; ormanda gezen bir inek koroyu yükseltmesin. */
    private static final Set<GameEvent> FROM_ANYONE = Set.of(GameEvent.ENTITY_DAMAGE, GameEvent.ENTITY_DIE, GameEvent.BLOCK_OPEN,
            GameEvent.BLOCK_CLOSE, GameEvent.EXPLODE, GameEvent.LIGHTNING_STRIKE, GameEvent.PRIME_FUSE);
    /** Kimsenin yapmadığı değil, bir oyuncunun yaptığı sayılır (yaprak dökülmesi, piston, akan su değil). */
    private static final Set<GameEvent> ONLY_PLAYERS = Set.of(GameEvent.STEP, GameEvent.HIT_GROUND, GameEvent.SWIM, GameEvent.SPLASH,
            GameEvent.BLOCK_PLACE, GameEvent.BLOCK_DESTROY);

    private Hearing() {}

    @SubscribeEvent
    public static void onAngelHears(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        GameEvent what = event.getVanillaEvent();
        Vec3 at = event.getEventPosition();
        if (what == GameEvent.BLOCK_CHANGE) {
            BlockPos p = BlockPos.containing(at);
            if (level.getBlockState(p).getBlock() instanceof BellBlock) Angels.ring(level, p);
            return;
        }
        Noise n = NOISES.get(what);
        if (n == null) return;

        Entity who = event.getCause();
        if (who instanceof AngelEntity || who instanceof FeatherEntity) return;
        if (who instanceof Projectile p && p.getOwner() != null) who = p.getOwner();
        if (who != null && !(who instanceof Player) && who.getControllingPassenger() instanceof Player rider) who = rider;
        if (who != null && who.getVehicle() instanceof AngelEntity) return;
        if (who instanceof Player player) {
            if (player.isSpectator()) return;
            if (player.isDeadOrDying() && ONLY_PLAYERS.contains(what)) return; // yutulanın yere düşen bedeni
        } else if (ONLY_PLAYERS.contains(what) || who instanceof LivingEntity && !FROM_ANYONE.contains(what)) {
            return;
        } else if (who instanceof Mob m && !Scp469.hasVoice(m) && !(m.getLastHurtByMob() instanceof Player)
                && (what == GameEvent.ENTITY_DAMAGE || what == GameEvent.ENTITY_DIE)) {
            return; // tilkinin tavşan avlaması koroyu başlatmasın: şarkıyı hep oyuncu başlatır
        }

        if (what == GameEvent.STEP || what == GameEvent.HIT_GROUND) {
            BlockState floor = event.getContext().affectedState();
            if (floor != null && floor.is(Scp469.SILENT_FLOOR)) return;
            if (what == GameEvent.STEP && who != null && who.isShiftKeyDown()) return;
            if (what == GameEvent.STEP && who != null && who.isSprinting()) n = SPRINT;
        }
        Angels.hear(level, at, n.loud, n.range, who instanceof LivingEntity l ? l : null);
    }

    /** Konuşmak: söz uzadıkça ses de. */
    @SubscribeEvent
    public static void onAngelHearsWords(ServerChatEvent event) {
        ServerPlayer p = event.getPlayer();
        if (p.isSpectator()) return;
        float loud = Math.min(0.32F, 0.12F + event.getRawText().length() * 0.004F);
        p.server.execute(() -> Angels.hear(p.serverLevel(), p.getEyePosition(), loud, 52, p));
    }
}
