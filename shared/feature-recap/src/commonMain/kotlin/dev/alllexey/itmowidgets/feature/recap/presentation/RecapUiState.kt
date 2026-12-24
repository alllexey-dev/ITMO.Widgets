package dev.alllexey.itmowidgets.feature.recap.presentation

/** The recap screen: what is over the page ([phase]) and the page itself; null while there is nothing to load yet. */
data class RecapUiState(
    val phase: RecapPhase = RecapPhase.OPENING,
    val load: RecapLoad? = null,
)

/**
 * One life of the web view: a new [attempt] is a new web view on [url]. The address follows the page the student is
 * on, so a web view made again (a rotation, a killed web process) opens there.
 */
data class RecapLoad(val attempt: Int, val url: String)

enum class RecapPhase {
    /** The page is on its way and usually there at once: only its night colour. */
    OPENING,

    /** It takes a while: the indicator. */
    LOADING,

    /** It takes too long: the student may start again. */
    SLOW,

    /** The page is drawn. */
    SHOWN,

    OFFLINE,
    FAILED,

    /** The web view of the device is too old for the page. */
    OUTDATED,
}

/** What the screen does for its view model. */
sealed interface RecapEvent {

    /** Hand [text] to the page. */
    data class Send(val text: String) : RecapEvent {
        override fun toString(): String = "Send"
    }

    /** Offer the file at [path] in the system's share sheet. */
    data class Share(val path: String, val mime: String) : RecapEvent
}

/** What a web view says when the page did not come. */
enum class RecapLoadError { OFFLINE, BROKEN, OUTDATED }
