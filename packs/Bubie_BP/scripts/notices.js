// Short news about a Bubie for its owner, wherever they are: what it brought, what it finished, what holds it up. They
// take turns over the hotbar, one line each. The same trouble is told once, not every time the Bubie stumbles over it.
import { STATUS_PROBLEM, STATUS_KEYS } from "./const.js";
import { helpText, say, statusText } from "./hud.js";
import { now, safe, text } from "./util.js";

/** @typedef {import("@minecraft/server").Player} Player */
/** @typedef {import("@minecraft/server").RawMessage} RawMessage */
/** @typedef {import("./bubie.js").Bubie} Bubie */

const P_OFF = "bubie:notices_off";
const EACH = 60, WAITING = 3, ROUTINE_GAP = 200;
/** How long trouble has to last (seconds) before it is news, and how long until the same trouble is news again (ticks). */
const LASTS = 6, AGAIN = 6000;

/** @type {Map<string, {until: number, routineAt: number, queue: (RawMessage | string)[]}>} */
const boards = new Map();

/** @param {Player} player */
export function noticesOn(player) {
    return safe(() => player.getDynamicProperty(P_OFF), undefined) !== true;
}

/** @param {Player} player @param {boolean} on */
export function setNotices(player, on) {
    safe(() => player.setDynamicProperty(P_OFF, on ? undefined : true));
}

/**
 * Tells the owner something about their Bubie. An answer to what they asked for always gets through; routine news is
 * dropped when there was some a moment ago.
 * @param {Bubie} b @param {RawMessage | string} msg @param {{routine?: boolean, sound?: string}} [how]
 */
export function notify(b, msg, how = {}) {
    const owner = b.ownerPlayer;
    if (!owner || !owner.isValid) return false;
    const t = now();
    let board = boards.get(owner.id);
    if (!board) boards.set(owner.id, (board = { until: 0, routineAt: -ROUTINE_GAP, queue: [] }));
    if (how.routine) {
        if (!noticesOn(owner) || t - board.routineAt < ROUTINE_GAP || board.queue.length) return false;
        board.routineAt = t;
    }
    board.queue.push(text("§e" + b.name + "§r: ", msg));
    if (board.queue.length > WAITING) board.queue.shift();
    if (how.sound) safe(() => owner.playSound(/** @type {string} */ (how.sound), { volume: 0.5 }));
    if (t >= board.until) next(owner, board, t);
    return true;
}

/** @param {Player} player @param {{until: number, queue: (RawMessage | string)[]}} board @param {number} t */
function next(player, board, t) {
    const msg = board.queue.shift();
    if (msg === undefined) return;
    board.until = t + EACH;
    say(player, msg);
}

/** Every few ticks: the next line for whoever has one waiting. @param {Player[]} players */
export function tickNotices(players) {
    if (!boards.size) return;
    const t = now();
    for (const player of players) {
        if (!player.isValid) continue;
        const board = boards.get(player.id);
        if (board && board.queue.length && t >= board.until) next(player, board, t);
    }
}

/** @param {string} playerId */
export function forgetNotices(playerId) {
    boards.delete(playerId);
}

/** Once a second: trouble that lasts is worth telling, with what to do about it. @param {Bubie} b */
export function watchTrouble(b) {
    const w = b.trouble;
    if (!STATUS_PROBLEM[b.status]) {
        if (w.seconds > 0) w.seconds--;
        return;
    }
    if (w.status !== b.status) {
        w.status = b.status;
        w.seconds = 0;
    }
    if (++w.seconds < LASTS) return;
    w.seconds = 0;
    const t = now(), key = String(STATUS_KEYS[b.status]);
    if (t < (w.told.get(key) ?? 0)) return;
    const help = helpText(b);
    if (notify(b, help ? text("§c", statusText(b), "§r ", help) : text("§c", statusText(b)), { routine: true, sound: "bubie.error" })) w.told.set(key, t + AGAIN);
}
