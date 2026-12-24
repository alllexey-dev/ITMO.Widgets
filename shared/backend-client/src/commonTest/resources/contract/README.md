# Golden contract fixtures

What released clients and Web exchange with Backend, on synthetic data. The files were recorded
from the controllers of the Kotlin implementation (up to release `v1.23.1`) and are kept by hand
since. The golden tests (`internal/wire`, `internal/feature/*`, `internal/app`) check Backend
against these files on every build; consumers (the shared backend client, Web) read them as they
are.

## Layout

| Path | Content |
|---|---|
| `http/<area>/<operation>.json` | The whole response body (`ApiResponse`) of one app route; `<operation>` is the Core 1.7.0 method name |
| `http/admin/<operationId>.json` | The response body of one `/api/admin/` route; named after its `docs/openapi.json` operationId |
| `requests/<Type>.json` | A request body as Core's Gson writes it: declaration order, `null` fields omitted, `LocalTime` as `08:20` |
| `fcm/<TYPE>.json` | The FCM data map of one `type`: `recipient_isu` as sent, `data` parsed from its JSON string |
| `errors/<code>.json` | An error body any route answers with |
| `index.json` | One entry per fixture, sorted by `id`: `id`, `kind` (`http`, `request`, `fcm`, `error`), `method`, `path`, `file`, `minCore` |

- The app routes are the 56 `ItmoWidgetsApi` and 6 `ItmoWidgetsModerationApi` methods of Core 1.7.0
  but the 2 retired web-login routes ([connections](../docs/contracts/connections.md)),
  plus the routes of the shared client and the connected clients (`minCore` `1.8.0`): every Backend
  route except `/api/admin/**`. A test (`TestContractIndex`) fails when a route outside that prefix
  has no fixture.
- The 49 admin routes carry the response shape Web reads: one fixture per route, no request
  fixtures, and no rule to cover every enum value or nullable field. The same test fails when an
  admin route has no fixture.
- `minCore` is the oldest Core release (`1.2.0` or `1.7.0`) that calls the route or sends the
  body. `1.8.0` marks a fixture no released Core
  reads: `appVersionInfoIos` (`GET /api/app/version-info?platform=IOS`, the same route as
  `appVersionInfo` with another query, for the shared client), the connections and client routes
  and the admin routes. `method` and `path` are `null` outside `http`; `path` never carries the query.
- `unauthorized` (kind `error`) is the 401 body of every protected route called without valid
  credentials. Released apps tell errors apart by the HTTP status alone, so it carries `1.8.0`;
  the shared client and Web read it.
- `reauth_required` (kind `error`) is the 401 body of an admin or moderation route called with a
  web connection approved longer ago than the admin max age
  ([connections](../docs/contracts/connections.md#fresh-approval-for-admin-routes)). Only Web
  reads it.
- `not_enrolled` and `client_session` (kind `error`) are the 403 bodies of an ITMO.ID bearer of a
  user who has not enrolled, and of a connected client's own ITMO.ID session
  ([connections](../docs/contracts/connections.md)).
- `SportLessonIds` is the bare `List<Long>` body of `POST /api/sport/sign/sync`.
- Together the app fixtures set every optional field, show every nullable field as `null` at least
  once, carry both sport entry subtypes and every value of the enums the routes return. The values
  are fixture data, not route behaviour: `moderationCases` lists every case status side by side.

## Comparison

Semantic: object key order is ignored; two ISO date-times are equal when their instant and offset
are (Gson writes `12:00+03:00` where Jackson writes `12:00:00+03:00`); everything else is exact,
including integral against floating numbers and `08:20` against `08:20:00`.

## Changing a fixture

Nothing records these files any more: a fixture is added or changed by hand, in the same pull
request as the route or wire type, and the golden tests then have to reproduce it.

- Only a change that adds a route or an optional response field touches a file here. Any other
  difference is a wire change and needs the compatibility rule of `docs/contracts/` first; a
  refactor leaves every file unchanged.
- A new fixture gets its entry in `index.json`, which stays sorted by `id`.
- Request fixtures stand for what released clients send: a new one may be added, an existing one
  is never rewritten.
- Released Core 1.2.0 and 1.7.0 used to decode every fixture of their `minCore` in the Kotlin
  build. Nothing runs them now, so a change to a fixture with `minCore` `1.2.0` or `1.7.0` is
  checked by hand against what those releases read.
- A pull request that changes a file here names the fixture ids in a `Contract change:` line, so
  the client side re-syncs.
