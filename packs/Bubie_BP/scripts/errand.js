// "Bring me": the owner asks for an item, the Bubie takes it out of the chests around it (its own, its Station's, and
// whatever container is near) and carries it to them. One order at a time, in any mode; then it goes on as before.
import { BlockVolume } from "@minecraft/server";
import { clampToWorld } from "./area.js";
import { CONTAINER_TYPES } from "./blocks.js";
import { boxSound } from "./boxsound.js";
import { Face, Gesture, ITEM, Status } from "./const.js";
import { containerAt } from "./inv.js";
import { Move } from "./mover.js";
import { notify } from "./notices.js";
import { known } from "./scan.js";
import { blockAt, blockOf, centerOf, distSq, key, now, safe, tr } from "./util.js";

/** @typedef {import("@minecraft/server").Vector3} Vector3 */
/** @typedef {import("@minecraft/server").ItemStack} ItemStack */
/** @typedef {import("./bubie.js").Bubie} Bubie */
/**
 * @typedef {object} Errand
 * @property {string} typeId
 * @property {number} want how many to hand over
 * @property {Vector3[]} from where some were seen, nearest first
 * @property {number} fails ways that did not work out, on this leg
 * @property {number} since when this leg began
 * @property {number} planAt
 */

const RANGE = 16, UP = 6, LEG = 900, WAIT = 1200, CATCH_UP = 20;

/**
 * The containers a Bubie can fetch from, nearest first. Both halves of a double chest show the same slots: one is enough.
 * @param {Bubie} b
 */
function boxesNear(b) {
    const dim = b.e.dimension, c = blockOf(b.e.location);
    /** @type {Vector3[]} */ const list = [];
    if (b.chest) list.push(b.chest);
    if (b.homeHere && b.home) list.push(b.home);
    const box = clampToWorld({ min: { x: c.x - RANGE, y: c.y - UP, z: c.z - RANGE }, max: { x: c.x + RANGE, y: c.y + UP, z: c.z + RANGE } }, dim);
    try {
        const found = dim.getBlocks(new BlockVolume(box.min, box.max), { includeTypes: known([...CONTAINER_TYPES, ITEM.STATION]) }, true);
        for (const p of found.getBlockLocationIterator()) list.push({ x: p.x, y: p.y, z: p.z });
    } catch {
        // part of it is not loaded: its own chest will have to do
    }
    list.sort((p, q) => distSq(centerOf(p), b.e.location) - distSq(centerOf(q), b.e.location));
    const seen = new Set();
    /** @type {Map<string, string>} */ const doubles = new Map();
    return list.filter((p) => {
        const k = key(p);
        if (seen.has(k)) return false;
        seen.add(k);
        const type = blockAt(dim, p)?.typeId ?? "", size = containerAt(dim, p)?.size ?? 0;
        if (!size) return false;
        if (size <= 27 || !/chest$/.test(type)) return true;
        const inside = contents(containerAt(dim, p));
        for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) if (doubles.get(key({ x: p.x + dx, y: p.y, z: p.z + dz })) === type + inside) return false;
        doubles.set(k, type + inside);
        return true;
    });
}

/** @param {import("@minecraft/server").Container | undefined} c */
function contents(c) {
    let out = "";
    if (c) for (let i = 0; i < c.size; i++) {
        const s = c.getItem(i);
        out += s ? `${s.typeId}*${s.amount},` : ",";
    }
    return out;
}

/**
 * What it could bring right now, most of it first: from the containers around and from its own cargo.
 * @param {Bubie} b @returns {{stack: ItemStack, count: number}[]}
 */
export function stockAround(b) {
    /** @type {Map<string, {stack: ItemStack, count: number}>} */ const all = new Map();
    /** @param {import("@minecraft/server").Container | undefined} c @param {number} size */
    const add = (c, size) => {
        if (c) for (let i = 0; i < size; i++) {
            const stack = c.getItem(i);
            if (!stack) continue;
            const known = all.get(stack.typeId);
            if (known) known.count += stack.amount;
            else all.set(stack.typeId, { stack, count: stack.amount });
        }
    };
    for (const p of boxesNear(b)) {
        const c = containerAt(b.e.dimension, p);
        add(c, c?.size ?? 0);
    }
    add(b.inv, b.cap);
    return [...all.values()].sort((x, y) => y.count - x.count || (x.stack.typeId < y.stack.typeId ? -1 : 1));
}

/** @param {Bubie} b @param {string} typeId @param {number} want */
export function startErrand(b, typeId, want) {
    b.runner.cancelDeliver();
    b.runner.reset();
    b.rest = null;
    b.mover.stop();
    b.errand = { typeId, want, from: boxesNear(b).filter((p) => holds(b, p, typeId)), fails: 0, since: now(), planAt: 0 };
    b.showMood(Face.HAPPY, 30);
    b.voice("bubie.chirp_happy", 0.6);
}

/** Ends it early; what it carries by then stays in its cargo. @param {Bubie} b */
export function cancelErrand(b) {
    if (!b.errand) return;
    b.errand = null;
    b.mover.stop();
    b.runner.reset();
}

/** @param {Bubie} b @param {Vector3} pos @param {string} typeId */
function holds(b, pos, typeId) {
    const c = containerAt(b.e.dimension, pos);
    if (c) for (let i = 0; i < c.size; i++) if (c.getItem(i)?.typeId === typeId) return true;
    return false;
}

/** One step, every few ticks. @param {Bubie} b */
export function errandStep(b) {
    const e = b.errand;
    if (!e) return;
    if (!b.hasEnergy) return give(b, "bubie.notice.no_energy");
    const have = b.count(e.typeId);
    if (have < e.want && e.from.length) take(b, e);
    else if (have > 0) bring(b, e);
    else give(b, "bubie.notice.gone");
}

/** It did not work out: says why and goes back to what it did. @param {Bubie} b @param {string} why */
function give(b, why) {
    cancelErrand(b);
    b.showMood(Face.ERROR, 40);
    notify(b, tr(why), { sound: "bubie.error" });
}

/** @param {Errand} e */
function nextLeg(e) {
    e.fails = 0;
    e.since = now();
    e.planAt = 0;
}

/**
 * Walks towards a place. "there", "lost" (no way it can find) or "going".
 * @param {Bubie} b @param {Errand} e @param {Vector3} to the block @param {Vector3} spot its middle @param {number} reach
 */
function walk(b, e, to, spot, reach) {
    if (distSq(b.e.location, spot) <= reach * reach) {
        b.mover.stop();
        return "there";
    }
    const t = now();
    if (b.mover.state === Move.FAILED || b.mover.state === Move.ARRIVED) {
        b.mover.stop();
        e.fails++;
        e.planAt = t + 10;
    }
    if (e.fails >= 4 || t - e.since > LEG) return "lost";
    if (t >= e.planAt) b.mover.moveTo(to, 1, 1.2);
    return "going";
}

/** @param {Bubie} b @param {Errand} e */
function take(b, e) {
    b.setStatus(Status.CARRYING);
    const pos = e.from[0];
    const got = walk(b, e, pos, centerOf(pos), 2.8);
    if (got === "going") return;
    if (got === "there") {
        b.lookAtBlock(pos);
        if (now() - e.since < 8) return;
        const c = containerAt(b.e.dimension, pos);
        let moved = 0;
        if (c) for (let i = 0; i < c.size; i++) {
            const missing = e.want - b.count(e.typeId);
            if (missing <= 0) break;
            const stack = c.getItem(i);
            if (!stack || stack.typeId !== e.typeId) continue;
            const part = stack.clone();
            part.amount = Math.min(stack.amount, missing);
            const rest = b.insert(part);
            const n = part.amount - (rest ? rest.amount : 0);
            if (n <= 0) break; // its cargo is full: bring what there is
            moved += n;
            if (n >= stack.amount) c.setItem(i, undefined);
            else {
                stack.amount -= n;
                c.setItem(i, stack);
            }
        }
        if (moved && b.watched) boxSound(b.e.dimension, pos);
    }
    // on to the next one, or to its owner with what it has
    e.from.shift();
    nextLeg(e);
}

/** @param {Bubie} b @param {Errand} e */
function bring(b, e) {
    b.setStatus(Status.CARRYING);
    const owner = b.ownerPlayer, t = now();
    if (!owner || !owner.isValid || owner.dimension.id !== b.e.dimension.id) {
        if (b.mover.busy) b.mover.stop();
        if (t - e.since > WAIT) give(b, "bubie.notice.away");
        return;
    }
    const at = owner.location, block = blockOf(at);
    const got = walk(b, e, block, at, 2.6);
    if (got === "going") {
        if (distSq(b.e.location, at) <= CATCH_UP * CATCH_UP) return;
        // too far behind: it catches up like it does when following
        if (safe(() => owner.isOnGround, false) && b.teleportNear(block)) nextLeg(e);
        return;
    }
    if (got === "lost") {
        if (safe(() => owner.isOnGround, false) && b.teleportNear(block)) return nextLeg(e);
        if (t - e.since > LEG + WAIT) give(b, "bubie.notice.away");
        return;
    }
    b.lookAt({ x: at.x, y: at.y + 1.2, z: at.z });
    const mine = safe(() => owner.getComponent("minecraft:inventory")?.container), inv = b.inv;
    if (!mine || !inv) return;
    let given = 0, name;
    for (let i = 0; i < b.cap && given < e.want; i++) {
        const stack = inv.getItem(i);
        if (!stack || stack.typeId !== e.typeId) continue;
        name ??= stack;
        const part = stack.clone();
        part.amount = Math.min(stack.amount, e.want - given);
        const rest = mine.addItem(part);
        const n = part.amount - (rest ? rest.amount : 0);
        if (n <= 0) break;
        given += n;
        if (n >= stack.amount) inv.setItem(i, undefined);
        else {
            stack.amount -= n;
            inv.setItem(i, stack);
        }
    }
    b.storageVersion++;
    const left = Math.min(e.want - given, b.count(e.typeId));
    const want = e.want;
    cancelErrand(b);
    if (given > 0) {
        b.playGesture(Gesture.CELEBRATE);
        b.voice("bubie.chirp_happy", 0.8);
        safe(() => owner.playSound("random.pop", { volume: 0.5 }));
    } else b.showMood(Face.ERROR, 40);
    if (left > 0) notify(b, tr("bubie.notice.full", given, want), { sound: "bubie.error" });
    else notify(b, tr("bubie.notice.brought", given, want));
}
