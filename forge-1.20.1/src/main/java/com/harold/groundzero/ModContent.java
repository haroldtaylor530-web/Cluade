package com.harold.groundzero;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.harold.groundzero.block.LayerBlock;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.entity.FlashShadowEntity;
import com.harold.groundzero.item.BombItem;
import com.harold.groundzero.item.LauncherItem;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Everything the mod registers. */
public final class ModContent {
    private ModContent() {
    }

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, GroundZero.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, GroundZero.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, GroundZero.MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, GroundZero.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GroundZero.MODID);

    private static final List<RegistryObject<? extends Block>> TAB_BLOCKS = new ArrayList<>();

    private static <B extends Block> RegistryObject<B> block(String name, Supplier<B> make) {
        RegistryObject<B> b = BLOCKS.register(name, make);
        ITEMS.register(name, () -> new BlockItem(b.get(), new Item.Properties()));
        TAB_BLOCKS.add(b);
        return b;
    }

    private static BlockBehaviour.Properties props(MapColor color, float strength, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(strength).sound(sound);
    }

    // ---- what a burst leaves behind ---------------------------------------------------------
    public static final RegistryObject<Block> SCORCHED_EARTH = block("scorched_earth", () -> new Block(props(MapColor.COLOR_BROWN, 0.5F, SoundType.ROOTED_DIRT)));
    public static final RegistryObject<RotatedPillarBlock> CHARRED_LOG = block("charred_log",
            () -> new RotatedPillarBlock(props(MapColor.COLOR_BLACK, 1.6F, SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> CHARRED_PLANKS = block("charred_planks", () -> new Block(props(MapColor.COLOR_BLACK, 1.6F, SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> SCORCHED_STONE = block("scorched_stone", () -> new Block(props(MapColor.COLOR_GRAY, 1.5F, SoundType.STONE).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> SCORCHED_COBBLESTONE = block("scorched_cobblestone", () -> new Block(props(MapColor.COLOR_GRAY, 2F, SoundType.STONE).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> SCORCHED_STONE_BRICKS = block("scorched_stone_bricks", () -> new Block(props(MapColor.COLOR_GRAY, 1.5F, SoundType.STONE).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> SCORCHED_BRICKS = block("scorched_bricks", () -> new Block(props(MapColor.COLOR_BROWN, 2F, SoundType.STONE).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> SCORCHED_CONCRETE = block("scorched_concrete", () -> new Block(props(MapColor.COLOR_GRAY, 1.8F, SoundType.STONE).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> TRINITITE = block("trinitite", () -> new Block(props(MapColor.COLOR_GREEN, 1.2F, SoundType.GLASS).requiresCorrectToolForDrops()));
    /** the thin glassy crust left on sand where the fireball touched it, as at Trinity */
    public static final RegistryObject<LayerBlock> TRINITITE_LAYER = block("trinitite_layer",
            () -> new LayerBlock(props(MapColor.SAND, 0.4F, SoundType.GLASS).replaceable().forceSolidOff(), false));
    public static final RegistryObject<LayerBlock> ASH = block("ash", () -> new LayerBlock(props(MapColor.COLOR_GRAY, 0.1F, SoundType.SAND).replaceable().forceSolidOff().randomTicks(), true));
    public static final RegistryObject<LayerBlock> RUBBLE = block("rubble", () -> new LayerBlock(props(MapColor.STONE, 0.6F, SoundType.GRAVEL).replaceable().forceSolidOff(), false));

    /** Slotin's assembly, and what it becomes when the screwdriver slips (not in the creative tab) */
    public static final RegistryObject<com.harold.groundzero.block.DemonCoreBlock> DEMON_CORE = block("demon_core",
            () -> new com.harold.groundzero.block.DemonCoreBlock(props(MapColor.METAL, 1F, SoundType.METAL).noOcclusion(), false));
    public static final RegistryObject<com.harold.groundzero.block.DemonCoreBlock> ACTIVE_DEMON_CORE = BLOCKS.register("active_demon_core",
            () -> new com.harold.groundzero.block.DemonCoreBlock(props(MapColor.METAL, 1F, SoundType.METAL).noOcclusion(), true));
    public static final RegistryObject<Item> ACTIVE_DEMON_CORE_ITEM = ITEMS.register("active_demon_core", () -> new BlockItem(ACTIVE_DEMON_CORE.get(), new Item.Properties()));

    // ---- weapons ----------------------------------------------------------------------------
    public static final Map<String, RegistryObject<BombItem>> WEAPONS = new LinkedHashMap<>();

    static {
        for (Weapon w : Weapon.LIST) {
            WEAPONS.put(w.id(), ITEMS.register(w.id(), () -> new BombItem(new Item.Properties().stacksTo(1), w)));
        }
    }

    /** the Davy Crockett M28: about 150 m/s, 2 km range */
    public static final RegistryObject<LauncherItem> DAVY_CROCKETT = ITEMS.register("davy_crockett",
            () -> new LauncherItem(new Item.Properties().stacksTo(1), 150, Weapon.M388));
    /** the M65 Atomic Cannon (here as a hand-aimed piece): 625 m/s, 30 km range */
    public static final RegistryObject<LauncherItem> ATOMIC_CANNON = ITEMS.register("atomic_cannon",
            () -> new LauncherItem(new Item.Properties().stacksTo(1), 625, Weapon.W9, Weapon.W48));

    public static final RegistryObject<Item> SCREWDRIVER = ITEMS.register("screwdriver", () -> new Item(new Item.Properties().stacksTo(1)) {
        @Override
        public void appendHoverText(ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level, List<Component> tip, net.minecraft.world.item.TooltipFlag flag) {
            tip.add(Component.translatable("item.groundzero.screwdriver.desc").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    public static final RegistryObject<com.harold.groundzero.item.MeterItem> GEIGER_COUNTER = ITEMS.register("geiger_counter",
            () -> new com.harold.groundzero.item.MeterItem(new Item.Properties().stacksTo(1), com.harold.groundzero.item.MeterItem.Kind.GEIGER));
    public static final RegistryObject<com.harold.groundzero.item.MeterItem> SURVEY_METER = ITEMS.register("survey_meter",
            () -> new com.harold.groundzero.item.MeterItem(new Item.Properties().stacksTo(1), com.harold.groundzero.item.MeterItem.Kind.SURVEY));
    public static final RegistryObject<com.harold.groundzero.item.MeterItem> DOSIMETER = ITEMS.register("dosimeter",
            () -> new com.harold.groundzero.item.MeterItem(new Item.Properties().stacksTo(1), com.harold.groundzero.item.MeterItem.Kind.DOSIMETER));
    public static final RegistryObject<Item> PLUTONIUM_CORE = ITEMS.register("plutonium_core", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BERYLLIUM_SHELL = ITEMS.register("beryllium_shell", () -> new Item(new Item.Properties().stacksTo(2)));


    // ---- the nuclear fuel cycle --------------------------------------------------------------------
    public static final RegistryObject<Block> URANIUM_ORE = block("uranium_ore",
            () -> new net.minecraft.world.level.block.DropExperienceBlock(props(MapColor.STONE, 3F, SoundType.STONE).requiresCorrectToolForDrops(), net.minecraft.util.valueproviders.UniformInt.of(1, 3)));
    public static final RegistryObject<Block> DEEPSLATE_URANIUM_ORE = block("deepslate_uranium_ore",
            () -> new net.minecraft.world.level.block.DropExperienceBlock(props(MapColor.DEEPSLATE, 4.5F, SoundType.DEEPSLATE).requiresCorrectToolForDrops(), net.minecraft.util.valueproviders.UniformInt.of(1, 3)));
    public static final RegistryObject<Block> SPODUMENE_ORE = block("spodumene_ore",
            () -> new net.minecraft.world.level.block.DropExperienceBlock(props(MapColor.STONE, 3F, SoundType.STONE).requiresCorrectToolForDrops(), net.minecraft.util.valueproviders.UniformInt.of(0, 2)));
    public static final RegistryObject<Block> GRAPHITE_BLOCK = block("graphite_block", () -> new Block(props(MapColor.COLOR_BLACK, 2F, SoundType.STONE).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> REACTOR_CASING = block("reactor_casing",
            () -> new Block(props(MapColor.COLOR_GRAY, 25F, SoundType.STONE).explosionResistance(1200F).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> CORIUM = block("corium",
            () -> new Block(props(MapColor.COLOR_BLACK, 50F, SoundType.BASALT).explosionResistance(1200F).requiresCorrectToolForDrops().lightLevel(s -> 6)));
    public static final Map<com.harold.groundzero.power.Role, RegistryObject<com.harold.groundzero.power.PlantBlock>> PLANT = new LinkedHashMap<>();

    static {
        for (com.harold.groundzero.power.Role r : com.harold.groundzero.power.Role.values()) {
            PLANT.put(r, block(plantName(r), () -> new com.harold.groundzero.power.PlantBlock(props(MapColor.METAL, 4F, SoundType.METAL).requiresCorrectToolForDrops(), r)));
        }
    }

    public static String plantName(com.harold.groundzero.power.Role r) {
        return switch (r) {
            case MILL -> "ore_mill";
            case CONVERSION -> "conversion_plant";
            case CENTRIFUGE -> "gas_centrifuge";
            case FABRICATOR -> "fuel_fabricator";
            case REPROCESSING -> "reprocessing_plant";
            case FUEL_CHANNEL -> "fuel_channel";
            case CONTROL_ROD -> "control_rod";
            case CONTROLLER -> "reactor_controller";
            case TURBINE -> "turbine";
        };
    }

    /** name, how many stack */
    public static final String[][] MATERIAL_LIST = {
            {"raw_uranium", "64"}, {"yellowcake", "64"}, {"empty_cylinder", "16"}, {"uf6_natural", "16"}, {"uf6_leu", "16"}, {"uf6_haleu", "16"},
            {"uf6_heu", "16"}, {"depleted_uranium", "64"}, {"natural_fuel", "16"}, {"leu_fuel", "16"}, {"mox_fuel", "16"}, {"irradiated_fuel", "16"},
            {"spent_fuel", "16"}, {"plutonium", "64"}, {"reactor_plutonium", "64"}, {"heu_ingot", "64"}, {"uranium_core", "1"}, {"nuclear_waste", "64"},
            {"raw_lithium", "64"}, {"lithium", "64"}, {"heavy_water", "16"}, {"lithium_deuteride", "64"}, {"explosive_lens", "16"},
            {"fission_primary", "1"}, {"fusion_secondary", "1"}};
    public static final Map<String, RegistryObject<Item>> MATERIALS = new LinkedHashMap<>();

    static {
        for (String[] m : MATERIAL_LIST) {
            String key = "item.groundzero." + m[0] + ".desc";
            MATERIALS.put(m[0], ITEMS.register(m[0], () -> new Item(new Item.Properties().stacksTo(Integer.parseInt(m[1]))) {
                @Override
                public void appendHoverText(ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level, List<Component> tip, net.minecraft.world.item.TooltipFlag flag) {
                    tip.add(Component.translatable(key).withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            }));
        }
    }

    public static final RegistryObject<EntityType<BombEntity>> BOMB = ENTITIES.register("bomb",
            () -> EntityType.Builder.<BombEntity>of(BombEntity::new, MobCategory.MISC).sized(0.8F, 0.8F).clientTrackingRange(16).updateInterval(1)
                    .build(GroundZero.MODID + ":bomb"));
    public static final RegistryObject<EntityType<FlashShadowEntity>> FLASH_SHADOW = ENTITIES.register("flash_shadow",
            () -> EntityType.Builder.<FlashShadowEntity>of(FlashShadowEntity::new, MobCategory.MISC).sized(0.5F, 0.5F).clientTrackingRange(10)
                    .updateInterval(200).noSummon().build(GroundZero.MODID + ":flash_shadow"));

    // ---- sound: the boom arrives late, at the speed of the shock ---------------------------------
    public static final RegistryObject<SoundEvent> BOOM_NEAR = sound("boom_near");
    public static final RegistryObject<SoundEvent> BOOM_FAR = sound("boom_far");
    public static final RegistryObject<SoundEvent> BLAST_WIND = sound("blast_wind");
    public static final RegistryObject<SoundEvent> RUMBLE = sound("rumble");
    public static final RegistryObject<SoundEvent> SWITCH = sound("switch");
    public static final RegistryObject<SoundEvent> GEIGER_CLICK = sound("geiger_click");

    private static RegistryObject<SoundEvent> sound(String name) {
        ResourceLocation id = GroundZero.id(name);
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    static {
        TABS.register("weapons", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup." + GroundZero.MODID + ".weapons"))
                .icon(() -> new ItemStack(WEAPONS.get("little_boy").get()))
                .displayItems((params, out) -> {
                    for (RegistryObject<BombItem> i : WEAPONS.values()) out.accept(i.get());
                    out.accept(DAVY_CROCKETT.get());
                    out.accept(ATOMIC_CANNON.get());
                    out.accept(GEIGER_COUNTER.get());
                    out.accept(SURVEY_METER.get());
                    out.accept(DOSIMETER.get());
                    out.accept(SCREWDRIVER.get());
                    out.accept(PLUTONIUM_CORE.get());
                    out.accept(BERYLLIUM_SHELL.get());
                    for (RegistryObject<? extends Block> b : TAB_BLOCKS) out.accept(b.get());
                    for (RegistryObject<Item> i : MATERIALS.values()) out.accept(i.get());
                })
                .build());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
    }

    public static Item weaponItem(Weapon w) {
        return WEAPONS.get(w.id()).get();
    }
}
