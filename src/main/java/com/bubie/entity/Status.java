package com.bubie.entity;

/** What the Bubie is doing now, shown in the menu, on Jade and (for problems) in a balloon over its head. */
public enum Status {
    IDLE(false), FOLLOWING(false), STAYING(false), WORKING(false), COLLECTING(false), DEPOSITING(false),
    GOING_HOME(false), CHARGING(false), RESTING(false), FLEEING(false), DONE(false), NOTHING_TO_DO(false),
    NO_AREA(true), AREA_TOO_BIG(true), NO_CHEST(true), INVENTORY_FULL(true), CHEST_FULL(true), NO_TOOL(true), TOOL_LOW(true),
    NO_ENERGY(true), NEED_FILLER(true), NO_SEEDS(true),
    FETCHING(false), NO_BLUEPRINT(true), NO_MATERIAL(true),
    CARRYING(false), STUCK(true),
    NEEDS_PROGRAM(true), GUARDING(false), ON_GUARD(false),
    TOOL_NO_ENERGY(true),
    /** Working as a Dummy: standing still, waiting to be hit. */
    TRAINING(false),
    /** A delivery to a player: they are away, their inventory is full, or they have not accepted deliveries yet. */
    NO_RECIPIENT(true), RECIPIENT_FULL(true), NEEDS_CONSENT(true),
    /** A delivery to a chest: which end of the route needs the player. The Clipboard only sets the source. */
    NO_SOURCE(true), NO_TARGET(true), TARGET_FULL(true),
    /** Done, except for ores that need a better pickaxe than it has. */
    ORE_LEFT(false);

    /** Problems the player must fix: the Bubie shows a 404 face and a balloon. */
    public final boolean problem;
    Status(boolean problem) {
        this.problem = problem;
    }

    /** Nothing to do right now: free for a chat with another Bubie. */
    public boolean calm() {
        return switch (this) {
            case IDLE, FOLLOWING, STAYING, CHARGING, RESTING, DONE, ORE_LEFT, NOTHING_TO_DO -> true;
            default -> false;
        };
    }

    /** The job is finished, whether or not something had to be left behind. */
    public boolean done() {
        return this == DONE || this == ORE_LEFT;
    }

    public static Status byId(int id) {
        Status[] values = values();
        return id >= 0 && id < values.length ? values[id] : IDLE;
    }

    public String key() {
        return "bubie.status." + name().toLowerCase();
    }

    /** For problems: what the player can do about it. */
    public String helpKey() {
        return key() + ".help";
    }
}
