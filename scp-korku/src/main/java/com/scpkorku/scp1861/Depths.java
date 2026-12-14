package com.scpkorku.scp1861;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Su dünyası: üst dünyanın batık kopyası ({@link Drowning} kopyalar). Oyuncu kendi evini, kendi köyünü suyun altında
 * bulur; insanların yerinde gözü ve ağzı olmayan bedenler ({@link BodyEntity}) asılı durur. Onlardan başka kimse yoktur.
 *
 * <p>On dakika sonra çan çalar ve denizaltı geri gelir. Çanı kaçıran orada kalır.</p>
 */
public final class Depths extends SavedData {
    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(ScpKorku.MODID, "scp1861_depths"));
    private static final String NAME = "scpkorku_depths";
    /** Oyuncunun çevresinde bu kadar alan (chunk) hazır tutulur; sisin ötesi görünmez. */
    private static final int RADIUS = 3;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("scpkorku_depths", Comparator.comparingLong(ChunkPos::toLong), 100);
    private static final ChunkPos[] AROUND = around();
    /** Denizaltının yarı boyu ve yarı eni. */
    private static final int HALF_LENGTH = 14, HALF_WIDTH = 2;
    private static final int THOUGHTS = 7;

    /** Birinin buradaki kalışı. */
    private static final class Stay {
        final Vec3 back;
        int time;
        int nextBody = 200, nextEvent = 900, lastThought = -1;
        final Set<UUID> met = new HashSet<>();
        @Nullable
        SubmarineEntity sub;

        Stay(Vec3 back) {
            this.back = back;
        }
    }

    private final Map<UUID, Stay> stays = new HashMap<>();
    private final LongOpenHashSet copied = new LongOpenHashSet();
    /** Birinin ineceği yerler ve ne zamana kadar hazır tutulacakları. */
    private final Map<ChunkPos, Integer> warm = new HashMap<>();

    private Depths() {}

    private static Depths load(CompoundTag tag) {
        Depths d = new Depths();
        for (long l : tag.getLongArray("Copied")) d.copied.add(l);
        for (Tag t : tag.getList("Stays", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Stay s = new Stay(new Vec3(c.getDouble("X"), c.getDouble("Y"), c.getDouble("Z")));
            s.time = c.getInt("Time");
            s.nextBody = s.time + 100;
            s.nextEvent = s.time + 400;
            d.stays.put(c.getUUID("Id"), s);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLongArray("Copied", copied.toLongArray());
        ListTag list = new ListTag();
        stays.forEach((id, s) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("Id", id);
            c.putDouble("X", s.back.x);
            c.putDouble("Y", s.back.y);
            c.putDouble("Z", s.back.z);
            c.putInt("Time", s.time);
            list.add(c);
        });
        tag.put("Stays", list);
        return tag;
    }

    @Override
    public boolean isDirty() {
        return super.isDirty() || !stays.isEmpty();
    }

    public static boolean isDepths(Level level) {
        return level.dimension() == DIMENSION;
    }

    static Depths get(ServerLevel depths) {
        return depths.getDataStorage().computeIfAbsent(Depths::load, Depths::new, NAME);
    }

    private static ChunkPos[] around() {
        int side = RADIUS * 2 + 1;
        ChunkPos[] all = new ChunkPos[side * side];
        for (int i = 0; i < all.length; i++) all[i] = new ChunkPos(i % side - RADIUS, i / side - RADIUS);
        Arrays.sort(all, Comparator.comparingInt(p -> p.x * p.x + p.z * p.z));
        return all;
    }

    // ------------------------------------------------------------------ kopya

    /** Birazdan buraya biri inecek: gerçek dünya yüklenir, kopyası çıkarılır. */
    static void prepare(MinecraftServer server, Vec3 at) {
        ServerLevel level = server.getLevel(DIMENSION);
        if (level == null) return;
        Depths depths = get(level);
        // Kimse yokken gelen, dünyanın bugünkü halini bulur.
        if (depths.stays.isEmpty() && depths.warm.isEmpty()) {
            depths.copied.clear();
            depths.setDirty();
        }
        depths.warm.put(new ChunkPos(BlockPos.containing(at)), server.getTickCount() + 200);
    }

    static boolean isReady(MinecraftServer server, Vec3 at) {
        ServerLevel level = server.getLevel(DIMENSION);
        if (level == null) return true;
        ChunkPos c = new ChunkPos(BlockPos.containing(at));
        Depths depths = get(level);
        for (ChunkPos o : AROUND) if (!depths.copied.contains(ChunkPos.asLong(c.x + o.x, c.z + o.z))) return false;
        return true;
    }

    private void copyAround(ServerLevel depths, ChunkPos c, long until) {
        ServerLevel overworld = depths.getServer().overworld();
        if (depths.getGameTime() % 20 == 0) {
            overworld.getChunkSource().addRegionTicket(TICKET, c, RADIUS, c);
            depths.getChunkSource().addRegionTicket(TICKET, c, RADIUS, c);
        }
        for (ChunkPos o : AROUND) {
            int x = c.x + o.x, z = c.z + o.z;
            if (copied.contains(ChunkPos.asLong(x, z))) continue;
            LevelChunk from = overworld.getChunkSource().getChunkNow(x, z), to = depths.getChunkSource().getChunkNow(x, z);
            if (from == null || to == null) continue;
            Drowning.copy(depths, from, to);
            copied.add(ChunkPos.asLong(x, z));
            setDirty();
            if (System.nanoTime() > until) return;
        }
    }

    // ------------------------------------------------------------------ iniş

    private record Berth(Vec3 pos, boolean alongX) {}

    /** Gövdenin sığacağı en düz yer. */
    private static Berth berth(ServerLevel level, Vec3 near, int min, int max) {
        Berth best = null;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < 40; i++) {
            double a = level.random.nextDouble() * Mth.TWO_PI, d = Mth.lerp(level.random.nextDouble(), min, max);
            int x = Mth.floor(near.x + Math.cos(a) * d), z = Mth.floor(near.z + Math.sin(a) * d);
            boolean alongX = i % 2 == 0;
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (int l = -HALF_LENGTH; l <= HALF_LENGTH; l += 2) {
                for (int w = -HALF_WIDTH; w <= HALF_WIDTH; w += 2) {
                    int h = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x + (alongX ? l : w), z + (alongX ? w : l));
                    low = Math.min(low, h);
                    high = Math.max(high, h);
                }
            }
            double score = (high - low) * 3 + Math.abs(high - near.y) * 0.5;
            if (score < bestScore) {
                bestScore = score;
                best = new Berth(new Vec3(x + 0.5, high, z + 0.5), alongX);
            }
        }
        return best;
    }

    private static SubmarineEntity spawnSub(ServerLevel level, Berth berth, double above, boolean hovering) {
        SubmarineEntity sub = new SubmarineEntity(ModRegistry.SUBMARINE.get(), level);
        sub.place(berth.pos.add(0.0, above, 0.0), berth.alongX, hovering ? 1.0F : 0.0F);
        level.addFreshEntity(sub);
        return sub;
    }

    /** Gövdenin altındaki kapaktan bırakılır; ağır giysi onu dibe indirir, denizaltı karanlığa çekilir. */
    static void enter(ServerPlayer player, Vec3 back) {
        ServerLevel level = player.server.getLevel(DIMENSION);
        if (level == null) return;
        Depths depths = get(level);
        Stay stay = new Stay(back);
        depths.stays.put(player.getUUID(), stay);
        depths.setDirty();
        Berth berth = berth(level, back, 0, 7);
        stay.sub = spawnSub(level, berth, 11.0, true);
        player.stopRiding();
        player.teleportTo(level, berth.pos.x, berth.pos.y + 5.0, berth.pos.z, player.getYRot(), 20.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.setAirSupply(player.getMaxAirSupply());
    }

    Vec3 back(ServerPlayer player) {
        Stay stay = stays.get(player.getUUID());
        return stay != null ? stay.back : SubmarineInterior.spawn(player.server);
    }

    void forget(ServerPlayer player) {
        Stay stay = stays.remove(player.getUUID());
        if (stay != null && stay.sub != null && stays.values().stream().noneMatch(s -> s.sub == stay.sub)) stay.sub.dive();
        setDirty();
    }

    // ------------------------------------------------------------------ akış

    void tick(ServerLevel level) {
        long until = System.nanoTime() + 7_000_000L;
        int now = level.getServer().getTickCount();
        warm.values().removeIf(t -> t < now);
        for (ChunkPos c : List.copyOf(warm.keySet())) copyAround(level, c, until);
        for (ServerPlayer p : List.copyOf(level.players())) {
            copyAround(level, p.chunkPosition(), until);
            if (!p.isAlive() || p.isSpectator() || SubmarineInterior.isMoving(p)) continue;
            Stay stay = stays.computeIfAbsent(p.getUUID(), id -> new Stay(SubmarineInterior.spawn(level.getServer())));
            stay.time++;
            visit(level, p, stay);
        }
    }

    private void visit(ServerLevel level, ServerPlayer p, Stay stay) {
        // Burada acıkılmaz.
        if (stay.time % 20 == 0) p.getFoodData().setExhaustion(0.0F);
        if (stay.time == 70) tell(p, "message.scpkorku.depths_enter", ChatFormatting.DARK_AQUA);
        if (stay.time == 160 && stay.sub != null) {
            stay.sub.dive();
            stay.sub = null;
        }
        if (stay.time >= Scp1861.STAY) {
            bell(level, p, stay, stay.time - Scp1861.STAY);
            return;
        }
        if (stay.time % 20 == 0) people(level, p, stay);
        if (stay.time >= stay.nextBody) wanderer(level, p, stay);
        if (stay.time >= stay.nextEvent) happen(level, p, stay);
    }

    private static void tell(ServerPlayer p, String key, ChatFormatting color) {
        p.displayClientMessage(Component.translatable(key).withStyle(color, ChatFormatting.ITALIC), true);
    }

    void ringNow(ServerPlayer p) {
        Stay stay = stays.get(p.getUUID());
        if (stay != null && stay.time < Scp1861.STAY) stay.time = Scp1861.STAY - 1;
    }

    /** Denizaltı döner; çan sesinden bulunur. Beklediği süre dolunca gider. */
    private void bell(ServerLevel level, ServerPlayer p, Stay stay, int t) {
        if (t < Scp1861.BELL) {
            if (stay.sub == null || stay.sub.isRemoved()) {
                stay.sub = stays.values().stream().map(s -> s.sub).filter(s -> s != null && !s.isRemoved() && !s.isDiving() && s.distanceToSqr(p) < 50 * 50)
                        .findFirst().orElseGet(() -> spawnSub(level, berth(level, p.position(), 18, 28), 3.4, false));
            }
            if (t == 0) tell(p, "message.scpkorku.depths_bell", ChatFormatting.DARK_AQUA);
            if (t == Scp1861.BELL / 2) tell(p, "message.scpkorku.depths_bell_half", ChatFormatting.DARK_AQUA);
            if (t == Scp1861.BELL - 20 * 20) tell(p, "message.scpkorku.depths_bell_last", ChatFormatting.DARK_RED);
            if (t % 110 == 0) sound(p, ModRegistry.SCP1861_BELL.get(), stay.sub.position(), 5.0F, 1.0F);
            if (t % 5 == 0 && stay.sub.isWaiting() && stay.sub.reaches(p)) SubmarineInterior.comeBack(p, stay.back);
            return;
        }
        if (t == Scp1861.BELL) {
            if (stay.sub != null) stay.sub.dive();
            stay.sub = null;
            tell(p, "message.scpkorku.depths_left", ChatFormatting.DARK_RED);
        }
        if (t == Scp1861.BELL + 100) {
            p.playNotifySound(SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.8F, 0.6F);
            Melting.start(p, Melting.Cause.LOST);
        }
    }

    // ------------------------------------------------------------------ bedenler

    /** Üst dünyada o an orada yaşayanların yerinde bir beden durur; senin yatağında da sen. */
    private void people(ServerLevel level, ServerPlayer p, Stay stay) {
        ServerLevel overworld = level.getServer().overworld();
        for (Villager v : overworld.getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(30.0, 16.0, 30.0))) {
            if (p.distanceTo(v) < 12.0 || !stay.met.add(v.getUUID())) continue;
            if (!level.getEntitiesOfClass(BodyEntity.class, v.getBoundingBox().inflate(1.0)).isEmpty()) continue;
            Vec3 at = floor(level, v.position());
            if (at != null) BodyEntity.spawn(level, at, BodyEntity.Kind.VILLAGER, v.getYRot(), null);
        }
        BlockPos bed = p.getRespawnPosition();
        if (bed == null || p.getRespawnDimension() != Level.OVERWORLD || !bed.closerToCenterThan(p.position(), 30.0)
                || bed.closerToCenterThan(p.position(), 5.0) || !level.isLoaded(bed)) return;
        BlockState state = level.getBlockState(bed);
        if (!(state.getBlock() instanceof BedBlock) || !stay.met.add(p.getUUID())) return;
        Direction facing = state.getValue(BedBlock.FACING);
        BlockPos head = state.getValue(BedBlock.PART) == BedPart.HEAD ? bed : bed.relative(facing);
        BodyEntity.spawn(level, Vec3.atBottomCenterOf(head).add(0.0, 0.5625, 0.0), BodyEntity.Kind.SELF, facing.toYRot(), p).lieDown();
    }

    /** Yolunu yitirmişler: sisin kıyısında tek başına ya da birkaçı yan yana, aynı yöne bakarak durur. Zamanla çoğalırlar. */
    private void wanderer(ServerLevel level, ServerPlayer p, Stay stay) {
        RandomSource random = level.random;
        stay.nextBody = stay.time + 120 + random.nextInt(160);
        int near = level.getEntitiesOfClass(BodyEntity.class, p.getBoundingBox().inflate(40.0)).size();
        if (near >= 3 + Math.min(9, stay.time / 1200)) return;
        double a = random.nextDouble() * Mth.TWO_PI, d = 21.0 + random.nextDouble() * 5.0;
        Vec3 middle = p.position().add(Math.cos(a) * d, 0.0, Math.sin(a) * d);
        int count = stay.time > 2400 && random.nextInt(3) == 0 ? 3 + random.nextInt(3) : 1;
        float yaw = random.nextFloat() * 360.0F;
        for (int i = 0; i < count; i++) {
            Vec3 at = floor(level, count == 1 ? middle : middle.add((i - count / 2) * 1.5, 0.0, random.nextDouble() * 1.4));
            if (at == null) continue;
            // Geç vakitte aralarında tanıdık biri çıkabilir.
            boolean self = count == 1 && stay.time > 3600 && random.nextInt(5) == 0;
            BodyEntity.spawn(level, at, self ? BodyEntity.Kind.SELF : BodyEntity.Kind.SAILOR, yaw, p);
        }
    }

    /** O yükseklikteki zemin; ayakta durulacak yer yoksa null. */
    @Nullable
    private static Vec3 floor(ServerLevel level, Vec3 near) {
        BlockPos.MutableBlockPos q = BlockPos.containing(near).mutable().move(0, 7, 0);
        if (!level.isLoaded(q)) return null;
        int open = 0;
        for (int i = 0; i < 20; i++, q.move(0, -1, 0)) {
            BlockState s = level.getBlockState(q);
            if (s.getCollisionShape(level, q).isEmpty()) {
                open++;
            } else {
                if (open >= 3) return new Vec3(near.x, q.getY() + s.getCollisionShape(level, q).max(Direction.Axis.Y), near.z);
                open = 0;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ olaylar

    /** Arada bir: uzaktan bir inilti, ensede bir fısıltı, yukarıdan ağır ağır inen bir beden. Hiçbiri zarar vermez. */
    private void happen(ServerLevel level, ServerPlayer p, Stay stay) {
        RandomSource random = level.random;
        stay.nextEvent = stay.time + 500 + random.nextInt(600);
        Vec3 look = Vec3.directionFromRotation(0.0F, p.getYRot());
        switch (random.nextInt(6)) {
            case 0 -> sound(p, ModRegistry.SCP1861_GROAN.get(), p.position().add(random.nextGaussian() * 18, 10, random.nextGaussian() * 18), 1.6F, 0.6F);
            case 1, 2 -> sound(p, ModRegistry.SCP1861_WHISPER.get(), p.getEyePosition().subtract(look.scale(1.6)), 0.9F, 0.9F + random.nextFloat() * 0.2F);
            case 3, 4 -> {
                Vec3 at = p.position().add(look.scale(5.0 + random.nextDouble() * 3.0)).add(0.0, 11.0, 0.0);
                if (level.noCollision(new AABB(at.x - 0.4, p.getY() + 2.0, at.z - 0.4, at.x + 0.4, at.y + 2.0, at.z + 0.4))) {
                    BodyEntity.spawn(level, at, BodyEntity.Kind.SAILOR, p.getYRot() + 180.0F, p).sink();
                    sound(p, ModRegistry.SCP1861_GROAN.get(), at, 0.8F, 0.8F);
                } else {
                    think(p, stay, random);
                }
            }
            default -> think(p, stay, random);
        }
    }

    private static void think(ServerPlayer p, Stay stay, RandomSource random) {
        int pick = random.nextInt(THOUGHTS);
        if (pick == stay.lastThought) pick = (pick + 1) % THOUGHTS;
        stay.lastThought = pick;
        tell(p, "message.scpkorku.depths_thought." + pick, ChatFormatting.GRAY);
    }

    /** Yalnızca bu oyuncu duyar. */
    private static void sound(ServerPlayer p, SoundEvent sound, Vec3 at, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.HOSTILE,
                at.x, at.y, at.z, volume, pitch, p.getRandom().nextLong()));
    }

    /** Sandıkların içinde yalnızca su vardır; yataklarda uyunmaz. */
    static InteractionResult use(Player player, Level level, BlockPos pos, InteractionHand hand) {
        boolean bed = level.getBlockState(pos).getBlock() instanceof BedBlock;
        if (!bed && (player.isCreative() || !(level.getBlockEntity(pos) instanceof BaseContainerBlockEntity))) return InteractionResult.PASS;
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p) {
            tell(p, bed ? "message.scpkorku.depths_bed" : "message.scpkorku.depths_chest", ChatFormatting.GRAY);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
