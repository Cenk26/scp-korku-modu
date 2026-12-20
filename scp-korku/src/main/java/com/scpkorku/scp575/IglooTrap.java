package com.scpkorku.scp575;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * İglo etkileşimi (kullanıcının isteği): oyuncu iglonun bodrumundaki alt odaya inince av karanlık beklemeden
 * başlar (her iglo için bir kere, {@link Triggered}). Oyuncu kaçmak için merdivene tutunduğu an kuyunun bütün
 * merdivenleri kırılır, eşya olarak düşer; oyuncu aşağı düşer. Karanlıkta merdivenleri toplayıp yeniden koymak
 * ya da kazarak çıkmak zorundadır.
 * <p>
 * Dikkat: vanilla iglonun parçaları kayıtta y=90'a göre durur, blokları ise yüzeyin yüksekliğine kaydırılarak
 * konur ({@code IglooPieces.IglooPiece.postProcess}). Yapının kayıtlı sınır kutusunun x/z'si doğru, y'si yanlıştır;
 * bu yüzden iglo x/z ile bulunur, merdivenler oyuncunun yüksekliği çevresinde aranır.
 */
public final class IglooTrap {
    /** Merdiven kuyusunun aranacağı yükseklik: oyuncunun bu kadar altı ve üstü (en derin kuyu ~35 blok). */
    private static final int SEARCH = 48;

    private IglooTrap() {}

    /** Bir iglonun kuyusu: kimliği ve merdivenleri (aşağıdan yukarı). */
    public record Shaft(String key, List<BlockPos> ladders) {
        int bottom() {
            return ladders.get(0).getY();
        }

        boolean contains(BlockPos pos) {
            return ladders.contains(pos);
        }
    }

    /** Oyuncunun x/z'sini içine alan iglo; yoksa null. Y'ye bakılmaz (bkz. sınıf açıklaması). */
    @Nullable
    private static StructureStart iglooAt(ServerLevel level, BlockPos pos) {
        Structure igloo = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(BuiltinStructures.IGLOO);
        if (igloo == null) return null;
        for (StructureStart start : level.structureManager().startsForStructure(SectionPos.of(pos), igloo)) {
            BoundingBox b = start.getBoundingBox();
            if (start.isValid() && pos.getX() >= b.minX() && pos.getX() <= b.maxX() && pos.getZ() >= b.minZ() && pos.getZ() <= b.maxZ()) {
                return start;
            }
        }
        return null;
    }

    private static List<BlockPos> ladders(ServerLevel level, StructureStart start, int aroundY) {
        BoundingBox b = start.getBoundingBox();
        int lo = Math.max(level.getMinBuildHeight(), aroundY - SEARCH), hi = Math.min(level.getMaxBuildHeight() - 1, aroundY + SEARCH);
        List<BlockPos> found = new ArrayList<>();
        for (int y = lo; y <= hi; y++) {
            for (BlockPos p : BlockPos.betweenClosed(b.minX(), y, b.minZ(), b.maxX(), y, b.maxZ())) {
                if (level.getBlockState(p).is(Blocks.LADDER)) found.add(p.immutable());
            }
        }
        return found;
    }

    /**
     * Oyuncu henüz avı tetiklememiş bir iglonun alt odasındaysa (en alttaki merdivenin altında, merdivende değil)
     * o iglonun kuyusu; değilse null. Bodrumsuz iglonun merdiveni yok, hiç tetiklenmez.
     */
    @Nullable
    public static Shaft untriggeredBasement(ServerLevel level, ServerPlayer player) {
        if (player.onClimbable()) return null;
        BlockPos pos = player.blockPosition();
        StructureStart start = iglooAt(level, pos);
        if (start == null) return null;
        String key = Long.toString(start.getChunkPos().toLong());
        if (Triggered.get(level).contains(key) || CalciumTrap.ContainedHaunts.get(level).contains("minecraft:igloo@" + key)) return null;
        List<BlockPos> ladders = ladders(level, start, pos.getY());
        if (ladders.isEmpty()) return null;
        Shaft shaft = new Shaft(key, ladders);
        // Alt odanın tabanı en alttaki merdivenin bir altı; oda 3 blok yüksek.
        return pos.getY() < shaft.bottom() && pos.getY() >= shaft.bottom() - 3 ? shaft : null;
    }

    public static void markTriggered(ServerLevel level, Shaft shaft) {
        Triggered.get(level).add(shaft.key());
    }

    /** Av sürerken oyuncu bu kuyunun bir merdivenine tutundu mu (kaçmaya çalışıyor)? */
    public static boolean grabbing(ServerPlayer player, Shaft shaft) {
        return player.onClimbable() && shaft.contains(player.blockPosition());
    }

    /** Kuyunun bütün merdivenleri kırılır, eşya olarak düşer. */
    public static void collapse(ServerLevel level, Shaft shaft) {
        BlockPos first = null;
        for (BlockPos p : shaft.ladders()) {
            if (!level.getBlockState(p).is(Blocks.LADDER)) continue;
            if (first == null) first = p;
            level.destroyBlock(p, true); // kırılma sesi ve parçacıklarıyla, eşya düşer
        }
        if (first != null) {
            // Hepsi aynı anda çatırdasın: oyuncu bir şeyin koptuğunu duysun.
            level.playSound(null, first, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1.0F, 0.6F);
        }
    }

    /** Avı bir kere tetiklemiş iglolar. Boyut başına kayda geçer: dünya yeniden açılınca da geçerli. */
    public static final class Triggered extends SavedData {
        private static final String NAME = "scpkorku_scp575_igloos";
        private final Set<String> igloos = new HashSet<>();

        public static Triggered get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(Triggered::load, Triggered::new, NAME);
        }

        private static Triggered load(CompoundTag tag) {
            Triggered data = new Triggered();
            ListTag list = tag.getList("igloos", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) data.igloos.add(list.getString(i));
            return data;
        }

        public boolean contains(String key) {
            return igloos.contains(key);
        }

        public void add(String key) {
            if (igloos.add(key)) setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (String k : igloos) list.add(StringTag.valueOf(k));
            tag.put("igloos", list);
            return tag;
        }
    }
}
