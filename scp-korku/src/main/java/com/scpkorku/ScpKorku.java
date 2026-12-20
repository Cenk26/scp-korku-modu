package com.scpkorku;

import com.scpkorku.casefile.CaseFiles;
import com.scpkorku.scp1861.Scp1861Network;
import com.scpkorku.scp575.Scp575Network;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(ScpKorku.MODID)
public class ScpKorku {
    public static final String MODID = "scpkorku";

    public ScpKorku() {
        ModRegistry.register(FMLJavaModLoadingContext.get().getModEventBus());
        Scp575Network.register();
        DeathRecord.register();
        CaseFiles.register();
        Scp1861Network.register();
    }
}
