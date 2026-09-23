# Antline reliability pass

The existing saved graph, surface pathfinder, iterative signal engine, MultiTool editor, and legacy block networks remain in place.

## Connection model

- `IAntlineConnectable` is the device contract: named ports describe source/sink capabilities and optional face restrictions. The resolver validates the saved port name and face, and resolves multiblock addresses without loading their master chunks.
- Vanilla emitters use their normal signal API. Vanilla receivers are selected by the extensible `aperture_innovations:antline_receivers` block tag. This avoids treating every supporting stone block as a device. Add modded consumers to this tag when they use vanilla signal queries.
- Checkmarks and timers implement `IAntlineSurfaceComponent`, exposing the supporting face and grid anchor independently of their block representation. The vent owns its existing device behavior directly. Buttons use the common redstone adapter.
- `AntlineConnections` owns automatic selection and edit-time validation. Gate inputs use the first free input in index order; output fan-out remains possible. Explicit selection can intentionally share an input. Drawing from a sink toward a source works too.
- Multiple graph anchors addressing the same named custom-device input are aggregated before delivery. Feedback detection follows these aliases too; independent anchors cannot conceal a physical device loop.
- Converting a wired junction to a gate remaps incoming edges to independent inputs and outgoing edges to the output, before publishing the edit. More than three independent inputs rejects the whole edit. Crossover lanes still use explicit port selection.

The previous automatic mode always selected destination port 0, joining separate XOR inputs into one electrical input. It also assumed that every first-click endpoint was a source. The resolver recognized a few device classes and vanilla emitters, but had no way to deliver signals to ordinary vanilla receivers. These were connection/workflow problems; XOR's parity evaluation was already correct.

## Redstone and lifecycle

`AntlineRedstone` publishes a complete map of receiver-face contacts before notifying vanilla blocks. A narrowly scoped `SignalGetter` mixin contributes those contacts to vanilla weak/direct signal queries on the server. Ordinary blocks retain their own state changes, scheduled ticks, sounds, and block events. Repeaters and comparators receive their rear input and keep their native delay.

Vanilla input is digital: any positive signal becomes 15. Distance and the number of passive segments add neither attenuation nor scheduled delay. Existing custom analog component/gate calculations remain intact for compatibility; vanilla contacts are digital. Neighbor notifications on watched route/device positions update the network immediately. A post-tick pass handles availability and block-entity changes that do not notify neighbors. Updates are iterative and bounded; the existing graph feedback detection is retained.

Do not replace `AntlineWorldAccess` reads with ordinary `Level.getBlockState` polling. Even after a loaded-chunk check, ordinary reads can renew Minecraft's temporary chunk tickets. The read-only view uses non-requesting chunk access, including indirect shape and signal queries. The regression test first reproduced a chunk remaining loaded, then passed after this change.

Unavailable routes fail closed and remain saved. They reconnect when the required chunks/surfaces return. Deleted unloaded endpoints remain in a small saved pending-disconnect list until they can be cleared. This prevents a saved powered checkmark from surviving deletion and restart.

## Geometry and compatibility

- New dots use face coordinates 2, 6, 10, 14 out of 16: one-quarter-block pitch with an eighth-block inset. Block edges are exactly halfway between adjacent dots.
- Placement, preview, pathfinding, component anchors, and rendering all consume the same `SurfacePoint` coordinates. Centered routes transition directly between samples on the two faces of a crease.
- A simple convex or concave wrap uses relay dots. Real branches retain connection markers; existing same-face bend/reversal markers remain.
- New checkmarks use quarter-block plates centered on their selected grid dot, with matching hitboxes and rotation/mirror transformations.
- Graph schema remains 1. Old paths retain their integer coordinates and appearance rather than being shifted across obstacles. Short adapter segments connect them to the new grid. Client and server share old-anchor snapping.
- Existing checkmarks default to their old centered placement and renderer. Optional blockstate slots `grid_u`/`grid_v` use 0 for the legacy center and 1–4 for 2/6/10/14. Existing block IDs, component NBT, toggle state, timer deadlines, graph IDs, channels, and legacy network data are retained.
- The optional graph NBT list `pending_disconnects` is the only saved graph addition. Older versions ignore it, so downgrading while disconnects are pending can lose that deferred cleanup. There is no bulk world migration.

## Editor ownership

The existing `MultiToolScreen` layout and widgets are unchanged. Shared component controls now live in `AntlineConfigurationProperties`, independent of a particular screen or graph edit buffer. GUI changes are confined to localized Antline titles/help and the small port preview layout. Broader visual redesign remains with the GUI owner. Interactive client appearance has not been manually reviewed in this environment.

## Validation

Verified on 2026-09-23: production build succeeded, 47 JUnit tests passed, and all 13 required GameTests passed. The production jar contains neither the GameTest class nor its structure fixture.

Run the focused unit suite:

```powershell
.\gradlew.bat test --offline
```

Run the isolated world tests:

```powershell
.\gradlew.bat test runGameTestServer -PantlineGameTests --offline
```

The GameTest source set and its empty 40×8×8 fixture are enabled only by that property; they are excluded from the production jar. The server uses `run-antline-tests`, separately from the normal development world. Registration follows the [NeoForge 1.21.1 GameTest API](https://docs.neoforged.net/docs/1.21.1/misc/gametest/).

Coverage includes deterministic free ports, invalid connections, disconnect/reconnect, graph/configuration persistence, XOR's four cases through automatic wiring, multiple sources, passive loops, feedback fault handling, new and legacy grids, all six faces, both crease directions, branches, checkmark rotations/mirrors, actual source/receiver chunk unload and reload, and deletion while a checkmark is unloaded followed by saved-data reload. Vanilla world fixtures use redstone blocks, a lever, lamps, a hopper, a repeater, and a comparator.

Debugger launch was attempted but IntelliJ reports that the project has no configured JDK and exposes no unit-test run points. Gradle's Java 21 toolchain successfully runs both suites.
