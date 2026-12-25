<p align="center">
  <img src="docs/images/readme/icon.png" width="96" alt="Иконка ITMO.Widgets" />
</p>

<h1 align="center">ITMO.Widgets</h1>

<p align="center">
  <strong>My ITMO, который вы заслужили</strong>
  <br />
  Расписание, зачётка, спорт и QR-пропуск ИТМО на Android и iPhone
</p>

<p align="center">
  <a href="https://github.com/alllexey-dev/ITMO.Widgets/releases"><img src="https://img.shields.io/github/v/release/alllexey-dev/ITMO.Widgets?include_prereleases&style=flat-square&color=blue" alt="Release" /></a>
  <a href="https://github.com/alllexey-dev/ITMO.Widgets/releases"><img src="https://img.shields.io/github/downloads/alllexey-dev/ITMO.Widgets/total?style=flat-square&color=orange" alt="Downloads" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/iOS-26.1%2B-000000?style=flat-square&logo=apple&logoColor=white" alt="iOS 26.1+" />
  <a href="LICENSE"><img src="https://img.shields.io/github/license/alllexey-dev/ITMO.Widgets?style=flat-square" alt="MIT" /></a>
</p>

<p align="center">
  <a href="#скачать"><strong>Скачать</strong></a> ·
  <a href="https://t.me/itmowidgets">Telegram</a> ·
  <a href="https://widgets.alllexey.dev">Сайт</a> ·
  <a href="https://widgets.alllexey.dev/app/">Веб-версия</a> ·
  <a href="https://widgets.alllexey.dev/privacy.html">Конфиденциальность</a>
</p>

Неофициальное приложение для студентов ИТМО: данные My ITMO и БАРС в одном месте, на главном экране и без пароля в приложении.

<table>
  <tr><th>Сегодня</th><th>Расписание</th><th>Зачётка</th><th>Запись на спорт</th></tr>
  <tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/android-today-dark.webp"><img src="docs/images/readme/android-today.webp" width="180" alt="Сегодня"></picture></td><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/android-schedule-dark.webp"><img src="docs/images/readme/android-schedule.webp" width="180" alt="Расписание"></picture></td><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/android-recordbook-dark.webp"><img src="docs/images/readme/android-recordbook.webp" width="180" alt="Зачётка"></picture></td><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/android-sport-dark.webp"><img src="docs/images/readme/android-sport.webp" width="180" alt="Запись на спорт"></picture></td></tr>
</table>

## Что умеет

- **Сегодня** — пара, на которую идти: аудитория, адрес и сколько осталось.
- **Расписание** — лента дней с изменениями и уведомлениями о переносах и отменах.
- **Зачётка** — баллы My ITMO, БАРС и таблиц преподавателей в одном списке, уведомления о новых оценках.
- **Спорт** — запись в одно касание, очередь на свободное место, секции с автозаписью.
- **QR-пропуск** — на «Сегодня», в виджете и шторке, в Пункте управления на iPhone; работает без сети.
- **Карта кампуса** — аудитория на своём этаже, маршрут до неё и бронь аудиторий, коворкингов и мест.
- **Заявки и справки** — подать, следить за статусом, открыть готовый документ.
- **Стипендия и оплата** — выплаты по месяцам, договоры, общежитие.
- **Виджеты** — пара, день, список пар и спорт на домашнем экране.
- **Друзья** — их расписание и где они сейчас; кто видит ваше, решаете вы.
- **Преподаватели** — отзывы студентов, ИИ-сводка и ссылки к предметам.
- **Устройства** — веб-версия, [агент](https://github.com/alllexey-dev/itmo-widgets-agent) и [MCP для ИИ-ассистентов](https://github.com/alllexey-dev/itmo-mcp) подключаются по QR.

## Скачать

| | Версия | Требования |
|---|---|---|
| **Android** | [Google Play](https://play.google.com/store/apps/details?id=dev.alllexey.itmowidgets) или APK [2.4.2](https://github.com/alllexey-dev/ITMO.Widgets/releases/tag/v2.4.2): `arm64` для большинства телефонов, `armv7` для старых | Android 8.0+ |
| **iPhone** | [App Store](https://apps.apple.com/app/id6838850366) или `.ipa` без подписи [2.4.2](https://github.com/alllexey-dev/ITMO.Widgets/releases/tag/v2.4.2) | iOS 26.1+ |

- 2.4 ставится поверх 2.3 и 2.2 с сохранением данных; вернуться на 2.2 можно только переустановкой.
- `.ipa` без подписи ставится через [AltStore](https://altstore.io): с SideStore и Sideloadly виджеты не работают. В такой сборке нет push-уведомлений, поэтому автозапись на спорт в ней работает только через [itmo-widgets-agent](https://github.com/alllexey-dev/itmo-widgets-agent): его может подключить любой пользователь. В версии из App Store уведомления есть.
- Версии из Google Play и с GitHub ставятся друг поверх друга с сохранением данных: первая обновляется через Play, вторая сама предлагает новую версию.
- Новые версии и ответы на вопросы — в [@itmowidgets](https://t.me/itmowidgets).

<details>
<summary>Не открывается страница входа ITMO.ID</summary>

Войдите токеном через «Другие способы входа»:

1. Откройте [my.itmo.ru](https://my.itmo.ru/) в браузере на компьютере.
2. `F12` → **Application** → **Cookies** → `https://my.itmo.ru`.
3. Скопируйте значение `auth.refresh_token.itmoId` и вставьте его в приложении.

</details>

## Как выглядит

**iPhone**

<table>
  <tr><th>Сегодня</th><th>Пара</th><th>Маршрут</th><th>Спорт</th></tr>
  <tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/iphone-today-dark.webp"><img src="docs/images/readme/iphone-today.webp" width="180" alt="Сегодня"></picture></td><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/iphone-lesson-dark.webp"><img src="docs/images/readme/iphone-lesson.webp" width="180" alt="Пара"></picture></td><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/iphone-map-dark.webp"><img src="docs/images/readme/iphone-map.webp" width="180" alt="Маршрут"></picture></td><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/iphone-sport-dark.webp"><img src="docs/images/readme/iphone-sport.webp" width="180" alt="Спорт"></picture></td></tr>
</table>

**Виджеты**

<table>
  <tr><th>Пара</th><th>Спорт</th></tr>
  <tr><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/widget-lesson-dark.webp"><img src="docs/images/readme/widget-lesson.webp" width="360" alt="Виджет «Пара»"></picture></td><td><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/widget-sport-dark.webp"><img src="docs/images/readme/widget-sport.webp" width="360" alt="Виджет «Спорт»"></picture></td></tr>
  <tr><th>Расписание на день</th><th>Список пар</th></tr>
  <tr><td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/widget-day-dark.webp"><img src="docs/images/readme/widget-day.webp" width="360" alt="Виджет «Расписание на день»"></picture></td><td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/images/readme/widget-list-dark.webp"><img src="docs/images/readme/widget-list.webp" width="360" alt="Виджет «Список пар»"></picture></td></tr>
</table>

<p align="center">
  <img src="docs/images/readme/android-lesson-route.gif" width="240" alt="Из расписания в карточку пары и по маршруту до аудитории" />
  <br />
  <sub>Из расписания — в карточку пары и по маршруту до аудитории</sub>
</p>

## Данные и приватность

- Вход через официальную страницу ITMO.ID: пароль приложение не видит.
- Расписание, зачётка и пропуск загружаются с My ITMO и БАРС прямо на телефон и хранятся там.
- Друзья, очереди на спорт, отзывы и подключённые устройства работают через сервер ITMO.Widgets и включаются отдельно.
- Рекламы и аналитики нет. Аккаунт на сервере можно [удалить](https://widgets.alllexey.dev/delete-account).

Подробно — в [«Как это работает»](docs/how-it-works/README.md) и [политике конфиденциальности](https://widgets.alllexey.dev/privacy.html).

## Экосистема

| Репозиторий | Что это |
|---|---|
| **ITMO.Widgets** (этот репозиторий) | Приложение для Android и iPhone |
| [itmo-widgets-backend](https://github.com/alllexey-dev/itmo-widgets-backend) | Сервер: друзья, приватность, очереди на спорт, отзывы, уведомления |
| [itmo-widgets-web](https://github.com/alllexey-dev/itmo-widgets-web) | Сайт и веб-версия |
| [itmo-widgets-agent](https://github.com/alllexey-dev/itmo-widgets-agent) | Агент для компьютера или сервера: автозапись на спорт без телефона |
| [itmo-mcp](https://github.com/alllexey-dev/itmo-mcp) | MCP-сервер ИТМО для Claude, Codex, Cursor и других ассистентов |
| [my-itmo-api](https://github.com/alllexey-dev/my-itmo-api) | Библиотека для My ITMO и БАРС: Kotlin Multiplatform и Java |

## Разработчикам

Kotlin Multiplatform: общая логика в `shared/`, Android на Compose в `app/`, iOS на SwiftUI в `iosApp/`.

- [Сборка и запуск](docs/getting-started.md), [тесты](docs/testing.md), [архитектура](docs/architecture.md), [вся документация](docs/README.md)
- [Правила для PR](CONTRIBUTING.md)

```bash
./gradlew verifyQuick      # тесты, Konsist, lint и debug-сборки (JDK 21)
scripts/ios/test.sh        # сборка и тесты iOS (Mac с Xcode)
```

## Обратная связь

Ошибки и идеи: [форма обратной связи](https://widgets.alllexey.dev/ideas/) (её же открывает «Обратная связь» в приложении), [Issues](https://github.com/alllexey-dev/ITMO.Widgets/issues) или [@itmowidgets](https://t.me/itmowidgets). К отчёту можно приложить «Журнал ошибок» из «Настройки → О приложении»: в нём нет токенов и личных данных.

## Лицензия

[MIT](LICENSE). Приложение не связано с Университетом ИТМО.

## Star History

<a href="https://www.star-history.com/?repos=alllexey-dev%2Fitmo.widgets&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=alllexey-dev/itmo.widgets&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=alllexey-dev/itmo.widgets&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=alllexey-dev/itmo.widgets&type=date&legend=top-left" />
 </picture>
</a>
