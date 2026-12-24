package dev.alllexey.itmowidgets.feature.recap.domain

import kotlinx.coroutines.flow.Flow

/** Whether the card on Сегодня was closed: for good, on this device. */
interface RecapCardStore {

    fun observeHidden(): Flow<Boolean>

    suspend fun hide()
}
