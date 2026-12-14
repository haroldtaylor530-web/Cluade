package com.harold.corpsedecay;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Item stacks to and from NBT. Since 1.20.5 a stack's data lives in components that need the game's
 * registries to read and write; this finds them on the server, or on the client when there isn't one.
 */
public final class Nbt {
    /** Set by the client so it can read stacks with no integrated server running. */
    public static java.util.function.Supplier<HolderLookup.Provider> clientRegistries = () -> null;

    private Nbt() {
    }

    public static HolderLookup.Provider registries() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess();
        HolderLookup.Provider p = clientRegistries.get();
        return p != null ? p : RegistryAccess.EMPTY;
    }

    /** An entity's whole save data, as {@code saveWithoutId} used to give it. */
    public static CompoundTag saveEntity(net.minecraft.world.entity.Entity e) {
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                net.minecraft.util.ProblemReporter.DISCARDING, e.registryAccess());
        e.saveWithoutId(out);
        return out.buildResult();
    }

    /** Loads save data into an entity, as {@code load(CompoundTag)} used to. */
    public static void loadEntity(net.minecraft.world.entity.Entity e, CompoundTag tag) {
        e.load(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, e.registryAccess(), tag));
    }

    public static CompoundTag save(ItemStack stack) {
        if (stack.isEmpty()) return new CompoundTag();
        Tag t = ItemStack.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries()), stack).result().orElse(null);
        return t instanceof CompoundTag c ? c : new CompoundTag();
    }

    public static ItemStack stack(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) return ItemStack.EMPTY;
        return ItemStack.OPTIONAL_CODEC.parse(RegistryOps.create(NbtOps.INSTANCE, registries()), tag).result().orElse(ItemStack.EMPTY);
    }
}
