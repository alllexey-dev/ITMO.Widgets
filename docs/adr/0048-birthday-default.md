# 0048 New accounts start with the birthday visible to friends

**Decision (2026-12-19, [#736](https://github.com/alllexey-dev/ITMO.Widgets/issues/736)).**
Amends [0041](0041-birthdays.md) only for the initial audience of new server accounts.

- Backend sets `FRIENDS` when it inserts a new user, regardless of app version. A reinstall, a later
  opt-in or repairing missing settings cannot widen an existing audience. An unchosen audience stays
  hidden and still triggers the question in the bell. Deleting the account and starting over creates
  a new account.
- Only accepted friends see the day and month. There is still no audience of everyone, no birth year
  in storage and no birthday in a push. The app renders the server value, never a local default.
- First-run setup and the full connection sheet explain this before the opt-in. The owner can change
  it under `Кто видит` at any time.

**Rollout.** Older clients cannot show the new disclosure. The policy must describe both cases and
the store data declarations must be reviewed before enabling this in production.
