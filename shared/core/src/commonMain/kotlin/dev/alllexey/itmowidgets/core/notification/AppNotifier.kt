package dev.alllexey.itmowidgets.core.notification

import dev.alllexey.itmowidgets.core.navigation.RecordbookSubjectArgs
import dev.alllexey.itmowidgets.core.navigation.SubjectLinksArgs
import dev.alllexey.itmowidgets.core.text.UiText

sealed interface NotificationDestination {
    data object Sport : NotificationDestination
    data class UserProfile(val isu: Int) : NotificationDestination
    /** The bell over Сегодня, where the found changes are. */
    data object ScheduleChanges : NotificationDestination
    data object Recordbook : NotificationDestination
    data class RecordbookSubject(val args: RecordbookSubjectArgs) : NotificationDestination
    /** The recordbook with the BARS sign-in above it. */
    data object BarsLogin : NotificationDestination
    /** «Устройства». */
    data object Devices : NotificationDestination
    /** One connected client of «Устройства». */
    data class Connection(val id: String) : NotificationDestination
    /** `Общежитие` over Сегодня. */
    data object Dormitory : NotificationDestination
    /** `Оплата обучения` over Сегодня. */
    data object Tuition : NotificationDestination
    /** `Стипендия` over Сегодня. */
    data object Scholarship : NotificationDestination
    /** The sheet of the own request [id] over Сегодня. */
    data class Request(val id: Long) : NotificationDestination
    /** A subject period's links over the recordbook. */
    data class SubjectLinks(val args: SubjectLinksArgs) : NotificationDestination
}

data class AppNotification(
    val channel: String,
    val id: Int,
    val title: UiText,
    val text: UiText,
    val destination: NotificationDestination,
    /** Shown without sound or vibration, whatever the channel says. */
    val silent: Boolean = false,
    /** The lock screen's version: this title only. Without it the lock screen hides the notification's content. */
    val publicTitle: UiText? = null
)

interface AppNotifier {
    fun show(notification: AppNotification)
    /** Removes one shown notification; [channel] is its tag, as in [show]. */
    fun cancel(channel: String, id: Int)
    fun clear()
}
