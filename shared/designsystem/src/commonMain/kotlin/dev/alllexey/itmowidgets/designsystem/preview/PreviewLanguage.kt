package dev.alllexey.itmowidgets.designsystem.preview

import dev.alllexey.itmowidgets.core.text.AppLanguage

/**
 * Selects the [AppLanguage] of a preview rendered in the locale [tag], as the app does on start (`AppLocale.apply`).
 * `DateTexts` and the other shared formatters read it when a sample state is built, before any composition, so a
 * capture in `en` or `ru-Cyrs` needs it beside the Robolectric locale. The screenshot harness calls it from
 * `CaptureSize.configure`; `shared/testing` reaches core only through here (ADR 0018).
 */
fun selectPreviewLanguage(tag: String) = AppLanguage.select(tag)
