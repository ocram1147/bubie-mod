// What can go wrong while it works: things out of reach, chunks that are not loaded, a chest that is gone.
import assert from "node:assert/strict";
import { test } from "node:test";
import { cfg, K, ItemStack, giveTool, newBubie, newPlayer, sim } from "./helpers.mjs";
const player = newPlayer("S", 0.5, 64, 0.5);
cfg.maxPerPlayer = 64;
const S=(b)=>K.STATUS_KEYS[b.status];
async function setup(x, job, tool, extra=()=>{}) {
  player._loc={x:x-1.5,y:64,z:-1.5}; sim.setBlock(x-1,64,-1,"minecraft:chest",{"minecraft:cardinal_direction":"south"});
  const b=await newBubie(player,x,63,-1); if(tool)giveTool(b,tool); b.setChest([x-1,64,-1]); extra(b); b.setJob(job); b.setMode(K.Mode.WORK); return b;
}
async function watch(b,n){const s={};for(let i=0;i<n;i+=4){await sim.run(4);s[S(b)]=(s[S(b)]??0)+4;}return s;}
test("miner: buried ores nearby do not hide an exposed one", async()=>{
  sim.fill(996,60,-4,1006,60,4,"minecraft:iron_ore"); // y60, under ground (dirt/stone), buried
  sim.fill(1005,64,3,1005,65,3,"minecraft:iron_ore");
  const b=await setup(1000,K.Job.MINER,"minecraft:iron_pickaxe");
  await sim.run(3000);
  assert.equal(sim.block(1005,64,3),"minecraft:air");
});
test("farmer: cut cane nearby does not hide grown cane", async()=>{
  sim.fill(1198,64,1,1204,64,5,"minecraft:reeds");
  sim.fill(1206,64,6,1206,66,6,"minecraft:reeds");
  const b=await setup(1200,K.Job.FARMER);
  await sim.run(3000);
  assert.equal(sim.block(1206,65,6),"minecraft:air");
});
function big(x,z,h){ for(let y=64;y<64+h;y++) for(const [a,c] of [[0,0],[1,0],[0,1],[1,1]]) sim.setBlock(x+a,y,z+c,"minecraft:dark_oak_log",{pillar_axis:"y"});
  for(let a=-2;a<=3;a++)for(let c=-2;c<=3;c++)for(let y=64+h-2;y<=64+h;y++) if(sim.block(x+a,y,z+c)==="minecraft:air") sim.setBlock(x+a,y,z+c,"minecraft:dark_oak_leaves",{persistent_bit:false}); }
for (const h of [5,6,7,8,15,20,24]) test("2x2 tree height "+h, async()=>{
  const X=1400+h*100; big(X+5,3,h);
  const b=await setup(X,K.Job.LUMBERJACK,"minecraft:iron_axe",(b)=>b.give(new ItemStack("minecraft:dark_oak_sapling",8)));
  await sim.run(4000);
  const left=[]; for(let y=64;y<64+h;y++)for(const [a,c] of [[0,0],[1,0],[0,1],[1,1]]) if(/log/.test(sim.block(X+5+a,y,3+c))) left.push([a,y,c].join());
  const sap=[[0,0],[1,0],[0,1],[1,1]].filter(([a,c])=>/sapling/.test(sim.block(X+5+a,64,3+c))).length;
  assert.equal(left.length,0); assert.equal(sap,4);
});
test("guard: a monster it cannot reach does not keep it from the others", async()=>{
  const X=1200;
  sim.fill(X+1,64,1,X+7,68,7,"minecraft:stone"); sim.setBlock(X+4,65,4,"minecraft:air");sim.setBlock(X+4,66,4,"minecraft:air");
  const z1=sim.spawn("minecraft:zombie",{x:X+4.5,y:65,z:4.5});
  const b=await setup(X,K.Job.GUARD,"minecraft:iron_sword");
  await sim.run(40);
  const z2=sim.spawn("minecraft:zombie",{x:X-8.5,y:64,z:-7.5});
  let s=await watch(b,4000);
  assert.ok(!z2.isValid);
});
test("quarry: its chest is taken away, and it does not dig on the other side", async()=>{
  const X=1400;
  const b=await setup(X,K.Job.QUARRY,"minecraft:iron_pickaxe",b=>b.setOption("radius",2));
  const north=()=>{let n=0;for(let x=X-3;x<=X+1;x++)for(let z=-6;z<=-3;z++)for(let y=48;y<=63;y++)if(sim.block(x,y,z)==="minecraft:air")n++;return n;};
  await sim.run(400); const a0=JSON.stringify(b.workArea), n0=north();
  sim.setBlock(X-1,64,-1,"minecraft:air"); const a1=JSON.stringify(b.workArea);
  const s=await watch(b,2000);
  assert.equal(north(),0);
});
test("quarry: an area that is not loaded is not done", async()=>{
  const X=1600; sim.loaded=(x)=>x<X+20;
  const b=await setup(X,K.Job.QUARRY,"minecraft:iron_pickaxe",b=>b.setArea([X+24,62,0,X+26,63,2]));
  const s1=await watch(b,600); sim.loaded=null; const s2=await watch(b,4000);
  let dug=0;for(let x=X+24;x<=X+26;x++)for(let z=0;z<=2;z++)for(let y=62;y<=63;y++)if(sim.block(x,y,z)==="minecraft:air")dug++;
  assert.ok(dug>10);
});
test("quarry: goes from one layer to the next without a rest", async () => {
  const X=1800; const b=await setup(X,K.Job.QUARRY,"minecraft:iron_pickaxe",b=>{b.setArea([X+2,60,0,X+4,63,2]);b.setChest(null);});
  const s=await watch(b,4000);
  assert.equal(s.nothing_to_do??0,0);
  assert.ok(s.done);
});
test("courier: leaves the Stations of others alone", async()=>{
  const X=2000;
  player._loc={x:X+3.5,y:64,z:3.5}; player.hold(new ItemStack("bubie:bubie_station",1));
  sim.placeBlock(player,X+4,64,4,"bubie:bubie_station"); await sim.run(20);
  const { containerAt }=await import("../packs/Bubie_BP/scripts/inv.js");
  const st=containerAt(sim.overworld(),{x:X+4,y:64,z:4}); st?.addItem(new ItemStack("minecraft:redstone",20));
  const b=await setup(X,K.Job.COURIER); b.setHome(null);
  await watch(b,1500);
  assert.equal(st?.count("minecraft:redstone"),20);
});
test("boxed in: it says that it is stuck", async()=>{
  const X=2200; for(let i=0;i<14;i++)sim.setBlock(X-7+i,64,7,"minecraft:iron_ore");
  const b=await setup(X,K.Job.MINER,"minecraft:iron_pickaxe");
  const l=b.e.location; const fx=Math.floor(l.x),fz=Math.floor(l.z);
  for(let dx=-1;dx<=1;dx++)for(let dz=-1;dz<=1;dz++)if(dx||dz)sim.fill(fx+dx,64,fz+dz,fx+dx,66,fz+dz,"minecraft:obsidian");
  const s=await watch(b,4000); assert.ok(s.stuck);
});
test("quarry: chests in the way do not hide the rest of a layer", async()=>{
  const X=2400; sim.fill(X+2,63,0,X+6,63,5,"minecraft:chest"); 
  const b=await setup(X,K.Job.QUARRY,"minecraft:iron_pickaxe",b=>b.setArea([X+2,63,0,X+12,63,5]));
  const s=await watch(b,4000); let left=0;for(let x=X+7;x<=X+12;x++)for(let z=0;z<=5;z++)if(sim.block(x,63,z)!=="minecraft:air")left++;
  assert.equal(left,0);
});
test("rancher: a sheep out of reach does not keep it from the cow", async()=>{
  const X=3000;
  // a sheep on top of a pillar 7 high, in the area (up 5)... use an island across a wide ring of lava instead
  sim.fill(X-20,63,2,X+20,63,7,"minecraft:lava"); 
  const sheep=sim.spawn("minecraft:sheep",{x:X+.5,y:64,z:8.5}); sim.fill(X-20,64,9,X+20,70,9,"minecraft:stone"); sim.fill(X-20,64,2,X-20,70,9,"minecraft:stone"); sim.fill(X+20,64,2,X+20,70,9,"minecraft:stone");
  sim.spawn("minecraft:cow",{x:X-4.5,y:64,z:-4.5});
  player._loc={x:X-1.5,y:64,z:-1.5}; sim.setBlock(X-1,64,0,"minecraft:chest");
  const b=await newBubie(player,X,63,-1); giveTool(b,"minecraft:shears"); b.give(new ItemStack("minecraft:bucket",1)); b.setChest([X-1,64,0]); b.setOption("radius",9); b.setJob(K.Job.RANCHER); b.setMode(K.Mode.WORK);
  const s={};for(let i=0;i<4000;i+=4){await sim.run(4);const k=K.STATUS_KEYS[b.status];s[k]=(s[k]??0)+4;}
  const milk=sim.container(X-1,64,0).count("minecraft:milk_bucket")+b.count("minecraft:milk_bucket");
  assert.equal(milk,1);
});
