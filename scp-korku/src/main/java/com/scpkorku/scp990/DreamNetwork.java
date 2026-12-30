package com.scpkorku.scp990;

import com.scpkorku.ScpKorku;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayDeque;
import java.util.Deque;

/** Rüyanın akışını istemciye anlatır. İstemci yalnızca "hazırım" der (manzara yüklendi). */
public final class DreamNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ScpKorku.MODID, "scp990"), () -> VERSION, VERSION::equals, VERSION::equals);

    public enum Kind {
        /** Uykuya gömülür, ekran kararır. */
        FALL,
        /** Dalarken uyandı. */
        CANCEL,
        /** Tepeye varıldı; manzara yüklenince istemci hazır olduğunu söyler. */
        ENTER,
        /** Rüya başlar. value: toplam süre (tick). */
        START,
        /** 990 konuşur. text: dil.bölüm.sıra */
        LINE,
        /** Göz kırpışı: yer değişir. value: yeni sahne (1 bankta, 2 uyanmadan önce). */
        CUT,
        /** 990 ile karaltı yer değiştirir. value: 1 yanındaki karaltıdır, 0 yine 990. */
        SWAP,
        ALARM,
        BLAST,
        /** Uyanır. */
        LEAVE
    }

    public record DreamMsg(Kind kind, String text, int value) {}

    private record ReadyMsg() {}

    /** İstemcide: gelen iletiler, client.DreamView her tick okur. */
    public static final class Client {
        public static final Deque<DreamMsg> INBOX = new ArrayDeque<>();
        /** Göz yüksekliği için: hangi sahnede (-1 rüyada değil). */
        public static int stage = -1;
        /** 990'ın yerinde karaltı mı oturuyor (client.DreamView günceller). */
        public static boolean swapped;

        private Client() {}
    }

    private DreamNetwork() {}

    public static void register() {
        CHANNEL.messageBuilder(DreamMsg.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> {
                    buf.writeEnum(msg.kind);
                    buf.writeUtf(msg.text);
                    buf.writeVarInt(msg.value);
                })
                .decoder(buf -> new DreamMsg(buf.readEnum(Kind.class), buf.readUtf(), buf.readVarInt()))
                .consumerMainThread((msg, ctx) -> Client.INBOX.add(msg))
                .add();
        CHANNEL.messageBuilder(ReadyMsg.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> {})
                .decoder(buf -> new ReadyMsg())
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p != null) Dreams.ready(p);
                })
                .add();
    }

    static void send(ServerPlayer player, Kind kind, String text, int value) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new DreamMsg(kind, text, value));
    }

    static void send(ServerPlayer player, Kind kind) {
        send(player, kind, "", 0);
    }

    public static void sendReady() {
        CHANNEL.sendToServer(new ReadyMsg());
    }
}
