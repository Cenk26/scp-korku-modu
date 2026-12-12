package com.scpkorku.scp575;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientMobEffectExtensions;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * SCP-575 karanlığı oyuncunun üstüne çöktü. Kendi başına bir şey yapmaz: istemciye ekranı karartmasını söyler
 * ({@code client.DarknessFog}). Saldırıları {@link Stalker} yapar.
 *
 * <p>Simgesi envanterde de ekranın köşesinde de görünmez: oyuncu bunun "yalnızca bir efekt" olduğunu anlamamalı.
 * Süt silmez.</p>
 */
public class PredatoryDarknessEffect extends MobEffect {
    public PredatoryDarknessEffect() {
        super(MobEffectCategory.HARMFUL, 0x050505);
    }

    @Override
    public void initializeClient(Consumer<IClientMobEffectExtensions> consumer) {
        consumer.accept(new IClientMobEffectExtensions() {
            @Override
            public boolean isVisibleInInventory(MobEffectInstance instance) {
                return false;
            }

            @Override
            public boolean isVisibleInGui(MobEffectInstance instance) {
                return false;
            }
        });
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
