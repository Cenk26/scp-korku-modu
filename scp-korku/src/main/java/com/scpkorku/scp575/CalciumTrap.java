package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * Kalsiyum tuzağı: SCP-575'i yenmenin yolu (kullanıcının kararı). Oyuncu avlanan karanlığı her yanı kalsiyum
 * olan bir odaya (zemin, duvarlar, tavan ve girişi kapatan blok) çeker; karanlık içerideyken odanın içine ışık
 * konur ya da içerideki bir lamba yanarsa karanlık hapsolur ve dağılır. Yakalandığı yapı karanlık üretmez
 * (bkz. {@link ContainedHaunts}); oda onun hücresi olur, ışığı sönerse kaçabilir (bkz. {@link Cells}).
 */
public final class CalciumTrap {
    /** Kapalı sayılan hacmin üst sınırı (blok). Bunu aşan doldurma "dışarı sızdı" sayılır. */
    public static final int MAX_CELLS = 256;
    /** Bu ışık değeri ve üstü odayı aydınlatır (konan ışıkla aynı eşik). */
    public static final int LIGHT_MIN = 10;

    private CalciumTrap() {}

    /**
     * Noktanın bulunduğu bloktan başlayıp kalsiyum olmayan her bloğa (hava ya da başka bir şey) yüzlerden yayılır.
     * Doldurma {@link #MAX_CELLS} sınırını aşmadan, yüklenmemiş bir yere ya da dünyanın üstüne/altına varmadan
     * biterse hacim kapalıdır.
     * @return kapalı hacmin blokları; kapalı değilse null
     */
    @Nullable
    public static LongSet enclosure(ServerLevel level, BlockPos start) {
        if (!level.isLoaded(start) || Scp575.isCalcium(level, start)) return null;
        LongSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(start.asLong());
        queue.enqueue(start.asLong());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty()) {
            long cur = queue.dequeueLong();
            for (Direction d : Direction.values()) {
                p.set(cur).move(d);
                long key = p.asLong();
                if (seen.contains(key)) continue;
                if (!level.isLoaded(p)) return null; // dünyanın kenarı ya da yüklenmemiş yer: açık sayılır
                if (Scp575.isCalcium(level, p)) continue;
                if (seen.size() >= MAX_CELLS) return null;
                seen.add(key);
                queue.enqueue(key);
            }
        }
        return seen;
    }

    /** Kapalı hacmin içinde yanan bir ışık (ışık değeri 10 ve üstü) var mı? Açılan lamba da sayılır. */
    public static boolean litInside(ServerLevel level, LongSet cells) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long c : cells) {
            if (level.getBlockState(p.set(c)).getLightEmission() >= LIGHT_MIN) return true;
        }
        return false;
    }

    /**
     * Karanlık hapsoldu: sönen bir haykırış, kara mürekkep ve kemik külü savrulur, oyuncuya haber verilir.
     * Yakalandığı yer bir yuvanın içindeyse o yapı artık karanlık üretmez.
     */
    public static void capture(ServerLevel level, ServerPlayer player, Vec3 at) {
        level.playSound(null, at.x, at.y, at.z, ModRegistry.SCP575_CONTAINED.get(), SoundSource.HOSTILE, 1.6F,
                0.9F + level.random.nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 60, 0.6, 0.7, 0.6, 0.08);
        level.sendParticles(ParticleTypes.WHITE_ASH, at.x, at.y, at.z, 80, 0.9, 0.9, 0.9, 0.02);
        player.displayClientMessage(Component.translatable("message.scpkorku.darkness_contained")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
        String key = hauntKey(level, BlockPos.containing(at));
        if (key != null) ContainedHaunts.get(level).add(key);
        Cells.add(level, BlockPos.containing(at), key); // oda artık onun hücresi
    }

    /**
     * Bu konumda karanlık hâlâ yaşayan bir yuva var mı? {@link Scp575#inHaunt} gibi, ama karanlığın
     * hapsedildiği yapılar sayılmaz.
     */
    public static boolean inLiveHaunt(ServerLevel level, BlockPos pos) {
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos, Scp575.HAUNTS);
        if (!start.isValid() || !Scp575.hauntedPiece(level, start, pos)) return false; // bu ev, bu oda yuva değil
        String key = hauntKey(level, pos);
        return key != null && !ContainedHaunts.get(level).contains(key);
    }

    /** Konumdaki yuva yapısının kimliği: yapı türü ve başlangıç chunk'ı. Yuva yoksa null. */
    @Nullable
    private static String hauntKey(ServerLevel level, BlockPos pos) {
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos, Scp575.HAUNTS);
        return start.isValid() ? hauntKey(level, start) : null;
    }

    static String hauntKey(ServerLevel level, StructureStart start) {
        ResourceLocation id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(start.getStructure());
        return (id == null ? "?" : id.toString()) + "@" + start.getChunkPos().toLong();
    }

    /** Karanlığın hapsedildiği yuvalar. Boyut başına kayda geçer: dünya yeniden açılınca da geçerli. */
    public static final class ContainedHaunts extends SavedData {
        private static final String NAME = "scpkorku_scp575_contained";
        private final Set<String> haunts = new HashSet<>();

        public static ContainedHaunts get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(ContainedHaunts::load, ContainedHaunts::new, NAME);
        }

        private static ContainedHaunts load(CompoundTag tag) {
            ContainedHaunts data = new ContainedHaunts();
            ListTag list = tag.getList("haunts", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) data.haunts.add(list.getString(i));
            return data;
        }

        public boolean contains(String key) {
            return haunts.contains(key);
        }

        public void add(String key) {
            if (haunts.add(key)) setDirty();
        }

        /** Hücresinden kaçtı: yapı yeniden yuva olur. */
        public void remove(String key) {
            if (haunts.remove(key)) setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (String h : haunts) list.add(StringTag.valueOf(h));
            tag.put("haunts", list);
            return tag;
        }
    }
}
