// Finding work in an area. The game does the looking (dimension.getBlocks with a filter returns the matching blocks
// closest to the Bubie), a tile of the area at a time, so even a 128-block quarry never costs a tick.
import { BlockTypes, BlockVolume } from "@minecraft/server";
import { clampToWorld } from "./area.js";
import { isLog, isOre } from "./blocks.js";
import { takeScanToken } from "./sched.js";
import { blockAt, distSq } from "./util.js";

const TILE = 32;
/** How many matches beyond the nearest are tried in one go. */
const LOOKS = 128;

/** @type {string[] | null} */ let logs = null;
/** @type {string[] | null} */ let ores = null;

function allTypes() {
    try {
        return BlockTypes.getAll().map((t) => t.id);
    } catch {
        return [];
    }
}

/** @type {Set<string> | null} */ let every = null;

/**
 * The ones of these blocks this version of the game has. One name it does not know makes a whole search throw.
 * @param {string[]} types
 */
export function known(types) {
    if (!every?.size) every = new Set(allTypes());
    const all = every;
    return all.size ? types.filter((t) => !t.startsWith("minecraft:") || all.has(t)) : types;
}

/** Every log, wood, stem and hyphae block in the game, other add-ons' included. */
export function logTypes() {
    if (!logs) logs = allTypes().filter(isLog);
    return logs;
}

/** Every ore block in the game, other add-ons' included (anything named *_ore, and ancient debris). */
export function oreTypes() {
    if (!ores) ores = allTypes().filter(isOre);
    return ores;
}

/**
 * Scans an area for blocks, one tile per call. Layered scans (Quarry, Digger) go a layer at a time from the top.
 */
export class Scanner {
    /** @param {import("./area.js").Area} area @param {boolean} layered */
    constructor(area, layered) {
        this.area = area;
        this.layered = layered;
        this.layer = area.max.y;
        /** @type {{x0: number, z0: number, x1: number, z1: number, y0: number, y1: number}[]} */
        this.tiles = [];
        // pieces of at most 32x32x32 blocks: one native block search each
        const yStep = layered ? 100000 : TILE;
        for (let y = area.max.y; y >= area.min.y; y -= yStep) {
            const y0 = layered ? area.min.y : Math.max(area.min.y, y - yStep + 1);
            for (let x = area.min.x; x <= area.max.x; x += TILE) {
                for (let z = area.min.z; z <= area.max.z; z += TILE) {
                    this.tiles.push({ x0: x, z0: z, x1: Math.min(x + TILE - 1, area.max.x), z1: Math.min(z + TILE - 1, area.max.z), y0, y1: y });
                }
            }
        }
        this.i = 0;
        /** Tiles scanned since the last one that had anything. */
        this.emptyRun = 0;
        this.sawAny = false;
        this.finished = false;
        /** How many of a tile's matches were looked at and turned down, when they are too many for one go. */
        this.skip = 0;
        /** Whether the last tile asked for is not loaded: it is not known to be empty. */
        this.unloaded = false;
        /** The targets of the last look, used up before the area is looked at again. */
        /** @type {import("@minecraft/server").Vector3[]} */ this.cache = [];
        this.cacheAt = 0;
    }

    get tileCount() {
        return this.tiles.length;
    }

    restart() {
        this.layer = this.area.max.y;
        this.i = 0;
        this.emptyRun = 0;
        this.sawAny = false;
        this.finished = false;
        this.skip = 0;
        this.cache = [];
    }

    /**
     * The `count` nearest matching blocks of the next tile, nearest first; an empty list when that tile has none;
     * null when the tick's scan budget is spent (ask again next time).
     * @param {import("@minecraft/server").Dimension} dim
     * @param {import("@minecraft/server").BlockFilter} filter
     * @param {import("@minecraft/server").Vector3} near @param {number} count
     * @param {(pos: import("@minecraft/server").Vector3) => unknown} [accept] when it turns down all of the nearest,
     * the ones further away are looked at too
     * @returns {import("@minecraft/server").Vector3[] | null}
     */
    scanTile(dim, filter, near, count, accept) {
        if (!takeScanToken()) return null;
        this.unloaded = false;
        const t = this.tiles[this.i], tile = this.i;
        this.i = (this.i + 1) % this.tiles.length;
        const box = clampToWorld({
            min: { x: t.x0, y: this.layered ? this.layer : t.y0, z: t.z0 },
            max: { x: t.x1, y: this.layered ? this.layer : t.y1, z: t.z1 },
        }, dim);
        if (box.min.y > box.max.y) return [];
        // a job that goes down layer by layer never comes back to one it took for empty
        if (this.layered && !loaded(dim, box)) {
            this.i = tile;
            this.unloaded = true;
            return [];
        }
        /** @type {import("@minecraft/server").Vector3[]} */
        const out = [];
        const look = { ...filter };
        if (filter.includeTypes) look.includeTypes = known(filter.includeTypes);
        if (filter.excludeTypes) look.excludeTypes = known(filter.excludeTypes);
        if (look.includeTypes?.length === 0) return out;
        try {
            const found = dim.getBlocks(new BlockVolume(box.min, box.max), look, true);
            for (const p of found.getBlockLocationIterator()) out.push({ x: p.x, y: p.y, z: p.z });
        } catch {
            return [];
        }
        const close = nearest(out, near, count);
        if (!accept || out.length <= count || close.some(accept)) {
            this.skip = 0;
            return close;
        }
        const far = nearest(out, near, out.length), from = Math.max(count, this.skip);
        const to = this.layered ? far.length : Math.min(far.length, from + LOOKS);
        /** @type {import("@minecraft/server").Vector3[]} */
        const kept = [];
        for (let i = from; i < to && kept.length < count; i++) if (accept(far[i])) kept.push(far[i]);
        if (kept.length || to >= far.length) {
            this.skip = 0;
            return kept;
        }
        this.skip = to; // the rest of this tile next time
        this.i = tile;
        return null;
    }

    /**
     * Records how a tile went. Returns true when a whole pass over the area found nothing at all.
     * @param {boolean} tileHadTargets
     */
    passDone(tileHadTargets) {
        if (tileHadTargets) {
            this.emptyRun = 0;
            this.sawAny = true;
            return false;
        }
        this.emptyRun++;
        return this.emptyRun >= this.tiles.length;
    }

    /** Layered: moves down a layer. Returns false at the bottom (the area is finished). */
    nextLayer() {
        this.layer--;
        this.cache = [];
        this.emptyRun = 0;
        this.sawAny = false;
        if (this.layer < this.area.min.y) {
            this.finished = true;
            return false;
        }
        return true;
    }
}


/** Whether every chunk a box touches is loaded. @param {import("@minecraft/server").Dimension} dim @param {import("./area.js").Area} box */
function loaded(dim, { min, max }) {
    for (let x = min.x; ; x = Math.min(x + 16, max.x)) {
        for (let z = min.z; ; z = Math.min(z + 16, max.z)) {
            if (!blockAt(dim, { x, y: min.y, z })) return false;
            if (z >= max.z) break;
        }
        if (x >= max.x) break;
    }
    return true;
}

/**
 * The `count` positions nearest to a point, nearest first.
 * @param {import("@minecraft/server").Vector3[]} list @param {import("@minecraft/server").Vector3} near
 * @param {number} count
 */
export function nearest(list, near, count) {
    if (list.length > count * 4) {
        // a long list: sort its distances once, not the positions themselves
        const d = list.map((p) => distSq(p, near));
        const order = d.map((_, i) => i).sort((a, b) => d[a] - d[b]);
        return order.slice(0, count).map((i) => list[i]);
    }
    list.sort((a, b) => distSq(a, near) - distSq(b, near));
    return list.length > count ? list.slice(0, count) : list;
}
