package com.harold.groundzero.item;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

/**
 * The civil-defence radiation instruments, as issued in the 1950s and 60s:
 * <ul>
 * <li>CD V-700, a Geiger counter: clicks, very sensitive, reads to 50 mR/h. Fine for checking
 * contamination; in heavy fallout its tube jams and the needle falls back towards zero.</li>
 * <li>CD V-715, an ion-chamber survey meter: silent, reads 0 to 500 R/h. The one to use after an
 * attack; it barely moves at everyday levels.</li>
 * <li>CD V-742, a pocket dosimeter: a quartz fibre that shows the total dose you have taken, 0 to 200 R.</li>
 * </ul>
 * Their readings are worked out on the client from what the server sends (see ClientRadiation).
 */
public class MeterItem extends Item {
    public enum Kind {
        GEIGER, SURVEY, DOSIMETER
    }

    public final Kind kind;

    public MeterItem(Properties p, Kind kind) {
        super(p);
        this.kind = kind;
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level,
            java.util.List<net.minecraft.network.chat.Component> tip, net.minecraft.world.item.TooltipFlag flag) {
        tip.add(net.minecraft.network.chat.Component.translatable(getDescriptionId() + ".desc").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    public static Kind held(Player p) {
        if (p.getMainHandItem().getItem() instanceof MeterItem m) return m.kind;
        if (p.getOffhandItem().getItem() instanceof MeterItem m) return m.kind;
        return null;
    }

    public static boolean holding(Player p) {
        return held(p) != null;
    }
}
