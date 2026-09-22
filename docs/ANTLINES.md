# Surface Antlines

New Antlines are saved graph geometry attached to block faces. They place no blocks or block entities. Floors, walls, ceilings, coplanar bends, inner corners and outer corners use the same routing and rendering system.

## MultiTool controls

Default bindings can be changed in Minecraft's Controls menu under **Antline MultiTool**.

| Control | Action |
| --- | --- |
| M | Switch Configure / Draw Antline |
| Right-click in Draw mode | Select start, then request a destination |
| Shift-right-click while drawing | Add an ordered waypoint |
| Enter | Commit the server-approved green preview |
| Backspace | Remove destination, then last waypoint, then start |
| X | Cancel the whole draft |
| P | Cycle automatic port, then ports 0–3 |
| Ctrl-right-click | Create an independent node at the selected location |
| Right-click in Configure mode | Configure the picked graph node or edge |
| Shift-right-click in Configure mode | Configure the physical block/device underneath |
| Delete in Configure mode | Delete the picked edge; aim between nodes |

Blue previews are speculative. Green previews are approved candidates; nothing is persisted until Enter is pressed. Switching away from the tool, changing dimension, disconnecting, opening a screen or letting the session expire cancels the draft. Edits by another player invalidate a pending candidate. Drafts expire after one minute without a placement action.

Starting or ending on an existing edge deliberately splits it into an electrical junction **at commit time**. Merely crossing an edge while routing does not connect it. Ctrl-click prevents that automatic junction. Nodes are preferred over edges during configuration picking. With overlapping independent nodes, configuration currently picks the first closest node; prefer an explicit crossover when both lanes need convenient configuration access.

## Ports and signals

| Node | Port behavior |
| --- | --- |
| Passive junction | All four ports share one conductive group |
| Crossover | 0 ↔ 2 and 1 ↔ 3 are independent groups |
| AND / OR / XOR / threshold | 0, 1, 2 are inputs; 3 is the output |
| Device endpoint | 0 is device input; 3 is device output |

Automatic selection uses output port 3 when starting at a gate/device, and input port 0 at the destination. Use P to wire additional gate inputs or a different crossover lane. To build a gate, finish a wire at the intended gate location, configure that junction, then start the outgoing wire there.

Signal strength is 0–15. Passive components take the maximum source strength with no delay per segment. AND takes the minimum of its wired inputs, OR the maximum, XOR passes the maximum when an odd number of inputs are active, and threshold emits 15 when its maximum input reaches the threshold. Inversion produces `15 - result`. An unavailable wire remains a wired, unpowered gate input.

The server settles combinational logic before delivering device inputs. Passive loops are collapsed. Positive feedback uses a least fixed point recomputed when inputs change. Cycles involving inversion, XOR or a device's input-to-output relationship are electrically faulted; affected paths render red and carry zero. Timers/checkmarks are sampled and transitioned at the device boundary, so chaining stateful devices can introduce device-level tick delays.

Channels are independent of color. Both endpoint nodes and their connecting edge must use the same channel. Changing colors never joins networks. Disable **Use original texture colors** to use custom colors. The channel field accepts resource names such as `aperture_innovations:door_a`. Hover number/text fields for their setting names.

## Devices

- Checkmarks support momentary analog output and a toggle that flips once per settled rising edge. Toggle state and previous input survive reloads.
- Timers default to a timed strength-15 output. Duration is measured in ticks (20 ticks = one second); a running timer retains its captured duration. Retrigger either restarts on a new rising edge or ignores rising edges while running. Holding an input high does not restart an expired timer. Legacy fading analog output remains configurable and is selected when loading old timer data.
- Checkmarks and timers emit vanilla weak power and retain their direct-power behavior. Their existing textures and block entity renderers remain in use. Countdown visuals derive from synchronized start/deadline state.
- Large buttons and pedestal buttons provide source adapters. Vital Apparatus Vents expose a sink adapter. Multiblock addresses resolve to loaded master blocks.
- Vanilla redstone sources, including floor/wall/ceiling levers and buttons, can be sampled. Thin sources are addressed at their supporting surface.

Completely block-free output into arbitrary vanilla blocks is **not implemented**. Use a physical checkmark/timer or a supported mod adapter. No global redstone-query mixin was added.

## Persistence, availability and compatibility

`AntlineData` retains the old SavedData file and legacy records. Its versioned graph section stores a separate graph UUID per dimension, stable node/edge IDs, integer sixteenth-block surface points, ports, channels, style, endpoint addresses and gate settings. Runtime indices, compiled components, live adapters, signal values, drafts and meshes are rebuilt.

The current router snaps to quarter-block positions (including face boundaries), accepts eight waypoints, caps route cost at 64 blocks and expands at most 24,000 states. Preview routing has a smaller 5,000-state budget. It follows exposed full supporting faces; arbitrary slopes and detailed non-cubic surface contours are outside this implementation.

Graph geometry never blocks normal placement. If support is removed, a solid block covers a face, or a required chunk unloads, the affected edge stops conducting without being deleted. Exposed portions remain renderable. Neither simulation nor routing deliberately loads referenced chunks.

Synchronization uses nearby chunk indices, capped at an eight-chunk radius and the server view distance. Initial records and topology changes are sent as per-edge snapshots/upserts/removals; signals are separate bounded batches. This is spatial subscription rather than an exact mirror of Minecraft's per-player chunk-watch list. Clients clear presentation and request a fresh snapshot on world changes. Global dimension revisions conservatively reject conflicting edits, even when another edit was far away.

Legacy physical Antline registrations, block entities, SavedData readers, replacement `fakeState` data, packets and renderers remain available for existing worlds. The legacy item is hidden from the creative tab and cannot place new physical paths. **Automatic legacy conversion is intentionally deferred**: old SavedData alone cannot prove geometry or safe replacement state across unloaded chunks. No legacy block is destroyed or restored by this implementation. The legacy link-list reader was corrected to read the saved links rather than block members.

## Validation

`gradlew.bat build` runs the focused JUnit suite through ModDevGradle's NeoForge unit-test environment, which also loads the mod and catches registration failures. The setup follows [ModDevGradle's JUnit support](https://github.com/neoforged/ModDevGradle#unit-testing-with-junit).

Automated coverage includes graph round-trips, IDs/dimensions, port rejection, passive loops, source removal, maximum aggregation, isolated crossover lanes, gate truth tables, feedback faults, unavailable inputs, explicit edge splitting, draft undo without persistent mutation, six face orientations, corners, waypoints, routing bounds, endpoint transitions, packet codecs and client-cache revisions/resets.

Still requires manual in-game validation:

1. Draw floor → wall → ceiling routes, both corner types, and a waypoint detour. Verify preview alignment, alpha, active pulsing and textures with Sodium/Iris enabled.
2. Connect a vanilla lever or mod button to checkmark/timer endpoints. Exercise toggle, timer expiration/retrigger, redstone dust and comparators.
3. Configure a gate and a crossover with explicit ports; cross unrelated paths without joining them.
4. Place and remove blocks through paths, unload/reload chunks, save/reload the world and move between dimensions.
5. Use two clients to confirm snapshot visibility, conflicting edits and cancellation behavior.
6. Open an old save containing physical Antlines and fake replacement states; verify retained legacy visuals/behavior.

No interactive Minecraft client session or multiplayer playtest was performed during implementation.

## Implementation file inventory

Created files:

- `docs/ANTLINES.md`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/AntlineEndpointResolver.java`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/AntlineEndpointState.java`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/AntlineGraphConfiguration.java`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/AntlinePlacementSession.java`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/AntlineRuntime.java`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/AntlineService.java`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/AntlineSignalEngine.java`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/IAntlineConnectable.java`
- `src/main/java/net/mistersecret312/aperture_innovations/antline/SurfacePathfinder.java`
- `src/main/java/net/mistersecret312/aperture_innovations/blocks/AntlineEndpointShapes.java`
- `src/main/java/net/mistersecret312/aperture_innovations/client/antline/AntlineClientControls.java`
- `src/main/java/net/mistersecret312/aperture_innovations/client/antline/AntlineMeshBuilder.java`
- `src/main/java/net/mistersecret312/aperture_innovations/client/antline/AntlineWorldRenderer.java`
- `src/main/java/net/mistersecret312/aperture_innovations/client/antline/ClientAntlineGraphCache.java`
- `src/main/java/net/mistersecret312/aperture_innovations/client/antline/GraphConfigurationPreview.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/antline/graph/AntlineEdge.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/antline/graph/AntlineEndpointRef.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/antline/graph/AntlineGraph.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/antline/graph/AntlineNode.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/antline/graph/AntlineStyle.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/antline/graph/SurfacePath.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/antline/graph/SurfacePoint.java`
- `src/main/java/net/mistersecret312/aperture_innovations/network/ClientboundAntlineGraphPacket.java`
- `src/main/java/net/mistersecret312/aperture_innovations/network/ServerboundAntlineActionPacket.java`
- `src/test/java/net/mistersecret312/aperture_innovations/antline/AntlineEndpointStateTest.java`
- `src/test/java/net/mistersecret312/aperture_innovations/antline/AntlineGraphTest.java`
- `src/test/java/net/mistersecret312/aperture_innovations/antline/AntlineSynchronizationTest.java`
- `src/test/java/net/mistersecret312/aperture_innovations/antline/SurfacePathfinderTest.java`

Modified files:

- `build.gradle`
- `src/main/java/net/mistersecret312/aperture_innovations/ApertureInnovations.java`
- `src/main/java/net/mistersecret312/aperture_innovations/block_entities/AntlineOutputBlockEntity.java`
- `src/main/java/net/mistersecret312/aperture_innovations/block_entities/AntlineTimerBlockEntity.java`
- `src/main/java/net/mistersecret312/aperture_innovations/blocks/AntlineBlock.java`
- `src/main/java/net/mistersecret312/aperture_innovations/blocks/AntlineOutputBlock.java`
- `src/main/java/net/mistersecret312/aperture_innovations/blocks/AntlineTimerBlock.java`
- `src/main/java/net/mistersecret312/aperture_innovations/client/renderer/antline/AntlineOutputRenderer.java`
- `src/main/java/net/mistersecret312/aperture_innovations/client/renderer/antline/AntlineTimerRenderer.java`
- `src/main/java/net/mistersecret312/aperture_innovations/client/screen/MultiToolScreen.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/AntlineData.java`
- `src/main/java/net/mistersecret312/aperture_innovations/data/antline/Antline.java`
- `src/main/java/net/mistersecret312/aperture_innovations/events/CommonEvents.java`
- `src/main/java/net/mistersecret312/aperture_innovations/init/DataComponentInit.java`
- `src/main/java/net/mistersecret312/aperture_innovations/init/ItemTabInit.java`
- `src/main/java/net/mistersecret312/aperture_innovations/init/MultiToolConfigTypeInit.java`
- `src/main/java/net/mistersecret312/aperture_innovations/init/NetworkInit.java`
- `src/main/java/net/mistersecret312/aperture_innovations/items/MultiToolItem.java`
- `src/main/java/net/mistersecret312/aperture_innovations/multitool/InteractionFactory.java`
- `src/main/java/net/mistersecret312/aperture_innovations/network/ClientPacketHandler.java`
- `src/main/java/net/mistersecret312/aperture_innovations/network/ServerboundMultiToolApplyBlockEntityPacket.java`
- `src/main/resources/assets/aperture_innovations/lang/en_us.json`
