# 0046 Publish editable campus plans independently of ITMO updates

**Status.** Accepted (2026-12-18). The plans are live at `https://widgets.alllexey.dev/map/app/v2/`. How the apps read
them is [ADR 0053](0053-published-plans-native-map.md), where the service lives is
[ADR 0052](0052-web-services-one-origin.md).

**Decision.** ITMO supplies updates, not the student-facing plan. We need to correct a wall, furnish a room
or draw a missing floor without losing the work on the next import. Keep permitted upstream snapshots
unchanged and separate from corrections and original objects. Publish one coherent plan for students.

## Editing and updates

- Import only reliably recoverable geometry, places and routing data. Verify reconstruction across tile
  boundaries before relying on it. Editors can author buildings without the upstream API and replace parts of
  a floor gradually, checking openings and route connectivity.
- Compare the previous upstream value, local value and incoming value per property. Accept safe upstream
  changes, preserve local corrections, retire a correction when upstream agrees and flag divergent edits.
  Keep the last consistent affected objects while unrelated updates proceed. Never match split rooms by name
  alone, stretch furniture or silently transfer a booking link.
- An import is automatic, reviewed or independent by building, floor, room or object. Independent geometry need
  not sever a MyITMO link. An editor works in a draft, may submit it for review, and only a moderator or an
  administrator publishes. A publisher can roll back a building; the source revision it undoes is not imported again.
  Keep limited history and provenance, not a permanent archive.
- An outage keeps the last permitted plan. Missing buildings, even an empty upstream catalog, require review.
  An explicit withdrawal overrides retention, rollback and import: stop serving affected materials and purge
  affected client copies on receipt of the withdrawal.

## Delivery

itmo-map (it grew out of itmo-map-web) is one Go service with PostgreSQL: importer, publisher, editor, public web map
and the definition of the format. Its deployment stays in srvscripts. Unlike client-side patching, server-side
assembly resolves conflicts once for every client. Unlike serving each request from the editor, static publication
survives an editor outage and keeps public offline access without the Backend opt-in.

A building is published as separate content-addressed files: the plan, the objects, their types, the routing graph and
the search terms. There is no style among them: each client draws the plan its own way. Live availability and personal
data stay outside the public files. v1 (`https://map.alllexey.dev/app/v1/`) runs alongside for versions up to 2.3.

Suggestions from students were discussed and are not built.

[Decision discussion](https://github.com/alllexey-dev/ITMO.Widgets/issues/799)
