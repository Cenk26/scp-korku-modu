package com.scpkorku.scp575;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;

/**
 * SCP-575 (Yırtıcı Karanlık) ortak kuralları.
 *
 * <p>Oyunda gerçek bir yaratık yoktur. Oyuncu bir yapının (bkz. {@link #HAUNTS}) tamamen karanlık bir köşesinde
 * kalınca sunucu onun çevresinde görünmez bir nokta tutmaya başlar ({@link Stalker}). Sesler, darbeler ve geri
 * tepme hep o noktadan gelir; ekran ışığın işlemediği bir karanlığa gömülür ({@code client.DarknessFog}).
 * Işık onu tutar: ana elde ışık tutan oyuncuya ve aydınlıktakine saldırmaz; peşini ise yalnız gün ışığı bıraktırır.
 * Kalsiyuma dokunamaz: kemik bloğu, kalsit ve kalsiyum sıvasının içinden geçemez ({@link #CALCIUM}).</p>
 */
public final class Scp575 {
    /** Bu ışık seviyesi ve altı "karanlık" sayılır (gece köy sokağı 4, meşalenin 11 blok ötesi 3). */
    public static final int DARK_MAX = 2;

    /** Fark etmesi için karanlıkta geçmesi gereken süre. */
    public static final int NOTICE_TICKS = 30;
    /** Bu kadar sonra karanlık çöker. Ardından 15-20 sn oyuncuyla oynar (etrafında dolaşır, ışıkları söndürür). */
    public static final int DARKEN_AFTER = 2 * 20;
    public static final int PLAY_MIN = 15 * 20;
    public static final int PLAY_MAX = 20 * 20;
    /** Av başladıktan bu kadar sonra tam kızışmış olur (daha hızlı, daha sık, daha sert). */
    public static final int FRENZY_TICKS = 90 * 20;
    /** Av başlayınca gölgede ay ışığı korumaz: blok ışığı yoksa bu seviyeye kadar (gece açık hava 4) karanlıktır. */
    public static final int NIGHT_MAX = 4;

    /** Kemik tozu yuvası bu kadar büyüyünce karanlık güçlenir. */
    public static final int STRONG_NEST = 10;

    /** Ortaya çıktığı yapılar: insan yapıları, ev, malikâne, kale, maden... */
    public static final TagKey<Structure> HAUNTS =
            TagKey.create(Registries.STRUCTURE, new ResourceLocation(ScpKorku.MODID, "scp575_haunts"));
    /** Kenardan söndürdüğü ışıklar: zayıflar hep, güçlüler arada bir söner. */
    public static final TagKey<Block> WEAK_LIGHTS =
            TagKey.create(Registries.BLOCK, new ResourceLocation(ScpKorku.MODID, "scp575_weak_lights"));
    public static final TagKey<Block> STRONG_LIGHTS =
            TagKey.create(Registries.BLOCK, new ResourceLocation(ScpKorku.MODID, "scp575_strong_lights"));
    /** Kalsiyum: karanlığın içinden geçemediği bloklar (kemik bloğu, kalsit, kalsiyum sıvası). */
    public static final TagKey<Block> CALCIUM =
            TagKey.create(Registries.BLOCK, new ResourceLocation(ScpKorku.MODID, "scp575_calcium"));

    private Scp575() {}

    public static int light(Level level, BlockPos pos) {
        return level.getMaxLocalRawBrightness(pos);
    }

    public static boolean isDark(Level level, BlockPos pos) {
        return light(level, pos) <= DARK_MAX;
    }

    /**
     * Av sürerken geçerli karanlık: ışık kaynağı yoksa ay ışığı da korumaz. Peşini yalnız gün ışığı bıraktırır;
     * meşale, fener gibi ışıklar ise yine korur.
     */
    public static boolean isShadow(Level level, BlockPos pos) {
        return level.getBrightness(LightLayer.BLOCK, pos) <= DARK_MAX && light(level, pos) <= NIGHT_MAX;
    }

    public static boolean inShadow(Player p) {
        return isShadow(p.level(), p.blockPosition()) && isShadow(p.level(), BlockPos.containing(p.getEyePosition()));
    }

    /** Gündüz, gökyüzünün altında: av burada biter. */
    public static boolean inDaylight(Player p) {
        Level level = p.level();
        BlockPos eye = BlockPos.containing(p.getEyePosition());
        return level.isDay() && level.canSeeSky(eye) && light(level, eye) > NIGHT_MAX;
    }

    /** Oyuncunun hem ayağı hem başı karanlıkta mı? */
    public static boolean inDarkness(Player p) {
        return isDark(p.level(), p.blockPosition()) && isDark(p.level(), BlockPos.containing(p.getEyePosition()));
    }

    public static boolean inHaunt(ServerLevel level, BlockPos pos) {
        return level.structureManager().getStructureWithPieceAt(pos, HAUNTS).isValid();
    }

    /** Ana elde ışık (meşale, fener, ışıltı taşı...). Sol el sayılmaz: ışık ile silah arasında seçim yapılır. */
    public static boolean holdsLight(Player p) {
        ItemStack stack = p.getMainHandItem();
        return stack.getItem() instanceof BlockItem bi && bi.getBlock().defaultBlockState().getLightEmission() >= 10;
    }

    public static boolean canBeHunted(Player p) {
        return !p.isCreative() && !p.isSpectator() && p.isAlive();
    }

    /** Arada kalsiyum var mı? Karanlık kalsiyumun içinden geçemez. */
    public static boolean calciumBetween(Level level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        int steps = Math.max(1, (int) Math.ceil(d.length() / 0.25));
        BlockPos last = null;
        for (int i = 0; i <= steps; i++) {
            BlockPos p = BlockPos.containing(from.add(d.scale((double) i / steps)));
            if (p.equals(last)) continue;
            last = p;
            if (level.getBlockState(p).is(CALCIUM)) return true;
        }
        return false;
    }

    public static boolean isCalcium(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(CALCIUM);
    }

    public static DamageSource damageSource(Level level, Vec3 from) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(ModRegistry.PREDATORY_DARKNESS_DAMAGE), from);
    }

    public static boolean killedBy(DamageSource source) {
        return source.is(ModRegistry.PREDATORY_DARKNESS_DAMAGE);
    }

    public static boolean isHunting(LivingEntity e) {
        return e.hasEffect(ModRegistry.PREDATORY_DARKNESS.get());
    }
}
