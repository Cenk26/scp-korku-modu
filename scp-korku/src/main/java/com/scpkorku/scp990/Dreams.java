package com.scpkorku.scp990;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import com.scpkorku.scp009.Scp009;
import com.scpkorku.scp1861.BloodRain;
import com.scpkorku.scp1861.Melting;
import com.scpkorku.scp1861.Returned;
import com.scpkorku.scp990.DreamNetwork.Kind;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * SCP-990: iki ile altı gecede bir, uyuyan oyunculardan birinin rüyasına girer ve henüz bilinmeyen bir SCP'den adını, ne
 * olduğunu ve yerini söylemeden söz eder. Rüya ayrı bir boyutta geçer ({@link Overlook}): önce bankın arkasında ayaktasın,
 * sonra yanında oturuyorsun, en sonda o uçurumun kenarında duruyor. Oyuncu yalnızca başını çevirir; bitince yatağında
 * uyur halde uyanır ve gece her zamanki gibi geçer.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Dreams {
    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(ScpKorku.MODID, "scp990_dream"));

    /** İki rüya arasındaki gece sayısı. */
    static final int MIN_NIGHTS = 2, MAX_NIGHTS = 6;
    /** Hangi SCP'lerden söz ettiği. Yeni SCP: dil dosyalarına dream.scpkorku.<ad>_<n>.<satır> yaz, sesleri üret, adı buraya ekle. */
    private static final List<String> SUBJECTS = List.of("scp3000_");

    private static final int FALL_TICKS = 36, READY_LIMIT = 220, PAUSE = 30, BLAST_TICKS = 114, SHOCK = 86;
    private static final String RET = "scpkorku_dream_ret";
    /** Yer değiştirirken görüntünün titrediği süre. */
    public static final int SWAP_TICKS = 16;
    static final float STAND_EYE = 1.55F, SIT_EYE = 1.2F;

    private static final Map<UUID, Dream> DREAMS = new HashMap<>();

    private Dreams() {}

    public static boolean inDream(Player player) {
        return player.level().dimension() == DIMENSION;
    }

    // ------------------------------------------------------------------ kayıt

    /**
     * Sıradaki rüyaya kaç gece kaldığı ve şimdiye kadar anlatılanlar. Geceler dünyanın saatinden değil, hava karardıkça
     * birer birer sayılır: /time set gün sayısını geri alır, saate bakan bir sayaç o dünyada hiç ilerlemezdi.
     */
    private static final class Calendar extends SavedData {
        int left = -1;
        boolean dark;
        String last = "";
        final List<String> seen = new ArrayList<>();

        static Calendar get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(Calendar::load, Calendar::new, "scpkorku_scp990");
        }

        static Calendar load(CompoundTag tag) {
            Calendar c = new Calendar();
            c.left = tag.contains("Left") ? tag.getInt("Left") : -1;
            c.dark = tag.getBoolean("Dark");
            c.last = tag.getString("Last");
            for (Tag t : tag.getList("Seen", Tag.TAG_STRING)) c.seen.add(t.getAsString());
            return c;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putInt("Left", left);
            tag.putBoolean("Dark", dark);
            tag.putString("Last", last);
            ListTag list = new ListTag();
            for (String s : seen) list.add(StringTag.valueOf(s));
            tag.put("Seen", list);
            return tag;
        }

        /** Hava kararınca bir gece eksilir. */
        void watch(ServerLevel level) {
            long hour = level.getDayTime() % 24000L;
            boolean now = hour >= 12500L && hour < 23500L;
            if (left < 0) plan(level.random);
            if (now == dark) return;
            dark = now;
            if (now && left > 0) left--;
            setDirty();
        }

        void plan(RandomSource random) {
            left = MIN_NIGHTS + random.nextInt(MAX_NIGHTS - MIN_NIGHTS + 1);
            setDirty();
        }
    }

    /** Bütün rüya metinleri, anlatılış sırasıyla. */
    static List<String> bodies() {
        List<String> all = new ArrayList<>();
        for (String s : SUBJECTS) for (int i = 1; i <= Voice.variants(s); i++) all.add(s + i);
        return all;
    }

    // ------------------------------------------------------------------ rüya

    private enum Phase { FALL, LOAD, PLAY }

    private record Cue(int at, Runnable run) {}

    private static final class Dream {
        final ServerPlayer player;
        final String body;
        final boolean first, natural;
        int time, slot;
        Phase phase = Phase.FALL;
        /** 0 bankın arkasında, 1 bankta, 2 uyanmadan önce. */
        int stage;
        boolean ready, done;
        /** Akışın bir sonraki adımının vakti (ms), bkz. {@link #early}. */
        long due;
        final List<Cue> cues = new ArrayList<>();
        @Nullable
        DreamManEntity man, shade;
        int shadeStep;
        boolean shadeSeen;
        /** Karaltı 990'ın yerinde mi; {@code swapPlanned} akış yazılırken kullanılır. */
        boolean swapped, swapPlanned;

        Dream(ServerPlayer player, String body, boolean first, boolean natural) {
            this.player = player;
            this.body = body;
            this.first = first;
            this.natural = natural;
        }
    }

    /** Uyandırılıp yatağına dönenler: birkaç tick sonra yeniden uyur sayılırlar ki gece geçsin. */
    private record Waking(ServerPlayer player, BlockPos bed, int[] left) {}

    private static final List<Waking> WAKING = new ArrayList<>();

    @Nullable
    private static String refuse(ServerPlayer p) {
        if (p.server.getLevel(DIMENSION) == null) return "no dimension " + DIMENSION.location();
        if (DREAMS.containsKey(p.getUUID()) || inDream(p)) return "already dreaming";
        if (!p.isAlive() || p.isSpectator() || p.isPassenger()) return "not able to dream";
        if (Scp009.isInfected(p) || p.hasEffect(ModRegistry.PREDATORY_DARKNESS.get())) return "something else has them";
        if (Returned.is(p) || Melting.isMelting(p)) return "a diver does not dream";
        if (p.getPersistentData().getInt("scpkorku_scene") > 0) return "already in a memory";
        if (p.getInventory().items.stream().anyMatch(s -> s.is(ModRegistry.FILLED_SAMPLE_CONTAINER.get()))) return "carrying red ice";
        BloodRain rain = BloodRain.get(p.serverLevel());
        if (rain.isActive() && rain.covers(p.level(), p.getX(), p.getZ())) return "the rain is here";
        return null;
    }

    private static void begin(ServerPlayer p, @Nullable String body, boolean natural) {
        Calendar cal = Calendar.get(p.server);
        List<String> all = bodies();
        if (body == null) {
            // Önce hiç anlatılmamış olanlar sırayla; hepsi bittiyse sonuncu dışında rastgele.
            for (String s : all) {
                if (!cal.seen.contains(s)) {
                    body = s;
                    break;
                }
            }
            if (body == null) {
                do body = all.get(p.getRandom().nextInt(all.size())); while (all.size() > 1 && body.equals(cal.last));
            }
        }
        DREAMS.put(p.getUUID(), new Dream(p, body, cal.seen.isEmpty(), natural));
        DreamNetwork.send(p, Kind.FALL);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        for (Dream d : List.copyOf(DREAMS.values())) {
            try {
                tick(d);
            } catch (RuntimeException e) {
                LogUtils.getLogger().error("[scpkorku] SCP-990 rüyası yarıda kesildi", e);
                wake(d, false);
            }
        }
        WAKING.removeIf(w -> {
            if (--w.left[0] > 0) return false;
            sleepAgain(w.player, w.bed);
            return true;
        });
        if (server.getTickCount() % 5 == 0) visit(server);
    }

    /** Vakti geldiyse uyuyanlardan birini seçer. */
    private static void visit(MinecraftServer server) {
        ServerLevel level = server.overworld();
        Calendar cal = Calendar.get(server);
        cal.watch(level);
        if (cal.left > 0 || level.isDay() || !level.getGameRules().getBoolean(ModRegistry.RULE_SCP990_DREAMS)) return;
        List<ServerPlayer> asleep = new ArrayList<>();
        boolean deep = false;
        for (ServerPlayer p : level.players()) {
            if (!p.isSleeping() || p.getSleepTimer() < 20 || refuse(p) != null) continue;
            asleep.add(p);
            deep |= p.getSleepTimer() >= 50;
        }
        if (deep) begin(asleep.get(level.random.nextInt(asleep.size())), null, true);
    }

    private static void tick(Dream d) {
        ServerPlayer p = d.player;
        d.time++;
        if (p.hasDisconnected() || !p.isAlive() || d.phase != Phase.FALL && !inDream(p)) {
            clean(d);
            DREAMS.remove(p.getUUID());
            p.getPersistentData().remove(RET);
            DreamNetwork.send(p, Kind.CANCEL);
            return;
        }
        switch (d.phase) {
            case FALL -> {
                if (d.natural && !p.isSleeping()) {
                    DREAMS.remove(p.getUUID());
                    DreamNetwork.send(p, Kind.CANCEL);
                } else if (d.time >= FALL_TICKS) enter(d);
            }
            case LOAD -> {
                hold(d);
                if (d.ready && d.time > 10 || d.time > READY_LIMIT) {
                    script(d);
                    d.phase = Phase.PLAY;
                    d.time = 0;
                }
            }
            case PLAY -> {
                if (early(d)) {
                    d.time--;
                    hold(d);
                    return;
                }
                while (!d.cues.isEmpty() && d.cues.get(0).at <= d.time) d.cues.remove(0).run.run();
                if (d.done) return;
                hold(d);
                haunt(d);
            }
        }
    }

    /**
     * Takılan sunucu, kaçırdığı tick'leri arka arkaya işler; sözler ise gerçek zamanda çalar. Akış o sırada hızlanırsa
     * bir sonraki söz öncekinin üstüne biner, bu yüzden adımlar 50 ms'den sık atılmaz.
     */
    private static boolean early(Dream d) {
        long now = Util.getMillis();
        if (now < d.due - 15) return true;
        d.due = Math.max(d.due + 50, now + 10);
        return false;
    }

    static void ready(ServerPlayer p) {
        Dream d = DREAMS.get(p.getUUID());
        if (d != null) d.ready = true;
    }

    private static void enter(Dream d) {
        ServerPlayer p = d.player;
        ServerLevel dream = p.server.getLevel(DIMENSION);
        if (dream == null) {
            DREAMS.remove(p.getUUID());
            return;
        }
        BlockPos bed = p.getSleepingPos().orElse(null);
        if (p.isSleeping()) p.stopSleepInBed(true, false);
        CompoundTag ret = new CompoundTag();
        ret.putString("Dim", p.level().dimension().location().toString());
        ret.putDouble("X", p.getX());
        ret.putDouble("Y", p.getY());
        ret.putDouble("Z", p.getZ());
        ret.putFloat("Yaw", p.getYRot());
        ret.putFloat("Pitch", p.getXRot());
        if (bed != null) ret.putLong("Bed", bed.asLong());
        p.getPersistentData().put(RET, ret);

        while (d.slot < 64 && taken(d)) d.slot++;
        if (d.natural) Calendar.get(p.server).plan(p.getRandom());

        d.phase = Phase.LOAD;
        d.time = 0;
        Vec3 at = spot(d);
        p.teleportTo(dream, at.x, at.y, at.z, 171.0F, 5.0F);
        p.setDeltaMovement(Vec3.ZERO);
        p.refreshDimensions();
        DreamNetwork.send(p, Kind.ENTER);
        Vec3 o = Vec3.atLowerCornerOf(Overlook.origin(d.slot));
        for (DreamManEntity e : dream.getEntitiesOfClass(DreamManEntity.class, p.getBoundingBox().inflate(80.0))) e.discard();
        d.man = DreamManEntity.spawn(dream, o.add(Overlook.MAN_SEAT), 180.0F, false);
        LogUtils.getLogger().info("[scpkorku] SCP-990 rüyası: {} -> {}", p.getGameProfile().getName(), d.body);
    }

    private static boolean taken(Dream d) {
        for (Dream o : DREAMS.values()) if (o != d && o.phase != Phase.FALL && o.slot == d.slot) return true;
        return false;
    }

    private static Vec3 spot(Dream d) {
        return Vec3.atLowerCornerOf(Overlook.origin(d.slot)).add(d.stage == 0 ? Overlook.BEHIND : Overlook.SEAT);
    }

    /** Yalnız başını çevirebilir. */
    private static void hold(Dream d) {
        ServerPlayer p = d.player;
        Vec3 at = spot(d);
        if (p.position().distanceToSqr(at) > 0.04) p.connection.teleport(at.x, at.y, at.z, p.getYRot(), p.getXRot());
    }

    /** Rüyanın bütün akışı: sözlerin süresi kayıtlardan geldiği için baştan bellidir. */
    private static void script(Dream d) {
        RandomSource r = d.player.getRandom();
        String open = "open" + (d.first ? 1 : 2 + r.nextInt(Voice.variants("open") - 1));
        String close = "close" + (d.first ? 1 : 2 + r.nextInt(Voice.variants("close") - 1));
        int t = 60;
        t = say(d, t, open, 1, Voice.lines(open));
        cut(d, t, 1);
        t += 44;
        int last = Voice.lines(d.body);
        t = say(d, t, d.body, 1, last - 1);
        d.cues.add(new Cue(t - 8, () -> {
            if (d.man != null) d.man.glance();
        }));
        t = say(d, t + 12, d.body, last, last);
        t = swap(d, t, false);
        cut(d, t + 6, 2);
        t += 14;
        d.cues.add(new Cue(t, () -> DreamNetwork.send(d.player, Kind.ALARM)));
        t = say(d, t + 46, close, 1, Voice.lines(close) - 1);
        // Son söz, parlamadan sonraki sessizliğe düşer; patlamanın sesi ve rüzgârı ondan sonra gelir.
        int length = Voice.ticks(close, Voice.lines(close)), flash = t + 10 + Math.max(0, length + 4 - (SHOCK - 12));
        say(d, flash + Math.min(12, SHOCK - 4 - length), close, Voice.lines(close), Voice.lines(close));
        d.cues.add(new Cue(flash, () -> DreamNetwork.send(d.player, Kind.BLAST)));
        d.cues.add(new Cue(flash + BLAST_TICKS, () -> {
            // Yarıda kalan rüya anlatılmış sayılmaz.
            Calendar cal = Calendar.get(d.player.server);
            if (!cal.seen.contains(d.body)) cal.seen.add(d.body);
            cal.last = d.body;
            cal.setDirty();
            wake(d, true);
        }));
        d.cues.sort(java.util.Comparator.comparingInt(Cue::at));
        DreamNetwork.send(d.player, Kind.START, "", flash);
        d.shade = null;
        shade(d, 0);
    }

    private static int say(Dream d, int t, String segment, int from, int to) {
        for (int i = from; i <= to; i++) {
            int n = i;
            t = swap(d, t, Voice.shade(segment, n));
            d.cues.add(new Cue(t, () -> DreamNetwork.send(d.player, Kind.LINE, segment + "." + n, Voice.ticks(segment, n))));
            t += Voice.ticks(segment, n) + PAUSE;
        }
        return t;
    }

    /**
     * 990'ın kendi sözleri dışındakileri arkadaki karaltı söyler: o konuşurken 990'ın yerinde oturur, 990 da onun yerinde
     * durur. Görüntüyü istemci değiştirir ({@code DreamView.swapped}); sırası gelen aynı kişiyse bir şey olmaz.
     */
    private static int swap(Dream d, int t, boolean shade) {
        if (d.swapPlanned == shade) return t;
        d.swapPlanned = shade;
        d.cues.add(new Cue(t, () -> {
            DreamNetwork.send(d.player, Kind.SWAP, "", shade ? 1 : 0);
            if (!shade) return;
            d.swapped = true;
            if (d.man != null) d.man.glance();
            if (d.shade == null && d.stage < 2) shade(d, 1);
        }));
        // Yerine dönen karaltı eskisinden bir adım yakındadır.
        if (!shade) d.cues.add(new Cue(t + SWAP_TICKS, () -> {
            d.swapped = false;
            if (d.stage < 2) shade(d, Math.max(2, d.shadeStep));
        }));
        return t + SWAP_TICKS + 14;
    }

    private static void cut(Dream d, int t, int stage) {
        d.cues.add(new Cue(t, () -> DreamNetwork.send(d.player, Kind.CUT, "", stage)));
        // Gözler kapalıyken yer değişir.
        d.cues.add(new Cue(t + 5, () -> {
            d.stage = stage;
            Vec3 o = Vec3.atLowerCornerOf(Overlook.origin(d.slot)), at = spot(d);
            if (stage == 1) d.player.connection.teleport(at.x, at.y, at.z, 176.0F, 2.0F);
            d.player.refreshDimensions();
            if (stage == 2 && d.man != null) d.man.place(o.add(Overlook.MAN_EDGE), false);
            if (stage == 2 && d.shade != null) {
                d.shade.discard();
                d.shade = null;
                d.shadeStep = 99;
            }
        }));
    }

    // ------------------------------------------------------------------ arkadaki karaltı

    /** Arkadaki yolda duran yüzü olmayan biri; bakıp başını çevirdiğinde bir adım daha yakındır. */
    private static final double[] SHADE_Z = {27.0, 17.0, 9.5, 3.6};

    private static void shade(Dream d, int step) {
        if (d.shade != null) d.shade.discard();
        d.shade = null;
        d.shadeStep = step;
        d.shadeSeen = false;
        if (step >= SHADE_Z.length) return;
        BlockPos o = Overlook.origin(d.slot);
        double z = SHADE_Z[step];
        int x = -2 + Math.round(Mth.sin((float) z / 8.0F) * 1.5F);
        if (step == SHADE_Z.length - 1) x = 0;
        int y = Overlook.height(x, (int) z);
        d.shade = DreamManEntity.spawn(d.player.serverLevel(), new Vec3(o.getX() + x + 0.5, o.getY() + y, o.getZ() + z), 180.0F, true);
    }

    private static void haunt(Dream d) {
        if (d.shade == null || d.swapped) return;
        Vec3 to = d.shade.getEyePosition().subtract(d.player.getEyePosition()).multiply(1, 0, 1).normalize();
        Vec3 look = Vec3.directionFromRotation(0.0F, d.player.getYRot());
        double dot = to.dot(look);
        if (dot > 0.8) d.shadeSeen = true;
        // Bankın arkasında ayaktayken çok yaklaşmaz: orada zaten sen duruyorsun.
        else if (d.shadeSeen && dot < 0.1 && d.shadeStep + 1 < (d.stage == 0 ? 2 : SHADE_Z.length + 1)) shade(d, d.shadeStep + 1);
    }

    // ------------------------------------------------------------------ uyanış

    private static void clean(Dream d) {
        d.done = true;
        d.cues.clear();
        if (d.man != null) d.man.discard();
        if (d.shade != null) d.shade.discard();
        d.man = d.shade = null;
    }

    private static void wake(Dream d, boolean sleep) {
        clean(d);
        DREAMS.remove(d.player.getUUID());
        DreamNetwork.send(d.player, Kind.LEAVE);
        goHome(d.player, sleep);
    }

    private static void goHome(ServerPlayer p, boolean sleep) {
        CompoundTag ret = p.getPersistentData().getCompound(RET);
        p.getPersistentData().remove(RET);
        ServerLevel home = ret.isEmpty() ? null : p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(ret.getString("Dim"))));
        if (home == null) {
            BlockPos at = p.server.overworld().getSharedSpawnPos();
            p.teleportTo(p.server.overworld(), at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 0.0F, 0.0F);
        } else {
            p.teleportTo(home, ret.getDouble("X"), ret.getDouble("Y"), ret.getDouble("Z"), ret.getFloat("Yaw"), ret.getFloat("Pitch"));
            if (sleep && ret.contains("Bed")) WAKING.add(new Waking(p, BlockPos.of(ret.getLong("Bed")), new int[]{12}));
        }
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0.0F;
        p.refreshDimensions();
    }

    /** Yatağa geri: vanilla'nın "derin uykuda" saydığı kadar uyumuş sayılır, böylece gece hemen geçer. */
    private static void sleepAgain(ServerPlayer p, BlockPos bed) {
        if (p.hasDisconnected() || !p.isAlive() || p.isSleeping() || p.level().dimension() != Level.OVERWORLD || p.level().isDay()) return;
        if (p.position().distanceToSqr(Vec3.atCenterOf(bed)) > 64.0) return;
        BlockState state = p.level().getBlockState(bed);
        if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.OCCUPIED)) return;
        p.startSleeping(bed);
        ObfuscationReflectionHelper.setPrivateValue(Player.class, p, 100, "f_36110_"); // sleepCounter
        p.serverLevel().updateSleepingPlayerList();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        // Rüyadayken çıkan, yatağının başında uyanır.
        if (event.getEntity() instanceof ServerPlayer p && (inDream(p) || p.getPersistentData().contains(RET))) {
            if (inDream(p)) goHome(p, false);
            else p.getPersistentData().remove(RET);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Dream d = DREAMS.remove(event.getEntity().getUUID());
        if (d != null) clean(d);
        WAKING.removeIf(w -> w.player == event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        DREAMS.clear();
        WAKING.clear();
    }

    /** Rüya boyutunda sahipsiz kalan (ör. komutla ışınlanan) hayatta oyuncu geri gönderilir. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || !inDream(p)) return;
        if (p.tickCount > 40 && !DREAMS.containsKey(p.getUUID()) && !p.isSpectator() && !p.isCreative()) goHome(p, false);
    }

    // ------------------------------------------------------------------ rüyada hiçbir şey incitmez, hiçbir şeye dokunulmaz

    @SubscribeEvent
    public static void onSize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof Player p) || p.level() == null || !inDream(p)) return;
        int stage = -1;
        if (p.level().isClientSide) stage = DreamNetwork.Client.stage;
        else {
            Dream d = DREAMS.get(p.getUUID());
            if (d != null) stage = d.stage;
        }
        if (stage >= 0) event.setNewEyeHeight(stage == 0 ? STAND_EYE : SIT_EYE);
    }

    @SubscribeEvent
    public static void onAttacked(LivingAttackEvent event) {
        if (event.getEntity() instanceof Player p && (inDream(p) || WAKING.stream().anyMatch(w -> w.player == p))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (inDream(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (inDream(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (inDream(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHit(PlayerInteractEvent.LeftClickBlock event) {
        if (inDream(event.getEntity())) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ komutlar

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("scp990").requires(s -> s.hasPermission(2))
                .then(Commands.literal("dream")
                        .executes(c -> dream(c.getSource(), null))
                        .then(Commands.argument("which", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(bodies(), b))
                                .executes(c -> dream(c.getSource(), StringArgumentType.getString(c, "which")))))
                .then(Commands.literal("next").executes(c -> {
                    MinecraftServer server = c.getSource().getServer();
                    Calendar cal = Calendar.get(server);
                    cal.watch(server.overworld());
                    int left = cal.left;
                    c.getSource().sendSuccess(() -> Component.translatable("command.scpkorku.scp990.next", left, cal.seen.size(), bodies().size()), false);
                    return left;
                }))
                .then(Commands.literal("tonight").executes(c -> {
                    MinecraftServer server = c.getSource().getServer();
                    Calendar cal = Calendar.get(server);
                    cal.left = 0;
                    cal.setDirty();
                    c.getSource().sendSuccess(() -> Component.translatable("command.scpkorku.scp990.tonight"), true);
                    return 1;
                })));
    }

    private static int dream(CommandSourceStack source, @Nullable String which) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = source.getPlayerOrException();
        if (which != null && !bodies().contains(which)) {
            source.sendFailure(Component.translatable("command.scpkorku.scp990.unknown"));
            return 0;
        }
        String no = refuse(p);
        if (no != null) {
            source.sendFailure(Component.translatable("command.scpkorku.scp990.failed", no));
            return 0;
        }
        begin(p, which, false);
        return 1;
    }
}
