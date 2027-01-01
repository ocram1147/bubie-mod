# Bubie 3.2.0-beta.2 — mobile companions

Minecraft 1.21.1 with NeoForge 21.1.265. Install the matching preview on client and server in place of the previous Bubie jar. Keep a world backup. No save migration or new dependencies are required by this change.

## Using companions

Choose Guard or Collector, then select Follow. Neither needs a chest, station or marked area. Existing Work assignments retain their fixed area. Stay cancels the mobile activity. The existing manual delivery command takes priority.

- Guard watches for visible hostile mobs near the owner, including while standing still. Recent attackers have priority over mobs targeting the owner or robot. The guard skips creepers, allies and invisible mobs. It looks within 12 blocks and disengages beyond 16. Keep its battery charged and equip a weapon. The Program Chip requirement still applies when enabled by the server.
- Collector retrieves available drops within six blocks of the owner. If too far away, it follows the owner first. A full inventory stops active retrieval. Reserved drops belonging to another player are skipped. Existing automatic pickup and magnet behavior remain available.
- Both companions abandon stalled paths and use the existing navigation system. At or below one quarter health they pause these tasks so escape can take priority.

## Remaining checks

Test combat while sprinting, mixed modded mobs, owner dimension changes, low battery, full inventories, controller bindings and two players with different pickup permissions. The radar and notifications from beta.1 still need client visual checks. Quantity orders and automatic stock targets are separate future features.

# 3.2.0-beta.8: a workshop that restocks itself

Use matching builds on the client and server (network protocol 6). Saved orders keep working and keep their old behavior: the minimum is off until you set it.

- **Shared deficit.** Couriers that keep the same chest in stock count what the others already carry to it, including either half of a double chest and overlapping filters. The largest target wins, targets are never added up. Cargo stops counting when its Courier is paused, out of energy, unloaded or has come no closer for ten seconds.
- **Fuller trips.** A combined total loads up to five stacks per trip, as separate quantities already did.
- **Minimum.** With Keep in stock and one total, set a minimum below the target to refill in batches. With 224 and 256 it waits at 225, and from 224 it fills up to 256.
- **Clearer toasts.** A delivery to another player tells the owner what was delivered and to whom, and tells that player who sent it.
- **On its way.** The player waiting for a delivery sees what is coming and about when it arrives.
- **Clear stops.** A delivery that stops names the end of the route that needs you, what the Bubie still carries and what to do. The history tells each stop once.
- **Work before chat.** Bubies only chat after five seconds with nothing to do. A job ends the chat at once, and in a group one pair talks at a time.
- **Ores out of reach.** Miners and Quarries pass over ores that no pickaxe in their hand, storage or chest can harvest, instead of walking to the chest and back. They never destroy such an ore to get past it. When done they say that ore was left, and go back for it once a better pickaxe is there.
- **No lost cargo.** A Courier takes only what fits in its storage. Before, what a furnace would not take back was lost when its storage was nearly full.

A Courier that was held up can arrive with more than is missing. It keeps the surplus for the next refill. Routes do not check land claims yet.
