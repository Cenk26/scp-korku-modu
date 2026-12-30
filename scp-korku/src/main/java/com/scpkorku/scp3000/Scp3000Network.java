package com.scpkorku.scp3000;

import com.scpkorku.ScpKorku;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

/** İstemciye gövdenin şeklini, hafıza kaybının derecesini ve içine düşülen anıyı bildirir. */
public final class Scp3000Network {
    private static final String VERSION = "3";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ScpKorku.MODID, "scp3000"), () -> VERSION, VERSION::equals, VERSION::equals);

    /** İstemcide: bu dünyadaki gövde (yoksa null), hafıza kaybı (0-1) ve son zaman atlamasının yaşı. */
    public static final class Client {
        @Nullable
        public static Body body;
        public static float memory;
        /** İçinde bulunulan anı ({@link MemoryScenes.Scene} sırası; -1 yok), ne zamandır sürdüğü ve uzunluğu (tick). */
        public static int scene = -1, sceneTime, sceneLength;

        private Client() {}
    }

    private record BodyMsg(@Nullable Body body) {}

    private record MemoryMsg(float memory) {}

    private record SceneMsg(int scene, int length) {}

    private record ForgottenMsg(Set<String> items, Set<String> notes) {}

    private Scp3000Network() {}

    public static void register() {
        CHANNEL.messageBuilder(BodyMsg.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> {
                    buf.writeBoolean(msg.body != null);
                    if (msg.body != null) msg.body.write(buf);
                })
                .decoder(buf -> new BodyMsg(buf.readBoolean() ? Body.read(buf) : null))
                .consumerMainThread((msg, ctx) -> Client.body = msg.body)
                .add();
        CHANNEL.messageBuilder(MemoryMsg.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> buf.writeFloat(msg.memory))
                .decoder(buf -> new MemoryMsg(buf.readFloat()))
                .consumerMainThread((msg, ctx) -> Client.memory = msg.memory)
                .add();
        CHANNEL.messageBuilder(SceneMsg.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> {
                    buf.writeByte(msg.scene);
                    buf.writeVarInt(msg.length);
                })
                .decoder(buf -> new SceneMsg(buf.readByte(), buf.readVarInt()))
                .consumerMainThread((msg, ctx) -> {
                    Client.scene = msg.scene;
                    Client.sceneLength = msg.length;
                    Client.sceneTime = 0;
                })
                .add();
        CHANNEL.messageBuilder(ForgottenMsg.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> {
                    buf.writeCollection(msg.items, FriendlyByteBuf::writeUtf);
                    buf.writeCollection(msg.notes, FriendlyByteBuf::writeUtf);
                })
                .decoder(buf -> new ForgottenMsg(buf.readCollection(HashSet::new, FriendlyByteBuf::readUtf),
                        buf.readCollection(HashSet::new, FriendlyByteBuf::readUtf)))
                .consumerMainThread((msg, ctx) -> {
                    Amnesia.Client.items = msg.items;
                    Amnesia.Client.notes = msg.notes;
                })
                .add();
    }

    static void body(ServerPlayer player, @Nullable Body body) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new BodyMsg(body));
    }

    static void memory(ServerPlayer player, float memory) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MemoryMsg(memory));
    }

    /** İksirle unutulan eşyalar ve dosya satırları ({@link Amnesia}). */
    static void forgotten(ServerPlayer player, Set<String> items, Set<String> notes) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ForgottenMsg(items, notes));
    }

    static void scene(ServerPlayer player, int scene, int length) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SceneMsg(scene, length));
    }
}
