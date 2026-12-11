package dev.alllexey.itmowidgets.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class HtmlTextTest {

    @Test
    fun decodesCharacterReferencesAndTrims() {
        assertEquals("a&b<c>", htmlText(" a&amp;b&#60;c&#x3E; "))
        assertEquals("\"it's\" 1", htmlText("&quot;it&apos;s&quot;&nbsp;1"))
    }

    @Test
    fun keepsPunctuationAndUnknownReferences() {
        assertEquals("Abcd(1234;&x", htmlText("Abcd(1234;&x"))
        assertEquals("&unknown; &#0;", htmlText("&unknown; &#0;"))
    }
}
