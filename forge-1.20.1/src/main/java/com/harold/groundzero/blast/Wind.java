package com.harold.groundzero.blast;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * The wind and rain that carry and wash out the dust: the mushroom cloud drifts on it, the ash
 * blows with it, the fallout plume is laid down along it, and rain scrubs the dust out of the air.
 * <p>
 * If Weather, Storms &amp; Tornadoes (Weather2) is installed its wind and its local storms are
 * used, read by reflection so the mod is not needed. Otherwise the wind comes from vanilla
 * weather: a light breeze that slowly veers, stronger in rain and strongest in a thunderstorm.
 * Both sides compute the same wind from synced state, so the cloud a player sees drifts the way
 * the fallout is actually laid down.
 */
public final class Wind {
    private Wind() {
    }

    /** Weather2 reports wind in its own units; 1.0 is about 9.65 mph. */
    private static final double W2_TO_MS = 4.31;

    private static boolean triedW2;
    private static MethodHandle w2Angle, w2Speed, w2Manager, w2Precip;

    private static synchronized void initW2() {
        if (triedW2) return;
        triedW2 = true;
        try {
            Class<?> reader = Class.forName("weather2.util.WindReader");
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            w2Angle = l.findStatic(reader, "getWindAngle", MethodType.methodType(float.class, Level.class, Vec3.class));
            w2Speed = l.findStatic(reader, "getWindSpeed", MethodType.methodType(float.class, Level.class, BlockPos.class));
            try {
                Class<?> mgr = Class.forName("weather2.weathersystem.WeatherManager");
                w2Manager = l.findStatic(reader, "getWeatherManagerFor", MethodType.methodType(mgr, Level.class));
                w2Precip = l.findVirtual(mgr, "isPrecipitatingAt", MethodType.methodType(boolean.class, Vec3.class));
            } catch (Throwable ignored) {
                w2Manager = null;
                w2Precip = null;
            }
        } catch (Throwable t) {
            w2Angle = null;
            w2Speed = null;
        }
    }

    /** True when the wind is coming from Weather2. */
    public static boolean weather2() {
        initW2();
        return w2Angle != null;
    }

    /**
     * The wind at a point, m/s, as {east, south}. Winds aloft are stronger than at the ground, so
     * a high cloud travels faster than the breeze a player feels.
     */
    public static double[] at(Level level, double x, double y, double z) {
        double k = com.harold.groundzero.Config.get(com.harold.groundzero.Config.WIND_STRENGTH);
        double[] w = raw(level, x, y, z);
        return new double[]{w[0] * k, w[1] * k};
    }

    private static double[] raw(Level level, double x, double y, double z) {
        double aloft = 1 + Math.min(Math.max(y - 64, 0), 12000) / 4000.0;
        // turned off: the old steady breeze from the west
        if (!com.harold.groundzero.Config.get(com.harold.groundzero.Config.WEATHER_WIND)) return new double[]{3 * aloft, 0};
        initW2();
        if (w2Angle != null) {
            try {
                float ang = (float) w2Angle.invoke(level, new Vec3(x, y, z));
                float spd = (float) w2Speed.invoke(level, (BlockPos) null);
                double v = spd * W2_TO_MS * aloft;
                double rad = Math.toRadians(ang);
                return new double[]{-Math.sin(rad) * v, Math.cos(rad) * v};
            } catch (Throwable t) {
                w2Angle = null; // something changed in Weather2: fall back for good
            }
        }
        // vanilla: a prevailing breeze that wanders over the days, gusting a little
        double days = level.getGameTime() / 24000.0;
        double ang = 0.9 + 1.1 * Math.sin(days * 0.7) + 0.5 * Math.sin(days * 2.9 + 1.3) + 0.15 * Math.sin(days * 31);
        double rain = level.getRainLevel(1F), thunder = level.getThunderLevel(1F);
        double v = (4 + 5 * rain + 7 * thunder) * (1 + 0.2 * Math.sin(days * 57 + 0.4)) * aloft;
        return new double[]{Math.cos(ang) * v, Math.sin(ang) * v};
    }

    /** How hard it is raining (or snowing) at a point, 0 to 1. Rain and snow scrub dust out of the air. */
    public static double rain(Level level, double x, double y, double z) {
        if (!com.harold.groundzero.Config.get(com.harold.groundzero.Config.WEATHER_WIND)) return 0;
        initW2();
        if (w2Precip != null) {
            try {
                Object mgr = w2Manager.invoke(level);
                if (mgr != null && (boolean) w2Precip.invoke(mgr, new Vec3(x, y, z))) return 1;
            } catch (Throwable t) {
                w2Precip = null;
            }
        }
        double r = level.getRainLevel(1F);
        if (r <= 0.05) return 0;
        // vanilla rain falls everywhere it can reach the ground; up in the cloud it is just raining
        BlockPos p = BlockPos.containing(x, Math.min(y, level.getMaxBuildHeight() - 1), z);
        boolean here = y > level.getSeaLevel() + 150 || level.isRainingAt(level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p));
        return here ? Math.min(1, r * (1 + 0.5 * level.getThunderLevel(1F))) : 0;
    }
}
