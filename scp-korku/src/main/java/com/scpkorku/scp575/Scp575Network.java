package com.scpkorku.scp575;

import com.scpkorku.ScpKorku;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Boşluğa vurmayı sunucu kendisi göremez (blok ya da varlık yoksa paket gitmez). İstemci, karanlıktayken
 * boşluğa vurulunca bu paketi yollar; sunucu vuruşun görünmez noktaya isabet edip etmediğine bakar.
 */
public final class Scp575Network {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ScpKorku.MODID, "scp575"), () -> VERSION, VERSION::equals, VERSION::equals);

    /** Karanlığa boşluğa vuruldu. */
    public record StrikeDarkness() {}

    private Scp575Network() {}

    public static void register() {
        CHANNEL.messageBuilder(StrikeDarkness.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> {})
                .decoder(buf -> new StrikeDarkness())
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null) Scp575Events.onSwing(player);
                })
                .add();
    }
}
