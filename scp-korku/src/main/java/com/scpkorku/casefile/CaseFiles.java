package com.scpkorku.casefile;

import com.scpkorku.ScpKorku;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Vaka dosyaları: oyuncuların SCP'ler hakkında öğrendikleri ve muhafaza ettikleri. İlerleme dünyadaki herkes
 * için ortaktır (kullanıcının kararı) ve hiç geri gitmez: kaçan SCP yalnızca "firar" olarak işaretlenir.
 * Vaka panosu ({@code client.CaseBoardScreen}) ve ölüm ekranındaki karartılmış dosya bu kaydı gösterir.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class CaseFiles extends SavedData {
    private static final String NAME = "scpkorku_case_files", VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ScpKorku.MODID, "case_files"), () -> VERSION, VERSION::equals, VERSION::equals);
    private static final SoundEvent PAGE =
            SoundEvent.createVariableRangeEvent(new ResourceLocation(ScpKorku.MODID, "dossier.page_turn"));
    /** "Not düşüldü" yazısı olayın kendi yazısını ezmesin diye bu kadar sonra çıkar. */
    private static final int NOTE_DELAY = 80;

    /**
     * Bir SCP'nin dosyası.
     *
     * @param opened    onunla karşılaşıldı mı
     * @param clues     bulunan kanıtlar
     * @param contained en az bir kez muhafaza edildi mi (firar bunu silmez)
     * @param held      şu an hücrede tutulanların sayısı
     */
    public record State(boolean opened, Set<String> clues, boolean contained, int held) {
        public static final State EMPTY = new State(false, Set.of(), false, 0);

        public boolean escaped() {
            return contained && held == 0;
        }

        /** Bu SCP hakkında hiçbir şey bulunmadı. */
        public boolean blank() {
            return !opened && clues.isEmpty() && !contained;
        }

        private State with(Set<String> found) {
            return new State(opened, found, contained, held);
        }
    }

    private record Message(Map<String, State> files) {
        private static Message read(FriendlyByteBuf buf) {
            return new Message(buf.readMap(FriendlyByteBuf::readUtf, b -> new State(b.readBoolean(),
                    b.readCollection(HashSet::new, FriendlyByteBuf::readUtf), b.readBoolean(), b.readVarInt())));
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeMap(files, FriendlyByteBuf::writeUtf, (b, s) -> {
                b.writeBoolean(s.opened);
                b.writeCollection(s.clues, FriendlyByteBuf::writeUtf);
                b.writeBoolean(s.contained);
                b.writeVarInt(s.held);
            });
        }
    }

    /** @param contained muhafaza edilen SCP: not düşülürken başarımı da verilir; başka notlarda null */
    private record Note(int at, Component text, @Nullable String contained) {}

    /** İstemcide: sunucunun gönderdiği son kayıt. */
    private static volatile Map<String, State> received = Map.of();
    private static final ArrayDeque<Note> NOTES = new ArrayDeque<>();

    private final Map<String, State> files = new HashMap<>();

    private CaseFiles() {}

    public static void register() {
        CHANNEL.messageBuilder(Message.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Message::write).decoder(Message::read)
                .consumerMainThread((msg, ctx) -> received = msg.files)
                .add();
    }

    // ---------------------------------------------------------------- istemci

    /** Bu SCP hakkında bilinenler. */
    public static State known(String id) {
        return received.getOrDefault(id, State.EMPTY);
    }

    /** Yetki seviyesi: en az bir kez muhafaza edilen SCP sayısı. */
    public static int clearance() {
        return (int) received.values().stream().filter(State::contained).count();
    }

    /** Pano henüz boş mu: üzerinde yalnızca tesisin notu durur. */
    public static boolean boardEmpty() {
        return received.values().stream().allMatch(State::blank);
    }

    // ---------------------------------------------------------------- sunucu: olaylar

    /** Panoya bakıldı: başarım ağacının kökü açılır. Panoda not olup olmadığını döndürür. */
    static boolean visit(ServerPlayer player) {
        award(player, "root");
        return !get(player.server).files.values().stream().allMatch(State::blank);
    }

    /** {@code advancements/case/<name>.json}; o SCP'nin başarımı yoksa hiçbir şey olmaz. */
    private static void award(ServerPlayer player, String name) {
        Advancement a = advancement(player.server, name);
        if (a != null) player.getAdvancements().award(a, "done");
    }

    @Nullable
    private static Advancement advancement(MinecraftServer server, String name) {
        return server.getAdvancements().getAdvancement(new ResourceLocation(ScpKorku.MODID, "case/" + name));
    }

    /** SCP ile karşılaşıldı: dosyası açılır. */
    public static void open(MinecraftServer server, String id) {
        CaseFiles data = get(server);
        State s = data.state(id);
        if (s.opened) return;
        data.put(server, id, new State(true, s.clues, s.contained, s.held));
        note(server, "opened", id);
    }

    /** Kanıt bulundu. Dosya daha açılmadıysa da yazılır; neyin izi olduğu karşılaşınca anlaşılır. */
    public static void clue(MinecraftServer server, String id, String clue) {
        CaseFiles data = get(server);
        State s = data.state(id);
        if (s.clues.contains(clue)) return;
        Set<String> clues = new HashSet<>(s.clues);
        clues.add(clue);
        data.put(server, id, s.with(clues));
        note(server, s.opened ? "note" : "note_unknown", id);
    }

    /** Muhafaza edildi. Nasıl yapıldığı artık bilindiği için eksik kanıtlar da tamamlanır. */
    public static void contain(MinecraftServer server, String id) {
        CaseFiles data = get(server);
        State s = data.state(id);
        Set<String> clues = new HashSet<>(s.clues);
        ScpCase c = ScpCase.byId(id);
        if (c != null) c.clues().forEach(clue -> clues.add(clue.id()));
        data.put(server, id, new State(true, clues, true, s.held + 1));
        note(server, "contained", id);
    }

    /** Hücresinden kaçtı. İlerleme durur, yalnız panoya "firar" damgası basılır. */
    public static void breach(MinecraftServer server, String id) {
        CaseFiles data = get(server);
        State s = data.state(id);
        data.put(server, id, new State(s.opened, s.clues, s.contained, Math.max(0, s.held - 1)));
        note(server, "breach", id);
    }

    /** Ölmek de bir şey öğretir: dosya açılır, etkisi anlaşılır. Ölüm ekranından önce çağrılır (bkz. DeathRecord). */
    public static void death(MinecraftServer server, String deathId) {
        ScpCase c = ScpCase.byDeath(deathId);
        if (c == null) return;
        CaseFiles data = get(server);
        State s = data.state(c.id());
        Set<String> clues = new HashSet<>(s.clues);
        for (ScpCase.Clue clue : c.clues()) if (clue.reveals().equals("effect")) clues.add(clue.id());
        if (!s.opened || clues.size() != s.clues.size()) data.put(server, c.id(), new State(true, clues, s.contained, s.held));
    }

    /** Vaka dosyaları eklenmeden önceki ölümler: dosyası hiç tutulmamışsa açılır. */
    public static void pastDeath(MinecraftServer server, String deathId) {
        ScpCase c = ScpCase.byDeath(deathId);
        if (c != null && !get(server).files.containsKey(c.id())) death(server, deathId);
    }

    /** Deneme için: bütün dosyaları kapatır. Hücrelerdekiler yerinde durur. */
    static void reset(MinecraftServer server) {
        CaseFiles data = get(server);
        data.files.replaceAll((id, s) -> new State(false, Set.of(), false, s.held));
        data.setDirty();
        data.sendAll(server);
        for (ScpCase c : ScpCase.ALL) {
            Advancement a = advancement(server, c.id());
            if (a != null) server.getPlayerList().getPlayers().forEach(p -> p.getAdvancements().revoke(a, "done"));
        }
    }

    private static void note(MinecraftServer server, String kind, String id) {
        ScpCase c = ScpCase.byId(id);
        int at = server.getTickCount() + NOTE_DELAY;
        if (!NOTES.isEmpty()) at = Math.max(at, NOTES.peekLast().at + NOTE_DELAY);
        NOTES.add(new Note(at, Component.translatable("message.scpkorku.case_" + kind, c == null ? id : c.number())
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), kind.equals("contained") ? id : null));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || NOTES.isEmpty()) return;
        MinecraftServer server = event.getServer();
        if (NOTES.peekFirst().at > server.getTickCount()) return;
        Note note = NOTES.pollFirst();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.displayClientMessage(note.text, true);
            if (note.contained != null) award(p, note.contained);
            p.playNotifySound(PAGE, SoundSource.PLAYERS, 0.5F, 0.9F);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        NOTES.clear();
    }

    @SubscribeEvent
    public static void onCaseLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Map<String, State> files = get(p.server).files;
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Message(files));
            // Muhafaza herkesindir: o sırada dünyada olmayan da başarımı alır
            files.forEach((id, s) -> {
                if (s.contained) award(p, id);
            });
        }
    }

    // ---------------------------------------------------------------- sunucu: kayıt

    private static CaseFiles get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(CaseFiles::load, CaseFiles::new, NAME);
    }

    private State state(String id) {
        return files.getOrDefault(id, State.EMPTY);
    }

    private void put(MinecraftServer server, String id, State s) {
        files.put(id, s);
        setDirty();
        sendAll(server);
    }

    private void sendAll(MinecraftServer server) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), new Message(Map.copyOf(files)));
    }

    private static CaseFiles load(CompoundTag tag) {
        CaseFiles data = new CaseFiles();
        for (String id : tag.getAllKeys()) {
            CompoundTag t = tag.getCompound(id);
            Set<String> clues = new HashSet<>();
            t.getList("clues", Tag.TAG_STRING).forEach(c -> clues.add(c.getAsString()));
            data.files.put(id, new State(t.getBoolean("opened"), clues, t.getBoolean("contained"), t.getInt("held")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        files.forEach((id, s) -> {
            CompoundTag t = new CompoundTag();
            ListTag clues = new ListTag();
            s.clues.forEach(c -> clues.add(StringTag.valueOf(c)));
            t.putBoolean("opened", s.opened);
            t.put("clues", clues);
            t.putBoolean("contained", s.contained);
            t.putInt("held", s.held);
            tag.put(id, t);
        });
        return tag;
    }
}
