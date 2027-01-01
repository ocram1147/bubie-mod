package com.bubie.gametest;

import com.bubie.Bubie;
import com.bubie.client.ToastLayout;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.ToIntFunction;

/** The words of a Bubie toast ({@link ToastLayout}), with a stand-in font: 6 pixels a letter, 9 for wide scripts and emoji. */
@GameTestHolder(Bubie.MOD_ID)
@PrefixGameTestTemplate(false)
public class ToastGameTests {
    private static final ToIntFunction<String> FONT = s -> s.codePoints().map(c -> c > 0x2E7F ? 9 : 6).sum();

    private static int room(ToastLayout l, boolean item) {
        return l.width() - ToastLayout.TEXT_X - ToastLayout.MARGIN - (item ? ToastLayout.SLOT : 0);
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastShortNewsKeepsTheSmallSize(GameTestHelper h) {
        ToastLayout l = ToastLayout.of("Bubao", "Delivered", "", true, 34, false, FONT);
        h.assertTrue(l.width() == ToastLayout.MIN_WIDTH && l.name().equals("Bubao") && l.detail().equals("Delivered"), "Short news changed: " + l);
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastGrowsThenCutsLongNames(GameTestHelper h) {
        ToastLayout wide = ToastLayout.of("Bubao", "Bob has not accepted yet", "", false, 0, false, FONT);
        h.assertTrue(wide.width() > ToastLayout.MIN_WIDTH && wide.width() <= ToastLayout.MAX_WIDTH && !wide.detail().endsWith("…"),
                "A line that fits under the cap was cut or not given room: " + wide);
        ToastLayout cut = ToastLayout.of("Ronaldinha Gaucha da Silva Sauro Junior", "Delivered", "", true, 1, false, FONT);
        h.assertTrue(cut.width() == ToastLayout.MAX_WIDTH && cut.name().endsWith("…") && FONT.applyAsInt(cut.name()) <= room(cut, true),
                "A long name runs past the toast: " + cut);
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastKeepsTheProgressWhenAPlayerNameIsLong(GameTestHelper h) {
        ToastLayout l = ToastLayout.of("Bubao", "To a_very_long_player_name_here", " · 1280/4096", true, 1280, false, FONT);
        h.assertTrue(l.detail().endsWith("… · 1280/4096") && FONT.applyAsInt(l.detail()) <= room(l, true), "The progress was cut: " + l);
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastDeliveryIsASentence(GameTestHelper h) {
        ToastLayout l = ToastLayout.delivery(s -> s + " delivered", "Bubao", s -> "24x " + s, "Oak Log", s -> "to " + s, "Bob", " · 24/64", FONT);
        h.assertTrue(l.name().equals("Bubao delivered") && l.detail().equals("24x Oak Log") && l.extra().equals("to Bob · 24/64")
                && l.height() == ToastLayout.TALL, "Wrong lines: " + l);
        ToastLayout two = ToastLayout.delivery(s -> s + " delivered", "Bubao", s -> "24x " + s, "Oak Log", null, "", "", FONT);
        h.assertTrue(two.extra().isEmpty() && two.height() == ToastLayout.HEIGHT, "No other player, still three lines: " + two);
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastDeliveryCutsNamesNotWords(GameTestHelper h) {
        ToastLayout l = ToastLayout.delivery(s -> s + " delivered", "Ronaldinha Gaucha da Silva Sauro", s -> "1280x " + s,
                "Polished Blackstone Brick Stairs", s -> "to " + s, "a_very_long_player_name_here", " · 1280/4096", FONT);
        h.assertTrue(l.width() <= ToastLayout.MAX_WIDTH && l.name().endsWith("… delivered") && l.detail().startsWith("1280x ")
                && l.detail().endsWith("…") && l.extra().startsWith("to ") && l.extra().endsWith("… · 1280/4096"), "Words were cut: " + l);
        for (String line : new String[] {l.name(), l.detail(), l.extra()})
            h.assertTrue(FONT.applyAsInt(line) <= room(l, true), "Runs into the item: " + line);
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastTimesAreRough(GameTestHelper h) {
        h.assertTrue(ToastLayout.about(1).equals("5 s") && ToastLayout.about(18).equals("20 s") && ToastLayout.about(89).equals("90 s")
                && ToastLayout.about(90).equals("2 min") && ToastLayout.about(125).equals("2 min"), "Wrong time text");
        h.succeed();
    }

    /** The promised time is about what the walk takes. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 200)
    public static void arrivalTimeMatchesTheWalk(GameTestHelper h) {
        BubieGameTests.floor(h, net.minecraft.world.level.block.Blocks.STONE);
        var bot = CourierGameTests.busyCourier(h, new net.minecraft.core.BlockPos(3, 1, 3));
        double[] from = {0};
        long[] at = {0};
        h.startSequence().thenWaitUntil(() -> h.assertTrue(bot.getStatus() == com.bubie.entity.Status.DEPOSITING, "not loaded yet"))
                .thenExecuteAfter(10, () -> { from[0] = bot.getX(); at[0] = h.getTick(); })
                .thenWaitUntil(() -> h.assertTrue(Math.abs(bot.getX() - from[0]) >= 4, "still walking"))
                .thenExecute(() -> {
                    double took = (h.getTick() - at[0]) / 20.0, real = took * 50 / Math.abs(bot.getX() - from[0]);
                    int told = bot.orders().secondsFor(50);
                    h.assertTrue(Math.abs(told - real) < 4, "50 blocks: told " + told + " s, takes " + real);
                }).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastNeverSplitsAnEmojiOrWideLetter(GameTestHelper h) {
        String name = "\u30d6\u30d3\u30a8".repeat(12) + "\ud83e\udd16".repeat(12);
        for (int room = 0; room < 200; room += 7) {
            String cut = ToastLayout.ellipsize(name, FONT, room);
            h.assertTrue(FONT.applyAsInt(cut) <= room || cut.equals("…"), "Too wide for " + room + ": " + cut);
            h.assertTrue(cut.chars().filter(c -> Character.isHighSurrogate((char) c)).count()
                            == cut.chars().filter(c -> Character.isLowSurrogate((char) c)).count(),
                    "Half an emoji left at " + room);
        }
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastCountsLikeAStack(GameTestHelper h) {
        h.assertTrue(ToastLayout.count(1, false).isEmpty() && ToastLayout.count(64, false).equals("64")
                && ToastLayout.count(999, false).equals("999") && ToastLayout.count(1280, false).equals("1.2k")
                && ToastLayout.count(40960, false).equals("40k") && ToastLayout.count(64, true).equals("64+")
                && ToastLayout.count(1, true).equals("1+"), "Wrong count text");
        ToastLayout none = ToastLayout.of("Bubao", "Bob has no room", " · 12/24", false, 0, false, FONT);
        h.assertTrue(none.count().isEmpty(), "A toast without an item shows a count");
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void toastAddsUpOnlyTheSameTransfer(GameTestHelper h) {
        h.assertTrue(ToastLayout.merged(true, true, 12, 12) == 24, "Two transfers of the same item did not add up");
        h.assertTrue(ToastLayout.merged(true, false, 12, 5) == 5 && ToastLayout.merged(false, true, 12, 5) == 5,
                "Another item or another kind of news was added to the count");
        h.succeed();
    }
}
