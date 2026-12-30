package com.scpkorku.scp469;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** SCP-469'un (Çok Kanatlı Melek) sayıları ve kısa kuralları. Süreler tick. */
public final class Scp469 {
    public static final String ID = "scp469";

    /** Bedenin ölçüsü (otururken boyu, blok): sessiz odada küçülebileceği en az, doğduğundaki ve en büyük hali. Ayakta 2,6 katıdır. */
    public static final float SIZE_MIN = 1.2F, SIZE_START = 1.8F, SIZE_MAX = 4.4F;

    /** Koro en çok bu hızla yükselir ve alçalır: tek ses onu patlatmaz. */
    public static final float SWELL_UP = 1.0F / 120, SWELL_DOWN = 1.0F / 240;
    /** Bu kadar sessizlikten sonra uyanıklık azalmaya başlar; doluyken sıfıra inmesi 25 saniye. */
    public static final int QUIET_AFTER = 60;
    public static final float ALERT_DOWN = 1.0F / 500;
    /** Koro bu düzeydeyken ve bu kadar sürdükten sonra ilk ses tüyü getirir. Donup susan kurtulur. */
    public static final float ARMED_AT = 0.97F;
    public static final int ARMED_AFTER = 40, STRIKE_EVERY = 14;
    public static final int STRIKE_RANGE = 34;

    /** Tüy saplanınca: sürükleme, ardından kanatların içi. */
    public static final int DRAG_MIN = 26, DRAG_MAX = 74, GAZE = 14, SWALLOW = 78, JOINED_AT = 48;

    /** Çan: duyulduğu uzaklık, ayağa kalkma, kanat çırpışı, düşüş, sonra sersemlik. */
    public static final int BELL_RANGE = 192, RISE = 100, FLAPS = 5, FLAP = 32, FALL = 26, DOCILE = 900;
    public static final int FLIGHT = RISE + FLAPS * FLAP + FALL;

    /** Muhafaza: panel oda en çok bu kadar blok; bu kadar sessizlikten sonra tutulmuş sayılır. */
    public static final int ROOM_MAX = 2000, SETTLE = 200, OPEN_LIMIT = 1200;
    /** Bu yakınlıktaki çan kapalı odadan bile duyulur. */
    public static final int ROOM_BELL = 15;

    /** Üstüne basınca ses çıkmayan bloklar (yün, halı, Yankısız Panel). */
    public static final TagKey<Block> SILENT_FLOOR = BlockTags.DAMPENS_VIBRATIONS;
    public static final TagKey<Block> PANELS = TagKey.create(Registries.BLOCK, new ResourceLocation(ScpKorku.MODID, "anechoic"));

    private Scp469() {}

    public static boolean enabled(ServerLevel level) {
        return level.getGameRules().getBoolean(ModRegistry.RULE_SCP469_WAKE);
    }

    static boolean griefing(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    public static boolean isPanel(BlockState state) {
        return state.is(PANELS);
    }

    static DamageSource damage(ServerLevel level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ModRegistry.SCP469_DAMAGE));
    }

    static boolean killedBy(DamageSource source) {
        return source.is(ModRegistry.SCP469_DAMAGE);
    }

    /** Tüyün saplanabileceği canlı: sesi olan herkes. Ölüler (zombi, iskelet) ve yaratıcı moddakiler değil. */
    static boolean isPrey(LivingEntity e) {
        if (!e.isAlive() || e.isRemoved()) return false;
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator();
        return e instanceof Mob m && m.getMobType() != MobType.UNDEAD
                && (m instanceof AbstractVillager || m.getType().getCategory() != MobCategory.MISC);
    }

    /** Koroya yeni bir ses katar mı? Hayvanlar yalnız besler. */
    static boolean hasVoice(LivingEntity e) {
        return e instanceof Player || e instanceof AbstractVillager || e instanceof Raider;
    }

    /** İki nokta arasında Yankısız Panel var mı: sesi yutar. */
    static boolean panelBetween(ServerLevel level, Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        int n = Math.min(400, (int) (d.length() * 3) + 1);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 1; i < n; i++) {
            double t = (double) i / n;
            p.set(a.x + d.x * t, a.y + d.y * t, a.z + d.z * t);
            if (level.isLoaded(p) && isPanel(level.getBlockState(p))) return true;
        }
        return false;
    }
}
