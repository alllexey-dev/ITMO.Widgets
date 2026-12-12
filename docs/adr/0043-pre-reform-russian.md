# 0043 Pre-reform Russian, an optional handwritten language

**Status.** Accepted (2026-12-12). Extends [0042](0042-app-localization.md).

**Decision.** The catalog has a third language, Russian in the orthography before 1918 with archaic words
(«Росписаніе», «Убранство», «Откланяться»). Its tag is `ru-Cyrs`, Russian in the Old Church Slavonic variant of
Cyrillic: Compose Multiplatform resources accept a script subtag but not a variant such as `petr1708`. Its files are
`values-b+ru+Cyrs/` beside each `values/`, and `iosApp/Strings/values-b+ru+Cyrs/` for iOS-only strings.

- The text is written by hand, following the style guide in [GLOSSARY.md](../../GLOSSARY.md#pre-reform-russian).
- The language is optional. `checkStringCatalog` checks the keys it has, with Russian plural forms and the source's
  format arguments, but a key it lacks is no error: Android and Compose fall back to `values`, and the Apple export
  writes the Russian text for it, because a bundle does not fall back to its source language.
- The Russian source is in untagged `values/`, and Compose Multiplatform picks a resource of the device's language
  over an untagged one, so a `ru-` translation alone would show for every Russian user. `:shared:compose-strings`
  therefore also copies each source file to `values-ru/` of its generated catalog. Android's own resources and the
  Apple bundles match the script themselves.
- On Android 13+ the system's per-app list leaves `ru-Cyrs` out unless it is already selected, so «Язык» in the
  settings opens the app's own choice (system, Russian, English, pre-reform) and stores it as the per-app locale.
  On iOS the row opens the app's page in Settings. Dates use the old spelling of month and weekday names. Backend
  receives `Accept-Language: ru`.

**Why.** It is a joke the audience understands, and a partial language costs nothing to keep: a new string needs no
pre-reform text.
