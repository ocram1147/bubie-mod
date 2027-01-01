package com.bubie.client;

import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;

/**
 * Where the words of a Bubie toast go, worked out once when the toast is made or updated. Plain Java with the font
 * passed in as a width function, so the edge cases (long names, wide scripts, big counts) are tested without a client.
 *
 * <p>News is a name and a line, 32 high. A delivery is a sentence over two lines, or three (43 high) when it says who
 * the other player is. A toast is 160 wide and grows with its words up to {@link #MAX_WIDTH}; past that the
 * words are cut with an ellipsis, measured in pixels, never by counting characters.
 */
public record ToastLayout(String name, String detail, String extra, String count, int width, int height) {
    public static final int MIN_WIDTH = 160, MAX_WIDTH = 208, HEIGHT = 32, TALL = 43;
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
        return new ToastLayout(ellipsize(name, width, room), ellipsize(line, width, room), "", item ? count(count, mixed) : "",
                total, HEIGHT);
    }

    /**
     * A delivery: "Bubao delivered", "24x Oak Log", "to Bob · 24/64". The item slot is always there, without a number:
     * the words have it.
     *
     * @param end  the last line around the other player's name, or null for two lines
     * @param tail what must stay readable after the last line, or ""
     */
    public static ToastLayout delivery(UnaryOperator<String> title, String name, UnaryOperator<String> cargo, String item,
                                       UnaryOperator<String> end, String other, String tail, ToIntFunction<String> width) {
        int side = TEXT_X + MARGIN + SLOT, room = MAX_WIDTH - side;
        String first = fit(title, name, width, room), second = fit(cargo, item, width, room);
        String third = end == null ? "" : fit(end, other, width, room - width.applyAsInt(tail)) + tail;
        int words = Math.max(width.applyAsInt(first), Math.max(width.applyAsInt(second), width.applyAsInt(third)));
        return new ToastLayout(first, second, third, "", Math.max(MIN_WIDTH, side + words), end == null ? HEIGHT : TALL);
    }

    /** A rough time: "20 s" in steps of five, "2 min" from a minute and a half on. */
    public static String about(int seconds) {
        return seconds < 90 ? Math.max(5, (seconds + 2) / 5 * 5) + " s" : (seconds + 30) / 60 + " min";
    }

    /** The sentence around a name, cutting the name, not the sentence, when it does not fit. */
    private static String fit(UnaryOperator<String> sentence, String name, ToIntFunction<String> width, int room) {
        String cut = ellipsize(name, width, Math.max(0, room - width.applyAsInt(sentence.apply(""))));
        return ellipsize(sentence.apply(cut), width, room);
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
