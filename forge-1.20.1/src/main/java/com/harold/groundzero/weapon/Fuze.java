package com.harold.groundzero.weapon;

import com.harold.groundzero.Nbt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * A weapon's fuze and arming state, as set on the arming panel. Kept on the bomb item and on the
 * bomb once it is placed or dropped.
 */
public record Fuze(Mode mode, float yield, float height, int timer, boolean safeties, boolean armed) {

    public enum Mode {
        /** goes off when it hits the ground */
        CONTACT,
        /** radar altimeter: goes off at the set height above the ground (contact fuze as backup) */
        AIRBURST,
        /** goes off when the timer runs out */
        TIMER,
        /** parachute laydown: lands, then goes off after the timer, giving the plane time to get away */
        LAYDOWN,
        /** fired by a redstone signal (the firing circuit) */
        REMOTE;

        public static Mode byId(int i) {
            Mode[] v = values();
            return i >= 0 && i < v.length ? v[i] : CONTACT;
        }
    }

    /** As the weapon comes from the factory: safe, with its usual fuze. */
    public static Fuze factory(Weapon w) {
        Mode m = switch (w.kind()) {
            case DEMOLITION -> Mode.TIMER;
            case DEVICE -> Mode.REMOTE;
            default -> w.burstHeight() > 0 ? Mode.AIRBURST : w.parachute() ? Mode.LAYDOWN : Mode.CONTACT;
        };
        return new Fuze(m, (float) w.defaultYield(), (float) Math.max(w.burstHeight(), 100), w.kind() == Weapon.Kind.DEMOLITION ? 600 : 600,
                false, false);
    }

    /** Ready to go off: the safeties are out and the arming switch is on. */
    public boolean live() {
        return safeties && armed;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("Mode", mode.ordinal());
        t.putFloat("Yield", yield);
        t.putFloat("Height", height);
        t.putInt("Timer", timer);
        t.putBoolean("Safeties", safeties);
        t.putBoolean("Armed", armed);
        return t;
    }

    public static Fuze load(CompoundTag t, Weapon w) {
        if (!t.contains("Mode")) return factory(w);
        return new Fuze(Mode.byId(Nbt.getInt(t, "Mode", 0)), Nbt.getFloat(t, "Yield", (float) w.defaultYield()), Nbt.getFloat(t, "Height", 500F),
                Nbt.getInt(t, "Timer", 600), Nbt.getBoolean(t, "Safeties", false), Nbt.getBoolean(t, "Armed", false));
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(mode.ordinal());
        buf.writeFloat(yield);
        buf.writeFloat(height);
        buf.writeVarInt(timer);
        buf.writeBoolean(safeties);
        buf.writeBoolean(armed);
    }

    public static Fuze read(FriendlyByteBuf buf) {
        return new Fuze(Mode.byId(buf.readVarInt()), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
    }

    /** Clamps what a client sent to what the weapon allows. */
    public Fuze sanitise(Weapon w) {
        float y = (float) w.yields()[0];
        for (double v : w.yields()) {
            if (Math.abs(v - yield) < Math.abs(y - yield)) y = (float) v;
        }
        return new Fuze(mode, y, Math.max(0, Math.min(height, 20000)), Math.max(20, Math.min(timer, 20 * 3600)), safeties, armed);
    }
}
