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

    public static final ForgeConfigSpec SPEC = B.build();
}
