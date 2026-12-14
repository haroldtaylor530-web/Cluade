package com.harold.corpsedecay.corpse;

import java.util.Set;

import com.harold.corpsedecay.CorpseKind;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.BuiltInRegistries;

/** Everything a corpse needs to know about the mob, captured the moment it dies. */
public final class DeathSnapshot {
    /** Save-data keys that don't affect how the mob looks (or would make the body act alive). */
    private static final Set<String> STRIP = Set.of(
            "Pos", "Motion", "Rotation", "UUID", "Passengers", "Leash", "Brain", "Attributes", "ActiveEffects",
            "Fire", "Air", "HurtTime", "HurtByTimestamp", "DeathTime", "FallDistance", "FallFlying", "OnGround",
            "PortalCooldown", "Invulnerable", "Offers", "Gossips", "Inventory", "ArmorItems", "HandItems",
            "ArmorDropChances", "HandDropChances", "CustomName", "CustomNameVisible", "ForgeData", "ForgeCaps",
            "TicksFrozen", "Health", "AbsorptionAmount", "CanPickUpLoot", "PersistenceRequired", "Xp",
            // 26.x names
            "fall_distance", "invulnerable_time", "NeoForgeData", "attributes", "active_effects", "equipment", "drop_chances",
            "sleeping_pos", "home_pos", "home_radius", "last_hurt_by_player_memory_time", "ticks_since_last_hurt_by_mob",
            "current_impulse_context_reset_grace_time", "current_explosion_impact_pos", "locator_bar_icon", "data",
            "DeathLootTable", "DeathLootTableSeed", "NoGravity", "FoodLevel",
            "LastRestock", "RestocksToday", "LastGossipDecay", "AngerTime", "AngryAt", "Items", "Tags",
            "SleepingX", "SleepingY", "SleepingZ", "NoAI", "Silent", "Glowing", "HasVisualFire", "Owner",
            "DrownedConversionTime", "InWaterTime", "ConversionTime", "Bred", "InLove", "LoveCause");

    public String type;
    public CompoundTag renderTag;
    public float width, height, bodyYaw;
    public Vec3 feet, velocity, push;
    /** every equipment slot, by ordinal (8 since 1.21.5: saddle and body armour are slots now) */
    public static final int SLOTS = EquipmentSlot.values().length;
    public final ItemStack[] equipment = new ItemStack[SLOTS];
    public final boolean[] lootable = new boolean[SLOTS];
    public ListTag arrows;
    public CompoundTag extraLoot = new CompoundTag();
    public Component name;
    public CorpseKind kind;
    /** died on fire (or from fire): leaves a charred body */
    public boolean burning;
    public com.harold.corpsedecay.DeathCause cause = com.harold.corpsedecay.DeathCause.NORMAL;
    /** whether the body will mummify where it lies: {@link CorpseEntity#BOG}, {@link CorpseEntity#ICE} or 0 */
    public int mummy;
    /** what the mob dropped, kept inside the body */
    public final java.util.List<ItemStack> stored = new java.util.ArrayList<>();
    /** the way the killing arrow was flying, or null if it wasn't an arrow */
    public Vec3 pinDir;

    public static DeathSnapshot of(LivingEntity mob, DamageSource source) {
        DeathSnapshot s = new DeathSnapshot();
        s.type = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()));
        CompoundTag full = new CompoundTag();
        try {
            full = com.harold.corpsedecay.Nbt.saveEntity(mob);
        } catch (Throwable ignored) {
            // a mob that can't be saved still gets a (default-looking) body
        }
        CompoundTag render = new CompoundTag();
        for (String key : full.keySet()) {
            if (!STRIP.contains(key)) render.put(key, full.get(key));
        }
        s.renderTag = render;
        s.width = mob.getBbWidth();
        s.height = mob.getBbHeight();
        s.bodyYaw = mob.yBodyRot;
        s.feet = mob.position();
        Vec3 v = mob.getDeltaMovement();
        s.velocity = new Vec3(v.x, Math.max(-0.5, Math.min(0.4, v.y)), v.z);
        s.push = pushFrom(mob, source);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            s.equipment[slot.ordinal()] = mob.getItemBySlot(slot).copy();
        }
        s.arrows = StuckArrows.of(mob);
        s.name = mob.getCustomName();
        s.kind = CorpseKind.of(mob.getType());
        s.cause = com.harold.corpsedecay.DeathCause.of(mob, source);
        s.burning = s.cause == com.harold.corpsedecay.DeathCause.BURNT;
        s.mummy = CorpseEntity.mummyFor(mob.level(), mob.blockPosition(), s.kind, s.cause);
        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow
                && arrow.getDeltaMovement().lengthSqr() > 0.04) {
            s.pinDir = arrow.getDeltaMovement().normalize();
        }
        return s;
    }

    /** Direction and strength the killing blow throws the body. */
    private static Vec3 pushFrom(LivingEntity mob, DamageSource source) {
        Entity direct = source.getDirectEntity();
        Vec3 from = source.getSourcePosition();
        double strength = 0.18;
        Vec3 dir = null;
        if (direct != null && direct != mob && direct.getDeltaMovement().lengthSqr() > 0.01 && source.getEntity() != direct) {
            dir = direct.getDeltaMovement().normalize(); // projectile: the way it was flying
            strength = 0.22;
        } else if (from != null) {
            dir = mob.position().subtract(from);
            if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) strength = 0.55;
        }
        if (dir == null) return Vec3.ZERO;
        Vec3 flat = new Vec3(dir.x, 0, dir.z);
        if (flat.lengthSqr() < 1e-6) return Vec3.ZERO;
        return flat.normalize().scale(strength).add(0, strength * 0.4, 0);
    }

    /** Keys in the mob's own data that hold gear drawn on it (saddles, horse armour, carpets). */
    public static final String[] EXTRA_GEAR_KEYS = {"SaddleItem", "ArmorItem", "DecorItem"};

    /** Moves gear the mob would have dropped onto the body instead (it can be taken off it later). */
    public boolean claimDrop(ItemStack dropped, boolean lootAll) {
        for (int i = 0; i < SLOTS; i++) {
            if (lootable[i] || equipment[i].isEmpty()) continue;
            if (ItemStack.isSameItem(dropped, equipment[i])) {
                equipment[i] = dropped.copy();
                lootable[i] = true;
                return true;
            }
        }
        for (String key : EXTRA_GEAR_KEYS) {
            if (!renderTag.getCompound(key).isPresent() || extraLoot.contains(key)) continue;
            ItemStack worn = com.harold.corpsedecay.Nbt.stack(renderTag.getCompoundOrEmpty(key));
            if (!worn.isEmpty() && ItemStack.isSameItem(dropped, worn)) {
                extraLoot.put(key, com.harold.corpsedecay.Nbt.save(dropped));
                return true;
            }
        }
        return false;
    }

    /** Keeps a dropped stack inside the body; false if the body is full (it drops as normal). */
    public boolean store(ItemStack stack) {
        ItemStack left = stack.copy();
        for (ItemStack s : stored) {
            if (left.isEmpty()) break;
            if (ItemStack.isSameItemSameComponents(s, left) && s.getCount() < s.getMaxStackSize()) {
                int move = Math.min(left.getCount(), s.getMaxStackSize() - s.getCount());
                s.grow(move);
                left.shrink(move);
            }
        }
        if (left.isEmpty()) return true;
        if (stored.size() >= CorpseEntity.STORE) return false;
        stored.add(left);
        return true;
    }

    /** With lootAllEquipment on, anything still worn becomes lootable too. */
    public void lootEverything() {
        for (int i = 0; i < SLOTS; i++) {
            if (!equipment[i].isEmpty()) lootable[i] = true;
        }
    }
}
