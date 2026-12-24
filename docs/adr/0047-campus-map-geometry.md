# 0047 Edit campus plans in local metric coordinates with stable identities

**Status.** Accepted (2026-12-18) for [editable plans](0046-editable-campus-plans.md). The model is `internal/plan` of
itmo-map, the published format its `schema/README.md`.

**Decision.** Give buildings, rooms, walls, doors and independent objects permanent internal IDs. Upstream IDs, room
numbers, geometry and booking references are evidence or links, not identity. A rename keeps the ID. A split or merge
is never resolved by itself: the originals stay as they were and the importer lists the possible successors for review.
Review furniture reassignment and confirm booking links separately.

Two things have no ID of their own. A floor is the level number of the source (0 is the first floor). The published
outline of a wall joins several editor segments, so its ID is not the ID of each of them.

## Coordinates and anchors

Use one metric frame across a building's floors: metres east and south of the building's origin, for rooms and
everything in them. The published files stay in metres, and the client converts them with the origin from the manifest.
This avoids editing in degrees, and a room that changes shape does not resize its furniture.

Free objects retain their position. Wall, corner and parent anchors follow the referenced geometry, not the nearest
replacement; a door is an object anchored to a wall. A template places a copy of its objects at their own size and
never infers a new seat count.

Adjoining rooms do not share an edge in the model: each has its own outline, and imported outlines are not forced to
agree.

## Reconciliation

Match by geometry first: an exact unique shape, then a changed one that has a single match in both directions. Accept
only unambiguous matches, including rooms without source IDs; a source number alone never moves an existing link.
Escalate conflicting evidence, lost anchors and unsafe moves. Block invalid geometry and unsafe booking or doorway
changes locally, not unrelated updates. Warn about cosmetic inaccuracies rather than requiring a precise survey of
every desk.

[Decision discussion](https://github.com/alllexey-dev/ITMO.Widgets/issues/803)
