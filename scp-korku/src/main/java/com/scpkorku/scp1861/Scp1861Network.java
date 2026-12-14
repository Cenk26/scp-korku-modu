package com.scpkorku.scp1861;

import com.scpkorku.ScpKorku;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.UUID;

/** Kanlı yağmurun nerede yağdığını ve ekranın ne zaman kararacağını istemciye bildirir. */
public final class Scp1861Network {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ScpKorku.MODID, "scp1861"), () -> VERSION, VERSION::equals, VERSION::equals);

    /** İstemcinin bildiği son durum. */
    public record RainState(boolean active, BlockPos center, int left) {
        public static RainState current = new RainState(false, BlockPos.ZERO, 0);
        /** Bildirildiğinden beri geçen süre. */
        public static int age;

        /** Yağmurun dinmesine kalan pay: 1 yeni başladı, 0 dindi. */
        public static float remaining() {
            return current.active ? Mth.clamp((float) (current.left - age) / Scp1861.DURATION, 0.0F, 1.0F) : 0.0F;
        }

        void write(FriendlyByteBuf buf) {
            buf.writeBoolean(active);
            buf.writeBlockPos(center);
            buf.writeVarInt(Math.max(0, left));
        }

        static RainState read(FriendlyByteBuf buf) {
            return new RainState(buf.readBoolean(), buf.readBlockPos(), buf.readVarInt());
        }
    }

    /** Ekran kararır, karanlıkta bekler, açılır (tick). */
    public record Fade(int in, int hold, int out) {
        /** İstemcide: son kararma ve başladığından beri geçen süre. */
        public static Fade current;
        public static int age;

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(in);
            buf.writeVarInt(hold);
            buf.writeVarInt(out);
        }

        static Fade read(FriendlyByteBuf buf) {
            return new Fade(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }
    }

    private Scp1861Network() {}

    public static void register() {
        CHANNEL.messageBuilder(RainState.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RainState::write)
                .decoder(RainState::read)
                .consumerMainThread((msg, ctx) -> {
                    RainState.current = msg;
                    RainState.age = 0;
                })
                .add();
        CHANNEL.messageBuilder(Fade.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Fade::write)
                .decoder(Fade::read)
                .consumerMainThread((msg, ctx) -> {
                    Fade.current = msg;
                    Fade.age = 0;
                })
                .add();
        CHANNEL.messageBuilder(Melt.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> buf.writeUUID(msg.id).writeVarInt(msg.age).writeBoolean(msg.pouring))
                .decoder(buf -> new Melt(buf.readUUID(), buf.readVarInt(), buf.readBoolean()))
                .consumerMainThread((msg, ctx) -> Melting.receive(msg.id, msg.age, msg.pouring))
                .add();
    }

    /** Bir oyuncu sıvıya dönüşüyor; -1 ise durdu. */
    private record Melt(UUID id, int age, boolean pouring) {}

    static void melt(ServerPlayer player, int age) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new Melt(player.getUUID(), age, Returned.is(player)));
    }

    static void fade(ServerPlayer player, int in, int hold, int out) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Fade(in, hold, out));
    }

    static void sync(MinecraftServer server, BloodRain rain) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), new RainState(rain.isActive(), rain.center(), rain.left()));
    }

    static void sync(ServerPlayer player, BloodRain rain) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RainState(rain.isActive(), rain.center(), rain.left()));
    }
}
