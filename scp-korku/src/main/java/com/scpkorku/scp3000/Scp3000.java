package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Level;

/** SCP-3000 (Anantashesha): ortak sabitler. */
public final class Scp3000 {
    /** Baş bu uzaklıktaki avı fark edip atılır (yalnız suda, görüş hattı açıksa). */
    public static final double STRIKE_RANGE = 14.0;
    /** Baş yuvasından en çok bu kadar uzaklaşır. */
    public static final double REACH = 18.0;
    /** Hendeğe suya indirilen köylüyü bu kadar uzaktan sezer ve yuvasından bu kadar uzağa atılır. */
    public static final double OFFER_RANGE = 32.0, OFFER_REACH = 36.0;
    /** Köylüyü yedikten sonra tok kaldığı süre (2,5 dk); bu sürede Y-909 sızar, hendekteki herkes hafızasını yitirir. */
    public static final int FED_TICKS = 3000;
    /** Her bu kadar tickte bir jöle öbeği, beslenme başına en çok JELLY_MAX. */
    public static final int JELLY_EVERY = 300, JELLY_MAX = 10;
    /** Yuvaya çekildikten sonra yutma sahnesi (tick): iç çene ileri fırlar, av içeri çekilir, karanlık, ölüm. */
    public static final int SWALLOW_PULL = 30, SWALLOW_DARK = 36, SWALLOW_DEATH = 96;

    private Scp3000() {}

    public static DamageSource damage(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ModRegistry.SCP3000_DAMAGE));
    }

    /** Y-909'u çiğ içip kendini unutan. */
    static DamageSource rawDamage(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ModRegistry.SCP3000_RAW_DAMAGE));
    }
}
