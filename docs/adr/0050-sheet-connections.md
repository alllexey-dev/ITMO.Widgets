# 0050 Sync a verified sheet choice, never the student's row

**Decision (2026-12-19, [#791](https://github.com/alllexey-dev/ITMO.Widgets/issues/791)).**
Amend [0014](0014-sheet-scores-on-device.md) for the choice of a sheet and
its formula only. The existing local file remains what the app reads.
Pairing the official ITMO.Widgets agent starts sync for the account.
The snapshot exists even while the agent is offline. No separate switch
or dialog is needed. The agent's permission to read sheet cells is part
of `watch:marks`; the existence of the snapshot grants no access itself.
Without a paired agent, choices stay local.

**What can leave a phone.** An existing or new choice is eligible only
after a fresh check finds the signed-in student's own ISU unambiguously on
every tab it uses. A manual selection is not evidence. A row known only by
name, a duplicate, a different ISU or an ambiguous column stays local.
The [Backend contract](https://github.com/alllexey-dev/itmo-widgets-backend/pull/99)
ties a setting to the authenticated owner, subject and study period. It
needs the sheet id, optional link id, tab and column references, selected
formula and choice. It does not take an edit time, row key, ISU number,
names, raw labels, AI summary, cell readings, grades or a baseline.

A column carries its position and a fingerprint of its normalized header,
not the header text, which may contain a name. The fingerprint is scoped to
the sheet and tab. It matches a moved column; it is not encryption or a
guarantee of anonymity.

**Restoring and editing.** Restore only with the current account, local
subject and a fresh workbook. The first reading is a baseline, not news.
A new agent generation can stage existing choices at revision zero.
If a workbook is unavailable, verify that subject on a later pass before
any upload. An empty snapshot with a higher revision may mean another
phone already removed a choice. Beyond that first batch, sync only
deliberate saves and disconnects. A private replacement stays local
and never turns into a remote delete. Remove a local choice
only when a complete, understood snapshot omits a previously synced key
and the user has no pending edit for it.

**Conflicts.** Backend owns one snapshot per account. The first paired
official agent starts a fresh generation (UUID). Each change advances the revision
of the whole snapshot. Send one key at a time against the version just read,
then replan against the full response. Device clocks do not order edits.
An offline change that has never been sent can use the current revision.
A possibly delivered change can retry only with its original condition.
If another key demonstrably won that exact revision, the losing request
can no longer commit. Its edit becomes unsent again. A missing workbook
does not block a verified choice for a different subject.
On an explicit conflict, read again. Replan a rejected user edit once
if both snapshots prove only a different subject changed in the single
intervening revision. Never restart an initial import this way. For the
same key, or when in doubt, accept the server's choice. Other unsent
edits keep their turn. Never merge an incomplete snapshot or one with
an unknown format.

**Revocation.** Revoking the last paired official agent clears the generation
and the server snapshot. Drop receipts and pending edits, never local
choices. Never carry work across generations. Signing out clears local
state, not the online account. An unavailable server never prevents
local use.

**Rollout.** The collector, planner and local file support this lifecycle,
but no transport is wired. No configuration is sent until the contract reaches
Backend's dev branch, the client is synchronized under [0026](0026-core-2-backend-client.md), and the disclosure is in place.
