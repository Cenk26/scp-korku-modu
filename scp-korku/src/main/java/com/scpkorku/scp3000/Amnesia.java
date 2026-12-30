package com.scpkorku.scp3000;

import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Hafıza silici iksir (Y-909'dan). İçen rastgele eşyaların adını, bildiği tariflerin bir kısmını ve SCP dosyalarındaki
 * bazı satırları unutur; ölünce de geçmez. Unutulan eşya adı, o eşya yapılınca ya da yerden alınınca (kendi attığın
 * sayılmaz) geri öğrenilir; SCP dosyası, o SCP yeniden öldürünce. Tarifler vanilla'da olduğu gibi yapılınca geri gelir.
 *
 * <p>Köylüye içirilince ona yapılan kötülükleri unutur. Atılan iksirin bulutundaki yaratıklar hedefini unutur
 * ({@link AmnesticCloud}). İçen oyuncuyu bir gün boyunca, adını taşıyan SCP-1861 dalgıcı tanımaz. SCP-575'e etkisi yok.
 *
 * <p>Yeni SCP eklenince {@link #KILLERS}'a bir satır ekle. SCP panosu da {@code <scp>.<bölüm>} anahtarlarını
 * ({@link Client#forgotNote}) kullanabilir.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Amnesia {
    private static final String ITEMS_KEY = "scpkorku_forgot_items", NOTES_KEY = "scpkorku_forgot_notes",
            STRANGER = "scpkorku_stranger_until", BLANK = "scpkorku_blank_until";
    /** Hasar adının başı -> dosya kimliği. */
    private static final Map<String, String> KILLERS = Map.of(
            "scpkorku.red_ice", "scp009",
            "scpkorku.predatory_darkness", "scp575",
            "scpkorku.scp1861", "scp1861",
            "scpkorku.scp469", "scp469",
            "scpkorku.scp3000", "scp3000");
    private static final List<String> PARTS = List.of("description", "containment", "effect");
    /** Her içişte bütün eşyaların bu kadarı, taşınanların yarısı, bilinen tariflerin üçte biri, üç dosya satırı. */
    private static final float ITEM_SHARE = 0.2F;
    private static final int NOTES = 3;
    /** Yaratık buluttan çıktıktan sonra da bu kadar tick kimseyi hedef almaz. */
    private static final int BLANK_TICKS = 200;
    private static final int VILLAGER_LINES = 4;

    /** İstemcide: bu oyuncunun unuttukları. */
    public static final class Client {
        static volatile Set<String> items = Set.of(), notes = Set.of();

        private Client() {}

        public static boolean forgotItem(Item item) {
            Set<String> set = items;
            return !set.isEmpty() && set.contains(BuiltInRegistries.ITEM.getKey(item).toString());
        }

        /** Ör. ("scp009", "effect"). */
        public static boolean forgotNote(String scp, String part) {
            return notes.contains(scp + "." + part);
        }

        public static void clear() {
            items = Set.of();
            notes = Set.of();
        }
    }

    private Amnesia() {}

    /** Mod kurulumunda bir kez: simya standı tarifleri. */
    public static void registerBrewing() {
        BrewingRecipeRegistry.addRecipe(Ingredient.of(ModRegistry.Y909_BOTTLE.get()), Ingredient.of(Items.FERMENTED_SPIDER_EYE),
                new ItemStack(ModRegistry.AMNESTIC.get()));
        BrewingRecipeRegistry.addRecipe(Ingredient.of(ModRegistry.AMNESTIC.get()), Ingredient.of(Items.GUNPOWDER),
                new ItemStack(ModRegistry.SPLASH_AMNESTIC.get()));
    }

    // ------------------------------------------------------------------ oyuncu

    /** İksiri içti ya da bulutunu soludu. */
    static void drink(ServerPlayer player) {
        RandomSource random = player.getRandom();
        CompoundTag data = persisted(player);
        Set<String> items = read(data, ITEMS_KEY);
        for (Item item : BuiltInRegistries.ITEM) {
            if (item != Items.AIR && random.nextFloat() < ITEM_SHARE) items.add(id(item));
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty() && random.nextBoolean()) items.add(id(stack.getItem()));
        }
        write(data, ITEMS_KEY, items);

        Set<String> notes = read(data, NOTES_KEY);
        List<String> left = new ArrayList<>();
        for (String scp : KILLERS.values()) for (String part : PARTS) if (!notes.contains(scp + "." + part)) left.add(scp + "." + part);
        Collections.shuffle(left, new java.util.Random(random.nextLong()));
        notes.addAll(left.subList(0, Math.min(NOTES, left.size())));
        write(data, NOTES_KEY, notes);

        List<Recipe<?>> recipes = new ArrayList<>();
        for (Recipe<?> recipe : player.server.getRecipeManager().getRecipes()) {
            if (player.getRecipeBook().contains(recipe) && random.nextInt(3) == 0) recipes.add(recipe);
        }
        if (!recipes.isEmpty()) player.resetRecipes(recipes);

        data.putLong(STRANGER, player.server.overworld().getGameTime() + 24000L);
        Memory.set(player, Memory.get(player) + 0.35F);
        send(player);
        player.displayClientMessage(Component.translatable("message.scpkorku.amnestic").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), false);
        player.playNotifySound(ModRegistry.SCP3000_WHISPER.get(), SoundSource.PLAYERS, 0.8F, 0.8F);
    }

    /** Adını taşıyan dalgıç bu oyuncuyu tanımaz: yakın zamanda iksir içmiş. */
    public static boolean isStranger(Player player) {
        return player instanceof ServerPlayer p && persisted(p).getLong(STRANGER) > p.server.overworld().getGameTime();
    }

    private static void learn(ServerPlayer player, ItemStack stack) {
        CompoundTag data = persisted(player);
        if (stack.isEmpty() || !data.contains(ITEMS_KEY)) return;
        Set<String> items = read(data, ITEMS_KEY);
        if (!items.remove(id(stack.getItem()))) return;
        write(data, ITEMS_KEY, items);
        send(player);
    }

    static void send(ServerPlayer player) {
        CompoundTag data = persisted(player);
        Scp3000Network.forgotten(player, read(data, ITEMS_KEY), read(data, NOTES_KEY));
    }

    @SubscribeEvent
    public static void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) learn(p, event.getCrafting());
    }

    @SubscribeEvent
    public static void onSmelt(PlayerEvent.ItemSmeltedEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) learn(p, event.getSmelting());
    }

    @SubscribeEvent
    public static void onPickup(PlayerEvent.ItemPickupEvent event) {
        ItemEntity from = event.getOriginalEntity();
        if (event.getEntity() instanceof ServerPlayer p && from.getOwner() != p) learn(p, event.getStack());
    }

    /** Öldüren SCP'nin dosyası yeniden öğrenilir. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        String cause = event.getSource().getMsgId();
        CompoundTag data = persisted(player);
        for (Map.Entry<String, String> killer : KILLERS.entrySet()) {
            if (!cause.equals(killer.getKey()) && !cause.startsWith(killer.getKey() + ".")) continue;
            Set<String> notes = read(data, NOTES_KEY);
            if (notes.removeIf(n -> n.startsWith(killer.getValue() + "."))) {
                write(data, NOTES_KEY, notes);
                send(player);
            }
        }
    }

    // ------------------------------------------------------------------ köylü

    @SubscribeEvent
    public static void onVillager(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        if (!stack.is(ModRegistry.AMNESTIC.get()) || !(event.getTarget() instanceof Villager villager) || !villager.isAlive()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        forgive(villager);
        villager.playSound(SoundEvents.GENERIC_DRINK, 1.0F, 1.0F);
        villager.playSound(SoundEvents.VILLAGER_AMBIENT, 1.0F, 0.8F);
        player.sendSystemMessage(Component.translatable("offering.scpkorku.say", villager.getDisplayName(),
                Component.translatable("amnestic.scpkorku.villager." + (player.getRandom().nextInt(VILLAGER_LINES) + 1))).withStyle(ChatFormatting.GRAY));
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
            giveBottle(player, event.getHand());
        }
    }

    static void giveBottle(Player player, InteractionHand hand) {
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        if (player.getItemInHand(hand).isEmpty()) player.setItemInHand(hand, bottle);
        else if (!player.getInventory().add(bottle)) player.drop(bottle, false);
    }

    /** Yalnız kötü anılar silinir; iyilikler durur. */
    static void forgive(Villager villager) {
        villager.getGossips().remove(GossipType.MINOR_NEGATIVE);
        villager.getGossips().remove(GossipType.MAJOR_NEGATIVE);
    }

    // ------------------------------------------------------------------ yaratıklar

    /** SCP'ler ve boss'lar (Ejderha, Wither) unutmaz. */
    static boolean canForget(LivingEntity e) {
        return e instanceof Mob && !e.getType().is(Tags.EntityTypes.BOSSES)
                && !BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals(ScpKorku.MODID);
    }

    static void forgetTarget(Mob mob) {
        mob.getPersistentData().putLong(BLANK, mob.level().getGameTime() + BLANK_TICKS);
        boolean hunting = mob.getTarget() != null;
        if (mob instanceof Warden warden) {
            for (int i = 0; i < 32; i++) {
                var angry = warden.getEntityAngryAt();
                if (angry.isEmpty()) break;
                hunting = true;
                warden.clearAnger(angry.get());
            }
        }
        if (mob instanceof NeutralMob neutral) neutral.stopBeingAngry();
        mob.setTarget(null);
        mob.setLastHurtByMob(null);
        mob.setLastHurtByPlayer(null);
        for (MemoryModuleType<?> memory : List.of(MemoryModuleType.ATTACK_TARGET, MemoryModuleType.ANGRY_AT, MemoryModuleType.UNIVERSAL_ANGER,
                MemoryModuleType.HURT_BY, MemoryModuleType.HURT_BY_ENTITY, MemoryModuleType.ROAR_TARGET, MemoryModuleType.DISTURBANCE_LOCATION)) {
            mob.getBrain().eraseMemory(memory);
        }
        if (hunting) mob.getNavigation().stop();
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity e = event.getEntity();
        if (event.getNewTarget() == null || !e.getPersistentData().contains(BLANK)) return;
        if (e.getPersistentData().getLong(BLANK) > e.level().getGameTime()) event.setCanceled(true);
        else e.getPersistentData().remove(BLANK);
    }

    // ------------------------------------------------------------------ kayıt

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private static Set<String> read(CompoundTag data, String key) {
        Set<String> out = new HashSet<>();
        for (Tag tag : data.getList(key, Tag.TAG_STRING)) out.add(tag.getAsString());
        return out;
    }

    private static void write(CompoundTag data, String key, Collection<String> values) {
        ListTag list = new ListTag();
        for (String value : values) list.add(StringTag.valueOf(value));
        if (list.isEmpty()) data.remove(key);
        else data.put(key, list);
    }

    /** Ölünce de kalan oyuncu verisi. */
    private static CompoundTag persisted(Player player) {
        CompoundTag all = player.getPersistentData();
        if (!all.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) all.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return all.getCompound(Player.PERSISTED_NBT_TAG);
    }
}
