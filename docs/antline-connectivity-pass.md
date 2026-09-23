# Antline connectivity polish

## Physical attachments and logical ports

`IAntlineConnectable.antlineAttachments(position, port)` exposes physical grid points for a named logical port. Its default port lookup validates these points; reconciliation retains valid selections and snaps only obsolete/off-grid points. An empty attachment list preserves the existing freely placed endpoint contract for other devices.

Timers and checkmarks expose every occupied cell. Four locations still share one named port, one timer/latch, one configuration, and one saved activation history. The existing service aggregates input strength once per device address. Multiple outputs sample the same state. No new signal feedback paths or duplicate component instances are created.

Click resolution uses the nearest occupied dot to the actual cursor. Wire nodes and paths persist that selection independently. Moving the footprint retains each wire's relative cell offset; rotating the square leaves its occupied cells and attachments unchanged. The editor outlines all attachments, distinguishes connected cells, and shows the shared role, connection count, and automatic/manual assignment on hover. Placement previews mark all occupied attachment cells.

## Buttons

Both button block entities implement the shared `IAntlineButtonSource` adapter. It samples their existing native signal and exposes one source-only `signal` port. Normal pressure detection, press actions, scheduled release, animations, and button configuration are unchanged.

Attachments are existing Antline grid dots under the actual base, on its mounting plane. The adapter derives the footprint from the button's oriented physical shape. Large Button master/dummy sections resolve through the existing canonical endpoint resolver; the selected physical location is retained even when the logical source lives in the master block. Ordinary routes touching other vanilla blocks remain inert unless explicitly configured.

Automatic placement reconsiders an automatic starting role once the destination is known. For example, drawing from a timer to a button selects timer input and button output. Explicit manual role selections are never silently overridden. Gates retain their existing automatic input selection and truth tables.

## Compatibility and limits

No serialization change or world migration is required. Existing single-corner component connections remain valid. Footprint v2 and graph schema 1 stay unchanged. Buttons use the already established named `signal` address. Chunk unloading retains graph data and fails closed through the existing availability checks.

Button attachment locations are on the mounting surface beneath the base, not on the moving cap or pedestal head. Those clicks project to the nearest valid base dot. A route still needs valid supporting faces, and unavailable multiblock masters are not force-loaded. Earlier compact legacy surface components retain their smaller occupied area.

## Checks and artifacts

Final result: **66 JUnit tests and 30 NeoForge GameTests passed**, production build succeeded, and the real-client review completed. The button attachment test covers all six mounting faces and two supported orientations per face.

Focused unit coverage checks all four cells across every footprint origin, face, and tangent orientation; movement/rotation preservation; shared logical port resolution; invalid cell rejection; and automatic reverse-drawing roles.

NeoForge tests exercise native Large Button pressure/release and pedestal press/timeout, both drawing directions, reverse drawing from a timer, master/dummy addressing, block-entity reload, real chunk unload/reload, four simultaneous surface inputs, two simultaneous outputs, single toggle processing, timer deadlines, and removal of one attachment. Existing gate/XOR, explicit-redstone, lossless transport, grid, and deferred-disconnect suites remain included.

Run `gradlew.bat build runGameTestServer -PantlineGameTests --offline`.

The real client review uses `gradlew.bat runClient -PantlineClientReview -PantlineGridReview --offline`. Four-cell placement preview and connected-cell editor screenshots are in `run-antline-review/screenshots/grid-02-centered-placement-preview.png` and `grid-07-editor-actual-footprint.png`. Logs are `build/antline-connectivity-tests.log` and `build/antline-connectivity-client.log`. Fixtures are excluded from the production jar.

The IDE debugger launch could not load the opt-in fixtures (`No test functions were given`), so runtime validation used the Gradle GameTest runner. Its assertion diagnostics showed that an immediate pressure entity after chunk reload was not yet visible to Minecraft's entity query. The fixture now waits for entity loading/ticking before testing native pressure; no button gameplay change was needed.
