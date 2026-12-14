package com.scpkorku.scp009;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import org.jetbrains.annotations.Nullable;

/**
 * Köylü çocuğun günlüğü: kırmızı buz mağarasına yakın köylerin ve igloların sandıklarında çıkar, mağaranın yönünü
 * söyler. Her köyde ilk açılan sandıkta kesin, ötekilerde ara sıra bulunur.
 */
public class RedIceDiary extends LootModifier {
    public static final Codec<RedIceDiary> CODEC = RecordCodecBuilder.create(i -> codecStart(i).apply(i, RedIceDiary::new));
    /** Kitabın işareti; okununca vaka panosuna kanıt düşer. */
    private static final String MARK = "scp009_diary";
    private static final int RANGE = 700;
    private static final String[] WINDS = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};

    public RedIceDiary(LootItemCondition[] conditions) {
        super(conditions);
    }

    public static boolean is(ItemStack stack) {
        return stack.is(Items.WRITTEN_BOOK) && stack.getTag() != null && stack.getTag().getBoolean(MARK);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext ctx) {
        ResourceLocation table = ctx.getQueriedLootTableId();
        Vec3 origin = ctx.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null || !table.getNamespace().equals("minecraft")
                || !(table.getPath().startsWith("chests/village/") || table.getPath().equals("chests/igloo_chest"))) return loot;
        ServerLevel level = ctx.getLevel();
        if (level.dimension() != Level.OVERWORLD) return loot;

        BlockPos chest = BlockPos.containing(origin);
        BlockPos cave = nearestCave(level, chest);
        if (cave == null) return loot;
        if (RedIceCaves.get(level).firstDiary(settlement(level, chest)) || ctx.getRandom().nextFloat() < 0.2F) loot.add(write(chest, cave));
        return loot;
    }

    /** En yakın mağaranın ağzı; menzilde yoksa null. */
    @Nullable
    private static BlockPos nearestCave(ServerLevel level, BlockPos from) {
        Holder<Structure> cave = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(RedIceCaveStructure.KEY).orElse(null);
        if (cave == null) return null;
        Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(cave), from, 1, false);
        if (found == null) return null;
        ChunkPos chunk = new ChunkPos(found.getFirst());
        StructureStart start = level.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(cave.value());
        if (start == null) return null;
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof RedIceCavePiece p && Math.hypot(p.mouth().getX() - from.getX(), p.mouth().getZ() - from.getZ()) <= RANGE) return p.mouth();
        }
        return null;
    }

    /** Sandığın bulunduğu köyün kimliği: yapının başladığı chunk. */
    private static long settlement(ServerLevel level, BlockPos chest) {
        long id = Long.MAX_VALUE;
        for (LongSet starts : level.structureManager().getAllStructuresAt(chest).values()) {
            for (long s : starts) id = Math.min(id, s);
        }
        return id == Long.MAX_VALUE ? new ChunkPos(chest).toLong() : id;
    }

    private static ItemStack write(BlockPos chest, BlockPos cave) {
        double dx = cave.getX() - chest.getX(), dz = cave.getZ() - chest.getZ();
        int wind = Math.floorMod(Mth.floor(Math.toDegrees(Math.atan2(-dx, dz)) / 45.0 + 0.5), 8);
        int steps = Math.max(50, (int) Math.round(Math.hypot(dx, dz) / 50.0) * 50);

        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "Arne");
        tag.putString("author", "Arne");
        tag.putBoolean("resolved", true);
        tag.putBoolean(MARK, true);
        ListTag pages = new ListTag();
        pages.add(page(Component.translatable("book.scpkorku.diary.1")));
        pages.add(page(Component.translatable("book.scpkorku.diary.2")));
        pages.add(page(Component.translatable("book.scpkorku.diary.3", Component.translatable("book.scpkorku.wind." + WINDS[wind]), steps)));
        tag.put("pages", pages);
        // Başlık düz metin olmak zorunda; çevrilebilmesi için ad ayrıca verilir.
        book.setHoverName(Component.translatable("book.scpkorku.diary.title").withStyle(s -> s.withItalic(false)));
        return book;
    }

    private static StringTag page(Component text) {
        return StringTag.valueOf(Component.Serializer.toJson(text));
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
