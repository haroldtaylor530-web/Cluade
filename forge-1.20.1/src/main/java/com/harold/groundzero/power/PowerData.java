package com.harold.groundzero.power;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** The level's {@link PowerState}, kept with the world save. */
public final class PowerData extends SavedData {
    public PowerState state = new PowerState();

    public static PowerData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(PowerData::load, PowerData::new, "groundzero_power");
    }

    static PowerData load(CompoundTag t) {
        PowerData d = new PowerData();
        List<String> lines = new ArrayList<>();
        for (Tag e : t.getList("Lines", Tag.TAG_STRING)) lines.add(e.getAsString());
        d.state = PowerState.decode(lines);
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (String s : state.encode()) l.add(StringTag.valueOf(s));
        t.put("Lines", l);
        return t;
    }
}
