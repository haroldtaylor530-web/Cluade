package com.harold.groundzero.power;

import java.util.ArrayList;
import java.util.List;

import com.harold.groundzero.GroundZero;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The level's {@link PowerState}, kept with the world save. */
public final class PowerData extends SavedData {
    public PowerState state = new PowerState();

    static final com.mojang.serialization.Codec<PowerData> CODEC = CompoundTag.CODEC.xmap(PowerData::load, PowerData::save);
    static final SavedDataType<PowerData> TYPE = new SavedDataType<>(GroundZero.id("power"), PowerData::new, CODEC);

    public static PowerData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    static PowerData load(CompoundTag t) {
        PowerData d = new PowerData();
        List<String> lines = new ArrayList<>();
        for (Tag e : t.getListOrEmpty("Lines")) e.asString().ifPresent(lines::add);
        d.state = PowerState.decode(lines);
        return d;
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (String s : state.encode()) l.add(StringTag.valueOf(s));
        t.put("Lines", l);
        return t;
    }
}
