// Beside its owner without an area: the Guard protects, the Collector picks up; and "Bring me".
import assert from "node:assert/strict";
import { test } from "node:test";
import { K, ItemStack, assertClean, buttonOf, giveTool, newBubie, newPlayer, sim, until } from "./helpers.mjs";

const ui = await import("../packs/Bubie_BP/scripts/ui.js");
const { startErrand, stockAround } = await import("../packs/Bubie_BP/scripts/errand.js");
const player = newPlayer("ocram1147", 0.5, 64, 0.5);
const near = (b, d) => Math.hypot(b.e.location.x - player.location.x, b.e.location.z - player.location.z) <= d;
const textOf = (m) => JSON.stringify(m ?? "");
const fillChest = (x, y, z, ...stacks) => {
    sim.setBlock(x, y, z, "minecraft:chest");
    const c = player.dimension.getBlock({ x, y, z }).getComponent("minecraft:inventory").container;
    for (const [id, n] of stacks) c.addItem(new ItemStack("minecraft:" + id, n));
    return c;
};
const count = (c, id) => {
    let n = 0;
    for (let i = 0; i < c.size; i++) if (c.getItem(i)?.typeId === "minecraft:" + id) n += c.getItem(i).amount;
    return n;
};

test("guard in Follow mode: fights what comes near its owner, leaves peaceful ones alone, then follows again", async () => {
    player._loc = { x: 100.5, y: 64, z: 100.5 };
    const b = await newBubie(player, 102, 63, 100);
    giveTool(b, "minecraft:iron_sword");
    b.setJob(K.Job.GUARD);
    b.setMode(K.Mode.FOLLOW);
    const enderman = sim.spawn("minecraft:enderman", { x: 104.5, y: 64, z: 96.5 });
    const creeper = sim.spawn("minecraft:creeper", { x: 97.5, y: 64, z: 103.5 });
    await sim.run(60);
    assert.equal(b.status, K.Status.FOLLOWING);
    const zombie = sim.spawn("minecraft:zombie", { x: 106.5, y: 64, z: 103.5 });
    await until(() => !zombie.isValid, 600, "the zombie is dealt with");
    assert.ok(enderman.isValid && creeper.isValid, "the others were left alone");
    enderman.remove(), creeper.remove();
    // the owner walks off in the middle of a fight: it lets go and comes along
    const far = sim.spawn("minecraft:zombie", { x: 100.5, y: 64, z: 108.5 });
    await sim.run(12);
    assert.equal(b.status, K.Status.GUARDING);
    player._loc = { x: 130.5, y: 64, z: 100.5 };
    player.isOnGround = true;
    await until(() => near(b, 5), 600, "it caught up");
    assert.equal(b.status, K.Status.FOLLOWING);
    if (far.isValid) far.remove();
    b.e.remove();
    assertClean("after the escort");
});

test("collector in Follow mode: picks up what lies around its owner", async () => {
    player._loc = { x: 200.5, y: 64, z: 200.5 };
    const b = await newBubie(player, 202, 63, 200);
    b.setJob(K.Job.COLLECTOR);
    b.setMode(K.Mode.FOLLOW);
    player.dimension.spawnItem(new ItemStack("minecraft:cobblestone", 20), { x: 205.5, y: 64, z: 203.5 });
    player.dimension.spawnItem(new ItemStack("minecraft:feather", 3), { x: 196.5, y: 64, z: 198.5 });
    await until(() => b.count("minecraft:cobblestone") === 20 && b.count("minecraft:feather") === 3, 600, "both picked up");
    b.e.remove();
    assertClean("after the drops");
});

test("bring me: takes exactly what was asked from the chests around, in any mode, and goes back to what it did", async () => {
    player._loc = { x: 300.5, y: 64, z: 300.5 };
    const b = await newBubie(player, 302, 63, 300);
    const one = fillChest(306, 64, 300, ["coal", 30], ["oak_log", 5]), two = fillChest(306, 64, 306, ["coal", 40]);
    b.setMode(K.Mode.STAY);
    const stock = stockAround(b).find((s) => s.stack.typeId === "minecraft:coal");
    assert.equal(stock.count, 70);
    // through the menu: the item, then everything
    const steps = ["bubie.m.l.bring", "item.coal.name"];
    let last;
    sim.onForm = (_p, form) => {
        last = form;
        return steps.length ? { selection: buttonOf(form, steps.shift()) } : undefined;
    };
    await ui.moreMenu(player, b);
    sim.onForm = null;
    assert.ok(textOf(last.buttons).includes("x64"), "it offers a stack");
    startErrand(b, "minecraft:coal", 50);
    await until(() => !b.errand, 1200, "delivered");
    assert.equal(player._inv.count("minecraft:coal"), 50);
    assert.equal(count(one, "coal") + count(two, "coal") + b.count("minecraft:coal"), 20, "nothing lost, nothing doubled");
    assert.equal(b.count("minecraft:coal"), 0);
    assert.ok(textOf(player.actionbar).includes("bubie.notice.brought"), textOf(player.actionbar));
    assert.equal(b.d.mode, K.Mode.STAY);
    await sim.run(20);
    assert.equal(b.status, K.Status.STAYING);
    // the owner has room for a part only
    const inv = player._inv;
    for (let i = 0; i < inv.size; i++) if (!inv.getItem(i)) inv.setItem(i, new ItemStack("minecraft:stone", 64));
    startErrand(b, "minecraft:coal", 20);
    await until(() => !b.errand, 1200, "it gave what fitted");
    assert.equal(player._inv.count("minecraft:coal"), 64);
    assert.equal(b.count("minecraft:coal"), 6, "the rest stays with it");
    await sim.run(80);
    assert.ok(textOf(player.actionbar).includes("bubie.notice.full"), textOf(player.actionbar));
    for (let i = 0; i < inv.size; i++) inv.setItem(i, undefined);
    // somebody empties the chest before it gets there
    startErrand(b, "minecraft:oak_log", 5);
    for (let i = 0; i < one.size; i++) one.setItem(i, undefined);
    await until(() => !b.errand, 1200, "it gave up");
    await sim.run(80);
    assert.ok(textOf(player.actionbar).includes("bubie.notice.gone"), textOf(player.actionbar));
    // a change of mind
    startErrand(b, "minecraft:coal", 6);
    b.setMode(K.Mode.FOLLOW);
    assert.equal(b.errand, null);
    b.e.remove();
    assertClean("after the orders");
});

test("notices: lasting trouble is told once, with what to do; switched off, not at all", async () => {
    player._loc = { x: 400.5, y: 64, z: 400.5 };
    const b = await newBubie(player, 402, 63, 400);
    const { setCards } = await import("../packs/Bubie_BP/scripts/cards.js");
    const { setNotices } = await import("../packs/Bubie_BP/scripts/notices.js");
    setCards(player, "never");
    player._rot = { x: 0, y: 90 }; // looking the other way
    b.setJob(K.Job.DIGGER);
    b.setMode(K.Mode.WORK);
    const told = [];
    const seen = async (ticks) => {
        for (let t = 0; t < ticks; t += 10) {
            await sim.run(10);
            const s = textOf(player.actionbar);
            if (s.includes("bubie.m.fix.") && told.at(-1) !== s) told.push(s);
        }
    };
    await seen(400);
    assert.ok(b.problem, K.STATUS_KEYS[b.status]);
    assert.equal(told.length, 1, told.join());
    player.actionbar = "";
    told.length = 0;
    await seen(600);
    assert.equal(told.length, 0, "not again");
    setNotices(player, false);
    b.trouble.told.clear();
    await seen(300);
    assert.equal(told.length, 0, "switched off");
    b.e.remove();
    assertClean("after the notices");
});
