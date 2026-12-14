package dev.alllexey.itmowidgets.feature.messages.domain

import dev.alllexey.itmowidgets.core.result.AppResult

/**
 * The user's own ISU messages, read on the device with the ITMO.ID session the app holds. Read-only: nothing here
 * sends, deletes or marks a message. Nothing read leaves the device.
 */
interface IsuMessagesRepository {

    /** Page [number] (from 1) of [folder]. `AppError.Unauthorized` when ITMO.ID no longer signs the user in to ISU. */
    suspend fun page(folder: IsuFolder, number: Int): AppResult<IsuMessagesPage>

    /** Downloads [attachment] and saves it for the system viewer, replacing the previous one. */
    suspend fun download(attachment: IsuAttachment): AppResult<AttachmentFile>
}
