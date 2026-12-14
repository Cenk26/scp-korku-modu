package com.scpkorku.scp009;

import net.minecraft.server.MinecraftServer;

/**
 * SCP-009'un vaka panosundaki dalı: mağaranın olaylarını panoya bildirir. Kanıtlar sırayla günlük (nereden geliyor),
 * heykeller (ne yapıyor) ve cam (onu ne tutar). Pano {@code gorev-agaci} dalında; birleşince çağrılar oraya bağlanır.
 */
final class RedIceCase {
    private RedIceCase() {}

    /** Mağaraya girildi. */
    static void open(MinecraftServer server) {}

    /** Günlük okundu. */
    static void diary(MinecraftServer server) {}

    /** Mağaradaki heykellere yaklaşıldı. */
    static void statues(MinecraftServer server) {}

    /** Kabın yetmediği (çatladı) ya da soğuğun onu tuttuğu görüldü. */
    static void glass(MinecraftServer server) {}

    /** Altı odanın buzu da soğutuculu odada. */
    static void contain(MinecraftServer server) {}

    /** Oda bozuk kaldı ya da buz yok oldu. */
    static void breach(MinecraftServer server) {}
}
