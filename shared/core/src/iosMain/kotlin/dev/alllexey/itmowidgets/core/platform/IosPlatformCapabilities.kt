package dev.alllexey.itmowidgets.core.platform

/**
 * What iOS offers of [PlatformCapabilities]: a feature stays off until iOS implements it, so its entry points stay
 * hidden (App Review 2.1). Never on iOS: the quick settings tile, Android's battery and Xiaomi
 * background screens, the GitHub update channel and the animated QR widget.
 *
 * - [PlatformCapabilities.recordbook]: the tab, the subject page and `Мои баллы`;
 *   [PlatformCapabilities.marks]: the background mark check, the settings recordbook page and the
 *   new-marks home card.
 * - [PlatformCapabilities.calendarExport]: the settings calendar rows over EventKit and the `.ics`
 *   sheet.
 * - [PlatformCapabilities.reviews]: the teacher reviews on the profile with their editor and report,
 *   the subject page's links with all links, the link editor, a link's actions and its report, and the teacher tones.
 * - [PlatformCapabilities.qrCustomSpoiler]: the spoiler image rows of the pass sheet: `PhotosPicker`, the crop sheet
 *   and a 420 x 420 PNG in the App Group that the QR widget draws (docs/ios.md, Widgets).
 * - [PlatformCapabilities.pushSwitches]: off until the notification service holds
 *   `com.apple.developer.usernotifications.filtering`; without it iOS shows a push the extension drops, so a switch
 *   would not work.
 */
val IosPlatformCapabilities = PlatformCapabilities(
    quickSettingsTile = false,
    backgroundWorkSettings = false,
    updateChannel = false,
    calendarExport = true,
    recordbook = true,
    marks = true,
    reviews = true,
    qrWidgetAnimation = false,
    qrCustomSpoiler = true,
    wallpaperColors = false,
    appColors = false,
    pinWidgets = false,
    lockScreenWidgets = true,
    pushSwitches = false,
    appLanguage = true,
)
