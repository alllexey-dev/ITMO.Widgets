# 0052 Web services on one origin, access granted in the cabinet

**Status.** Accepted (2026-12-22, [#889](https://github.com/alllexey-dev/ITMO.Widgets/issues/889)). Builds on
[0040](0040-client-platform.md): the browser's connection is the sign-in, the client registry stays as it is.

## Context

Several independent web services live around ITMO.Widgets: the cabinet, the map, the feedback board and services only
some people may open. Each one had its own domain, its own idea of who the visitor is and no link to the others.
Browsers are already signed in once, by the QR pairing of the cabinet. What is missing is one place that knows the
services, says who may open which, and lets a new service ask nothing of the visitor.

## Decision

### 1. One origin, one path per service

Every web service is served from `widgets.alllexey.dev` under its own path: `/app`, `/map`, `/ideas` and so on, `/api`
for Backend. Infrastructure panels keep their own subdomains and Authelia.

It gives:

- one cookie and one sign-in, with no redirects, OAuth or tokens between services;
- navigation that is a plain link, with one theme and one menu;
- calls to Backend without CORS;
- no DNS record, certificate or cookie domain per service.

It costs isolation. Browsers separate origins, not paths, so a script injected into one service can call every other
one as the visitor and read `localStorage` of all of them. The path of a cookie does not help: a script can request
any path. The price is therefore paid by every service on the origin:

- a strict CSP: scripts only from own files, no inline scripts, no `eval`, no third-party script hosts;
- no HTML of users or of other sites is rendered without escaping;
- code the owner did not write or does not trust gets its own subdomain and no access to this scheme;
- `localStorage` keys start with the service's id, and nothing secret is kept there;
- admin routes of Backend still ask for a recent approval on the phone, so an old sign-in is not enough for them.

### 2. Backend is the only source of identity and access

Backend holds the registry of services and one role per person and service. A service never sees the visitor's cookie
or token. Caddy asks Backend about a request (`GET /internal/authz?service=<id>`) and passes the answer on:

| Header | Meaning |
|---|---|
| `X-IW-User` | ISU number of the signed-in visitor, absent for an anonymous one |
| `X-IW-Role` | the visitor's role in this service, absent without one |
| `X-IW-Secret` | the service's own secret: the request came through Caddy |

Caddy removes `X-IW-*` of the incoming request first, so a visitor cannot send them. A service trusts the first two only
together with the third. What a role allows is the service's own business; Backend knows its name only.

A service is `public` or `closed`. A public one opens for everyone and Caddy does not ask Backend for its pages, so it
works while Backend is down; it is asked only for the paths where the service needs to know who came. A closed one is
asked about on every request and stays closed while Backend is down.

Roles are granted by ISU number in the cabinet, also to people who have never signed in. They work from the next
request: there is no session of a service to end.

### 3. A closed service looks like nothing

Without a role the answer is the answer to a mistyped address: Backend says 404 to Caddy, and Caddy hands the original
request to the site itself, which has no such page. It is the same page with the same headers because it is the same
server that answers. Names and paths of closed services stay out of every public repository: migrations, code, tests
and docs. They exist only in the database and in the private server configuration.

### 4. The browser cookie

`iw_client`, the cabinet's credential, stays as it is: `Path=/api`, `SameSite=Strict`. Pages of services need a
credential that comes with a navigation, also from a link in a chat, so there is a second cookie `iw_sso`: `Path=/`,
`HttpOnly`, `Secure`, `SameSite=Lax`. It only answers "who is it" to `authz` and opens no route of Backend. It is
issued with the browser's connection, stored as a SHA-256 hash and dies with the connection. Browsers connected
before it get it from `POST /api/client/sso`. Caddy removes it before a request reaches a service.

A request that changes data must carry `Origin` of the site, else `authz` answers 403. Together with `Lax` this keeps other
sites from acting for the visitor.

### 5. A service that is also a connected client

A service may point to its entry in the client registry (0040). Then its role also decides the pairing: without one the
phone's request is refused, and taking the role away ends the connection in the same transaction.

## Rejected

- A subdomain per service: a cookie for the whole `alllexey.dev` would reach every other site there, and one per
  service means a sign-in or a redirect flow for each.
- An authorization server (OIDC, Authelia for everyone): one more service to keep alive and a second list of people.
- Signed tokens the services check themselves: a revoked role would work until the token expires, and each service
  would need the library and the keys.
- Groups, several roles or finer rights per service: nobody needs them yet; a service can keep its own rights by ISU
  number.

## Consequences

- Closed services and signed-in features of public ones depend on Backend. Its answer comes from memory apart from
  one indexed query for the cookie, so the check is cheap.
- With several Backend processes a change is seen by the others within a minute; with one it is immediate.
- Timing still differs: a closed service's 404 takes one more local request than a mistyped address.
- A new service needs a row in the cabinet, a line in the Caddy file, its secret in both, and a check of `X-IW-Secret`.
