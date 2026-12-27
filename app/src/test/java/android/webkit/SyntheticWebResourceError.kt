package android.webkit

/** A main-frame load error for tests. It lives here because the SDK stub hides the constructor of [WebResourceError]. */
class SyntheticWebResourceError(private val code: Int) : WebResourceError() {
    override fun getErrorCode(): Int = code

    override fun getDescription(): CharSequence = "synthetic"
}
