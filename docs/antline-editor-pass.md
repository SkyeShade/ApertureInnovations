# Antline explicit I/O and editor follow-up

## What changed

The graph solver, endpoint contract, automatic selection, chunk-safe access and face-wrap topology remain in place. This follow-up corrects the preceding pass's broad contact semantics: ordinary path geometry now has no vanilla redstone side effects.

- `AntlineRedstoneRole` is persisted on nodes and surface components: None, Input or Output. Only explicit inputs sample native power, and only explicit outputs publish face signals. The transport is digital and lossless.
- `AntlineRedstoneInput` samples through the native, unloaded-chunk-safe world view and verifies external drivers behind dust/diode state. `AntlineRedstone` publishes before neighbor notifications, including zero notifications for newly loaded outputs with stale native block states.
- `AntlineSurfaceComponent` shares Countdown/Follow/Toggle behavior, orientation, configuration and footprint logic. Two-by-two cell quadrants use centers 4/12 in sixteenths, while saved wire anchors and named ports remain stable.
- `AntlineSurfaceBlockEntity` owns multiple independent entries and persists each entry's configuration, state and graph input. Occupied footprints, hitboxes and native output direction are independent.
- `AntlineEditorScreen` now extends the actual `MultiToolScreen` used by Large Button. It reuses its frame, header and nine-slice button assets. `MultiToolButton` is a sized action control built from that existing skin, not a separate GUI toolkit.
- The shared preview uses actual relay/junction/checkmark/timer textures. It shows semantic ports, connection counts, explicit I/O, idle/active previews and selected/hovered wiring. Assignment provenance is saved on each edge. Invalid role assignments are rejected before sending; server edits remain atomic.
- Placement still commits on the second right-click, and cancellation still discards a draft. Placing items onto a timer skips its empty-hand adjustment, preventing accidental duration changes. Pulsing and confirmation state remain removed.

Cleanup removed the path-wide redstone scans and automatic endpoint publication, obsolete refreshed-contact bookkeeping, duplicate special-purpose UI frames, and unused screen fields. Node, surface and path previews have separate methods. No new gate implementation or signal solver was introduced.

## Saved worlds

Graph schema remains 1; new fields are optional. Old explicitly wired endpoints infer a one-way I/O role from their saved port usage. Ordinary geometry stays None. Ambiguous bidirectional endpoints need an explicit choice in the editor.

New surface items occupy a 2×2 quadrant. Existing small holder entries pack deterministically into free quadrants without changing port IDs, original wire anchors, activation state or timer deadlines. A legacy face with more than four small entries stays compact as a whole so none become hidden or disappear; removing/replacing entries adopts the new footprint. Old centered standalone blocks migrate only when extended/edited, keep their named `signal` endpoint, and preserve their existing output role. There is no bulk world scan. Downgrades after holder migration remain unsupported.

## Validation

Final verification passed: **60 JUnit tests, 24 Minecraft GameTests, the production build, and the client review assertions**. Logs are `build/antline-pass3-tests.log` and `build/antline-client-review.log`. `git diff --check` passed, and the production jar contains no test/review fixtures.

The focused suite includes unit tests for all face/up UV bases, quadrant footprints, overlap, migration, explicit-role persistence, semantic ports, manual assignment persistence, atomic editor mapping, XOR truth-table/reload, and earlier graph/topology behavior.

Minecraft GameTests exercise explicit source/output roles, negative unconfigured crossings over powered blocks/lamps/pistons, lever/button/torch/repeater/comparator input, lossless long lines, multiple sources, dust feedback, saved lit-state cleanup, four checkmarks/four timers/mixed holders, actual item placement, independent interaction/configuration/removal, and real chunk unload/reload with deferred disconnects.

Commands:
- `gradlew.bat build runGameTestServer -PantlineGameTests --offline`
- `gradlew.bat runClient -PantlineClientReview --offline`

The client fixture launches Minecraft, drives actual screens and client/server packets, and saves rendered screenshots for visual inspection. This is automated interaction plus screenshot review, not an extended manual play session. It asserts graphical port reassignment, immediate placement/cancel, independent removal and per-component mode/I/O configuration round trips. Test/review fixtures are excluded from the production jar.

Review found and corrected low-contrast labels and a clipped third connection row. Reviewed screenshots in `run-antline-review/screenshots`:
- 01: four 2×2 components on one face.
- 02–08: XOR, hover/selection, path, timer, smaller GUI scale, checkmark and junction editors.
- 09–11: placement preview, immediate commit and independent removal.
- 12–17: upright idle/active checkmarks on all six faces.
- 18: existing Large Button GUI reference.
- 19–22: explicit input/output, active timer asset and configured Follow-mode timer.

The existing Large Button preview itself remains empty in this reference fixture; its shared frame/header/control style was compared. Fixing unrelated Large Button rendering/loot or other resource warnings is outside this pass. Gate boolean logic and the optional third input remain unchanged. No Antline editor work is deferred to a GUI owner.
