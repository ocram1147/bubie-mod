// The "My Bubies" cards in the corner of the screen. A script cannot draw on the HUD, so the values travel in a title
// that the resource pack hides and reads (ui/hud_screen.json, made by tools/build_screens.py): a marker, then a token
// for each thing to show, such as ~0sab~ (card 0, status ab). The names go in the subtitle, one on each line.
import { bubies } from "./bubie.js";
import { InputMode } from "@minecraft/server";
import { FACE_PARTS } from "./const.js";
import { isPlain } from "./plain.js";
import { HUD } from "./screens.js";
import { distSq, now, safe } from "./util.js";

/** @typedef {import("@minecraft/server").Player} Player */
/** @typedef {import("./bubie.js").Bubie} Bubie */

/** When the cards show. @typedef {"problems" | "always" | "never"} CardMode */

/** The modes, in the order the menu goes through them; the first is what a player has before choosing. @type {CardMode[]} */
export const CARD_MODES = ["problems", "always", "never"];
/** P_OFF is how versions up to 1.2.0 kept "never". */
const P_MODE = "bubie:cards", P_OFF = "bubie:cards_off", RANGE = 64, STAY = 60, RESEND = 30;
/** How long a problem has to last before its card shows, and how long the card stays once it is solved (ticks). */
const LASTS = 60, LINGER = 40;
/** What each player's screen shows, and when it was sent. @type {Map<string, {text: string, at: number}>} */
const shown = new Map();
/** Since when each Bubie has been in trouble, and when it last was. @type {WeakMap<Bubie, {from: number, last: number}>} */
const troubles = new WeakMap();

/** When a player wants the cards. With the simple menu there are none: they need the same drawing. @param {Player} player @returns {CardMode} */
export function cardMode(player) {
    if (isPlain(player)) return "never";
    const mode = CARD_MODES.find((m) => m === safe(() => player.getDynamicProperty(P_MODE), undefined));
    return mode ?? (safe(() => player.getDynamicProperty(P_OFF), undefined) === true ? "never" : CARD_MODES[0]);
}

/** @param {Player} player @param {CardMode} mode */
export function setCards(player, mode) {
    safe(() => player.setDynamicProperty(P_MODE, mode));
    safe(() => player.setDynamicProperty(P_OFF, undefined));
}

/** Whether a Bubie is in trouble that lasts: what comes and goes as it works does not make a card blink. @param {Bubie} b */
function inTrouble(b) {
    const t = now();
    let w = troubles.get(b);
    if (b.problem || b.d.off) {
        if (!w || t - w.last > LINGER) troubles.set(b, (w = { from: t, last: t }));
        w.last = t;
    }
    return !!w && w.last - w.from >= LASTS && t - w.last <= LINGER;
}

/** A number as two letters: the pack's pictures and texts are named with them. @param {number} k */
export function code(k) {
    return String.fromCharCode(97 + Math.floor(k / 26), 97 + (k % 26));
}

/** A name that fits a narrow place: at most `n` letters. @param {string} name @param {number} n */
export function short(name, n) {
    const all = [...name.replace(/[\n\r]/g, " ")];
    return all.length > n ? all.slice(0, n - 1).join("").trimEnd() + ".." : all.join("");
}

/** What the title says about one card. @param {Bubie} b @param {number} i which card */
export function cardOf(b, i) {
    const look = b.d.look, parts = b.d.off ? undefined : FACE_PARTS[b.face];
    const [eyes, mouth] = parts ?? [look.eyes, look.mouth];
    return ["on", "g" + code(look.glow), "e" + code(eyes), "m" + code(mouth), "b" + code(Math.round(b.energyFraction * HUD.bar)),
        "s" + (b.d.off ? "zz" : code(b.status))].map((t) => "~" + i + t + "~").join("");
}

/** On a touch screen the third card would lie over the buttons at the right. @param {Player} player */
function room(player) {
    return safe(() => player.inputInfo.lastInputModeUsed) === InputMode.Touch ? 2 : HUD.cards;
}

/**
 * Which Bubies get a card: the one being looked at, then the ones with a problem, then the nearest.
 * @param {Player} player @param {Bubie | undefined} looked @param {boolean} [onlyTrouble] no card for one that is fine
 */
export function pickCards(player, looked, onlyTrouble = false) {
    const at = player.location, dim = player.dimension.id;
    /** @type {{b: Bubie, rank: number}[]} */
    const list = [];
    for (const b of bubies.values()) {
        if (b.owner !== player.id || !b.e.isValid || b.seq || b.e.dimension.id !== dim) continue;
        const d = distSq(b.e.location, at);
        if (d > RANGE * RANGE || (onlyTrouble && !inTrouble(b))) continue;
        list.push({ b, rank: b === looked ? -1 : (b.problem || b.d.off ? 0 : RANGE * RANGE) + d });
    }
    // they keep their order on the screen: only who is shown depends on the rank
    return list.sort((x, y) => x.rank - y.rank).slice(0, room(player)).map((x) => x.b).sort((x, y) => (x.uid < y.uid ? -1 : 1));
}

/**
 * Brings a player's cards up to date (twice a second). Returns whether the Bubie being looked at is on one.
 * @param {Player} player @param {Bubie | undefined} looked
 */
export function updateCards(player, looked) {
    const mode = cardMode(player);
    const list = mode === "never" ? [] : pickCards(player, looked, mode === "problems");
    const was = shown.get(player.id);
    if (!list.length) {
        if (was) clearCards(player);
        return false;
    }
    const title = HUD.mark + list.map(cardOf).join(""), subtitle = HUD.names + list.map((b) => short(b.name, 14)).join("\n");
    const t = now(), all = title + subtitle, told = !!looked && list.includes(looked);
    if (was && was.text === all && t - was.at < RESEND) return told;
    shown.set(player.id, { text: all, at: t });
    safe(() => player.onScreenDisplay.setTitle(title, { subtitle, fadeInDuration: 0, stayDuration: STAY, fadeOutDuration: 0 }));
    return told;
}

/** Takes the cards off a player's screen. @param {Player} player */
export function clearCards(player) {
    if (!shown.delete(player.id)) return;
    safe(() => player.onScreenDisplay.setTitle("§r", { subtitle: "§r", fadeInDuration: 0, stayDuration: 1, fadeOutDuration: 0 }));
}

/** @param {string} playerId */
export function forgetCards(playerId) {
    shown.delete(playerId);
}
