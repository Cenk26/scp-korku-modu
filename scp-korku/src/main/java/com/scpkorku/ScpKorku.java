package com.scpkorku;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(ScpKorku.MODID)
public class ScpKorku {
    public static final String MODID = "scpkorku";

    public ScpKorku() {
        ModRegistry.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
