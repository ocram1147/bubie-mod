package com.bubie;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client config (config/bubie-client.toml): choices of each player on their own computer. */
public final class BubieClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue BUILD_GHOSTS;
    public static final ModConfigSpec.BooleanValue WORLD_VIEW;
    public static final ModConfigSpec.BooleanValue TOAST_DELIVERIES, TOAST_RETURNS, TOAST_PROBLEMS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        BUILD_GHOSTS = b.comment("Show what a Bubie Builder still has to place as see-through blocks, so you can build along:",
                        "aim at one to see which block goes there. Off if it clashes with a shader pack.")
                .define("buildGhosts", true);
        WORLD_VIEW = b.comment("\"Show in world\" zooms the camera out into a 3D view around the Bubie, where a click picks its chest",
                        "or its Station. Off: it only outlines the area, chest and home for ten seconds.")
                .define("worldView", true);
        b.comment("The little notices from your Bubies in the corner of the screen. Each kind can be switched off.").push("toasts");
        TOAST_DELIVERIES = b.comment("A Bubie handed something over, or is on its way to you with it: to you, to another player, or from another player's Bubie to you.")
                .define("deliveries", true);
        TOAST_RETURNS = b.comment("A Bubie is heading back with what it gathered.").define("returns", true);
        TOAST_PROBLEMS = b.comment("A delivery cannot go on: no room, the player is away, or has not accepted yet.")
                .define("problems", true);
        b.pop();
        SPEC = b.build();
    }

    private BubieClientConfig() {
    }
}
