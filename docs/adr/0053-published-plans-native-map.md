# 0053 The campus map draws the published plans natively

**Status.** Accepted (2026-12-22). Amends [ADR 0033](0033-campus-map-mirror.md).

**Decision.** The campus map reads the plans the owner edits and publishes in itmo-map
(`https://widgets.alllexey.dev/map/app/v2/`, format in its schema's README) instead of ITMO's MBTiles, and draws them itself.
- A building is JSON: objects in metres with permanent ids and a routing graph. Shared Kotlin reads it, turns a floor
  into GeoJSON and generates one MapLibre style per theme; Android and iOS only hand both to MapLibre Native.
- The camera rules, the tap and the texts are shared too. The controls are each platform's own: Compose with
  Material's bottom sheet, SwiftUI with system glass (ADR 0031, 0035).
- The style, the marks (Lucide's glyphs) and the glyphs of Noto Sans are the app's own. Nothing of the campus app's look
  is bundled any more.
- The files stay static, public, content-addressed and outside `BackendGate`, as ADR 0033 decided.

**Why.** ITMO's tiles could be shown but not corrected: a moved room or a closed passage waited for ITMO. Tiles also
carry the look of one app, so every change of it was a patch over a foreign style. Objects with ids make seats,
bookings and corrections possible, and a floor small enough to be GeoJSON changes without reloading the style, so the
plan does not blink and the camera stays.

The web viewer in a WebView was the cheaper way to the same picture. It was refused: gestures, haptics, the back
gesture, screen readers and opening without network are exactly what a map is judged by.

**Consequence.**
- The plan format is a contract between itmo-map and the released apps: schema 2 may grow optional fields, and anything
  else needs a new schema next to it.
- `https://map.alllexey.dev/app/v1/` stays up while versions up to 2.3 are in use.
- The plans still come from ITMO, so the permission request of ADR 0033 stands; `withdrawn` in the manifest takes a
  building down.
- The web viewer and the apps draw the same plans with two renderers, so a change of the look is made twice.

**Revisit when.** Buildings grow past what GeoJSON sources take without dropped frames, or ITMO publishes its plans for
third parties.
