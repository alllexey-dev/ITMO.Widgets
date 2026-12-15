package dev.alllexey.itmowidgets.feature.messages.di

import dev.alllexey.itmowidgets.core.files.AttachmentFiles
import dev.alllexey.itmowidgets.core.files.AttachmentFolder
import dev.alllexey.itmowidgets.core.files.AttachmentFolders
import org.koin.core.module.Module
import org.koin.dsl.module

/** The iOS bindings of [messagesModule]: attachments in core's ISU folder of the temporary directory. */
val messagesIosModule: Module = module {
    single<AttachmentFiles> { get<AttachmentFolders>().files(AttachmentFolder.ISU_MESSAGES) }
}
