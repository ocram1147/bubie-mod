package com.bubie.client;

import java.util.function.ToIntFunction;

/**
 * Where the words of a Bubie toast go, worked out once when the toast is made or updated. Plain Java with the font
 * passed in as a width function, so the edge cases (long names, wide scripts, big counts) are tested without a client.
 *
 * <p>A toast is always one row high: 32. It is 160 wide and grows with its words up to {@link #MAX_WIDTH}; past that the
 * words are cut with an ellipsis, measured in pixels, never by counting characters.
 */
public record ToastLayout(String name, String detail, String count, int width) {
    public static final int MIN_WIDTH = 160, MAX_WIDTH = 208, HEIGHT = 32;
    /** Left edge of the words: after the state light and the portrait. */
    public static final int TEXT_X = 33;
    /** Right margin, and the room an item slot takes with its gap. */
    public static final int MARGIN = 7, SLOT = 18 + 5;

    /**
     * @param detail what happened, which may be cut
     * @param tail   what must stay readable after it (the progress, " · 12/24"), or ""
     */
    public static ToastLayout of(String name, String detail, String tail, boolean item, int count, boolean mixed,
                                 ToIntFunction<String> width) {
        int side = MARGIN + (item ? SLOT : 0);
        int words = Math.max(width.applyAsInt(name), width.applyAsInt(detail + tail));
        int total = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, TEXT_X + words + side));
        int room = total - TEXT_X - side;
        // a long player name gives way before the numbers do
        String line = ellipsize(detail, width, Math.max(0, room - width.applyAsInt(tail))) + tail;
        return new ToastLayout(ellipsize(name, width, room), ellipsize(line, width, room), item ? count(count, mixed) : "", total);
    }

    /** The text, or as much of it as fits in {@code room} pixels followed by "…". Never splits a surrogate pair. */
    public static String ellipsize(String text, ToIntFunction<String> width, int room) {
        if (width.applyAsInt(text) <= room) return text;
        int end = text.length();
        while (end > 0) {
            end = text.offsetByCodePoints(end, -1);
            String cut = text.substring(0, end).stripTrailing() + "…";
            if (width.applyAsInt(cut) <= room) return cut;
        }
        return "…";
    }

    /** The number drawn on the item, as on a stack: nothing for one, "1.2k" past 999, "+" when other items came along. */
    public static String count(int n, boolean mixed) {
        String s = n <= 1 ? "" : n < 1000 ? Integer.toString(n) : n < 10000 ? n / 1000 + "." + n % 1000 / 100 + "k" : n / 1000 + "k";
        return mixed ? (s.isEmpty() ? "1" : s) + "+" : s;
    }

    /**
     * How many items an updated toast shows: transfers of the same item to the same place add up while the toast is on
     * screen, anything else starts from the new number.
     */
    public static int merged(boolean sameKind, boolean sameItem, int shown, int arrived) {
        return sameKind && sameItem ? shown + arrived : arrived;
    }
}
