package com.scpkorku.scp1861;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.scpkorku.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeMod;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Mürettebatın verdiği dalgıç giysisi: başlığıyla birlikte tek parça, göğüs yuvasına giyilir. Giymek iki saniye
 * sürer. İçindeyken suda nefes alınır, ama yüzülmez: kurşun çizmeler dibe çeker, yürünür.
 */
public class DivingSuitItem extends Item implements Equipable {
    private static final UUID SPEED = UUID.fromString("7d1f0f5e-6a1b-4f0e-9d0c-186118611861");

    public DivingSuitItem() {
        super(new Properties().stacksTo(1));
    }

    public static boolean isWearing(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.CHEST).is(ModRegistry.DIVING_SUIT.get());
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.CHEST;
    }

    @Override
    public SoundEvent getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_NETHERITE;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 40;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isWearing(player) || Melting.isMelting(player)) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        player.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 0.8F, 0.6F);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int left) {
        if (left % 12 == 4) entity.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 0.7F, 0.5F + level.random.nextFloat() * 0.2F);
    }

    /** Göğsündeki zırh ele geçer, giysi onun yerini alır. */
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack old = entity.getItemBySlot(EquipmentSlot.CHEST).copy();
        entity.setItemSlot(EquipmentSlot.CHEST, stack.copy());
        return old;
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        // Dönen dalgıç suda yüzer, bir blokluk basamağı takılmadan çıkar.
        if (slot == EquipmentSlot.CHEST && Returned.isMarked(stack)) {
            return ImmutableMultimap.of(ForgeMod.SWIM_SPEED.get(), new AttributeModifier(SPEED, "Diving suit", 1.6, AttributeModifier.Operation.MULTIPLY_BASE),
                    ForgeMod.STEP_HEIGHT_ADDITION.get(), new AttributeModifier(SPEED, "Diving suit", 0.4, AttributeModifier.Operation.ADDITION));
        }
        return slot != EquipmentSlot.CHEST ? super.getAttributeModifiers(slot, stack)
                : ImmutableMultimap.of(ForgeMod.SWIM_SPEED.get(), new AttributeModifier(SPEED, "Diving suit", 0.7, AttributeModifier.Operation.MULTIPLY_BASE));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.scpkorku.diving_suit").withStyle(ChatFormatting.DARK_AQUA));
    }
}
