// What can go wrong with what a Bubie keeps: other dimensions, a reopened world, full cargo, two players at once.
import assert from "node:assert/strict";
import { test } from "node:test";
import { buttonOf, K, ItemStack, bubies, cfg, newBubie, newPlayer, sim, until } from "./helpers.mjs";
import { world } from "./sim/server.mjs";
const { stationAt } = await import("../packs/Bubie_BP/scripts/station.js");
const ui = await import("../packs/Bubie_BP/scripts/ui.js");
const items = await import("../packs/Bubie_BP/scripts/items.js");
const errand = await import("../packs/Bubie_BP/scripts/errand.js");
const dim = sim.overworld();
const P = newPlayer("A", 98.5, 64, 98.5), Q = newPlayer("B", 99.5, 64, 97.5);
const red = (p) => p._inv.count("minecraft:redstone") + 9 * p._inv.count("minecraft:redstone_block");
const ground = (x, z, r = 8) => dim.getEntities({ type: "minecraft:item", location: { x, y: 64, z }, maxDistance: r }).map((e) => e._item);
const dust = (l) => l.reduce((n, s) => n + (s.typeId === "minecraft:redstone" ? s.amount : s.typeId === "minecraft:redstone_block" ? 9 * s.amount : 0), 0);

// first: the saved sightings are read once, when they are first asked for
test("tracker after the world is reopened", async () => {
    const R = newPlayer("R", 5000.5, 64, 5000.5);
    world.setDynamicProperty("bubie:reg:" + R.id, JSON.stringify({ u1: { n: "Longe", dim: dim.id, p: [300, 64, 300], hd: dim.id, h: [301, 64, 300], m: 4, s: 3, e: 80, off: false, id: "x", g: 0 } }));
    sim.forms.length = 0;
    await ui.openTracker(R, { dim: dim.id, pos: { x: 301, y: 64, z: 300 } });
    const t = JSON.stringify(sim.forms.at(-1));
    const { countOn } = await import("../packs/Bubie_BP/scripts/registry.js"); countOn(R.id);
    await ui.openTracker(R, { dim: dim.id, pos: { x: 301, y: 64, z: 300 } });
    assert.ok(t.includes("Longe"));
});
test("smelting chip + full cargo next to raw iron", async () => {
    const b = await newBubie(P, 101, 63, 100);
    for (let i = 0; i < b.cap; i++) b.e._inv.setItem(i, new ItemStack("minecraft:dirt", 64));
    b.setEnergy(48000);
    dim.spawnItem(new ItemStack("minecraft:raw_iron", 64), b.e.location);
    await sim.run(100);
    b.installChip("smelting");
    const before = b.energy;
    await sim.run(200);
    assert.ok(before - b.energy < 1000, "battery drained by nothing");
});
test("two players fuel one Station", async () => {
    sim.placeBlock(P, 100, 64, 90, "bubie:bubie_station"); await sim.run(2);
    P._loc = { x: 99.5, y: 64, z: 89.5 }; Q._loc = { x: 101.5, y: 64, z: 89.5 };
    const s = stationAt(dim, { x: 100, y: 64, z: 90 });
    for (const p of [P, Q]) { p.hold(undefined); for (let i = 0; i < 9; i++) p._inv.addItem(new ItemStack("minecraft:redstone", 64)); }
    const total = red(P) + red(Q);
    // P's amount form is open while Q does the whole thing
    const fu = new Set();
    sim.onForm = (p, f) => { if (f.kind === "modal") return { formValues: [400] }; if (fu.has(p)) return undefined; fu.add(p); return { selection: buttonOf(f, "bubie.m.l.fuel") }; };
    const a = ui.openStationMenu(P, s), c = ui.openStationMenu(Q, s);
    await Promise.all([a, c]); sim.onForm = null;
    assert.equal(red(P) + red(Q) + s.fuel + dust(ground(100, 90)), total);
});
test("Station picked up by B while A has the fuel form open", async () => {
    sim.placeBlock(P, 200, 64, 90, "bubie:bubie_station"); await sim.run(2);
    P._loc = { x: 199.5, y: 64, z: 89.5 };
    const s = stationAt(dim, { x: 200, y: 64, z: 90 });
    P._inv._slots.fill(undefined); for (let i = 0; i < 9; i++) P._inv.addItem(new ItemStack("minecraft:redstone", 64));
    let first = true;
    const { dismantle } = await import("../packs/Bubie_BP/scripts/station.js");
    sim.onForm = (p, f) => { if (f.kind === "modal") { dismantle(s, true, true); s.e._gone(); return { formValues: [400] }; } if (!first) return undefined; first = false; return { selection: buttonOf(f, "bubie.m.l.fuel") }; };
    await ui.openStationMenu(P, s); sim.onForm = null;
    assert.equal(red(P) + dust(ground(200, 90)), 576);
});
test("call/stop while delivering", async () => {
    P._loc = { x: 398.5, y: 64, z: 398.5 }; P._inv._slots.fill(undefined);
    const b = await newBubie(P, 400, 63, 399);
    sim.setBlock(430, 64, 399, "minecraft:chest"); b.setChest([430, 64, 399]);
    b.setMode(K.Mode.STAY); b.give(new ItemStack("minecraft:dirt", 5));
    b.runner.startOneShotDeposit(); await sim.run(20);
    b.setMode(K.Mode.FOLLOW); await sim.run(100);
    const moved = b.e.location.x;
    b.shutDown(); await sim.run(60); b.startBoot(); await sim.run(80);
    assert.ok(moved < 405);
});
test("27-slot Bubie packed and placed", async () => {
    const { Container } = await import("./sim/server.mjs");
    P._loc = { x: 498.5, y: 64, z: 498.5 }; P._inv._slots.fill(undefined);
    let b = await newBubie(P, 500, 63, 499);
    b.e._inv = new Container(27); b._inv = undefined; b.d.wide = false; b.d.drive = "ssd"; b.save();
    items.packUp(b, P); await sim.run(10);
    await sim.tapBlock(P, 500, 63, 499, "Up"); await sim.run(80);
    b = [...bubies.values()].at(-1);
    b.setMode(K.Mode.STAY);
    for (let i = 0; i < 30; i++) b.e._inv.setItem(i, new ItemStack("minecraft:dirt", 64));
    const e = sim.reload(sim.unload(b.e)); await sim.run(30);
    b = bubies.get(e.id);
    assert.equal(b.tool, undefined);
});
test("dust worth more than the battery", async () => {
    P._loc = { x: 598.5, y: 64, z: 598.5 }; P._inv._slots.fill(undefined);
    const b = await newBubie(P, 600, 63, 599);
    const r = cfg.redstoneEnergy; cfg.redstoneEnergy = 72000;
    b.setEnergy(0); b.d.fuel = 50; await sim.run(200); cfg.redstoneEnergy = r;
    assert.ok(b.energy > 0);
});
test("void, owner away, a roof over the Station", async () => {
    const G = newPlayer("G", 698.5, 64, 698.5); const b = await newBubie(G, 700, 63, 699);
    sim.setBlock(702, 64, 700, "bubie:bubie_station"); sim.fill(701, 65, 699, 703, 67, 701, "minecraft:stone");
    b.setHome([702, 64, 700]); b.setMode(K.Mode.STAY); sim.removePlayer(G);
    b.e._loc = { x: 720.5, y: -75, z: 720.5 };
    const seen = []; for (let i = 0; i < 20; i++) { await sim.run(1); const l = b.e.location; if (l.y > 0) { seen.push([l.x, l.y, l.z, sim.block(Math.floor(l.x), Math.floor(l.y), Math.floor(l.z))]); break; } }
    assert.equal(seen[0][3], "minecraft:air");
});
test("packed in one dimension, placed in another", async () => {
    const H = newPlayer("H", 798.5, 64, 798.5); let b = await newBubie(H, 800, 63, 799);
    sim.setBlock(799, 64, 799, "minecraft:chest");
    b.setTool(new ItemStack("minecraft:iron_shovel", 1)); b.setChest([799, 64, 799]); b.setArea([802, 62, 800, 805, 63, 803]);
    b.setJob(K.Job.QUARRY); b.setMode(K.Mode.WORK);
    items.packUp(b, H); await sim.run(5);
    const slot = H._inv._slots.findIndex((s) => s?.typeId === "bubie:bubie"); H.selectedSlotIndex = slot;
    const nether = world.getDimension("nether"); H.teleport({ x: 798.5, y: 64, z: 798.5 }, { dimension: nether });
    items.placeBubie(H, nether.getBlock({ x: 800, y: 63, z: 799 }), "Up"); await sim.run(60);
    b = [...bubies.values()].at(-1); b.setTool(new ItemStack("minecraft:iron_pickaxe", 1));
    let gone = 0; await sim.run(3000);
    for (let x = 802; x <= 805; x++) for (let z = 800; z <= 803; z++) for (const y of [62, 63]) if (nether.getBlock({ x, y, z }).isAir) gone++;
    assert.equal(gone, 0);
});
test("two hits on one Station in the same tick", async () => {
    sim.placeBlock(P, 900, 64, 90, "bubie:bubie_station"); await sim.run(2);
    const s = stationAt(dim, { x: 900, y: 64, z: 90 }); const { addFuel } = await import("../packs/Bubie_BP/scripts/station.js"); addFuel(s, 18);
    for (const p of [P, Q]) { p.selectedSlotIndex = 0; p.hold(new ItemStack("minecraft:iron_pickaxe", 1)); }
    sim.hit(P, s.e); sim.hit(Q, s.e); await sim.run(3);
    const g = ground(900, 90);
    assert.equal(dust(g), 18);
    assert.equal(g.filter((i) => i.typeId === "bubie:bubie_station").length, 1);
});
