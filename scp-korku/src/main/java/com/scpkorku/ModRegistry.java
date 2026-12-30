package com.scpkorku;

import com.scpkorku.casefile.CaseBoardBlock;
import com.scpkorku.casefile.EvidenceBlock;
import com.scpkorku.casefile.EvidenceBlockEntity;
import com.scpkorku.casefile.FacilityMainPiece;
import com.scpkorku.casefile.FacilityStructure;
import com.scpkorku.casefile.FacilitySurfacePiece;
import com.scpkorku.casefile.TesisPiece;
import com.scpkorku.casefile.OutsideFacilityFilter;
import com.scpkorku.scp009.CoolerBlock;
import com.scpkorku.scp009.FilledSampleContainerItem;
import com.scpkorku.scp009.FrozenStatueEntity;
import com.scpkorku.scp009.HazmatMaterial;
import com.scpkorku.scp009.RedIceBlock;
import com.scpkorku.scp009.RedIceCavePiece;
import com.scpkorku.scp009.RedIceCaveStructure;
import com.scpkorku.scp009.RedIceDiary;
import com.scpkorku.scp009.RedIceIcicleBlock;
import com.scpkorku.scp009.RedIceInfectionEffect;
import com.scpkorku.scp009.SampleContainerItem;
import com.scpkorku.scp009.TooltipArmorItem;
import com.scpkorku.scp1861.BodyEntity;
import com.scpkorku.scp1861.DiverEntity;
import com.scpkorku.scp1861.DivingSuitItem;
import com.scpkorku.scp1861.InteriorBlock;
import com.scpkorku.scp1861.RemainsEntity;
import com.scpkorku.scp1861.SubmarineEntity;
import com.scpkorku.scp3000.AmnesticCloud;
import com.scpkorku.scp3000.AmnesticItem;
import com.scpkorku.scp3000.FleshBlock;
import com.scpkorku.scp3000.HeadEntity;
import com.scpkorku.scp3000.JellyBlock;
import com.scpkorku.scp3000.MemoryPersonEntity;
import com.scpkorku.scp3000.MemoryPropBlock;
import com.scpkorku.scp3000.MemoryWallBlock;
import com.scpkorku.scp3000.ThrownAmnestic;
import com.scpkorku.scp3000.TrenchFeature;
import com.scpkorku.scp575.BoneRemainsBlock;
import com.scpkorku.scp575.DarkenedLightBlock;
import com.scpkorku.scp575.DarkenedLightBlockEntity;
import com.scpkorku.scp575.DarkenedLightItem;
import com.scpkorku.scp575.PredatoryDarknessEffect;
import com.scpkorku.scp990.DreamBlock;
import com.scpkorku.scp990.DreamGenerator;
import com.scpkorku.scp990.DreamManEntity;
import com.mojang.serialization.Codec;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ModRegistry {
    private static final String ID = ScpKorku.MODID;

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, ID);
    public static final DeferredRegister<StructureType<?>> STRUCTURES = DeferredRegister.create(Registries.STRUCTURE_TYPE, ID);
    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, ID);
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);

    public static final DeferredRegister<PlacementModifierType<?>> PLACEMENTS = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, ID);

    // ---- Vaka panosu ----
    public static final RegistryObject<Block> CASE_BOARD = BLOCKS.register("case_board", CaseBoardBlock::new);
    public static final RegistryObject<Item> CASE_BOARD_ITEM = ITEMS.register("case_board",
            () -> tooltipBlockItem(CASE_BOARD.get(), Rarity.UNCOMMON, "tooltip.scpkorku.case_board", ChatFormatting.GRAY));
    /** Sağ tıklanınca okunan kanıt belgesi (tesiste). */
    public static final RegistryObject<Block> EVIDENCE = BLOCKS.register("evidence", EvidenceBlock::new);
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<EvidenceBlockEntity>> EVIDENCE_ENTITY = BLOCK_ENTITIES.register("evidence",
            () -> BlockEntityType.Builder.of(EvidenceBlockEntity::new, EVIDENCE.get()).build(null));
    /** Terk edilmiş tesis: panonun bulunduğu yapı. */
    public static final RegistryObject<StructureType<FacilityStructure>> FACILITY =
            STRUCTURES.register("facility", () -> () -> FacilityStructure.CODEC);
    public static final RegistryObject<StructurePieceType> FACILITY_SURFACE =
            STRUCTURE_PIECES.register("facility_surface", () -> (StructurePieceType.ContextlessType) FacilitySurfacePiece::new);
    public static final RegistryObject<StructurePieceType> FACILITY_MAIN =
            STRUCTURE_PIECES.register("facility_main", () -> (StructurePieceType.ContextlessType) FacilityMainPiece::new);
    /** Tesisin şablon parçası (kullanıcının atölyede yaptığı). */
    public static final RegistryObject<StructurePieceType> TESIS =
            STRUCTURE_PIECES.register("tesis", () -> (StructurePieceType.StructureTemplateType) TesisPiece::new);
    public static final RegistryObject<PlacementModifierType<OutsideFacilityFilter>> OUTSIDE_FACILITY =
            PLACEMENTS.register("outside_facility", () -> () -> OutsideFacilityFilter.CODEC);

    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(ForgeRegistries.FEATURES, ID);

    public static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, ID);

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

    /** SCP-009'un bulunduğu yer: karlı biyomların altındaki kırmızı buz mağarası. */
    public static final RegistryObject<StructureType<RedIceCaveStructure>> RED_ICE_CAVE = STRUCTURES.register("red_ice_cave",
            () -> () -> RedIceCaveStructure.CODEC);
    public static final RegistryObject<StructurePieceType> RED_ICE_CAVE_PIECE = STRUCTURE_PIECES.register("red_ice_cave",
            () -> (StructurePieceType.ContextlessType) RedIceCavePiece::new);
    /** Mağaranın yakınındaki köy ve igloların sandıklarına günlük koyar. */
    public static final RegistryObject<Codec<RedIceDiary>> RED_ICE_DIARY = LOOT_MODIFIERS.register("red_ice_diary", () -> RedIceDiary.CODEC);

    public static final ResourceKey<DamageType> RED_ICE_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "red_ice"));

    /** /gamerule scp009Spread false  ->  SCP-009 artık suya yayılmaz. */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_SCP009_SPREAD =
            GameRules.register("scp009Spread", GameRules.Category.UPDATES, GameRules.BooleanValue.create(true));

    // ---- SCP-575 ----
    public static final RegistryObject<Block> BONE_REMAINS = BLOCKS.register("bone_remains", BoneRemainsBlock::new);
    public static final RegistryObject<Item> BONE_REMAINS_ITEM = ITEMS.register("bone_remains",
            () -> tooltipBlockItem(BONE_REMAINS.get(), Rarity.COMMON, "tooltip.scpkorku.bone_remains", ChatFormatting.GRAY));
    /** Büyük kemik yığını (3x3): yuvayı belli eder, yapı başına bir. */
    public static final RegistryObject<Block> BONE_PILE = BLOCKS.register("bone_pile", com.scpkorku.scp575.BonePileBlock::new);
    public static final RegistryObject<Item> BONE_PILE_ITEM = ITEMS.register("bone_pile",
            () -> new com.scpkorku.scp575.BonePileBlock.Item(BONE_PILE.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));
    /** Kalsiyum sıvası: kemik tozuyla yapılan ucuz kalsiyum bloğu. SCP-575 içinden geçemez (scp575_calcium etiketi). */
    public static final RegistryObject<Block> CALCIUM_PLASTER = BLOCKS.register("calcium_plaster",
            () -> new Block(Block.Properties.of().mapColor(MapColor.QUARTZ).instrument(NoteBlockInstrument.BASEDRUM)
                    .requiresCorrectToolForDrops().strength(1.5F, 6.0F).sound(SoundType.CALCITE)));
    public static final RegistryObject<Item> CALCIUM_PLASTER_ITEM = ITEMS.register("calcium_plaster",
            () -> tooltipBlockItem(CALCIUM_PLASTER.get(), Rarity.COMMON, "tooltip.scpkorku.calcium_plaster", ChatFormatting.GRAY));

    /** Karanlığın kırmadan kararttığı pahalı ya da nadir ışık (fener, ışıltı taşı...). Gün ışığında kendine gelir. */
    public static final RegistryObject<Block> DARKENED_LIGHT = BLOCKS.register("darkened_light", DarkenedLightBlock::new);
    public static final RegistryObject<Item> DARKENED_LIGHT_ITEM = ITEMS.register("darkened_light",
            () -> new DarkenedLightItem(DARKENED_LIGHT.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<DarkenedLightBlockEntity>> DARKENED_LIGHT_ENTITY = BLOCK_ENTITIES.register("darkened_light",
            () -> BlockEntityType.Builder.of(DarkenedLightBlockEntity::new, DARKENED_LIGHT.get()).build(null));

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

    // ---- SCP-1861 ----
    /** Kaydedilmezler: kanlı yağmur ikisini de yeniden oluşturur (bkz. BloodRain). */
    public static final RegistryObject<EntityType<SubmarineEntity>> SUBMARINE = ENTITIES.register("submarine",
            () -> EntityType.Builder.<SubmarineEntity>of(SubmarineEntity::new, MobCategory.MISC)
                    .sized(4.0F, 4.0F).clientTrackingRange(12).updateInterval(20).fireImmune().noSave().noSummon().build(ID + ":submarine"));
    public static final RegistryObject<EntityType<DiverEntity>> DIVER = ENTITIES.register("diver",
            () -> EntityType.Builder.<DiverEntity>of(DiverEntity::new, MobCategory.MISC)
                    .sized(0.7F, 1.95F).clientTrackingRange(8).fireImmune().noSave().build(ID + ":diver"));

    /** Su dünyasındaki gözsüz bedenler. */
    public static final RegistryObject<EntityType<BodyEntity>> BODY = ENTITIES.register("drowned_body",
            () -> EntityType.Builder.<BodyEntity>of(BodyEntity::new, MobCategory.MISC)
                    .sized(0.7F, 1.95F).clientTrackingRange(6).updateInterval(3).fireImmune().noSave().noSummon().build(ID + ":drowned_body"));

    /** Giysiden dökülen gözler, dişler ve boş giysi. */
    public static final RegistryObject<EntityType<RemainsEntity>> REMAINS = ENTITIES.register("diver_remains",
            () -> EntityType.Builder.<RemainsEntity>of(RemainsEntity::new, MobCategory.MISC)
                    .sized(0.16F, 0.16F).clientTrackingRange(5).updateInterval(20).fireImmune().noSummon().build(ID + ":diver_remains"));

    public static final RegistryObject<SimpleParticleType> BLOOD_SPLASH = PARTICLES.register("blood_splash", () -> new SimpleParticleType(false));

    /** Denizaltının içi. Eşyaları yok: elde edilmez, kırılmaz. */
    public static final RegistryObject<Block> SUB_WALL = BLOCKS.register("sub_wall", ModRegistry::submarinePlate);
    public static final RegistryObject<Block> SUB_BULKHEAD = BLOCKS.register("sub_bulkhead", ModRegistry::submarinePlate);
    public static final RegistryObject<Block> SUB_FLOOR = BLOCKS.register("sub_floor", ModRegistry::submarinePlate);
    public static final RegistryObject<Block> SUB_PORTHOLE = BLOCKS.register("sub_porthole", ModRegistry::submarinePlate);
    public static final RegistryObject<Block> SUB_GAUGES = BLOCKS.register("sub_gauges", ModRegistry::submarinePlate);
    public static final RegistryObject<Block> SUB_FLOOD = BLOCKS.register("sub_flood", InteriorBlock.Flood::new);
    public static final RegistryObject<Block> SUB_LAMP = BLOCKS.register("sub_lamp", InteriorBlock.Lamp::new);
    public static final RegistryObject<Block> SUB_PIPES = BLOCKS.register("sub_pipes", () -> new InteriorBlock.Fitting(7, 5, 16));
    public static final RegistryObject<Block> SUB_LADDER = BLOCKS.register("sub_ladder", () -> new InteriorBlock.Fitting(3, 0, 16));
    public static final RegistryObject<Block> SUB_HATCH = BLOCKS.register("sub_hatch", () -> new InteriorBlock.Fitting(5, 0, 16));
    public static final RegistryObject<Block> SUB_BUNK = BLOCKS.register("sub_bunk", () -> new InteriorBlock.Fitting(16, 0, 7));

    public static final RegistryObject<Item> DIVING_SUIT = ITEMS.register("diving_suit", DivingSuitItem::new);

    public static final ResourceKey<DamageType> SCP1861_DROWN_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "scp1861_drown"));
    /** Giysisini çıkaran sıvıya dönüşür; çanı kaçıranın camı çatlar. */
    public static final ResourceKey<DamageType> SCP1861_DISSOLVE_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "scp1861_dissolve"));
    public static final ResourceKey<DamageType> SCP1861_LOST_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "scp1861_lost"));
    /** Dalgıç olarak dönen, kanlı yağmur dinince suya karışır. */
    public static final ResourceKey<DamageType> SCP1861_DRIED_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "scp1861_dried"));

    public static final RegistryObject<SoundEvent> SCP1861_HORN = sound("scp1861.horn");
    public static final RegistryObject<SoundEvent> SCP1861_CHURN = sound("scp1861.churn");
    public static final RegistryObject<SoundEvent> SCP1861_GROAN = sound("scp1861.groan");
    public static final RegistryObject<SoundEvent> SCP1861_HATCH = sound("scp1861.hatch");
    public static final RegistryObject<SoundEvent> SCP1861_BREATH = sound("scp1861.breath");
    public static final RegistryObject<SoundEvent> SCP1861_SPEAK = sound("scp1861.speak");
    public static final RegistryObject<SoundEvent> SCP1861_BARK = sound("scp1861.bark");
    public static final RegistryObject<SoundEvent> SCP1861_CRY = sound("scp1861.cry");
    public static final RegistryObject<SoundEvent> SCP1861_STEP = sound("scp1861.step");
    public static final RegistryObject<SoundEvent> SCP1861_CLANG = sound("scp1861.clang");
    public static final RegistryObject<SoundEvent> SCP1861_GRAB = sound("scp1861.grab");
    public static final RegistryObject<SoundEvent> SCP1861_KNOCK = sound("scp1861.knock");
    public static final RegistryObject<SoundEvent> SCP1861_SCRATCH = sound("scp1861.scratch");
    public static final RegistryObject<SoundEvent> SCP1861_COLLAPSE = sound("scp1861.collapse");
    public static final RegistryObject<SoundEvent> SCP1861_VANISH = sound("scp1861.vanish");
    public static final RegistryObject<SoundEvent> SCP1861_SLAM = sound("scp1861.slam");
    public static final RegistryObject<SoundEvent> SCP1861_BELL = sound("scp1861.bell");
    public static final RegistryObject<SoundEvent> SCP1861_SPARK = sound("scp1861.spark");
    public static final RegistryObject<SoundEvent> SCP1861_INSIDE = sound("scp1861.inside");
    public static final RegistryObject<SoundEvent> SCP1861_DEPTHS = sound("scp1861.depths");
    public static final RegistryObject<SoundEvent> SCP1861_WHISPER = sound("scp1861.whisper");
    public static final RegistryObject<SoundEvent> SCP1861_DISSOLVE = sound("scp1861.dissolve");
    public static final RegistryObject<SoundEvent> SCP1861_SPILL = sound("scp1861.spill");
    public static final RegistryObject<SoundEvent> SCP1861_EYE = sound("scp1861.eye");
    public static final RegistryObject<SoundEvent> SCP1861_TOOTH = sound("scp1861.tooth");
    public static final RegistryObject<SoundEvent> SCP1861_AMBIENCE = sound("scp1861.ambience");
    /** Denizaltının içinden gelen eski gramofon valsi (kullanıcının seçimi). */
    public static final RegistryObject<SoundEvent> SCP1861_MUSIC = sound("scp1861.music");

    /** /gamerule scp1861Rain false  ->  kanlı yağmur kendiliğinden başlamaz. */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_SCP1861_RAIN =
            GameRules.register("scp1861Rain", GameRules.Category.SPAWNING, GameRules.BooleanValue.create(true));

    // ---- SCP-469 ----
    /** Yankısız Panel: sessiz odanın kaplaması. Üstünde adım duyulmaz, sesi yutar (scpkorku:anechoic etiketi). */
    public static final RegistryObject<Block> ANECHOIC_PANEL = BLOCKS.register("anechoic_panel",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.9F, 3.0F).sound(com.scpkorku.scp469.Hush.PANEL)));
    public static final RegistryObject<Item> ANECHOIC_PANEL_ITEM = ITEMS.register("anechoic_panel",
            () -> tooltipBlockItem(ANECHOIC_PANEL.get(), Rarity.COMMON, "tooltip.scpkorku.anechoic_panel", ChatFormatting.GRAY));
    /** Yere dökülmüş beyaz tüyler; eğilmeden geçen hışırdatır. */
    public static final RegistryObject<Block> ANGEL_FEATHER = BLOCKS.register("angel_feather", com.scpkorku.scp469.AngelFeatherBlock::new);
    public static final RegistryObject<Item> ANGEL_FEATHER_ITEM = ITEMS.register("angel_feather",
            () -> tooltipBlockItem(ANGEL_FEATHER.get(), Rarity.UNCOMMON, "tooltip.scpkorku.angel_feather", ChatFormatting.GRAY));
    /** Sessiz köyün bezlere sarılı çanı. Eşyası yok: kırınca gerçek çan düşer. */
    public static final RegistryObject<Block> MUFFLED_BELL = BLOCKS.register("muffled_bell", com.scpkorku.scp469.MuffledBellBlock::new);

    public static final RegistryObject<EntityType<com.scpkorku.scp469.AngelEntity>> ANGEL = ENTITIES.register("many_winged_angel",
            () -> EntityType.Builder.<com.scpkorku.scp469.AngelEntity>of(com.scpkorku.scp469.AngelEntity::new, MobCategory.MISC)
                    .sized(3.0F, 3.0F).clientTrackingRange(14).updateInterval(2).fireImmune().build(ID + ":many_winged_angel"));
    /** Sesin sahibine uçan tüy. */
    public static final RegistryObject<EntityType<com.scpkorku.scp469.FeatherEntity>> WHITE_FEATHER_ENTITY = ENTITIES.register("angel_feather",
            () -> EntityType.Builder.<com.scpkorku.scp469.FeatherEntity>of(com.scpkorku.scp469.FeatherEntity::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F).clientTrackingRange(6).updateInterval(1).fireImmune().noSave().noSummon().build(ID + ":angel_feather"));
    public static final RegistryObject<SimpleParticleType> WHITE_FEATHER = PARTICLES.register("white_feather", () -> new SimpleParticleType(true));

    /** Gökten düştüğü yer ve yanındaki sessiz köy. */
    public static final RegistryObject<StructureType<com.scpkorku.scp469.AngelHutStructure>> FALLEN_ANGEL =
            STRUCTURES.register("fallen_angel", () -> () -> com.scpkorku.scp469.AngelHutStructure.CODEC);
    public static final RegistryObject<StructurePieceType> FALLEN_ANGEL_HUT = STRUCTURE_PIECES.register("fallen_angel_hut",
            () -> (StructurePieceType.ContextlessType) com.scpkorku.scp469.AngelHutPiece::new);

    public static final ResourceKey<DamageType> SCP469_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "scp469"));

    /** Koronun katmanları burada yok: istemci onları kendisi, birbirine kilitli çalar (client.AngelChoir). */
    public static final RegistryObject<SoundEvent> SCP469_WEEP = sound("scp469.weep");
    public static final RegistryObject<SoundEvent> SCP469_RUSTLE = sound("scp469.rustle");
    public static final RegistryObject<SoundEvent> SCP469_QUILL = sound("scp469.quill");
    public static final RegistryObject<SoundEvent> SCP469_UNFOLD = sound("scp469.unfold");
    public static final RegistryObject<SoundEvent> SCP469_STRIKE = sound("scp469.strike");
    public static final RegistryObject<SoundEvent> SCP469_THUD = sound("scp469.thud");
    public static final RegistryObject<SoundEvent> SCP469_PIERCE = sound("scp469.pierce");
    public static final RegistryObject<SoundEvent> SCP469_SCREAM = sound("scp469.scream");
    public static final RegistryObject<SoundEvent> SCP469_WRAP = sound("scp469.wrap");
    public static final RegistryObject<SoundEvent> SCP469_JOINED = sound("scp469.joined");
    public static final RegistryObject<SoundEvent> SCP469_SURGE = sound("scp469.surge");
    public static final RegistryObject<SoundEvent> SCP469_FLAP = sound("scp469.flap");
    public static final RegistryObject<SoundEvent> SCP469_CRASH = sound("scp469.crash");
    public static final RegistryObject<SoundEvent> SCP469_TEAR = sound("scp469.tear");
    public static final RegistryObject<SoundEvent> SCP469_MUFFLED_BELL = sound("scp469.muffled_bell");

    /** /gamerule scp469Wake false  ->  SCP-469 hiçbir şey duymaz, koro çalmaz. */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_SCP469_WAKE =
            GameRules.register("scp469Wake", GameRules.Category.MOBS, GameRules.BooleanValue.create(true));

    // ---- SCP-3000 ----
    /** Dünyadaki tek hendeği oyar (bütün üst dünya biyomlarına eklenir, bkz. forge/biome_modifier/scp3000_trench.json). */
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> SCP3000_TRENCH = FEATURES.register("scp3000_trench", TrenchFeature::new);
    /** Gövdenin görünmez çarpışması. Eşyası yok. */
    public static final RegistryObject<Block> SCP3000_FLESH = BLOCKS.register("scp3000_flesh", FleshBlock::new);
    /** Kaydedilmez: yuvasına Scp3000Events yeniden koyar. */
    public static final RegistryObject<EntityType<HeadEntity>> SCP3000_HEAD = ENTITIES.register("scp3000_head",
            () -> EntityType.Builder.<HeadEntity>of(HeadEntity::new, MobCategory.MISC)
                    .sized(4.5F, 3.2F).clientTrackingRange(8).updateInterval(1).fireImmune().noSave().noSummon().build(ID + ":scp3000_head"));

    public static final ResourceKey<DamageType> SCP3000_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "scp3000"));

    public static final RegistryObject<SoundEvent> SCP3000_HUM = sound("scp3000.hum");
    public static final RegistryObject<SoundEvent> SCP3000_GILLS = sound("scp3000.gills");
    public static final RegistryObject<SoundEvent> SCP3000_STRIKE = sound("scp3000.strike");
    public static final RegistryObject<SoundEvent> SCP3000_BITE = sound("scp3000.bite");
    public static final RegistryObject<SoundEvent> SCP3000_SWALLOW = sound("scp3000.swallow");
    public static final RegistryObject<SoundEvent> SCP3000_RETREAT = sound("scp3000.retreat");
    public static final RegistryObject<SoundEvent> SCP3000_HEARTBEAT = sound("scp3000.heartbeat");
    public static final RegistryObject<SoundEvent> SCP3000_WHISPER = sound("scp3000.whisper");
    public static final RegistryObject<SoundEvent> SCP3000_SEEP = sound("scp3000.seep");
    public static final RegistryObject<SoundEvent> SCP3000_PLEA = sound("scp3000.plea");
    public static final RegistryObject<SoundEvent> SCP3000_SCREAM = sound("scp3000.scream");
    /** Hiç yaşamadığın anılardaki tanımadığın insanlar (bkz. scp3000.MemoryScenes). Kaydedilmez. */
    /** Anıların eşyaları ve duvar kaplamaları; eşya olarak yoktur. */
    public static final RegistryObject<Block> MEMORY_PROP = BLOCKS.register("memory_prop", MemoryPropBlock::new);
    public static final RegistryObject<Block> MEMORY_WALL = BLOCKS.register("memory_wall", MemoryWallBlock::new);
    public static final RegistryObject<EntityType<MemoryPersonEntity>> MEMORY_PERSON = ENTITIES.register("memory_person",
            () -> EntityType.Builder.<MemoryPersonEntity>of(MemoryPersonEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).clientTrackingRange(6).updateInterval(2).noSave().noSummon().build(ID + ":memory_person"));
    /** Anıların sesleri: okulda çocuklar, beşikte müzik kutusu, cenazede çan... (vanilla seslerden, sounds.json). */
    public static final RegistryObject<SoundEvent> MEM_MONITOR = sound("scp3000.mem.monitor");
    public static final RegistryObject<SoundEvent> MEM_FLATLINE = sound("scp3000.mem.flatline");
    public static final RegistryObject<SoundEvent> MEM_BREATH = sound("scp3000.mem.breath");
    public static final RegistryObject<SoundEvent> MEM_DOCTORS = sound("scp3000.mem.doctors");
    public static final RegistryObject<SoundEvent> MEM_RAILS = sound("scp3000.mem.rails");
    public static final RegistryObject<SoundEvent> MEM_WHISTLE = sound("scp3000.mem.whistle");
    public static final RegistryObject<SoundEvent> MEM_APPLAUSE = sound("scp3000.mem.applause");
    public static final RegistryObject<SoundEvent> MEM_KNOCKS = sound("scp3000.mem.knocks");
    public static final RegistryObject<SoundEvent> MEM_COUGH = sound("scp3000.mem.cough");
    public static final RegistryObject<SoundEvent> MEM_FIRE = sound("scp3000.mem.fire");
    public static final RegistryObject<SoundEvent> MEM_WIND = sound("scp3000.mem.wind");
    public static final RegistryObject<SoundEvent> MEM_RADIO = sound("scp3000.mem.radio");
    public static final RegistryObject<SoundEvent> MEM_WALTZ = sound("scp3000.mem.waltz");
    public static final RegistryObject<SoundEvent> MEM_GUESTS = sound("scp3000.mem.guests");
    public static final RegistryObject<SoundEvent> MEM_TOAST = sound("scp3000.mem.toast");
    public static final RegistryObject<SoundEvent> MEM_KIDS = sound("scp3000.mem.kids");
    public static final RegistryObject<SoundEvent> MEM_GIGGLE = sound("scp3000.mem.giggle");
    public static final RegistryObject<SoundEvent> MEM_BELL = sound("scp3000.mem.bell");
    public static final RegistryObject<SoundEvent> MEM_TOLL = sound("scp3000.mem.toll");
    public static final RegistryObject<SoundEvent> MEM_SOB = sound("scp3000.mem.sob");
    public static final RegistryObject<SoundEvent> MEM_ORGAN = sound("scp3000.mem.organ");
    public static final RegistryObject<SoundEvent> MEM_CHIME = sound("scp3000.mem.chime");
    public static final RegistryObject<SoundEvent> MEM_GIANT = sound("scp3000.mem.giant");
    public static final RegistryObject<SoundEvent> MEM_MURMUR = sound("scp3000.mem.murmur");
    public static final RegistryObject<SoundEvent> MEM_CLINK = sound("scp3000.mem.clink");
    public static final RegistryObject<SoundEvent> MEM_CLOCK = sound("scp3000.mem.clock");
    public static final RegistryObject<SoundEvent> MEM_LAUGH = sound("scp3000.mem.laugh");
    public static final RegistryObject<SoundEvent> MEM_WAVE = sound("scp3000.mem.wave");
    public static final RegistryObject<SoundEvent> MEM_CHALK = sound("scp3000.mem.chalk");
    public static final RegistryObject<SoundEvent> MEM_BIRD = sound("scp3000.mem.bird");
    public static final RegistryObject<SoundEvent> MEM_RAIN = sound("scp3000.mem.rain");
    /** Y-909: tok başın sızdırdığı sıvının birikintisi; boş şişeyle toplanır. */
    public static final RegistryObject<Block> Y909_BLOB = BLOCKS.register("y909_blob", JellyBlock::new);
    /** Şişedeki Y-909: simya standında hafıza silici iksire dönüşür; çiğ içen kendini unutup ölür. */
    public static final RegistryObject<Item> Y909_BOTTLE = ITEMS.register("y909_bottle", () -> new AmnesticItem(AmnesticItem.Kind.RAW,
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON).craftRemainder(Items.GLASS_BOTTLE)));
    public static final RegistryObject<Item> AMNESTIC = ITEMS.register("amnestic", () -> new AmnesticItem(AmnesticItem.Kind.POTION,
            new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON).craftRemainder(Items.GLASS_BOTTLE)));
    public static final RegistryObject<Item> SPLASH_AMNESTIC = ITEMS.register("splash_amnestic", () -> new AmnesticItem(AmnesticItem.Kind.SPLASH,
            new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<EntityType<ThrownAmnestic>> THROWN_AMNESTIC = ENTITIES.register("thrown_amnestic",
            () -> EntityType.Builder.<ThrownAmnestic>of(ThrownAmnestic::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10).build(ID + ":thrown_amnestic"));
    public static final RegistryObject<EntityType<AmnesticCloud>> AMNESTIC_CLOUD = ENTITIES.register("amnestic_cloud",
            () -> EntityType.Builder.<AmnesticCloud>of(AmnesticCloud::new, MobCategory.MISC)
                    .sized(6.0F, 0.5F).clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).fireImmune().build(ID + ":amnestic_cloud"));
    public static final ResourceKey<DamageType> SCP3000_RAW_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(ID, "scp3000_raw"));

    // ---- SCP-990 ----
    /** Rüyadaki tepe ve şehir (bkz. scp990.Overlook). Blokların eşyası yok. */
    public static final RegistryObject<Codec<DreamGenerator>> SCP990_GENERATOR = GENERATORS.register("scp990_dream", () -> DreamGenerator.CODEC);
    public static final RegistryObject<Block> DREAM_BENCH = BLOCKS.register("dream_bench", () -> new DreamBlock.Part(DreamBlock.prop()));
    public static final RegistryObject<Block> DREAM_LAMP = BLOCKS.register("dream_lamp",
            () -> new DreamBlock.Part(DreamBlock.prop().lightLevel(s -> s.getValue(DreamBlock.Part.PART) == 2 ? 13 : 0)));
    public static final RegistryObject<Block> DREAM_RAIL = BLOCKS.register("dream_rail", () -> new DreamBlock(DreamBlock.prop()));
    public static final RegistryObject<Block> DREAM_BIN = BLOCKS.register("dream_bin", () -> new DreamBlock(DreamBlock.prop()));
    public static final RegistryObject<Block> DREAM_LITTER = BLOCKS.register("dream_litter", () -> new DreamBlock(DreamBlock.prop()));
    public static final RegistryObject<Block> DREAM_PATH = BLOCKS.register("dream_path", () -> new DreamBlock(DreamBlock.solid()));
    public static final RegistryObject<Block> DREAM_BEACON = BLOCKS.register("dream_beacon", () -> new DreamBlock(DreamBlock.prop().lightLevel(s -> 5)));
    public static final RegistryObject<Block> DREAM_ROOF = BLOCKS.register("dream_roof", DreamBlock.Roof::new);
    public static final RegistryObject<Block> DREAM_PANEL = BLOCKS.register("dream_panel", DreamBlock.Facade::new);
    public static final RegistryObject<Block> DREAM_PLASTER = BLOCKS.register("dream_plaster", DreamBlock.Facade::new);
    public static final RegistryObject<Block> DREAM_BRICK = BLOCKS.register("dream_brick", DreamBlock.Facade::new);
    public static final RegistryObject<Block> DREAM_TOWER = BLOCKS.register("dream_tower", DreamBlock.Facade::new);
    /** Rüya Adam ve arkadaki karaltısı. Kaydedilmez. */
    public static final RegistryObject<EntityType<DreamManEntity>> SCP990 = ENTITIES.register("scp990",
            () -> EntityType.Builder.<DreamManEntity>of(DreamManEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.9F).clientTrackingRange(6).updateInterval(1).fireImmune().noSave().noSummon().build(ID + ":scp990"));
    /** /gamerule scp990Dreams false  ->  SCP-990 kimsenin rüyasına girmez. */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_SCP990_DREAMS =
            GameRules.register("scp990Dreams", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.scpkorku"))
            .icon(() -> new ItemStack(FILLED_SAMPLE_CONTAINER.get()))
            .displayItems((params, out) -> {
                out.accept(CASE_BOARD_ITEM.get());
                out.accept(RED_ICE_ITEM.get());
                out.accept(RED_ICE_ICICLE_ITEM.get());
                out.accept(FILLED_SAMPLE_CONTAINER.get());
                out.accept(SAMPLE_CONTAINER.get());
                out.accept(COOLER_ITEM.get());
                out.accept(GAS_MASK.get());
                out.accept(HAZMAT_BOOTS.get());
                out.accept(BONE_REMAINS_ITEM.get());
                out.accept(BONE_PILE_ITEM.get());
                out.accept(CALCIUM_PLASTER_ITEM.get());
                out.accept(DIVING_SUIT.get());
                out.accept(ANECHOIC_PANEL_ITEM.get());
                out.accept(ANGEL_FEATHER_ITEM.get());
                out.accept(Y909_BOTTLE.get());
                out.accept(AMNESTIC.get());
                out.accept(SPLASH_AMNESTIC.get());
            })
            .build());

    private ModRegistry() {}

    /** Denizaltının sac duvarı: kırılmaz, düşürmez. */
    private static Block submarinePlate() {
        return new Block(BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable().sound(SoundType.NETHERITE_BLOCK));
    }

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
        BLOCK_ENTITIES.register(modBus);
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        STRUCTURES.register(modBus);
        STRUCTURE_PIECES.register(modBus);
        LOOT_MODIFIERS.register(modBus);
        TABS.register(modBus);
        SOUNDS.register(modBus);
        PARTICLES.register(modBus);
        PLACEMENTS.register(modBus);
        FEATURES.register(modBus);
        GENERATORS.register(modBus);
    }
}
