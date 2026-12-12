package com.scpkorku;

import com.scpkorku.scp009.CoolerBlock;
import com.scpkorku.scp009.FilledSampleContainerItem;
import com.scpkorku.scp009.FrozenStatueEntity;
import com.scpkorku.scp009.HazmatMaterial;
import com.scpkorku.scp009.RedIceBlock;
import com.scpkorku.scp009.RedIceFeature;
import com.scpkorku.scp009.RedIceIcicleBlock;
import com.scpkorku.scp009.RedIceInfectionEffect;
import com.scpkorku.scp009.SampleContainerItem;
import com.scpkorku.scp009.TooltipArmorItem;
import com.scpkorku.scp575.BoneRemainsBlock;
import com.scpkorku.scp575.PredatoryDarknessEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ModRegistry {
    private static final String ID = ScpKorku.MODID;

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, ID);
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(ForgeRegistries.FEATURES, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);

    // ---- SCP-009 ----
    public static final RegistryObject<Block> RED_ICE = BLOCKS.register("red_ice", RedIceBlock::new);
    public static final RegistryObject<Block> RED_ICE_ICICLE = BLOCKS.register("red_ice_icicle", RedIceIcicleBlock::new);
    public static final RegistryObject<Block> COOLER = BLOCKS.register("cooler", CoolerBlock::new);

    public static final RegistryObject<Item> RED_ICE_ITEM = ITEMS.register("red_ice",
            () -> tooltipBlockItem(RED_ICE.get(), Rarity.EPIC, "tooltip.scpkorku.red_ice", ChatFormatting.RED));
    public static final RegistryObject<Item> RED_ICE_ICICLE_ITEM = ITEMS.register("red_ice_icicle",
            () -> tooltipBlockItem(RED_ICE_ICICLE.get(), Rarity.EPIC, "tooltip.scpkorku.red_ice_icicle", ChatFormatting.RED));
    public static final RegistryObject<Item> COOLER_ITEM = ITEMS.register("cooler",
            () -> tooltipBlockItem(COOLER.get(), Rarity.UNCOMMON, "tooltip.scpkorku.cooler", ChatFormatting.AQUA));

    public static final RegistryObject<EntityType<FrozenStatueEntity>> FROZEN_STATUE = ENTITIES.register("frozen_statue",
            () -> EntityType.Builder.<FrozenStatueEntity>of(FrozenStatueEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).fireImmune().build(ID + ":frozen_statue"));

    public static final RegistryObject<Item> GAS_MASK = ITEMS.register("gas_mask",
            () -> new TooltipArmorItem(HazmatMaterial.INSTANCE, ArmorItem.Type.HELMET, new Item.Properties(), "tooltip.scpkorku.gas_mask"));
    public static final RegistryObject<Item> HAZMAT_BOOTS = ITEMS.register("hazmat_boots",
            () -> new TooltipArmorItem(HazmatMaterial.INSTANCE, ArmorItem.Type.BOOTS, new Item.Properties(), "tooltip.scpkorku.hazmat_boots"));
    public static final RegistryObject<Item> SAMPLE_CONTAINER = ITEMS.register("sample_container",
            () -> new SampleContainerItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> FILLED_SAMPLE_CONTAINER = ITEMS.register("filled_sample_container",
            () -> new FilledSampleContainerItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    public static final RegistryObject<MobEffect> RED_ICE_INFECTION = EFFECTS.register("red_ice_infection", RedIceInfectionEffect::new);

    public static final RegistryObject<Feature<NoneFeatureConfiguration>> RED_ICE_PATCH = FEATURES.register("red_ice_patch",
            () -> new RedIceFeature(NoneFeatureConfiguration.CODEC));

    public static final ResourceKey<DamageType> RED_ICE_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "red_ice"));

    /** /gamerule scp009Spread false  ->  SCP-009 artık suya yayılmaz. */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_SCP009_SPREAD =
            GameRules.register("scp009Spread", GameRules.Category.UPDATES, GameRules.BooleanValue.create(true));

    // ---- SCP-575 ----
    public static final RegistryObject<Block> BONE_REMAINS = BLOCKS.register("bone_remains", BoneRemainsBlock::new);
    public static final RegistryObject<Item> BONE_REMAINS_ITEM = ITEMS.register("bone_remains",
            () -> tooltipBlockItem(BONE_REMAINS.get(), Rarity.COMMON, "tooltip.scpkorku.bone_remains", ChatFormatting.GRAY));
    /** Kalsiyum sıvası: kemik tozuyla yapılan ucuz kalsiyum bloğu. SCP-575 içinden geçemez (scp575_calcium etiketi). */
    public static final RegistryObject<Block> CALCIUM_PLASTER = BLOCKS.register("calcium_plaster",
            () -> new Block(Block.Properties.of().mapColor(MapColor.QUARTZ).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(1.5F, 6.0F).sound(SoundType.CALCITE)));
    public static final RegistryObject<Item> CALCIUM_PLASTER_ITEM = ITEMS.register("calcium_plaster",
            () -> tooltipBlockItem(CALCIUM_PLASTER.get(), Rarity.COMMON, "tooltip.scpkorku.calcium_plaster", ChatFormatting.GRAY));

    public static final RegistryObject<MobEffect> PREDATORY_DARKNESS = EFFECTS.register("predatory_darkness", PredatoryDarknessEffect::new);

    public static final ResourceKey<DamageType> PREDATORY_DARKNESS_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "predatory_darkness"));

    /** Sesler vanilla seslerinden üretilir (bkz. sounds.json); altyazıları kendine özgüdür. */
    public static final RegistryObject<SoundEvent> SCP575_STEP = sound("scp575.step");
    public static final RegistryObject<SoundEvent> SCP575_DRAG = sound("scp575.drag");
    public static final RegistryObject<SoundEvent> SCP575_CRUNCH = sound("scp575.crunch");
    public static final RegistryObject<SoundEvent> SCP575_PRESENCE = sound("scp575.presence");
    public static final RegistryObject<SoundEvent> SCP575_STRIKE = sound("scp575.strike");
    public static final RegistryObject<SoundEvent> SCP575_HIT = sound("scp575.hit");
    public static final RegistryObject<SoundEvent> SCP575_GROWL = sound("scp575.growl");
    public static final RegistryObject<SoundEvent> SCP575_HEARTBEAT = sound("scp575.heartbeat");
    /** Açık lisanslı (CC0) sesler; kaynakları PHOTO_CREDITS.md'de. */
    public static final RegistryObject<SoundEvent> SCP575_SCREAM = sound("scp575.scream");
    /** Kalsiyum kapanında yakalanıp yok olurken. */
    public static final RegistryObject<SoundEvent> SCP575_CONTAINED = sound("scp575.contained");
    public static final RegistryObject<SoundEvent> SCP575_THRASH = sound("scp575.thrash");
    public static final RegistryObject<SoundEvent> SCP575_DRONE = sound("scp575.drone");

    /** /gamerule scp575Hunt false  ->  SCP-575 kimsenin peşine düşmez. */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_SCP575_HUNT =
            GameRules.register("scp575Hunt", GameRules.Category.MOBS, GameRules.BooleanValue.create(true));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.scpkorku"))
            .icon(() -> new ItemStack(FILLED_SAMPLE_CONTAINER.get()))
            .displayItems((params, out) -> {
                out.accept(RED_ICE_ITEM.get());
                out.accept(RED_ICE_ICICLE_ITEM.get());
                out.accept(FILLED_SAMPLE_CONTAINER.get());
                out.accept(SAMPLE_CONTAINER.get());
                out.accept(COOLER_ITEM.get());
                out.accept(GAS_MASK.get());
                out.accept(HAZMAT_BOOTS.get());
                out.accept(BONE_REMAINS_ITEM.get());
                out.accept(CALCIUM_PLASTER_ITEM.get());
            })
            .build());

    private ModRegistry() {}

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ID, name)));
    }

    private static BlockItem tooltipBlockItem(Block block, Rarity rarity, String key, ChatFormatting color) {
        return new BlockItem(block, new Item.Properties().rarity(rarity)) {
            @Override
            public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
                tooltip.add(Component.translatable(key).withStyle(color));
            }
        };
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        FEATURES.register(modBus);
        TABS.register(modBus);
        SOUNDS.register(modBus);
    }
}
