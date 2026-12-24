package dev.alllexey.itmowidgets.feature.recap.data

import okio.FileSystem

/** okio's `FileSystem.SYSTEM`, declared per platform; tests pass a fake through the cache's internal constructor. */
internal expect val RecapFileSystem: FileSystem
