package com.scpkorku;

import com.scpkorku.casefile.CaseFiles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;

/**
 * Oyuncunun hangi SCP'lerden öldüğünün kaydı. Dünyada oyuncuyla birlikte saklanır, yeniden doğunca silinmez.
 * Ölüm ekranı yalnızca bu kayıttaki SCP'lerin dosyalarını gösterir. Yeni SCP için bir şey yapmak gerekmez:
 * adı "scpkorku." ile başlayan her hasar türü (message_id) kendiliğinden yazılır.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class DeathRecord {
    private static final String PREFIX = ScpKorku.MODID + ".", SCPS = "scpkorku_killed_by", LAST = "scpkorku_last_death";
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ScpKorku.MODID, "death_record"), () -> VERSION, VERSION::equals, VERSION::equals);

    /**
     * @param scps oyuncuyu şimdiye kadar öldüren SCP'lerin hasar adları (ör. scpkorku.red_ice)
     * @param last son ölümün hasar adı; bilinmiyorsa boş
     */
    public record Message(List<String> scps, String last) {
        private static Message read(FriendlyByteBuf buf) {
            return new Message(buf.readList(FriendlyByteBuf::readUtf), buf.readUtf());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeCollection(scps, FriendlyByteBuf::writeUtf);
            buf.writeUtf(last);
        }
    }

    /** İstemcide: sunucunun bu oyuncu için gönderdiği son kayıt. */
    private static volatile Message received = new Message(List.of(), "");

    private DeathRecord() {}

    public static Message received() {
        return received;
    }

    static void register() {
        CHANNEL.messageBuilder(Message.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Message::write).decoder(Message::read)
                .consumerMainThread((msg, ctx) -> received = msg)
                .add();
    }

    /** Ölüm ekranını açan vanilla paketinden önce çalışır; ekran açılırken kayıt istemciye ulaşmış olur. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag data = persisted(player);
        String id = event.getSource().getMsgId();
        ListTag scps = data.getList(SCPS, Tag.TAG_STRING);
        if (id.startsWith(PREFIX) && !scps.contains(StringTag.valueOf(id))) scps.add(StringTag.valueOf(id));
        data.put(SCPS, scps);
        data.putString(LAST, id);
        CaseFiles.death(player.server, id);
        send(player);
    }

    /** Ölüyken oyundan çıkıp geri girince ölüm ekranı yeniden açılır. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        persisted(player).getList(SCPS, Tag.TAG_STRING).forEach(id -> CaseFiles.pastDeath(player.server, id.getAsString()));
        send(player);
    }

    private static void send(ServerPlayer player) {
        CompoundTag data = persisted(player);
        List<String> scps = data.getList(SCPS, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Message(scps, data.getString(LAST)));
    }

    /** Ölünce de kalan oyuncu verisi. */
    private static CompoundTag persisted(Player player) {
        CompoundTag all = player.getPersistentData();
        if (!all.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) all.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return all.getCompound(Player.PERSISTED_NBT_TAG);
    }
}