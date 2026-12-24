package com.harold.groundzero;

import net.minecraft.nbt.CompoundTag;

/** NBT reads with defaults (26.4 has these built in). */
public final class Nbt {
    private Nbt() {
    }

    public static int getInt(CompoundTag t, String k, int d) {
        return t.contains(k) ? t.getInt(k) : d;
    }

    public static float getFloat(CompoundTag t, String k, float d) {
        return t.contains(k) ? t.getFloat(k) : d;
    }

    public static double getDouble(CompoundTag t, String k, double d) {
        return t.contains(k) ? t.getDouble(k) : d;
    }

    public static long getLong(CompoundTag t, String k, long d) {
        return t.contains(k) ? t.getLong(k) : d;
    }

    public static boolean getBoolean(CompoundTag t, String k, boolean d) {
        return t.contains(k) ? t.getBoolean(k) : d;
    }

    public static String getString(CompoundTag t, String k, String d) {
        return t.contains(k) ? t.getString(k) : d;
    }
}
