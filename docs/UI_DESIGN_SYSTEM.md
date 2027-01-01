# Bubie interface design system

Every Bubie window is the same object: a casing in the colour of the Bubie it shows, with a dark CRT screen set into it.
The casing holds things (slots, the name, energy). The screen holds what the Bubie is told to do. All drawing goes
through `BubieUi`; a screen that draws its own boxes needs a reason written next to it.

## Colour

`BubieUi.Theme` is built once per casing colour (`Look.SHELLS`) and never allocates while drawing.

| Role | Fields | Rule |
| --- | --- | --- |
| Casing | `casing`, `casingHi`, `casingShade`, `casingDeep`, `outline` | From the shell's four-step ramp. |
| Text on the casing | `ink`, `inkSoft`, `inkMuted` | Dark on light casings, light on the charcoal one. |
| Slot pocket | `slotBg`, `slotShade`, `slotLight` | A clear dark edge up and left, a faint light edge down and right, on every casing. |
| Screen | `screen`, `screenDeep`, `screenLine`, `screenHover` | Fixed. The screen does not take the casing's colour. |
| Light on the screen | `accent`, `accentLight`, `accentDark`, `dim` | The casing's colour; graphite on charcoal. |
| Meaning | `POWER`, `GREEN`, `BLUE`, `WARNING`, `ORANGE`, `RED` | Fixed on every casing: energy, done, on the move, waiting on someone, full, failed. |

`BubieUi.faint(theme)` is the one colour for faint lines on the casing (locked slots, plates). It sits between the casing
and its ink, so it shows on light and dark casings alike. Do not use `casingShade` for lines: on charcoal it is invisible.

## Controls on the screen

The player has to tell four things apart at a glance, so each has one look and no other.

| It is | Looks like | Call |
| --- | --- | --- |
| Something that acts | Raised bar, centred word. Filled with the accent when it is the one thing to press, or the picked choice. | `button` |
| A chosen value | Sunk dark box, word on the left. A mark on the right only when a click changes it: `▾` opens a list, `›` steps to the next value. | `field` |
| An on/off option | Small box that fills, word beside it. No frame. | `check` |
| How it is going | Coloured dot, word, count on the right, thin bar under it. No box, never clickable. | `indicator` + `bar` |
| A heading | Dim word, sentence case. | `label` in the screen |

Rules that follow:

- A status is never drawn with `button`. A value is never drawn with `button`.
- One filled button per panel at most, apart from a picked choice in a group.
- When an order cannot start yet, the start button is replaced by a `WARNING` indicator naming what is missing.

## Text

- No text is cut. A row of choices measures its words: it shares the row when they fit and stacks one under the other
  when they do not (Follow / Stay / Work, the Courier modes, the Digger's materials). Check `pt_br` as well as `en_us`.
- Where a cut cannot be avoided (a player's name, coordinates), the control's tooltip starts with the whole text.
  `fittedButton`, `field` and `check` in `BubieScreen` do this by themselves.
- No scaled-down fonts.
- A stop is told in three parts (`StopReason`): the reason, what the Bubie carries, what to do. Delivery & filters shows the
  reason in place of the counter, Status shows all three, and the tooltip always has the whole text.
- Long explanations live in tooltips. A paragraph on the screen is only for an empty state.

## Layout

- Panel: 108 wide, content 100 wide, 4 from each edge. Rows are 13 high (15 for the main action, 18 with an item picture),
  2 apart, 3 to 4 between groups.
- Slots are vanilla: 18 apart, 16 inside. Slot positions belong to `BubieMenu` and do not move, so recipe viewers and
  saved layouts keep working.
- Tabs are pictures with a tooltip. Status shows this Bubie's face and Job shows the job it has.
- Storage that an upgrade opens stays visible as dashed outlines with a plate naming the item (`drawLocked`).
- The window is 297 by 228. It fits the smallest GUI (320 by 240) with no room to spare, so nothing may be added
  below the hotbar row.

## Toasts

A toast (`ReturnToast`) is a small piece of the casing of the Bubie it is about, drawn with the same `casing`, `portrait`
and `slot` as the menus. It is 32 high, or 43 when a delivery names another player, and 160 wide, growing with its
words up to 208.

| Region | What | Rule |
| --- | --- | --- |
| State light | Round lamp, 6 by 6, level with the face. The same size on every toast | The only place the state colour appears. Text and background never take it. |
| Portrait | The Bubie's own look | The face follows the news: happy, working, a question mark, worried, error. |
| Words | Name, then one line of what happened | Name in `ink`, the rest in `inkSoft`. A delivery is a sentence: who delivered, how many of what, and to whom or thanks to whom. |
| Item | Slot with the stack's own count | Native item renderer; "1.2k" past 999, "+" for mixed cargo. No number on a delivery, the words have it. No slot when there is no item. |

| News | Light | Line |
| --- | --- | --- |
| Delivered (to a chest or to the owner) | `GREEN` | "Bubao delivered / 24x Oak Log" |
| Delivered to another player, for the owner | `GREEN` | "Bubao delivered / 24x Oak Log / to Bob · 24/64" |
| On its way, for the player who will get it (over 16 blocks, at most every 30 s) | `BLUE` | "Bubao is on its way / 24x Oak Log / arrives in ~20 s" |
| The same, for the player who got it | `GREEN` | "Bubao brought you / 24x Oak Log / Thank Alice" |
| Heading back | `BLUE` | "Heading back" |
| Waiting for the player to accept | `WARNING` | "Bob hasn't accepted yet" |
| The player's inventory is full | `ORANGE` | "Bob has no room · 12/24" |
| Out of reach, declined | `RED` | "Bob can't be reached", "Bob declined" |

- One toast per Bubie. News from a Bubie whose toast is up rewrites it and restarts its time; transfers of the same
  item to the same place add up in the count.
- Routine news (a trip home, a hand-over to the owner) is dropped when four Bubie toasts started within six seconds.
  Deliveries between players and problems always show.
- The server already limits how often an order reports; see `Orders`.
- `config/bubie-client.toml`, section `toasts`: `deliveries`, `returns`, `problems`.
- Words are measured in pixels (`ToastLayout`): the toast widens first, then cuts with "…". The progress is never cut;
  long names give way before it and before the words of a delivery. `ToastGameTests` covers the edge cases, `UiShots` shows every state.

## Checking a screen

`src/dev/.../UiShots.java` opens the menu in every state worth looking at and saves one screenshot each
(`-Dbubie.uiShots=true`, world `BubieUiQa`). Add a line there for every new state. A screen is done when its shots have
been looked at on a light casing, on charcoal, at GUI scale 2 and 3, and in `pt_br`.

## Not done yet

- `TrackerScreen`, `RemoteScreen`, `StationScreen`, `BubieInfoScreen`, `LookScreen` and `WorldViewScreen` still draw
  with the older helpers and have not been through this pass.
- The JEI and EMI overlays were not loaded in the checks of this pass.
- Texture inventory: five 16px block textures, twelve 16px item textures, thirty 96px face layers and fifteen entity
  textures at 64 or 128px. Keep their native pixel grids.
