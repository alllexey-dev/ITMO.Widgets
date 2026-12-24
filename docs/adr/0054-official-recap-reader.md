# 0054 The year recap reads ITMO's own recap directly, for one season

**Status.** Accepted (2026-12-24), until the season ends; then it is deleted with `:shared:feature-recap`.

**Decision.** `OfficialRecapClient` in `:shared:feature-recap` asks `actual.itmo.su` and Yandex Cloud itself, with a
Ktor client of its own. It is the one exception to "MyItmoApi is the only client for MyITMO": nothing is added to
MyItmoApi.

**Why.** Five numbers of the recap (hours in the buildings, the place by them, nights, people on the streams, the BARS
total) exist only in ITMO's recap. ITMO has no API for them: each is the text of an animation drawn for one student,
found by the names of its layers. That is worth a few files that leave the app after New Year, not a public area of a
library that would have to keep it.

**Boundaries.**

- The My ITMO token goes only to `actual.itmo.su`; it still comes from MyItmoApi's `TokenManager`, the one refresher.
- An animation's address holds the student's personal key. It is asked only over HTTPS at
  `functions.yandexcloud.net`, without the token, cookies or redirects, and is never stored, logged or put into an
  error.
- The phone asks ITMO, Backend never sees the numbers of the official recap or the key.
- The client checks `DemoMode` like every network client (`GateRulesTest`).
- Any change on ITMO's side reads as "no such number", and the recap leaves the page out.
