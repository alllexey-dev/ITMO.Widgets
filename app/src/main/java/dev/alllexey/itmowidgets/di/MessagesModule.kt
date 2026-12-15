package dev.alllexey.itmowidgets.di

import dev.alllexey.itmowidgets.core.files.AttachmentFiles
import dev.alllexey.itmowidgets.core.files.AttachmentFolder
import dev.alllexey.itmowidgets.core.files.AttachmentFolders
import org.koin.dsl.module

/** The Android side of ISU messages: attachments in core's ISU folder of the cache, shared through the `FileProvider`. */
val androidMessagesModule = module {
    single<AttachmentFiles> { get<AttachmentFolders>().files(AttachmentFolder.ISU_MESSAGES) }
}
