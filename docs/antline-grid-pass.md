# Antline surface-grid correction

Historical grid-pass report. The later [connectivity polish](antline-connectivity-pass.md) expands the single physical attachment described below to all four occupied cells; the footprint format remains unchanged.

This pass changes component geometry and its connection anchors. Graph logic, gate truth tables, explicit redstone I/O, lossless transport, and face-wrap classification retain their existing behavior.

## Coordinate and port rules

`SurfaceGrid` uses the existing `SurfacePoint` face basis. Cell centers are 2, 6, 10, and 14 sixteenths; pitch is one quarter block. A `Footprint` stores its first occupied cell as a `SurfacePoint` and its square width in cells. It derives occupied points, overlap, bounds, physical center, and the connection point. Physical center is used only to position the component artwork, not as its electrical endpoint.

New checkmarks and timers are two cells wide. Their column and row origins independently range from 0 through 2: all nine placements, including (1,1). Their visual centers are therefore 4, 8, or 12 sixteenths. Item placement uses the unrounded cursor position to find the nearest footprint center, clamped to the face. Overlapping occupied cells reject placement; there is no automatic move to another free position.

Each component retains one named bidirectional Trigger / Output port. Its physical location is the **bottom-left occupied dot when the component is viewed upright**. The existing texture basis (up crossed with outward normal gives right) defines this on every face. Rotation chooses another occupied dot; it never inserts a line from the component center. Ordinary Antline snapping cannot override a fixed component port.

The item preview outlines all four occupied cells and marks the connection dot. Green means available, red means rejected. A single right-click places the component. Hitboxes and individual selection derive from the same footprint.

## Editing and connected movement

The existing surface editor exposes grid column, grid row, and texture-up direction. Its preview shows the actual 4×4 face, occupied area, and port, viewed from outside the face. It continues using the existing Aperture UI and textures.

The server validates overlap before committing an edit. It preserves component identity, configuration, activation state, and named port. `AntlineEndpointGeometry` updates endpoint nodes and their route ends together, retaining wire IDs, logical port assignments, styles, channels, and the saved interior route. Repairs use saved faces and do not load remote chunks.

Movement through this editor is within the current supporting face. Moving to another block requires removal and replacement, with new connections. Because the footprint is square, rotating in place leaves the occupied cells and bounds unchanged but rotates the artwork and connection dot.

## Persistence and compatibility

Holder entries remain in `surface_components` block-entity NBT. Version 2 writes:

- `footprint_version: 2`
- `footprint: {origin: <SurfacePoint>, cells: 2}`
- existing `up`, named `port`, type, configuration, and activation-state fields

No separate saved render anchor or connection anchor remains. The graph schema is unchanged.

Previous large entries read their old `grid_anchor`, preserving their physical placement. Centered legacy blocks retain the centered footprint. Earlier compact grid entries remain one cell wide, preserving their positions and avoiding overlap or dropped components; remove/re-place those entries to adopt the new 2×2 size. Legacy standalone block IDs remain readable and migrate to shared holders only when edited or another component is added.

When a component's saved connection still uses the old face center, loaded endpoint reconciliation moves that endpoint and its route end to the derived occupied dot. The named port and connection identity remain intact. Unloaded components wait until their chunk returns; deferred disconnect handling is unchanged. Downgrading saves after this format change is unsupported.

## Validation

- 63 JUnit tests: all nine placements, all six faces and four tangent rotations, ordinary-dot agreement, bounds, occupied-cell overlap, invalid origins, exact reload, legacy centers/compact entries, and connected move/rotation geometry. Existing graph, XOR, automatic-port, and face-wrap tests remain included.
- 25 NeoForge GameTests: actual item placement for all nine anchors on all faces, editor-property decoding, moved endpoint repair, overlap rejection, independent hitboxes/removal/configuration, exact component reload, real chunk unload/reload and deferred disconnects. Existing explicit-I/O, vanilla redstone, gate, and signal-removal tests remain included.
- Real client launched with `gradlew.bat runClient -PantlineClientReview -PantlineGridReview --offline`. The fixture uses actual item actions, raycasts, wire-placement requests, editor widgets, configuration packets, and block removal. It verifies centered Timer/Checkmark placement, overlap rejection, grid-dot wire starts, direct finalization, editor-driven movement/rotation, four independently wired components, and removal without disturbing neighbors.
- Screenshots are in `run-antline-review/screenshots/grid-*.png`; build/test logs are `build/antline-grid-final.log` and `build/antline-grid-client.log`. These local artifacts and review fixtures are excluded from the production jar.

Useful review images: `grid-02-centered-placement-preview.png`, `grid-03-overlap-rejected-preview.png`, `grid-05-timer-connected.png`, `grid-06-checkmark-connected.png`, `grid-07-editor-actual-footprint.png`, `grid-08-moved-rotated-wire.png`, `grid-09-multiple-components-connected.png`, and `grid-10-independent-removal.png`.

The client review visually covers the north-facing wall layout. Automated geometry/orientation and server placement tests cover all six faces and supported rotations.
