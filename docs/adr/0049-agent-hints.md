# 0049 Let a paired agent request a local check

**Decision (2026-12-19, [#790](https://github.com/alllexey-dev/ITMO.Widgets/issues/790)).**
Amend [0013](0013-schedule-changes-on-device.md) for a wake-up hint, not
for the comparison. A self-hosted agent can notice a change before a sleeping
phone does. The phone still owns its snapshot, checks the current source
and decides whether to notify. Keep the existing periodic checks: a hint
is neither guaranteed to arrive nor evidence that a lesson or mark changed.

**Permissions.** Offer schedule, grades and pass checks on new agent
pairings. Do not widen an existing connection on upgrade or renewal. The
grade permission covers My ITMO grades and the inputs to the student's
selected spreadsheet total. The account setting for the sheet and formula
syncs automatically while a first-party agent is paired. There is no
separate sheet permission, prompt or delivery acknowledgement. BARS
requires an independent grant of access to the agent's ITMO.ID session;
never select it without the owner's choice.

**Data.** The agent checks its current grants and reads the sources on its
own machine. Keep fingerprints for the current agent session. The signal
names sources, not a row, sheet, grade, teacher, lesson, pass or digest.
Backend learns the kind and time and coalesces repeated requests. The
normal device message identifies the recipient. This does not change the
separate sharing of the schedule with friends.

**Phone.** Ignore stale, wrong-account, opted-out and demo requests.
Run only the selected checks with local preferences still in force. A
schedule request includes the schedule widget and calendar. A grade
request selects the actual changed sources, not all grants. A pass
request refreshes the code silently. Serialize each digest through
delivery and acknowledgement, including the iOS morning schedule.

**Rollout.** The local execution paths are testable without push delivery.
Activate the transport only after the [Backend contract](https://github.com/alllexey-dev/itmo-widgets-backend/pull/97)
has reached dev, the app has mirrored it under [0026](0026-core-2-backend-client.md),
and compatible phone and agent versions are available. No grant is seeded
by the phone. The session handoff is a different protocol.
