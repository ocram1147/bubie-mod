// What a Bubie does beside its owner in Follow mode, without an area or a chest: a Guard keeps monsters off them, a
// Collector picks up what lies around. Both stay close and come back at once when the owner moves on.
import { Job, Status } from "./const.js";
import { Move } from "./mover.js";
import { blockOf, distSq, now, safe } from "./util.js";

/** @typedef {import("@minecraft/server").Entity} Entity */
/** @typedef {import("@minecraft/server").Player} Player */
/** @typedef {import("./bubie.js").Bubie} Bubie */

const WATCH = 10, LEASH = 14, PICK = 8, LOOK_EVERY = 8, PATIENCE = 160;
/** Left alone: a hit only makes these worse (they are peaceful until someone starts it, or blow up). */
const LEAVE = ["minecraft:creeper", "minecraft:enderman", "minecraft:zombie_pigman", "minecraft:zombified_piglin", "minecraft:warden"];
/** The owner reaches these alone. */
const THEIRS = 1.8;

/** @param {Bubie} b */
const able = (b) => !b.jobLocked && b.hasEnergy;

/** Whether it stands up to monsters instead of running from them, here beside its owner. @param {Bubie} b */
export function protects(b) {
    return b.d.job === Job.GUARD && able(b) && b.health > 5;
}

/** @param {Bubie} b */
export function endEscort(b) {
    if (!b.escort) return;
    b.escort = null;
    b.working = false;
    b.mover.stop();
}

/**
 * One step of it. Returns whether there was something to do (else it simply follows).
 * @param {Bubie} b @param {Player} owner @param {number} dt
 */
export function escortStep(b, owner, dt) {
    const guard = protects(b), collect = b.d.job === Job.COLLECTOR && able(b);
    if (!guard && !collect) {
        endEscort(b);
        return false;
    }
    const t = now();
    const on = b.escort;
    if (on && (!on.target.isValid || t > on.until || distSq(on.target.location, owner.location) > LEASH * LEASH
        || distSq(b.e.location, owner.location) > (LEASH + 4) * (LEASH + 4))) {
        if (on.target.isValid) b.runner.skippedItems.set(on.target.id, t + 200);
        endEscort(b);
    }
    if (!b.escort) {
        if (t < b.escortAt) return false;
        b.escortAt = t + LOOK_EVERY;
        const target = guard ? threatNear(b, owner) : dropNear(b, owner);
        if (!target) return false;
        b.escort = { target, until: t + (guard ? PATIENCE * 2 : PATIENCE) };
        b.following = false;
        b.mover.stop();
    }
    const target = b.escort?.target;
    if (!target) return false;
    if (guard) {
        b.setStatus(Status.GUARDING);
        b.runner.strike(target, dt);
        return true;
    }
    b.setStatus(Status.COLLECTING);
    const here = b.e.location, to = target.location;
    const dx = to.x - here.x, dz = to.z - here.z, dy = to.y - here.y;
    if (dx * dx + dz * dz <= 1.6 * 1.6 && dy > -1.1 && dy < 1.6) {
        if (!b.collect(target)) b.runner.skippedItems.set(target.id, t + 600); // no room for it
        endEscort(b);
        b.escortAt = t;
    } else if (dx * dx + dz * dz < 9 && Math.abs(dy) < 1.5 && !b.mover.busy) {
        b.mover.steerTo(to, 1); // the path ends up to a block short of it
    } else if (b.mover.state === Move.FAILED) {
        b.runner.skippedItems.set(target.id, t + 600);
        endEscort(b);
    } else {
        b.mover.moveTo(blockOf(to), 1, 1.2);
    }
    return true;
}

/** The monster nearest to the owner. @param {Bubie} b @param {Player} owner */
function threatNear(b, owner) {
    const at = owner.location, t = now();
    const found = safe(() => owner.dimension.getEntities({ families: ["monster"], excludeTypes: LEAVE, location: at, maxDistance: WATCH }), []) ?? [];
    return nearestOf(found.filter((e) => Math.abs(e.location.y - at.y) <= 5 && !((b.runner.skippedItems.get(e.id) ?? 0) > t)), at);
}

/** The drop nearest to the Bubie, around the owner but not at their feet. @param {Bubie} b @param {Player} owner */
function dropNear(b, owner) {
    if (!b.hasFreeSlot) return undefined;
    const at = owner.location, t = now();
    const found = safe(() => owner.dimension.getEntities({ type: "minecraft:item", location: at, maxDistance: PICK }), []) ?? [];
    return nearestOf(found.filter((e) => {
        const l = e.location;
        return Math.abs(l.y - at.y) <= 3 && distSq(l, at) > THEIRS * THEIRS && !((b.runner.skippedItems.get(e.id) ?? 0) > t);
    }), b.e.location);
}

/** @param {Entity[]} list @param {import("@minecraft/server").Vector3} at */
function nearestOf(list, at) {
    /** @type {Entity | undefined} */ let best;
    let bestD = Infinity;
    for (const e of list) {
        const d = distSq(e.location, at);
        if (d < bestD) {
            bestD = d;
            best = e;
        }
    }
    return best;
}
