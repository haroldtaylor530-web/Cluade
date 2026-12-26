package com.harold.groundzero;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import com.harold.groundzero.block.LayerBlock;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.entity.FlashShadowEntity;
import com.harold.groundzero.item.BombItem;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything the mod registers. */
public final class ModContent {
    private ModContent() {
    }

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(GroundZero.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GroundZero.MODID);
    private static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(GroundZero.MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, GroundZero.MODID);

    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GroundZero.MODID);

    private static final DeferredRegister<net.minecraft.network.syncher.EntityDataSerializer<?>> SERIALIZERS =
            DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, GroundZero.MODID);
    /** synced NBT (vanilla dropped its own compound-tag serializer) */
    public static final DeferredHolder<net.minecraft.network.syncher.EntityDataSerializer<?>, net.minecraft.network.syncher.EntityDataSerializer<net.minecraft.nbt.CompoundTag>> COMPOUND_TAG =
            SERIALIZERS.register("compound_tag", () -> net.minecraft.network.syncher.EntityDataSerializer.forValueType(net.minecraft.network.codec.ByteBufCodecs.COMPOUND_TAG));

    private static final List<DeferredHolder<Block, ? extends Block>> TAB_BLOCKS = new ArrayList<>();

    @SuppressWarnings("unchecked")
    private static <B extends Block> DeferredHolder<Block, B> block(String name, Function<BlockBehaviour.Properties, B> make,
            Supplier<BlockBehaviour.Properties> props) {
        DeferredHolder<Block, B> b = (DeferredHolder<Block, B>) (DeferredHolder<Block, ?>) BLOCKS.registerBlock(name, make, props);
        ITEMS.registerSimpleBlockItem(b);
        TAB_BLOCKS.add(b);
        return b;
    }

    private static BlockBehaviour.Properties props(MapColor color, float strength, net.minecraft.resources.ResourceKey<net.minecraft.world.level.block.sounds.BlockSoundSet> sound) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(strength).sound(sound);
    }

    // ---- what a burst leaves behind ---------------------------------------------------------
    /** grass, podzol, mycelium and farmland after the flash: baked bare earth */
    public static final DeferredHolder<Block, Block> SCORCHED_EARTH = block("scorched_earth", Block::new,
            () -> props(MapColor.COLOR_BROWN, 0.5F, BlockSoundSets.ROOTED_DIRT));
    public static final DeferredHolder<Block, RotatedPillarBlock> CHARRED_LOG = block("charred_log", RotatedPillarBlock::new,
            () -> props(MapColor.COLOR_BLACK, 1.6F, BlockSoundSets.WOOD).ignitedByLava());
    public static final DeferredHolder<Block, Block> CHARRED_PLANKS = block("charred_planks", Block::new,
            () -> props(MapColor.COLOR_BLACK, 1.6F, BlockSoundSets.WOOD).ignitedByLava());
    /** granite, stone and andesite blistered by the heat, as at Hiroshima */
    public static final DeferredHolder<Block, Block> SCORCHED_STONE = block("scorched_stone", Block::new,
            () -> props(MapColor.COLOR_GRAY, 1.5F, BlockSoundSets.STONE).requiresCorrectToolForDrops());
    public static final DeferredHolder<Block, Block> SCORCHED_COBBLESTONE = block("scorched_cobblestone", Block::new,
            () -> props(MapColor.COLOR_GRAY, 2F, BlockSoundSets.STONE).requiresCorrectToolForDrops());
    public static final DeferredHolder<Block, Block> SCORCHED_STONE_BRICKS = block("scorched_stone_bricks", Block::new,
            () -> props(MapColor.COLOR_GRAY, 1.5F, BlockSoundSets.STONE).requiresCorrectToolForDrops());
    public static final DeferredHolder<Block, Block> SCORCHED_BRICKS = block("scorched_bricks", Block::new,
            () -> props(MapColor.COLOR_BROWN, 2F, BlockSoundSets.STONE).requiresCorrectToolForDrops());
    public static final DeferredHolder<Block, Block> SCORCHED_CONCRETE = block("scorched_concrete", Block::new,
            () -> props(MapColor.COLOR_GRAY, 1.8F, BlockSoundSets.STONE).requiresCorrectToolForDrops());
    /** sand fused to green glass where the fireball touched the ground, as at Trinity */
    public static final DeferredHolder<Block, Block> TRINITITE = block("trinitite", Block::new,
            () -> props(MapColor.COLOR_GREEN, 1.2F, BlockSoundSets.GLASS).requiresCorrectToolForDrops());
    /** the thin glassy crust left on sand where the fireball touched it, as at Trinity */
    public static final DeferredHolder<Block, LayerBlock> TRINITITE_LAYER = block("trinitite_layer", p -> new LayerBlock(p, false),
            () -> props(MapColor.SAND, 0.4F, BlockSoundSets.GLASS).replaceable().forceSolidOff());
    public static final DeferredHolder<Block, LayerBlock> ASH = block("ash", p -> new LayerBlock(p, true),
            () -> props(MapColor.COLOR_GRAY, 0.1F, BlockSoundSets.SAND).replaceable().forceSolidOff().randomTicks());
    public static final DeferredHolder<Block, LayerBlock> RUBBLE = block("rubble", p -> new LayerBlock(p, false),
            () -> props(MapColor.STONE, 0.6F, BlockSoundSets.GRAVEL).replaceable().forceSolidOff());

    /** Slotin's assembly, and what it becomes when the screwdriver slips (not in the creative tab) */
    public static final DeferredHolder<Block, com.harold.groundzero.block.DemonCoreBlock> DEMON_CORE = block("demon_core",
            p -> new com.harold.groundzero.block.DemonCoreBlock(p, false), () -> props(MapColor.METAL, 1F, BlockSoundSets.METAL).noOcclusion());
    public static final DeferredHolder<Block, com.harold.groundzero.block.DemonCoreBlock> ACTIVE_DEMON_CORE = BLOCKS.registerBlock("active_demon_core",
            p -> new com.harold.groundzero.block.DemonCoreBlock(p, true), () -> props(MapColor.METAL, 1F, BlockSoundSets.METAL).noOcclusion());
    static { ITEMS.registerSimpleBlockItem(ACTIVE_DEMON_CORE); }

    // ---- weapons ----------------------------------------------------------------------------
    public static final Map<String, DeferredItem<BombItem>> WEAPONS = new LinkedHashMap<>();

    static {
        for (Weapon w : Weapon.LIST) {
            WEAPONS.put(w.id(), ITEMS.registerItem(w.id(), p -> new BombItem(p, w), p -> p.stacksTo(1)));
        }
    }

    /** the Davy Crockett M28: about 150 m/s, 2 km range */
    public static final DeferredItem<com.harold.groundzero.item.LauncherItem> DAVY_CROCKETT = ITEMS.registerItem("davy_crockett",
            p -> new com.harold.groundzero.item.LauncherItem(p, 150, Weapon.M388), p -> p.stacksTo(1));
    /** the M65 Atomic Cannon (here as a hand-aimed piece): 625 m/s, 30 km range */
    public static final DeferredItem<com.harold.groundzero.item.LauncherItem> ATOMIC_CANNON = ITEMS.registerItem("atomic_cannon",
            p -> new com.harold.groundzero.item.LauncherItem(p, 625, Weapon.W9, Weapon.W48), p -> p.stacksTo(1));

    public static final DeferredItem<Item> SCREWDRIVER = ITEMS.registerItem("screwdriver", Item::new, p -> p.stacksTo(1).component(net.minecraft.core.component.DataComponents.LORE,
            new net.minecraft.world.item.component.ItemLore(List.of(Component.translatable("item.groundzero.screwdriver.desc").withStyle(net.minecraft.ChatFormatting.GRAY)))));
    public static final DeferredItem<com.harold.groundzero.item.MeterItem> GEIGER_COUNTER = ITEMS.registerItem("geiger_counter",
            p -> new com.harold.groundzero.item.MeterItem(p, com.harold.groundzero.item.MeterItem.Kind.GEIGER), p -> p.stacksTo(1).component(net.minecraft.core.component.DataComponents.LORE,
            new net.minecraft.world.item.component.ItemLore(List.of(Component.translatable("item.groundzero.geiger_counter.desc").withStyle(net.minecraft.ChatFormatting.GRAY)))));
    public static final DeferredItem<com.harold.groundzero.item.MeterItem> SURVEY_METER = ITEMS.registerItem("survey_meter",
            p -> new com.harold.groundzero.item.MeterItem(p, com.harold.groundzero.item.MeterItem.Kind.SURVEY), p -> p.stacksTo(1).component(net.minecraft.core.component.DataComponents.LORE,
            new net.minecraft.world.item.component.ItemLore(List.of(Component.translatable("item.groundzero.survey_meter.desc").withStyle(net.minecraft.ChatFormatting.GRAY)))));
    public static final DeferredItem<com.harold.groundzero.item.MeterItem> DOSIMETER = ITEMS.registerItem("dosimeter",
            p -> new com.harold.groundzero.item.MeterItem(p, com.harold.groundzero.item.MeterItem.Kind.DOSIMETER), p -> p.stacksTo(1).component(net.minecraft.core.component.DataComponents.LORE,
            new net.minecraft.world.item.component.ItemLore(List.of(Component.translatable("item.groundzero.dosimeter.desc").withStyle(net.minecraft.ChatFormatting.GRAY)))));
    public static final DeferredItem<Item> PLUTONIUM_CORE = ITEMS.registerItem("plutonium_core", Item::new, p -> p.stacksTo(1));
    public static final DeferredItem<Item> BERYLLIUM_SHELL = ITEMS.registerItem("beryllium_shell", Item::new, p -> p.stacksTo(2));

    public static final DeferredHolder<EntityType<?>, EntityType<BombEntity>> BOMB = ENTITIES.registerEntityType("bomb",
            BombEntity::new, MobCategory.MISC, b -> b.sized(0.8F, 0.8F).clientTrackingRange(16).updateInterval(1));
    public static final DeferredHolder<EntityType<?>, EntityType<FlashShadowEntity>> FLASH_SHADOW = ENTITIES.registerEntityType("flash_shadow",
            FlashShadowEntity::new, MobCategory.MISC, b -> b.sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(200).noSummon());

    // ---- sound: the boom arrives late, at the speed of the shock ---------------------------------
    public static final DeferredHolder<SoundEvent, SoundEvent> BOOM_NEAR = sound("boom_near");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOOM_FAR = sound("boom_far");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLAST_WIND = sound("blast_wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUMBLE = sound("rumble");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWITCH = sound("switch");
    public static final DeferredHolder<SoundEvent, SoundEvent> GEIGER_CLICK = sound("geiger_click");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        Identifier id = GroundZero.id(name);
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    static {
        TABS.register("weapons", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup." + GroundZero.MODID + ".weapons"))
                .icon(() -> new ItemStack(WEAPONS.get("little_boy").get()))
                .displayItems((params, out) -> {
                    for (DeferredItem<BombItem> i : WEAPONS.values()) out.accept(i.get());
                    out.accept(DAVY_CROCKETT.get());
                    out.accept(ATOMIC_CANNON.get());
                    out.accept(GEIGER_COUNTER.get());
                    out.accept(SURVEY_METER.get());
                    out.accept(DOSIMETER.get());
                    out.accept(SCREWDRIVER.get());
                    out.accept(PLUTONIUM_CORE.get());
                    out.accept(BERYLLIUM_SHELL.get());
                    for (DeferredHolder<Block, ? extends Block> b : TAB_BLOCKS) out.accept(b.get());
                })
                .build());
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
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
