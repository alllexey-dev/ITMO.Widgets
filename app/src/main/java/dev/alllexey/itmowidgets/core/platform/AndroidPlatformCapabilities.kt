package dev.alllexey.itmowidgets.core.platform

import android.os.Build

/** Android offers every feature; the wallpaper's colours from Android 12 (API 31), the app language from 13 (API 33). */
val AndroidPlatformCapabilities = PlatformCapabilities(
    quickSettingsTile = true,
    backgroundWorkSettings = true,
    updateChannel = true,
    calendarExport = true,
    recordbook = true,
    marks = true,
    reviews = true,
    qrWidgetAnimation = true,
    qrCustomSpoiler = true,
    wallpaperColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    appColors = true,
    pinWidgets = true,
    lockScreenWidgets = false,
    pushSwitches = true,
    appLanguage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
)
