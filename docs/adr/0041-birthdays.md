# 0041 Birthdays: day and month from ITMO.ID, shared only after the owner says so

**Amended by [0048](0048-birthday-default.md)** for new accounts. Existing accounts keep their audiences.

**Decision (2026-12-07).** Backend keeps the day and month of the ITMO.ID id token's `birthdate` claim and shows it to the owner and, when the owner chose so, to accepted friends. The app shows it on the person card and lists the friends' birthdays of the coming week on Сегодня.

- The year is never stored or sent: Backend drops it when it reads the token, the app when it reads its own token. Day and month are enough for a profile line and a reminder, and a full date of birth next to the name and the ISU is much more sensitive; some users are under 18.
- The audience is the fourth choice of `Кто видит`, `Друзья` or `Никто`, never `Все`. It starts unchosen for every account, old and new, and unchosen hides the birthday: an update shares nothing the owner did not agree to share. The app asks once, as a bell row that leads to `Кто видит` and goes away with either answer.
- Backend decides who sees it and puts the birthday into `UserData` only for those viewers; hidden, unchosen and unknown look the same to the app. It never puts it into a push: the friendship payload that goes through FCM carries the person without a birthday.
- Reminders are computed on the device from the friends the app already has, as the section `Дни рождения` of Сегодня: a birthday is a part of the day, not an event to read, so it is not in the bell (owner, 2026-12-07). Backend sends no birthday push: that would need a scheduler, a new FCM type and a notification setting, and can come later if the section is not enough.
- A text about a birthday names the person in the nominative (`Иванов Иван` over `Завтра, 8 сентября`): the app has no declension of names.

The contract is Backend's [privacy](https://github.com/alllexey-dev/itmo-widgets-backend/blob/dev/docs/contracts/privacy.md#birthday). Collecting the date of birth is declared in the stores' data forms and in the privacy policy before Backend's part reaches production.
