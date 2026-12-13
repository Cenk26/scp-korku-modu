package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Kanlı yağmurun kendisi: ne zaman başlayacağı, nereye yağdığı, denizaltının yeri ve dalgıçların gelişi.
 * Dünyayla birlikte kaydedilir. Denizaltı ve dalgıçlar kaydedilmez; buradan yeniden oluşturulur.
 */
public final class BloodRain extends SavedData {
    private static final String NAME = "scpkorku_blood_rain";

    private boolean active;
    private int age;
    private BlockPos center = BlockPos.ZERO;
    private BlockPos berth = BlockPos.ZERO;
    private boolean alongX;
    /** Denizaltı var mı? Dönüş yağmuru, yakında büyük su olmasa da yağar. */
    private boolean hull = true;
    /** Sıradaki yağmura kalan tick. Uyuyarak geçen geceler de sayılır. */
    private int wait = -1;

    private long lastDayTime = -1;
    private int nextWave;
    private int wave;
    /** Götürülen köylülerin dalgıç olarak çıkacağı anlar. */
    private final List<Long> recruits = new ArrayList<>();

    /**
     * Dalgıç olarak dönüp yağmur dinince giysisinden dökülen oyuncu. Sonraki yağmurlarda mürettebatın arasında,
     * kendi adıyla gelebilir.
     *
     * @param keepsake ölürken üstünde olan bir eşyanın adı
     * @param seen     öldüğünden beri en az bir kez geldi
     */
    record Lost(UUID id, String name, @Nullable Component keepsake, boolean seen) {
        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", id);
            tag.putString("Name", name);
            if (keepsake != null) tag.putString("Item", Component.Serializer.toJson(keepsake));
            tag.putBoolean("Seen", seen);
            return tag;
        }

        static Lost load(CompoundTag tag) {
            return new Lost(tag.getUUID("Id"), tag.getString("Name"), tag.contains("Item") ? Component.Serializer.fromJson(tag.getString("Item")) : null, tag.getBoolean("Seen"));
        }

        static Lost of(ServerPlayer p) {
            Inventory inv = p.getInventory();
            ItemStack held = inv.getSelected();
            for (int i = 0; i < inv.items.size() && held.isEmpty(); i++) held = inv.items.get(i);
            return new Lost(p.getUUID(), p.getGameProfile().getName(), held.isEmpty() ? null : held.getHoverName(), false);
        }
    }

    private static final int MAX_LOST = 12;
    private final List<Lost> lost = new ArrayList<>();
    /** Bu yağmurda adıyla gelecek olan; geldiyse ya da kimse gelmeyecekse null. */
    @Nullable
    private UUID coming;

    public static BloodRain get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(BloodRain::load, BloodRain::new, NAME);
    }

    private static BloodRain load(CompoundTag tag) {
        BloodRain r = new BloodRain();
        r.active = tag.getBoolean("Active");
        r.age = tag.getInt("Age");
        r.center = BlockPos.of(tag.getLong("Center"));
        r.berth = BlockPos.of(tag.getLong("Berth"));
        r.alongX = tag.getBoolean("AlongX");
        r.wait = tag.getInt("Wait");
        r.hull = !tag.getBoolean("NoHull");
        for (Tag t : tag.getList("Lost", Tag.TAG_COMPOUND)) r.lost.add(Lost.load((CompoundTag) t));
        if (tag.hasUUID("Coming")) r.coming = tag.getUUID("Coming");
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("Active", active);
        tag.putInt("Age", age);
        tag.putLong("Center", center.asLong());
        tag.putLong("Berth", berth.asLong());
        tag.putBoolean("AlongX", alongX);
        tag.putInt("Wait", wait);
        tag.putBoolean("NoHull", !hull);
        ListTag names = new ListTag();
        for (Lost l : lost) names.add(l.save());
        tag.put("Lost", names);
        if (coming != null) tag.putUUID("Coming", coming);
        return tag;
    }

    public boolean isActive() {
        return active;
    }

    public BlockPos center() {
        return center;
    }

    /** Denizaltının durduğu yer (suyun en üst bloğu). */
    public Vec3 submarine() {
        return Vec3.atBottomCenterOf(berth.above());
    }

    boolean hasSubmarine() {
        return hull;
    }

    /** Yağmurun dinmesine kalan süre. */
    int left() {
        return active ? Scp1861.DURATION - age : 0;
    }

    /** Burada kanlı yağmur yağıyor mu? Üstünün kapalı olması fark etmez. */
    public boolean covers(Level level, double x, double z) {
        return active && level.dimension() == Level.OVERWORLD
                && Mth.square(x - center.getX() - 0.5) + Mth.square(z - center.getZ() - 0.5) <= Scp1861.RADIUS * Scp1861.RADIUS;
    }

    /** Son düdük çaldı mı? */
    public boolean lastCall() {
        return active && age >= Scp1861.DURATION - Scp1861.LAST_CALL;
    }

    // ------------------------------------------------------------------ başlangıç ve bitiş

    /** @return false: yakında denizaltının sığacağı kadar su yok */
    public boolean start(ServerLevel level, ServerPlayer player) {
        if (active) return true;
        Scp1861.Berth found = Scp1861.findWater(level, player.blockPosition());
        if (found == null) return false;
        begin(level, player.blockPosition(), found, 0);
        return true;
    }

    /** Su dünyasından biri dönüyor: yağmur onun kıyısında yeniden başlar. Zaten yağıyorsa o yağmurla gelir. */
    void welcome(ServerLevel level, BlockPos at) {
        if (active) {
            age = Math.min(age, Scp1861.DURATION - 5 * 60 * 20);
            setDirty();
            Scp1861Network.sync(level.getServer(), this);
            return;
        }
        begin(level, at, Scp1861.findWater(level, at), Scp1861.RETURN_AGE);
        nextWave = age + 15 * 20;
        if (hull) horn(level);
    }

    /** Denizaltına biri götürüldü: yağmur biraz daha sürer. */
    void extend(ServerLevel level) {
        age = Math.min(age, Math.max(age - Scp1861.EXTENSION, Scp1861.RETURN_AGE));
        setDirty();
        Scp1861Network.sync(level.getServer(), this);
    }

    /** Götürülen köylü birazdan giysisiyle çıkar. */
    void recruit(ServerLevel level) {
        recruits.add(level.getGameTime() + Scp1861.RECRUIT);
    }

    /** Mürettebata katıldı. */
    void remember(ServerPlayer p) {
        lost.removeIf(l -> l.id().equals(p.getUUID()));
        lost.add(Lost.of(p));
        if (lost.size() > MAX_LOST) lost.remove(0);
        setDirty();
    }

    /** Yeni yağmurda kim adıyla gelecek? Öldükten sonraki ilk yağmura kesin gelir, sonrakilere ara sıra. */
    private void choose(RandomSource random) {
        coming = null;
        if (lost.isEmpty()) return;
        coming = lost.stream().filter(l -> !l.seen()).map(Lost::id).findFirst().orElse(null);
        if (coming == null && random.nextBoolean()) coming = lost.get(random.nextInt(lost.size())).id();
    }

    /** Beklenen kişi şimdi bu oyuncuya mı gelsin? Sahibi yağmurun altındaysa ona gider. */
    @Nullable
    private Lost arriving(ServerLevel level, ServerPlayer player) {
        if (coming == null || Returned.is(player)) return null;
        if (!coming.equals(player.getUUID()) && level.getPlayerByUUID(coming) instanceof ServerPlayer owner
                && owner.isAlive() && !owner.isSpectator() && covers(level, owner.getX(), owner.getZ())) return null;
        return lost.stream().filter(l -> l.id().equals(coming)).findFirst().orElse(null);
    }

    private void arrived(Lost who) {
        coming = null;
        lost.replaceAll(l -> l.id().equals(who.id()) ? new Lost(l.id(), l.name(), l.keepsake(), true) : l);
        setDirty();
    }

    private void begin(ServerLevel level, BlockPos at, @Nullable Scp1861.Berth found, int from) {
        active = true;
        age = from;
        wave = 0;
        nextWave = Scp1861.DIVERS_AT;
        center = at;
        hull = found != null;
        berth = hull ? found.pos() : at;
        alongX = hull && found.alongX();
        recruits.clear();
        coming = null;
        if (from == 0) choose(level.random);
        setDirty();
        keepRaining(level);
        Scp1861Network.sync(level.getServer(), this);
        for (ServerPlayer p : level.players()) {
            if (covers(level, p.getX(), p.getZ())) {
                p.displayClientMessage(Component.translatable("message.scpkorku.blood_rain")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
            }
        }
    }

    /** Yağmur diner: dalgıçlar suya dönüşür, kırmızılık gider, bir süre daha sıradan yağmur yağar. */
    public void stop(ServerLevel level) {
        if (!active) return;
        active = false;
        wait = Scp1861.WAIT;
        setDirty();
        for (DiverEntity diver : divers(level)) diver.vanish();
        for (SubmarineEntity sub : level.getEntities(ModRegistry.SUBMARINE.get(), s -> true)) sub.dive();
        if (level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) {
            level.setWeatherParameters(0, 45 * 20, true, false);
        } else {
            level.setWeatherParameters(6000, 0, false, false);
        }
        Scp1861Network.sync(level.getServer(), this);
    }

    // ------------------------------------------------------------------ akış

    void tick(ServerLevel level) {
        if (active) {
            run(level);
            return;
        }
        long day = level.getDayTime();
        int passed = lastDayTime < 0 ? 1 : (int) Mth.clamp(day - lastDayTime, 1, Scp1861.DAY);
        lastDayTime = day;
        if (wait < 0 || wait > Scp1861.WAIT) wait = Scp1861.WAIT;
        if (!level.getGameRules().getBoolean(ModRegistry.RULE_SCP1861_RAIN) || level.players().isEmpty()) return;
        wait -= passed;
        if (wait <= 0) {
            wait = 60 * 20; // Yakında su yoksa bir dakika sonra yeniden dener.
            List<ServerPlayer> players = level.getPlayers(p -> !p.isSpectator() && p.isAlive());
            if (!players.isEmpty()) start(level, players.get(level.random.nextInt(players.size())));
        }
        if (level.getGameTime() % 200 == 0) setDirty();
    }

    private void run(ServerLevel level) {
        lastDayTime = level.getDayTime();
        age++;
        if (age % 20 == 0) {
            keepRaining(level);
            setDirty();
        }
        if (age % 200 == 0) Scp1861Network.sync(level.getServer(), this);
        if (!recruits.isEmpty() && level.getGameTime() >= recruits.get(0)) {
            recruits.remove(0);
            if (level.isPositionEntityTicking(berth)) {
                DiverEntity.spawn(level, besideSubmarine(level), level.random.nextBoolean() ? DiverEntity.Mood.CALM : DiverEntity.Mood.PLEAD).recruit();
            }
        }
        int left = Scp1861.DURATION - age;
        if (left <= 0) {
            for (ServerPlayer p : level.players()) {
                if (p.isAlive() && covers(level, p.getX(), p.getZ()) && !Returned.is(p)) {
                    p.displayClientMessage(Component.translatable("message.scpkorku.blood_rain_survived").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
                }
            }
            stop(level);
            return;
        }

        if (age >= Scp1861.SURFACE_AT && left > Scp1861.DIVE && age % 20 == 0) ensureSubmarine(level);
        if (left == Scp1861.LAST_CALL) {
            horn(level);
            for (ServerPlayer p : level.players()) {
                if (covers(level, p.getX(), p.getZ())) {
                    p.displayClientMessage(Component.translatable("message.scpkorku.blood_rain_last_call")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
                }
            }
        }
        if (left == Scp1861.DIVE) {
            for (SubmarineEntity sub : level.getEntities(ModRegistry.SUBMARINE.get(), s -> true)) sub.dive();
        }
        if (age >= nextWave && left > Scp1861.LAST_CALL) {
            nextWave = age + Mth.nextInt(level.random, 22 * 20, 40 * 20);
            for (ServerPlayer p : level.players()) sendDivers(level, p);
            wave++;
        }
    }

    private void keepRaining(ServerLevel level) {
        level.setWeatherParameters(0, 60 * 20, true, false);
    }

    private void ensureSubmarine(ServerLevel level) {
        if (!hull || !level.isPositionEntityTicking(berth)) return;
        if (!level.getEntities(ModRegistry.SUBMARINE.get(), s -> !s.isRemoved()).isEmpty()) return;
        SubmarineEntity sub = new SubmarineEntity(ModRegistry.SUBMARINE.get(), level);
        // Yeni çıkıyorsa suyun altından yükselir, kayıttan dönülüyorsa zaten yüzeydedir.
        boolean fresh = age < Scp1861.SURFACE_AT + 40;
        sub.place(submarine(), alongX, fresh ? 0.0F : 1.0F);
        level.addFreshEntity(sub);
        if (fresh) horn(level);
    }

    private void horn(ServerLevel level) {
        Vec3 pos = submarine();
        SoundEvent horn = ModRegistry.SCP1861_HORN.get();
        level.playSound(null, pos.x, pos.y + 3, pos.z, horn, SoundSource.HOSTILE, 10.0F, 1.0F);
    }

    /** Denizaltıya alır. Dönerse denizaltının yanındaki kıyıda uyanır. */
    void takeAboard(ServerPlayer player) {
        SubmarineInterior.board(player, SubmarineInterior.shore(player.serverLevel(), submarine(), center));
    }

    // ------------------------------------------------------------------ dalgıçların gelişi

    private static List<? extends DiverEntity> divers(ServerLevel level) {
        return level.getEntities(ModRegistry.DIVER.get(), d -> !d.isRemoved());
    }

    private void sendDivers(ServerLevel level, ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive() || !covers(level, player.getX(), player.getZ())) return;
        // Derin mağaradakini bulamazlar.
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ());
        if (surface - player.getY() > 14) return;

        int around = (int) divers(level).stream().filter(d -> d.distanceToSqr(player) < 64 * 64).count();
        // Dönenin yanında yalnızca birkaç yoldaşı olur.
        int count = Math.min((Returned.is(player) ? 3 : Scp1861.MAX_DIVERS) - around, wave == 0 ? 2 : 1 + level.random.nextInt(2));
        for (int i = 0; i < count; i++) {
            DiverEntity.Mood mood = wave == 0
                    ? (i == 0 ? DiverEntity.Mood.CALM : DiverEntity.Mood.PLEAD)
                    : wave == 1 && i == 0 ? DiverEntity.Mood.FORCE : DiverEntity.Mood.random(level.random);
            Vec3 pos = spawnPoint(level, player);
            if (pos == null) continue;
            Lost who = wave > 0 ? arriving(level, player) : null;
            if (who != null) {
                DiverEntity.spawn(level, pos, DiverEntity.Mood.CALM).become(who);
                arrived(who);
            } else {
                DiverEntity.spawn(level, pos, mood);
            }
        }
    }

    /** Yükseğe çıkan onlardan saklanamaz: dibine gelip tırmanırlar. */
    private static boolean inReach(int y, ServerPlayer player) {
        return y - player.getY() < 16 && player.getY() - y < 60;
    }

    private Vec3 besideSubmarine(ServerLevel level) {
        double along = level.random.nextDouble() * 12 - 6;
        double side = level.random.nextBoolean() ? 3.4 : -3.4;
        return alongX ? submarine().add(along, -2.0, side) : submarine().add(side, -2.0, along);
    }

    /** Denizaltı yakındaysa onun yanından çıkarlar, değilse yakındaki derin sudan; su yoksa sisin içinden yürüyerek gelirler. */
    @Nullable
    private Vec3 spawnPoint(ServerLevel level, ServerPlayer player) {
        Vec3 sub = submarine();
        double dist = Math.sqrt(player.distanceToSqr(sub));
        if (dist < 56 && (wave == 0 || level.random.nextInt(3) > 0) && level.isPositionEntityTicking(berth)) {
            return besideSubmarine(level);
        }
        double base = Math.atan2(sub.z - player.getZ(), sub.x - player.getX());
        for (int i = 0; i < 24; i++) {
            double angle = base + (level.random.nextDouble() - 0.5) * 3.6;
            double r = 20 + level.random.nextInt(26);
            int x = Mth.floor(player.getX() + Math.cos(angle) * r), z = Mth.floor(player.getZ() + Math.sin(angle) * r);
            if (!level.isPositionEntityTicking(new BlockPos(x, 0, z)) || !covers(level, x, z)) continue;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            if (top - floor < 3 || !inReach(top, player) || !level.isWaterAt(new BlockPos(x, top - 1, z))) continue;
            return new Vec3(x + 0.5, top - 2.4, z + 0.5);
        }
        for (int i = 0; i < 12; i++) {
            double angle = base + (level.random.nextDouble() - 0.5) * 2.4;
            double r = 26 + level.random.nextInt(9);
            int x = Mth.floor(player.getX() + Math.cos(angle) * r), z = Mth.floor(player.getZ() + Math.sin(angle) * r);
            if (!level.isPositionEntityTicking(new BlockPos(x, 0, z)) || !covers(level, x, z)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (!inReach(y, player)) continue;
            return new Vec3(x + 0.5, y, z + 0.5);
        }
        return null;
    }
}
