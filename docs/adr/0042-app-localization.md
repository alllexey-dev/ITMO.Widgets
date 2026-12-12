# 0042 One catalog for Russian and English

**Status.** Accepted (2026-12-11). Amends the language decisions in [0028](0028-strings-and-icons.md) and
[0035](0035-ios-without-compose.md). Implements the selected language in [0036](0036-backend-scope-texts.md).

**Decision.** Russian (`ru`) stays the source and fallback. English (`en`) is a translation in `values-en/` beside
each owning module's `values/`, including the Android-only catalog. iOS-only translations live in
`iosApp/Strings/values-en/`. Every shipped language covers the source keys and format arguments. Plural categories
follow the language, with `one/few/many/other` for Russian and `one/other` for English for the app's integer counts.

- Android builds translated Compose resources and exports the matching translations of the existing `R` files.
  Android 13 and later expose English and Russian in the system's app-language picker. An explicit selection takes
  precedence over the first supported device language. On earlier Android versions the app uses the device language
  list. Earlier versions stored Russian as every install's app language; the first launch of this version clears it once. A language change recreates the activity with fresh ViewModels, so no screen keeps text formatted in the previous language.
- iOS uses both localizations of the generated catalogs, including `Localizable`, `InfoPlist` and `AppShortcuts`.
  The system selects the bundle language. Swift uses that language for plural selection and extension formatters.
  The development region remains Russian.
- Shared calendar labels, displayed amounts and Backend `Accept-Language` use the selected app language.
  English dates use British order ("Monday, 1 September", "1 Sep 2026"), as Russian ones do.
  Times remain in the academic time zone and use the 24-hour clock. My ITMO names, user content and text returned
  by Backend display as supplied. Backend can fall back to Russian for scope texts.

**Why.** The locale is a platform preference. Using the existing catalog keeps one resource key for Compose,
Android Views, widgets, Swift and APNs. It also keeps the app's catalog and the language of formatted values aligned.

**Terms.** The English interface terms are in [GLOSSARY.md](../../GLOSSARY.md#english-interface).

**Checks.** `checkStringCatalog` validates each locale against the Russian source and compares the committed Apple
tables with a fresh export. UI fixtures that assert Russian copy set the language explicitly. English regressions
cover formatted plurals and platform resource resolution.
