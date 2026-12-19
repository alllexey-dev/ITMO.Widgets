# 0050 Sync a verified sheet choice, never the student's row

**Decision (2026-12-19, [#791](https://github.com/alllexey-dev/ITMO.Widgets/issues/791)).**
Amend [0014](0014-sheet-scores-on-device.md) for the choice of a sheet and
its formula only. The existing local file remains what the app reads.
Server sync requires a separate opt-in, initially off. It is not a
consequence of signing in, using AI, enabling the ITMO.Widgets connection
or granting an agent access.

**What can leave a phone.** An existing or new choice is eligible only
after a fresh check finds the signed-in student's own ISU unambiguously on
every tab it uses. A manual selection is not evidence. A row known only by
name, a duplicate, a different ISU or an ambiguous column stays local.
The [Backend contract](https://github.com/alllexey-dev/itmo-widgets-backend/pull/99)
ties a setting to the authenticated owner, subject and study period. It
needs the sheet id, optional link id, tab and column references, selected
formula, choice and edit time. It does not take a row key, an ISU number,
names, raw labels, AI summary, cell readings, grades or a baseline.

A column carries its position and a fingerprint of its normalized header,
not the header text, which may contain a name. The fingerprint is scoped to
the sheet and tab. It matches a moved column; it is not encryption or a
guarantee of anonymity. Agent access to the settings is a separate choice.

**Restoring and editing.** Restore only with the current account, local
subject and a fresh workbook. The first reading is a baseline, not news.
Only a deliberate first opt-in may offer old connections for upload.
Regular sync sends explicit pending edits, never a difference inferred
from an incomplete snapshot. Last edit time wins, a deletion wins a tie,
and an unknown format stays untouched. A private replacement protects the
local choice and never turns into a remote delete.

**Revocation.** Disabling sync deletes the server settings and tombstones
and revokes sheet watching. Local choices remain. A new consent has a
new generation. Do not retry an enable without asking or carry old edits
into the new generation. Signing out clears local state, not the online
account. An unavailable server never prevents local use.

**Rollout.** The domain rules are preparatory. No configuration is sent
until the contract reaches Backend's dev branch, the client is synchronized
under [0026](0026-core-2-backend-client.md), and the disclosure is in place.
