package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import javax.annotation.Nullable;

/**
 * SCP-3000'in yakınında hafıza kaybı. Yaklaştıkça artar, ona (başa ya da gövdeye) bakmak üç kat hızlandırır;
 * uzaklaşınca birkaç dakikada yavaş yavaş geçer. Ölünce sıfırlanır (kayıt ölünce taşınmayan oyuncu verisinde).
 *
 * <p>Baş bir köylüyü yiyip tokken (Y-909 sızarken) hendeğin suyundaki herkes, bakmasa da hızla unutur.
 *
 * <p>Sunucudaki etkiler: sahte anı yazıları, haritanın gezilmiş kısmının silinmesi, zaman atlaması (hiç yaşamadığın
 * bir anıya düşersin, uyanınca birkaç blok daha derindesin, nefesin azalmış) ve hendeğin dibine doğru sürüklenme. Eşya adlarının "???" olması,
 * pusulanın dönmesi, sohbetin boşalması ve ad etiketlerinin kaybolması istemcide ({@code client.MemoryView}).
 */
public final class Memory {
    private static final String KEY = "scpkorku_scp3000_memory", SENT = "scpkorku_scp3000_sent", NEXT = "scpkorku_scp3000_next",
            LAST_LINES = "scpkorku_scp3000_lines", SKIP = "scpkorku_scp3000_skip";
    /** Sahte anı yazılarının sayısı: {@code memory.scpkorku.scp3000.<n>}. */
    public static final int LINES = 18;

    private Memory() {}

    public static float get(Player player) {
        return player.getPersistentData().getFloat(KEY);
    }

    /** Komutla ayarlamak için. */
    public static void set(ServerPlayer player, float memory) {
        player.getPersistentData().putFloat(KEY, Mth.clamp(memory, 0.0F, 1.0F));
    }

    /** Her 10 tickte bir. */
    static void tick(ServerPlayer player, @Nullable Trench trench, @Nullable HeadEntity head) {
        if (!player.isAlive()) return;
        CompoundTag data = player.getPersistentData();
        float memory = data.getFloat(KEY);
        float exposure = trench == null || player.isSpectator() || player.getAbilities().instabuild ? 0.0F : exposure(player, trench, head);
        if (exposure > 0.0F) memory = Math.min(1.0F, memory + exposure * 0.006F);
        else memory = Math.max(0.0F, memory - 0.002F);
        data.putFloat(KEY, memory);
        if (Math.abs(memory - data.getFloat(SENT)) > 0.01F || (memory == 0.0F) != (data.getFloat(SENT) == 0.0F)) {
            data.putFloat(SENT, memory);
            Scp3000Network.memory(player, memory);
        }
        if (memory <= 0.0F) return;

        RandomSource random = player.getRandom();
        long now = player.level().getGameTime();
        if (memory >= 0.25F && now >= data.getLong(NEXT)) {
            data.putLong(NEXT, now + 500 + random.nextInt(500));
            falseMemory(player, data, random);
        }
        if (memory >= 0.35F && random.nextInt(30) == 0) eraseMaps(player, random);
        if (memory >= 0.5F && exposure > 0.0F) {
            // Şansa bırakılmaz: eşiği geçen 10-20 saniye içinde bir anıya düşer, sonraki 35-60 saniye sonra gelir.
            float left = data.contains(SKIP) ? data.getFloat(SKIP) : 20.0F + random.nextInt(20);
            left -= memory;
            if (left <= 0.0F && !player.isPassenger()) {
                left = 60.0F + random.nextInt(50);
                timeSkip(player, trench, head);
            }
            data.putFloat(SKIP, left);
        }
        if (memory >= 0.4F && exposure > 0.0F && player.isInWater() && !player.isPassenger() && deep(player, trench)) {
            // Çok derine inen kendiliğinden aşağı, yuvaya doğru sürüklenir.
            Vec3 to = trench.body.home().subtract(player.position());
            Vec3 pull = new Vec3(to.x, 0.0, to.z).normalize().scale(0.03 * memory).add(0.0, -0.07 * memory, 0.0);
            player.setDeltaMovement(player.getDeltaMovement().add(pull));
            player.hurtMarked = true;
        }
    }

    /** 0 uzakta, 1 dibinde; bakıyorsa üç katı. */
    private static float exposure(ServerPlayer player, Trench trench, @Nullable HeadEntity head) {
        float seep = seep(player, trench, head);
        if (!trench.near(player.getX(), player.getZ(), 48)) return seep;
        Vec3 eye = player.getEyePosition();
        Vec3 headAt = head != null ? head.position().add(0.0, HeadEntity.CENTER, 0.0) : trench.body.home();
        double toHead = eye.distanceTo(headAt);
        double[] nearest = trench.body.nearest(eye.x, eye.y, eye.z);
        float near = Math.max(Mth.clamp((float) (1.0 - (toHead - 4.0) / 44.0), 0.0F, 1.0F),
                Mth.clamp((float) (1.0 - nearest[0] / 28.0), 0.0F, 1.0F) * 0.7F);
        if (near <= 0.0F) return 0.0F;
        Vec3 look = player.getViewVector(1.0F);
        boolean sees = toHead < 40.0 && looksAt(player, look, headAt, 0.93);
        if (!sees && nearest[0] < 28.0) sees = looksAt(player, look, trench.body.node((int) nearest[1]), 0.85);
        return Math.max(seep, near * (sees ? 3.0F : 1.0F));
    }

    /** Baş tokken sızan Y-909 hendeğin suyuna karışır: aşağıdaki herkes, bakmasa da, hızla unutur. */
    private static float seep(ServerPlayer player, Trench trench, @Nullable HeadEntity head) {
        if (head == null || !head.seeping() || !player.isInWater()) return 0.0F;
        Vec3 home = trench.body.home();
        double d = player.position().distanceTo(home);
        if (d > 64.0 || player.getY() > home.y + 40.0) return 0.0F;
        return 0.6F + 0.9F * (float) (1.0 - d / 64.0);
    }

    private static boolean looksAt(ServerPlayer player, Vec3 look, Vec3 at, double cone) {
        Vec3 to = at.subtract(player.getEyePosition());
        if (look.dot(to.normalize()) < cone) return false;
        return player.level().clip(new ClipContext(player.getEyePosition(), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS || to.length() < 6.0;
    }

    /** Hendeğin kenarının epey altında mı? */
    private static boolean deep(ServerPlayer player, Trench trench) {
        double[] nearest = trench.body.nearest(player.getX(), player.getY(), player.getZ());
        return nearest[0] < 22.0 && player.getY() < trench.body.y()[(int) nearest[1]] + 12.0;
    }

    /** Senin olmayan bir anı: hiç yaşamadığın bir şeyi hatırlıyorsun. Son altısı tekrarlanmaz. */
    private static void falseMemory(ServerPlayer player, CompoundTag data, RandomSource random) {
        String last = data.getString(LAST_LINES);
        int line = random.nextInt(LINES) + 1;
        for (int i = 0; i < 10 && last.contains("," + line + ","); i++) line = random.nextInt(LINES) + 1;
        String kept = ("," + line + last);
        String[] parts = kept.split(",");
        StringBuilder trimmed = new StringBuilder(",");
        for (int i = 1; i < Math.min(parts.length, 7); i++) trimmed.append(parts[i]).append(',');
        data.putString(LAST_LINES, trimmed.toString());
        player.displayClientMessage(Component.translatable("memory.scpkorku.scp3000." + line)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), false);
        player.playNotifySound(ModRegistry.SCP3000_WHISPER.get(), SoundSource.HOSTILE, 0.6F, 0.9F + random.nextFloat() * 0.2F);
    }

    /** Taşıdığın haritaların gezilmiş kısmından birkaç leke silinir. */
    private static void eraseMaps(ServerPlayer player, RandomSource random) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!(stack.getItem() instanceof MapItem)) continue;
            MapItemSavedData map = MapItem.getSavedData(stack, player.level());
            if (map == null) continue;
            for (int blot = 0; blot < 2; blot++) {
                int cx = random.nextInt(128), cz = random.nextInt(128), r = 5 + random.nextInt(9);
                for (int x = Math.max(0, cx - r); x < Math.min(128, cx + r); x++) {
                    for (int z = Math.max(0, cz - r); z < Math.min(128, cz + r); z++) {
                        double d = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz)) + random.nextDouble() * 2.5;
                        if (d < r) map.updateColor(x, z, (byte) 0);
                    }
                }
            }
        }
    }

    /**
     * Zaman atlar: hiç yaşamadığın bir anının içine düşersin ({@link MemoryScenes}). Uyandığında birkaç blok daha
     * derinde ve yuvaya daha yakınsın; o arada nefes harcanmış.
     */
    private static void timeSkip(ServerPlayer player, Trench trench, @Nullable HeadEntity head) {
        if (!player.isAlive() || player.isPassenger()) return;
        skipAhead(player, trench, head);
        MemoryScenes.enter(player);
    }

    private static void skipAhead(ServerPlayer player, Trench trench, @Nullable HeadEntity head) {
        if (!player.isAlive() || player.isPassenger()) return;
        ServerLevel level = player.serverLevel();
        Vec3 home = head != null ? head.position() : trench.body.home();
        Vec3 to = home.subtract(player.position());
        double step = Math.min(to.length() * 0.3, 3.0 + player.getRandom().nextInt(4));
        Vec3 move = to.normalize().scale(step).add(0.0, -1.5 - player.getRandom().nextInt(3), 0.0);
        for (int tries = 0; tries < 4; tries++, move = move.scale(0.6)) {
            AABB box = player.getBoundingBox().move(move);
            if (level.noCollision(player, box) && level.getFluidState(BlockPos.containing(box.getCenter())).isSource()) {
                player.teleportTo(player.getX() + move.x, player.getY() + move.y, player.getZ() + move.z);
                break;
            }
        }
        player.setAirSupply(Math.max(0, player.getAirSupply() - 60 - player.getRandom().nextInt(60)));
    }
}
