package com.harold.groundzero;

import net.minecraftforge.common.ForgeConfigSpec;

/** Server settings (config/groundzero-common.toml). */
public final class Config {
    private Config() {
    }

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.IntValue BUDGET_MS = B
            .comment("Milliseconds per tick spent working through blast damage. More finishes big blasts sooner; less keeps the server smoother.")
            .defineInRange("tickBudgetMs", 15, 1, 45);
    public static final ForgeConfigSpec.BooleanValue FLASH_SHADOWS = B
            .comment("Leave the shadows of mobs and players caught by the flash on the surfaces behind them.")
            .define("flashShadows", true);
    public static final ForgeConfigSpec.BooleanValue BLOCK_DAMAGE = B
            .comment("Whether blasts change the world at all (scorching, destruction, craters, ash). Entities are still hurt when off.")
            .define("blockDamage", true);

    public static final ForgeConfigSpec.BooleanValue COLLAPSE = B
            .comment("Buildings the blast has broken fall in on themselves when nothing holds them up any more.")
            .define("collapse", true);
    public static final ForgeConfigSpec.BooleanValue ASH = B
            .comment("Ash and soot settle over everything that burned.")
            .define("ash", true);
    public static final ForgeConfigSpec.BooleanValue RADIATION = B
            .comment("Living things take up radiation dose (from the flash, fallout and critical assemblies) and get radiation sickness.")
            .define("radiation", true);
    public static final ForgeConfigSpec.BooleanValue FALLOUT = B
            .comment("Ground bursts drop radioactive fallout downwind of the cloud.")
            .define("fallout", true);
    public static final ForgeConfigSpec.BooleanValue WEATHER_WIND = B
            .comment("The cloud, ash and fallout drift on the weather's wind (Weather, Storms & Tornadoes if installed, otherwise vanilla weather) and rain washes the dust out. Off: a steady light breeze from the west.")
            .define("weatherWind", true);
    public static final ForgeConfigSpec.DoubleValue WIND_STRENGTH = B
            .comment("Multiplies the wind the cloud, ash and fallout drift on.")
            .defineInRange("windStrength", 1.0, 0.0, 3.0);

    public static final ForgeConfigSpec SPEC = B.build();

    /** A setting's value, or its default before the config has loaded (on the title screen). */
    public static <T> T get(ForgeConfigSpec.ConfigValue<T> v) {
        try {
            return v.get();
        } catch (IllegalStateException e) {
            return v.getDefault();
        }
    }
}
