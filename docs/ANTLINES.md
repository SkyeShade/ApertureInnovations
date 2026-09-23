# Surface Antlines

Paths are saved graph geometry on exposed block faces. They occupy no blocks. Checkmarks and timers are independent grid components sharing thin holder blocks.

## Controls

| Control | Action |
| --- | --- |
| M | Switch Configure / Draw |
| Right-click in Draw mode | Select start; the next right-click immediately places the route |
| Shift-right-click while drawing | Add a waypoint |
| Backspace | Remove the last waypoint, or cancel the starting point |
| X | Cancel the draft |
| P | Select automatic wiring, Input A/B/C, or Output |
| Ctrl-right-click while drawing | Create an independent anchor instead of joining a wire |
| Right-click in Configure mode | Open the component, junction, or path editor |
| Ctrl-right-click in Configure mode | Edit the graph anchor underneath a surface component |
| Shift-right-click in Configure mode | Use the existing underlying device editor |
| Delete in Configure mode | Delete the picked edge; aim between nodes |
| Place checkmark/timer item | Snap a component to a free 2×2 quadrant |
| Left-click a surface component | Remove only that component and its own connections |
| Empty-hand right-click timer | Add five ticks; crouch to subtract five |

The blue preview is speculative. Finishing validates reach, route, revision, endpoints, and ports on the server, then commits immediately. There is no green confirmation stage or Enter binding. Switching tools/worlds, opening a screen, disconnecting, or inactivity cancels the draft. Concurrent graph edits reject stale drafts.

Starting or ending on a wire splits it into a junction at commit time. Merely crossing a wire does not connect it. Simple face wraps remain continuous lines without junction markers; real branches retain markers.

## Editor

The editor extends the same `MultiToolScreen` used by Large Button. It reuses its panel/header textures, nine-slice button skin and navigation, with paged Antline settings and an interactive preview. It uses actual relay, connection, checkmark and timer textures. Select a connection row, then a semantic input/output role to reassign it. Hover highlights a port and its corresponding connections; selection marks the chosen wire and role. Counts distinguish free and connected roles. Automatic/manual assignment is persisted and shown on hover. Passive junctions and crossover lanes expose conductive groups instead of internal numbers.

Settings use paged, bounded controls. Apply commits the detached edit; Cancel/Escape discards it. Preview switches between steady idle and active states. There is no pulsing setting.

## Ports and redstone

Automatic selection follows endpoint capabilities and picks the next free gate input. Sink-first drawing works. Gate inputs remain independent. The existing three-input capacity is retained: two wired XOR inputs give 00=0, 01=1, 10=1, 11=0; an optional third input keeps parity behavior.

Passive groups propagate without distance attenuation or delay per segment. Vanilla contacts are digital: positive power becomes strength 15. Threshold/inversion semantics and the legacy timer analog configuration remain readable; transport and native outputs normalize positive values to 15. Matching channels determine conduction independently of appearance.

Vanilla I/O is explicitly configured using **Redstone I/O** on a graph node or surface component:
- **None** (new-component default): no vanilla input or output.
- **Redstone Input**: samples the backing block and the emitter on that face, injecting digital power.
- **Redstone Output**: exposes strength 15 on the configured receiving face while powered.

Ordinary segments never exchange redstone, even across powered blocks, lamps or pistons. To add an I/O position midway along a route, start/finish a connection there to make a junction, then configure that junction. Named device ports still carry Antline signals independently of vanilla I/O. Large Buttons and Button Pedestals expose an automatic, source-only `signal` port using their existing native output. Attachment cells lie beneath their actual base on the mounting face, including Large Button dummy sections; clicking either master or dummy resolves the same logical source. No redstone-role setup is needed for these button outputs. No combined input/output mode is provided.

Input sampling excludes virtual Antline output and verifies external drivers behind stored dust/diode power, preventing self-latching. Native emitters retain their directional strong-power rules, preventing a mounted torch from being driven back through its attachment. Vanilla owns consumer states and scheduling; Antlines do not manually set lamp/piston/repeater states. Reentrant updates are queued and bounded. Passive loops are collapsed; invalid stateful/non-monotone graph cycles fail closed.

## Surface components and modes

A face has 4×4 Antline cells. A checkmark or timer occupies a 2×2 footprint with cell origin 0, 1, or 2 on either axis (all nine positions). Visual centers are 4, 8, or 12 sixteenths. Up to four components of either kind, including mixtures, share one holder. Occupied-cell overlap is rejected. Each has its own named port, orientation, hitbox, colors, configuration, I/O role, input history and output. Only components configured as inputs sample vanilla power; components on the same backing block necessarily share that block's native input.

| Mode | Components | Behavior |
| --- | --- | --- |
| Countdown | Timer | Rising input starts the captured duration. Output stays on until its deadline. Retrigger optionally restarts on another rising edge. Holding input does not repeatedly restart an expired timer. |
| Follow input | Both | Output follows the settled input. |
| Toggle on trigger | Both | Each rising edge flips a saved latch. Holding input does not flip it again. |

Duration uses ticks (20 per second). Countdown animation and ticking/expiration sounds remain; these are distinct from the removed Antline pulse effect. Follow/toggle timers use the shared checkmark symbol. Colorful Gel edits only the aimed component; crouch edits its active color.

## Grid, chunks, and compatibility

The grid has quarter-block pitch and eighth-block inset: face coordinates 2, 6, 10, 14 in sixteenths. Block edges lie halfway between neighboring dots. Rendering, placement, hitboxes, and routing share coordinates on all six faces. Texture tops follow each component's up direction.

Graph schema remains 1. Existing graph coordinates, IDs, channels, ports, endpoint addresses, and deferred disconnects are retained. Old pulse keys are ignored and omitted when saved. Old explicitly wired endpoints infer one-way Input/Output from their saved port usage; ambiguous bidirectional endpoints default to None and need configuration. No ordinary geometry acquires an I/O role during migration.

Existing standalone checkmark/timer blocks remain readable. Adding another component to their holder or applying the surface editor migrates that holder only. Migration preserves the named `signal` address, colors, timer deadline, latch, and input state. Centered legacy components keep their physical center. Previous large holder entries keep their visual footprint; older compact entries stay compact to avoid overlap or moving saved components.

Surface components now save one `footprint` (origin `SurfacePoint` plus cell width) and orientation, with `footprint_version=2`. Bounds, visual center, occupied cells, and connection port are derived from it. All four occupied grid dots attach to the same logical Trigger / Output port. Each wire retains its selected dot; rotation does not move those cells, and movement preserves the wire’s cell offset within the footprint. Legacy off-grid attachments snap to the nearest occupied dot; connections never use the physical center. Loaded legacy endpoint geometry is repaired to that dot while preserving connection IDs, named ports, settings, and the interior route. Unloaded endpoints wait for their chunk. There is no bulk world scan. New components have stable UUID port names.

The first surface-editor page edits the grid column, row, and orientation. Server validation rejects overlap before changing the component or its wires. Movement is within the supporting face; moving to another block uses remove/re-place.

Holder entries use `surface_components` in chunk block-entity NBT. Unloaded edges fail closed without being deleted. Antline queries do not intentionally load chunks. Deferred disconnects clear the appropriate named input after reload. Legacy physical path registrations/readers remain available. Downgrading after creating or migrating holders is unsupported.

Routing allows eight waypoints and a 64-block route cost, on exposed full faces and supported device surfaces. Arbitrary slopes remain outside scope. Chunk-based subscriptions and server-authoritative actions remain in place.

## Validation

Run `gradlew.bat build runGameTestServer -PantlineGameTests --offline` for unit and server tests.

Run `gradlew.bat runClient -PantlineClientReview --offline` for the isolated real-client review. It creates a world in `run-antline-review`, opens editors, sends visual connection edits through the server, places/cancels routes, and captures screenshots before closing. Test/review fixtures are excluded from production jars.

For the focused grid review, add `-PantlineGridReview` to the client command. It exercises actual item placement, connected port starts, movement/rotation, selection, and occupied-cell previews.

See [connectivity polish notes](antline-connectivity-pass.md), [grid correction notes](antline-grid-pass.md) and [implementation and review notes](antline-editor-pass.md) for results and artifacts.
