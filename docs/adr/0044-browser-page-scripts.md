# 0044 The ITMO browser's own page scripts

**Status.** Accepted (2026-12-13). Extends the browser of [itmo-web](../features/itmo-web.md).

**Decision.** The app's browser of the university websites may add scripts of its own to their pages:

- They are constants of `ItmoWebScripts` in `:shared:feature-account`, shipped with the app. Nothing is downloaded,
  so a script changes only with a release.
- Each names its hosts, all of them on `ItmoWebPolicy.hosts`, and runs only there: Android passes the origins to
  `WebViewCompat.addDocumentStartJavaScript`; iOS cannot, so the script checks `location.host` before anything else.
- There is still no JavaScript bridge: a script calls no app code. It reads the page only to find what it presses
  and sends nothing anywhere (`ItmoWebScriptsTest` rejects `fetch`, `XMLHttpRequest`, `sendBeacon`, `postMessage`
  and `document.cookie`).
- A script that finds nothing does nothing, so a redesign of a site costs the user a tap, not a broken page.

The first scripts press a site's own ITMO.ID sign-in (BARS, Физика), at most once per page and tab, and lay a page
out as on a computer for `Версия для ПК`.

**Why.** Some sites open on a public page and wait for a tap on their ITMO.ID button although the phone's ITMO.ID
session would sign in without a password; and a site that asks for the device's width ignores a desktop user agent.
Scripts bundled and limited this way keep the browser's guarantees: no token, no cookie and no page data leaves the
page, and no page reaches the app.
