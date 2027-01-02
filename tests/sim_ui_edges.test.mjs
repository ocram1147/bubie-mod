// What can go wrong around the menus: long pauses, two players at once, settings changed under a Bubie.
import assert from "node:assert/strict";
import { test } from "node:test";
import { buttonOf, K, ItemStack, bubies, cfg, newBubie, newPlayer, sim } from "./helpers.mjs";
import { ActionFormData, ModalFormData } from "./sim/server-ui.mjs";
const { openBubieMenu } = await import("../packs/Bubie_BP/scripts/menu.js");
const ui = await import("../packs/Bubie_BP/scripts/ui.js");
const { SCREENS } = await import("../packs/Bubie_BP/scripts/screens.js");
const { stationAt, dismantle } = await import("../packs/Bubie_BP/scripts/station.js");
const player = newPlayer("A", 98.5, 64, 98.5);
const b = await newBubie(player, 100, 63, 100);
b.setMode(K.Mode.STAY);
const mine = player._inv;
const clear = () => { for (let i = 0; i < 36; i++) mine.setItem(i, undefined); };
/** answers each form with a step; a step may wait */
async function script(open, steps) {
    const A = ActionFormData.prototype.show, M = ModalFormData.prototype.show;
    const shown = [];
    const h = async function () { shown.push(this); const s = steps.shift(); const r = s ? await s(this) : undefined;
        return r ? { canceled: false, ...r } : { canceled: true, cancelationReason: "UserClosed" }; };
    ActionFormData.prototype.show = h; ModalFormData.prototype.show = h;
    try { await open(); } finally { ActionFormData.prototype.show = A; ModalFormData.prototype.show = M; }
    return shown;
}
const press = (n, before) => async (f) => { if (before) await before(); const s = Object.keys(SCREENS).find((k) => String(f.titleText).startsWith(SCREENS[k].title)); return { selection: SCREENS[s].entries[n] }; };

test("zone: camera after a 5 min pause", async () => {
    b.setArea([95, 63, 95, 103, 68, 103]);
    await script(() => openBubieMenu(player, b, "area"), [press("show"), press("go_up", () => sim.run(6020)), press("save")]);
    await sim.run(100);
    assert.equal(player._camera, null);
});
test("zone: control, no pause", async () => {
    player.camera.clear();
    await script(() => openBubieMenu(player, b, "area"), [press("show"), press("go_up"), press("save")]);
    assert.equal(player._camera, null);
});
const st = async () => { sim.placeBlock(player, 103, 64, 101, "bubie:bubie_station"); await sim.run(2); return stationAt(sim.overworld(), { x: 103, y: 64, z: 101 }); };
const fuelBtn = (f) => ({ selection: buttonOf(f, "bubie.m.l.fuel") });
const red = () => mine.count("minecraft:redstone") + 9 * mine.count("minecraft:redstone_block") + sim.overworld().getEntities({ type: "minecraft:item" }).map((e) => e._item).reduce((n, i) => n + (i.typeId === "minecraft:redstone" ? i.amount : i.typeId === "minecraft:redstone_block" ? 9 * i.amount : 0), 0);
test("station fuel: only blocks, slider left at its default", async () => {
    clear(); const s = await st(); mine.setItem(9, new ItemStack("minecraft:redstone_block", 5)); b.energy = b.maxEnergy;
    await script(() => ui.openStationMenu(player, s), [fuelBtn, (f) => ({ formValues: [f.fields[0].defaultValue] })]);
    assert.ok(s.fuel > 0);
});
test("station fuel: two players fill at once", async () => {
    clear(); const s = stationAt(sim.overworld(), { x: 103, y: 64, z: 101 }); s.fuel = 500; b.energy = b.maxEnergy;
    mine.setItem(9, new ItemStack("minecraft:redstone", 64)); const before = red() + s.fuel;
    await script(() => ui.openStationMenu(player, s), [fuelBtn, async (f) => { s.fuel = 576; return { formValues: [64] }; }]);
    assert.equal(red() + s.fuel, before + 76);
});
test("station fuel: the Station is taken away meanwhile", async () => {
    clear(); const s = stationAt(sim.overworld(), { x: 103, y: 64, z: 101 }); s.fuel = 0;
    mine.setItem(9, new ItemStack("minecraft:redstone_block", 64)); const before = red();
    await script(() => ui.openStationMenu(player, s), [fuelBtn, async (f) => { dismantle(s, true, true); await sim.run(3); return { formValues: [576] }; }]);
    assert.equal(red(), before);
});
test("battery size made smaller: a resting Bubie", async () => {
    sim.problems.length = 0; b.energy = b.maxEnergy; const was = cfg.maxEnergy; cfg.maxEnergy = 24000;
    b.setMode(K.Mode.STAY); await sim.run(200);
    let f; await script(() => openBubieMenu(player, b), [(x) => { f = x; }]);
    cfg.maxEnergy = was;
    assert.deepEqual(sim.problems, []);
});
test("switch on at the limit right after it shut down", async () => {
    cfg.maxPerPlayer = 1; b.setMode(K.Mode.STAY); await sim.run(60);
    b.shutDown(); await sim.run(30);
    await script(() => openBubieMenu(player, b), [(f) => ({ selection: buttonOf(f, "bubie.m.l.power") })]);
    cfg.maxPerPlayer = 12;
    assert.equal(b.d.off, false);
});
test("nearest chest at the bottom of the world", async () => {
    if (b.d.off) { b.startBoot(); await sim.run(60); }
    sim.problems.length = 0;
    sim.fill(95, -63, 95, 105, -58, 105, "minecraft:air"); sim.setBlock(101, -61, 100, "minecraft:chest");
    for (let x = 95; x < 106; x++) for (let z = 95; z < 106; z++) sim.setBlock(x, -62, z, "minecraft:stone");
    b.e._loc = { x: 100.5, y: -61, z: 100.5 }; 
    assert.ok(ui.nearestContainer(b));
});
test("touch: a tap on a Bubie arrives as a hit and opens its menu once; a mouse hit and a Dummy's do not", async () => {
    clear();
    const b = await newBubie(player, 110, 63, 110);
    await sim.run(100); // it has booted
    const hits = async (mode, n = 3) => {
        await sim.run(10);
        player._inputMode = mode;
        sim.forms.length = 0;
        for (let i = 0; i < n; i++) sim.hit(player, b.e); // a held finger hits again and again
        await sim.run(3);
        return sim.forms.length;
    };
    assert.equal(await hits("Touch"), 1, "its menu, once");
    assert.equal(await hits("KeyboardAndMouse"), 0, "a punch stays a punch");
    player.isSneaking = true;
    assert.equal(await hits("Touch"), 1, "the list of extras");
    player.isSneaking = false;
    const job = b.d.job;
    b.setJob(K.Job.DUMMY);
    b.setMode(K.Mode.WORK);
    assert.equal(await hits("Touch"), 0, "a Dummy is there to be hit");
    b.setJob(job);
    player._inputMode = "KeyboardAndMouse";
});
test("look being tried on is already saved when the game stops", async () => {
    b.e._loc = { x: 100.5, y: 64, z: 100.5 }; b.d.look.shell = 0; b.save();
    let stop; const at = new Promise((r) => (stop = r));
    const never = () => { stop(); return new Promise(() => {}); };
    script(() => openBubieMenu(player, b), [press("edit"), press("shell4"), never]); await at;
    assert.equal(JSON.parse(b.e.getDynamicProperty("bubie:d")).look.shell, 0);
});
