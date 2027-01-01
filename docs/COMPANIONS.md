# Bubie 3.2.0-beta.2 — mobile companions

Minecraft 1.21.1 with NeoForge 21.1.265. Install the matching preview on client and server in place of the previous Bubie jar. Keep a world backup. No save migration or new dependencies are required by this change.

## Using companions

Choose Guard or Collector, then select Follow. Neither needs a chest, station or marked area. Existing Work assignments retain their fixed area. Stay cancels the mobile activity. The existing manual delivery command takes priority.

- Guard watches for visible hostile mobs near the owner, including while standing still. Recent attackers have priority over mobs targeting the owner or robot. The guard skips creepers, allies and invisible mobs. It looks within 12 blocks and disengages beyond 16. Keep its battery charged and equip a weapon. The Program Chip requirement still applies when enabled by the server.
- Collector retrieves available drops within six blocks of the owner. If too far away, it follows the owner first. A full inventory stops active retrieval. Reserved drops belonging to another player are skipped. Existing automatic pickup and magnet behavior remain available.
- Both companions abandon stalled paths and use the existing navigation system. At or below one quarter health they pause these tasks so escape can take priority.

## Remaining checks

Test combat while sprinting, mixed modded mobs, owner dimension changes, low battery, full inventories, controller bindings and two players with different pickup permissions. The radar and notifications from beta.1 still need client visual checks. Quantity orders and automatic stock targets are separate future features.
