package com.scpkorku.scp575;

import net.minecraftforge.eventbus.api.Event;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Scp575Events {
    /** Oyuncu başına durum. Kayda geçmez: sunucu kapanınca karanlık da dağılır. */
    private static final class Watch {
        int notice;
        boolean haunt;
        Stalker stalker;
        /** Avı tetikleyen iglonun kuyusu: oyuncu merdivene tutununca kırılır. */
        IglooTrap.Shaft shaft;
    }

    private static final Map<UUID, Watch> WATCHES = new HashMap<>();

    private Scp575Events() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        if (!level.getGameRules().getBoolean(ModRegistry.RULE_SCP575_HUNT) || !Scp575.canBeHunted(player)) {
            forget(player);
            return;
        }
        Watch w = WATCHES.computeIfAbsent(player.getUUID(), id -> new Watch());
        // Karanlığın kalsiyum tuzağında hapsedildiği yapı artık yuva sayılmaz: orada ne fark eder ne kemik biriktirir.
        if (player.tickCount % 10 == 0) w.haunt = CalciumTrap.inLiveHaunt(level, player.blockPosition());
        IglooTrap.Shaft basement = w.stalker == null && player.tickCount % 10 == 0
                ? IglooTrap.untriggeredBasement(level, player) : null;
        if (basement != null && (w.stalker = Stalker.spawn(player)) != null) {
            // #player_in_an_igloo (kullanıcının kararı): iglonun alt odasına inen oyuncu için av karanlık beklemeden
            // başlar, her iglo için bir kere. Bodrum meşalelerle aydınlık; karanlık önce onları söndürür.
            IglooTrap.markTriggered(level, basement);
            w.shaft = basement;
            w.notice = 0;
        } else if (w.stalker == null) {
            // Fark etmesi için bir yapının zifiri karanlık köşesi gerekir.
            boolean noticed = w.haunt && Scp575.inDarkness(player);
            w.notice = noticed ? w.notice + 1 : Math.max(0, w.notice - 2);
            if (w.notice >= Scp575.NOTICE_TICKS) {
                w.stalker = Stalker.spawn(player);
                w.notice = 0;
            }
        } else if (w.shaft != null && IglooTrap.grabbing(player, w.shaft)) {
            // Kaçmak için merdivene tutundu: kuyunun bütün merdivenleri kopar (kullanıcının kararı).
            IglooTrap.collapse(level, w.shaft);
            w.shaft = null;
        } else if (Scp575.inDaylight(player) || !w.stalker.tick(level, Scp575.inShadow(player))) {
            // Bir kez peşine düştü mü yapının dışına da izler; yalnız gün ışığı dağıtır ya da kalsiyum tuzağı yok eder.
            w.stalker = null;
            w.shaft = null;
            w.haunt = CalciumTrap.inLiveHaunt(level, player.blockPosition());
            player.removeEffect(ModRegistry.PREDATORY_DARKNESS.get());
        }

        if (w.haunt && player.tickCount % 40 == 0) BoneRemainsBlock.scatterNest(level, player);
        // Yuva yapısına ilk girişte, görmediği bir yere büyük kemik yığını (yapı başına bir kez)
        if (player.tickCount % 40 == 20) BonePileBlock.nest(level, player);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && level.getGameTime() % 20 == 0) {
            Cells.tick(level);
        }
    }

    /** Hücresinden kaçan karanlık en yakındaki oyuncunun peşine düşer. Kimse yoksa yuvasına döner. */
    static void release(ServerLevel level, Vec3 at) {
        if (!level.getGameRules().getBoolean(ModRegistry.RULE_SCP575_HUNT)) return;
        ServerPlayer near = null;
        for (ServerPlayer p : level.players()) {
            if (Scp575.canBeHunted(p) && p.distanceToSqr(at) < 48 * 48
                    && (near == null || p.distanceToSqr(at) < near.distanceToSqr(at))) near = p;
        }
        if (near == null) return;
        Watch w = WATCHES.computeIfAbsent(near.getUUID(), id -> new Watch());
        if (w.stalker == null) w.stalker = Stalker.escaped(near, at);
    }

    private static void forget(ServerPlayer player) {
        Watch w = WATCHES.remove(player.getUUID());
        if (w != null && w.stalker != null) player.removeEffect(ModRegistry.PREDATORY_DARKNESS.get());
    }

    /** Oyuncu karanlığa vurdu (boşluğa: istemciden paket, bloğa: sunucu olayı). */
    public static void onSwing(ServerPlayer player) {
        Watch w = WATCHES.get(player.getUUID());
        if (w != null && w.stalker != null) w.stalker.struck(player.getEyePosition(), player.getLookAngle());
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            onSwing(player);
        }
    }

    /** Yanına ışık koymak (meşale, fener...) karanlığı dağıtır: sönen bir çığlık atıp bir süre çekilir. */
    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) return;
        if (event.getPlacedBlock().getLightEmission() < 10) return;
        Watch w = WATCHES.get(player.getUUID());
        if (w != null && w.stalker != null) w.stalker.lightPlaced(level, event.getPos());
    }

    /**
     * Yuvada canavar doğmaz (kullanıcı, 2026-12-21): karanlıkta vuran her şey 575 olsun; görünmez darbeyle iskeletin oku
     * karışmasın. Karanlık orada yaşayanı zaten yer. Yalnız doğal doğma; kafesler ve büyücüler etkilenmez.
     */
    @SubscribeEvent
    public static void onSpawnCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL || !(event.getEntity() instanceof Enemy)) return;
        ServerLevel level = event.getLevel().getLevel();
        if (!level.getGameRules().getBoolean(ModRegistry.RULE_SCP575_HUNT)) return;
        if (CalciumTrap.inLiveHaunt(level, BlockPos.containing(event.getX(), event.getY(), event.getZ()))) event.setResult(Event.Result.DENY);
    }

    /** Karanlığın öldürdüğü canlıdan geriye yalnız kemik ve kemik kalıntısı kalır. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (e instanceof ServerPlayer p) forget(p);
        if (!(e.level() instanceof ServerLevel level) || !Scp575.killedBy(event.getSource())) return;

        level.playSound(null, e.getX(), e.getY(), e.getZ(), ModRegistry.SCP575_CRUNCH.get(), SoundSource.HOSTILE, 1.2F, 0.7F);
        level.sendParticles(ParticleTypes.WHITE_ASH, e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), 40,
                e.getBbWidth() * 0.5, e.getBbHeight() * 0.4, e.getBbWidth() * 0.5, 0.02);

        BlockPos feet = e.blockPosition();
        int spots = e instanceof Player ? 4 : 2;
        for (int i = 0; i < 12 && spots > 0; i++) {
            BlockPos p = i == 0 ? feet : feet.offset(level.random.nextInt(3) - 1, 0, level.random.nextInt(3) - 1);
            if (BoneRemainsBlock.place(level, p)) spots--;
        }
        if (e instanceof Player) {
            e.spawnAtLocation(new ItemStack(Items.BONE, 2 + level.random.nextInt(3)));
        }
    }

    /** Hayvanların ve canavarların eti emilir; düşen eşyaların yerini kemik alır. Oyuncu eşyalarına dokunulmaz. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity e = event.getEntity();
        if (e instanceof Player || !Scp575.killedBy(event.getSource())) return;
        event.getDrops().clear();
        event.getDrops().add(new ItemEntity(e.level(), e.getX(), e.getY(), e.getZ(),
                new ItemStack(Items.BONE, 1 + e.level().random.nextInt(2))));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) forget(p);
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) forget(p);
    }
}
