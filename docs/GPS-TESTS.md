# Wireless Station GPS and cargo notices

Local NeoForge 1.21.1 preview for Bubie 3.2.0-beta.1. Use matching builds on the client and server. Replace the previous Bubie jar only in a separate test profile. Never install both at once. The preview does not change saved jobs or add resource goals.

## In-game checks

1. Link two robots with different casing colors, eyes and mouths to the same station. Rename them Ronaldinha and Bubão. Link and open the handheld Wireless Station. The list, camera, information and fuel controls should still work.
2. Select GPS. North is up. The white square indicates the player. A small gold point anchors each portrait. Move both robots onto one block and verify that both heads remain selectable. Scroll to zoom between 16 and 1024 blocks. A plus marks a head beyond the outer ring. Hover for distance, energy, status and coordinates. Click to open the existing information panel.
3. Unload a robot on the client. Hover should indicate last known position. Robots in other dimensions belong in the list only. Unloaded terrain remains blank. Check the map at GUI scales 2 and 3.
4. Put 21 and 13 coal in separate storage slots, plus 8 charcoal. Use the existing delivery control while linked to a valid destination. Verify that only the owner sees the face, name, coal icon, 34 and a plus indicating other cargo. This reports departure, never successful insertion.
5. Test an empty load, a full destination, disconnected owner, tools retained by a job, redstone refueling and a very long name. For automatic deposits the destination must be at least eight blocks away and the automatic notice cooldown is 60 seconds per robot. Manual requests skip the cooldown.
6. Check both English and Brazilian Portuguese with the pack minimap and other vanilla toasts active. Verify the portrait against the robot editor. The client uses Minecraft's existing recipe toast sprite and item renderer.

Both local server runs passed all 136 required tests. PerfGameTests reported 175.8 and 206.2 microseconds per Bubie per tick, above the 150 microsecond project target but below the 500 microsecond test threshold. A separate Minecraft instance was running. Repeat on an idle host with the unmodified 3.1.0 build as a control. Visual and multiplayer checks are pending.
