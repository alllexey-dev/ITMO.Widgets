package dev.alllexey.itmowidgets.feature.booking.data

import okio.FileSystem

/** okio's `FileSystem.SYSTEM`, declared per platform; tests pass a fake through the store's internal constructor. */
internal expect val BookingFileSystem: FileSystem
