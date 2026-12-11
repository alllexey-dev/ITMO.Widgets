# 0037 ISU is read on the device with the phone's ITMO.ID session

**Status.** Accepted (2026-10-26).

**Decision.** The app reads the user's own ISU pages (isu.ifmo.ru, Oracle APEX) on the phone through one client,
`IsuWebClient` in `:shared:core` (`core/network`). It signs in as a browser that is already signed in to ITMO.ID: it
opens the portal `f?p=2143:1`, follows ISU's OIDC redirects by hand and sends the WebView's ITMO.ID SSO cookies
(`ItmoIdCookies`, ADR 0012) only to `id.itmo.ru`; the ISU cookies of the sign-in live in memory for one `IsuSession`
and go only to ISU. Any other host and plain HTTP are refused; ITMO.ID's `Set-Cookie` goes back to the WebView's
store. Every feature that reads ISU takes this client (the Wi-Fi sheet first, ISU messages next), and every holder
checks `DemoMode` (`GateRulesTest`).

**Why on the device.** The page holds the user's own data (the Wi-Fi password, the inbox). Reading it on a server
would need each user's ITMO.ID cookie there: a 90-day credential to all of ITMO's services. The backend's ISU client
uses one technical account and must never see users' cabinets.

**Why not MyItmoApi.** MyItmoApi is the client of My ITMO, BARS and ITMO.ID's own endpoints. ISU is another
application behind the same SSO, scraped from HTML; the ITMO.ID hop here is ISU's redirect, answered by the cookies
the WebView already holds, not a call to an ITMO.ID API. If the library grows an ISU area later, this client moves
there unchanged.

**Boundaries.** Cookies, session numbers and page bodies are never logged, put into exceptions or `toString()`.
A missing SSO cookie or ITMO.ID's sign-in form means the user is needed (a refresh-token sign-in has no cookies);
clients show a way to the page in the browser instead of asking for a password. Nothing is written in ISU: no
client calls a state-changing APEX process (amended 2026-12-09 for the user's own contacts, below).
`IsuSession` reads pages (`page`), the JSON of APEX's on-demand processes the pages' own JavaScript asks
(`process`, a `wwv_flow.show` POST; ISU messages' `MAIN_FN`) and files (`download`, with a size cap); a process may be
named there only when it changes nothing in ISU.

**Amendment (2026-12-07).** A second page is read the same way: `se.ifmo.ru/passwd`, which shows a student of the VT
department the login and the password of the department's services ([VT account](../features/se-account.md)). It
is neither My ITMO nor BARS, it holds a password no server of ours may see, and it signs in through ITMO.ID (the
client `se-ifmo`), so the reasons above hold for it. The walk is one piece of code: `ItmoIdWebWalk` (`core/network`)
follows a site's redirects with the cookie rules of this record (the SSO cookies only to `id.itmo.ru`, the site's
own cookies in memory and only to the site's hosts, no other host, no plain HTTP), and `IsuWebClient` and the new
`SeWebClient` are its two clients. `SeWebClient` reads that one page in a session of its own per read and keeps
nothing; the page is only read, it changes no password. Another site behind ITMO.ID that the app has to read gets a
client over the same walk, not a copy of it; every holder checks `DemoMode` (`GateRulesTest`).

**Amendment (2026-12-09).** The client also writes, for one feature: the user's own contacts in ISU
([My contacts](../features/my-contacts.md)). `IsuSession.call` posts to `wwv_flow.show` the request a page's own
JavaScript builds (`ApexCalls`: the legacy `htmldb_Get` of an on-demand process, or a dynamic action's PL/SQL call),
and `IsuSession.submit` posts a page's own form to `wwv_flow.accept` (`ApexForm`). What is written: an e-mail, phone
or site added (`ADD_CONT` of page 26) or deleted (the delete action of page 26), and one social network of page 7 set,
changed or cleared (`E_S_SAVE`, the whole form replayed with only that item changed). When: only on the user's tap in
`Мои контакты`, one change at a time, never in the background, never in the demo. On whose action: the user's own,
in the user's own session; a page that names another ISU number than the ITMO.ID token is refused. What it refuses:
any page that does not read exactly as expected (a missing or extra item in the add call, a delete action that
submits something else, a social item that is not a plain text input, a value with a line break) sends nothing; no
other process, page or item is written, and a request is built only from the page read just before it. A request that
met a lost session (ISU answers that before it runs anything) is built again from a fresh page after one new
sign-in. The rest of this record holds: nothing is logged, the
values never reach Backend or disk.
