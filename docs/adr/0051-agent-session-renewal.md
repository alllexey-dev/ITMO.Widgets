# 0051 Renew an agent sign-in using its verified QR key

**Decision (2026-12-19, [#789](https://github.com/alllexey-dev/ITMO.Widgets/issues/789)).**
Amend [0040](0040-client-platform.md) for the self-hosted ITMO.Widgets
agent only. Skip a repeated QR, not the user's isolated sign-in. Never
forward the phone's session. Sheet settings and wake-up hints have no
part in this protocol.

**Trust the QR, not a key directory.** Only a fresh protocol-2 pairing
can establish a key. The existing repository checks the scanned link
against the commitment before the phone shows the request. Capture the
public key of that exact request on success. Keep it only after the agent
registers the same pairing on the same connection. Registration says
the agent supports delivery; it does not prove possession of a key.
Backend supplies identifiers, never key material.

Bind a pin to the owner, installation, Backend host, connection and
pairing. Store it in SecureStore, without a QR code, pairing secret,
cookie or session. A new approval supersedes an earlier pin. Forget the
pin on revocation, on confirmed removal and on sign-out. Do not use
cached registration data when offline. An old agent, another phone,
a reinstall or a lost key needs one QR again. Failing to store the pin
must neither fail an approved QR pairing nor replay approval.

**Hand over, then switch.** The phone starts a new isolated sign-in for
the grants the user selected. SSO is separate and never implied by a
renewal. Send an encrypted offer to the registered pairing. Its contents
must be bound to the account, connection, pairing, version, session and
grant set. Do not reuse the QR message context. A long-lived pairing key
does not provide forward secrecy for stored offers; limit the lifetime
and end unused sessions. Never log offers, keys or credentials.

**Sender binding.** A new retained pairing has its own P-256 signing
key on the phone. The encrypted protocol-2 QR bundle carries only its
public key as `deliverySender` (DER SubjectPublicKeyInfo, unpadded
base64url). Ordinary QR bundles omit this field. Keep the private part
in the phone's protected store with the pairing, only after confirming
the fresh registration. Do not recover it from the server. The agent stores the
verified phone key and its own HPKE recipient inside the protected
agent login record. A missing key requires a new pairing, not an
unauthenticated offer or a key supplied by Backend.

For the pilot, HPKE uses the QR suite with separate context bytes:
UTF-8 `itmo-widgets agent delivery v1`, zero, the lowercase hyphenated
connection UUID, zero, and the lowercase hyphenated pairing UUID.
The plaintext is a JSON object with two unpadded base64url strings.
`payload` holds the signed UTF-8 JSON bytes. `signature` is a DER ECDSA
signature with SHA-256 over the context, a zero byte and those exact
payload bytes. The agent verifies the original bytes, not a reconstruction.
Only a single My ITMO refresh item is supported by this pilot.

The [Backend slot](https://github.com/alllexey-dev/itmo-widgets-backend/pull/101)
holds one pending offer for at most seven days, never past session expiry.
Fetching is repeatable. Keep the old login while the agent is unavailable.
Only after verifying and durably staging the new login can the agent
acknowledge the exact version. Only that acknowledgement changes the
active session. After an uncertain response, read the receipt and live
connection before using either session. Never infer success from a timeout.

For an interrupted publication, keep only the sealed request and its
retry deadline alongside the pin in SecureStore. Do not retain the
unsealed login. Resume with fresh owner, pairing, approval and version
checks. Retry only the original bytes, never a new login. Retire this
record on a matching receipt, supersession, expiry or loss of the pin.

**Cleanup.** The phone ends the old login after acknowledgement, or the
unused new one on rejection, cancellation or expiry. Report only the
exact session that ended. When narrowing ITMO access, end the broader
login first. Revoke a connection immediately even with a pending offer.
Neither action waits for the agent.

**Rollout.** The pin store is not installed in the app. Keep ordinary QR
pairing until the contract reaches dev and is mirrored under
[0026](0026-core-2-backend-client.md), clients can recover interrupted
deliveries, and the complete flow is tested. Installing the decorator
also requires one session cleaner and a fresh registration check on
the devices screen. No new grant or recurring sign-in is enabled here.
