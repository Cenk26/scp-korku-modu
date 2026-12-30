package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import com.scpkorku.casefile.CaseFiles;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Karanlığın hapsedildiği odalar. Işık yandığı sürece dağınık ve zararsızdır; duvar o sırada açılıp kapatılabilir.
 * Kaçması yalnız ihmaldendir (kullanıcının kararı):
 * <ul>
 *   <li>Kapalı odada ışık sönerse uyanır, duvarları döver. {@link #ESCAPE_SECONDS} içinde yakılmazsa kalsiyumu kırıp çıkar.</li>
 *   <li>Işık yokken oda açılırsa hemen çıkar.</li>
 * </ul>
 * Kimse yakında değilken (yüklenmemiş yerde) hiçbir şey olmaz.
 */
public final class Cells extends SavedData {
    public static final int ESCAPE_SECONDS = 60;
    private static final String NAME = "scpkorku_scp575_cells";

    private static final class Cell {
        final BlockPos pos;
        /** Yakalandığı yuva; kaçınca orası yeniden tehlikeli olur. Yuva dışında yakalandıysa boş. */
        final String haunt;
        /** Işıksız geçen saniye. */
        int dark;

        Cell(BlockPos pos, String haunt) {
            this.pos = pos;
            this.haunt = haunt;
        }
    }

    private final List<Cell> cells = new ArrayList<>();

    private static Cells get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Cells::load, Cells::new, NAME);
    }

    /** Karanlık bu noktada hapsoldu. Aynı odada zaten biri varsa yeni hücre sayılmaz. */
    static void add(ServerLevel level, BlockPos pos, @Nullable String haunt) {
        Cells data = get(level);
        LongSet room = CalciumTrap.enclosure(level, pos);
        for (Cell c : data.cells) {
            if (c.pos.equals(pos) || room != null && room.contains(c.pos.asLong())) return;
        }
        data.cells.add(new Cell(pos.immutable(), haunt == null ? "" : haunt));
        data.setDirty();
        CaseFiles.contain(level.getServer(), "scp575");
    }

    /** Saniyede bir. */
    static void tick(ServerLevel level) {
        Cells data = get(level);
        for (Iterator<Cell> it = data.cells.iterator(); it.hasNext(); ) {
            Cell c = it.next();
            // Odanın bir kısmı yüklü değilken açık sanılmasın
            if (!level.hasChunksAt(c.pos.offset(-16, 0, -16), c.pos.offset(16, 0, 16)) || Scp575.isCalcium(level, c.pos)) continue;
            LongSet room = CalciumTrap.enclosure(level, c.pos);
            boolean lit = !Scp575.isShadow(level, c.pos) || room != null && CalciumTrap.litInside(level, room);
            if (lit) {
                if (c.dark > 0) {
                    c.dark = 0;
                    data.setDirty();
                    sound(level, c.pos, ModRegistry.SCP575_SCREAM.get(), 0.7F);
                } else if (level.random.nextInt(20) == 0) {
                    // Hâlâ orada: arada duvarın içinden gelen belli belirsiz bir sürtünme
                    sound(level, c.pos, ModRegistry.SCP575_DRAG.get(), 0.25F);
                    level.sendParticles(ParticleTypes.SQUID_INK, c.pos.getX() + 0.5, c.pos.getY() + 0.3, c.pos.getZ() + 0.5,
                            1, 0.2, 0.1, 0.2, 0.0);
                }
                continue;
            }
            c.dark++;
            data.setDirty();
            if (room == null || c.dark >= ESCAPE_SECONDS) {
                it.remove();
                escape(level, c, room != null);
                continue;
            }
            if (c.dark == 1) warn(level, c.pos, "message.scpkorku.cell_dark");
            if (c.dark % 2 == 0) sound(level, c.pos, ModRegistry.SCP575_THRASH.get(), 0.9F + 0.9F * c.dark / ESCAPE_SECONDS);
            if (c.dark % 7 == 0) sound(level, c.pos, ModRegistry.SCP575_GROWL.get(), 1.0F);
        }
    }

    private static void escape(ServerLevel level, Cell c, boolean sealed) {
        if (sealed) crack(level, c.pos);
        Vec3 at = Vec3.atCenterOf(c.pos);
        sound(level, c.pos, ModRegistry.SCP575_GROWL.get(), 2.0F);
        level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 60, 0.6, 0.7, 0.6, 0.1);
        if (!c.haunt.isEmpty()) CalciumTrap.ContainedHaunts.get(level).remove(c.haunt);
        warn(level, c.pos, "message.scpkorku.cell_breach");
        CaseFiles.breach(level.getServer(), "scp575");
        Scp575Events.release(level, at);
    }

    /** Duvarın en yakın yerinde iki blok boyunda bir gedik açar. */
    private static void crack(ServerLevel level, BlockPos from) {
        int best = 16;
        BlockPos hole = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i < best; i++) {
                if (!Scp575.isCalcium(level, from.relative(d, i))) continue;
                best = i;
                hole = from.relative(d, i);
            }
        }
        if (hole == null) return;
        level.destroyBlock(hole, true);
        if (Scp575.isCalcium(level, hole.above())) level.destroyBlock(hole.above(), true);
    }

    private static void sound(ServerLevel level, BlockPos pos, SoundEvent sound, float volume) {
        level.playSound(null, pos, sound, SoundSource.HOSTILE, volume, 0.8F + level.random.nextFloat() * 0.2F);
    }

    private static void warn(ServerLevel level, BlockPos pos, String key) {
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().closerThan(pos, 48)) {
                p.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            }
        }
    }

    private static Cells load(CompoundTag tag) {
        Cells data = new Cells();
        for (Tag t : tag.getList("cells", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Cell cell = new Cell(BlockPos.of(c.getLong("pos")), c.getString("haunt"));
            cell.dark = c.getInt("dark");
            data.cells.add(cell);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Cell c : cells) {
            CompoundTag t = new CompoundTag();
            t.putLong("pos", c.pos.asLong());
            t.putString("haunt", c.haunt);
            t.putInt("dark", c.dark);
            list.add(t);
        }
        tag.put("cells", list);
        return tag;
    }
}
