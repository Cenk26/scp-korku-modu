package com.scpkorku;

import com.scpkorku.casefile.CaseFiles;
import com.scpkorku.scp1861.Scp1861Network;
import com.scpkorku.scp3000.Amnesia;
import com.scpkorku.scp3000.Scp3000Network;
import com.scpkorku.scp990.DreamNetwork;
import com.scpkorku.scp575.Scp575Network;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(ScpKorku.MODID)
public class ScpKorku {
    public static final String MODID = "scpkorku";

    public ScpKorku() {
        ModRegistry.register(FMLJavaModLoadingContext.get().getModEventBus());
        FMLJavaModLoadingContext.get().getModEventBus().addListener((FMLCommonSetupEvent event) -> event.enqueueWork(Amnesia::registerBrewing));
        Scp575Network.register();
        DeathRecord.register();
        CaseFiles.register();
        Scp1861Network.register();
        Scp3000Network.register();
        DreamNetwork.register();
    }
}
