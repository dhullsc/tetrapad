package io.github.tetrapad.web

import io.github.tetrapad.web.NavigationPolicy.allowedInFrame
import io.github.tetrapad.web.NavigationPolicy.isGame
import io.github.tetrapad.web.NavigationPolicy.opensInBrowser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationPolicyTest {
    @Test fun `the root path is the game`() {
        for (url in listOf("https://tetr.io/", "https://tetr.io/#ABCD", "https://tetr.io/?__cf_chl_tk=x", "https://tetr.io/?a=/b#c")) {
            assertTrue(url, isGame(url))
        }
    }

    @Test fun `nothing else is the game`() {
        for (url in listOf(
            "https://tetr.io", "http://tetr.io/", "https://tetr.io/about/", "https://tetr.io/about/desktop", "https://tetr.io//",
            "https://ch.tetr.io/", "https://x.com/tetriogame", "https://tetr.io.evil.com/", "https://tetr.io@evil.com/",
            "https://user@tetr.io/", "https://tetr.io:8443/", "https://evil.com/https://tetr.io/", "blob:https://tetr.io/", "about:blank", "",
        )) assertFalse(url, isGame(url))
    }

    @Test fun `a tapped link to another page opens in the browser`() {
        for (url in LINKS) assertTrue(url, opensInBrowser(url, byUser = true))
    }

    @Test fun `scripts can not leave the app`() {
        for (url in LINKS) assertFalse(url, opensInBrowser(url, byUser = false))
    }

    @Test fun `only web links are ever handed to Android`() {
        for (url in NOT_WEB) assertFalse(url, opensInBrowser(url, byUser = true))
    }

    @Test fun `frames may show web content but not start apps`() {
        for (url in LINKS + listOf("about:blank", "about:srcdoc", "data:text/html,x", "blob:https://ads.example/1")) assertTrue(url, allowedInFrame(url))
        for (url in listOf("intent://x#Intent;end", "INTENT://x#Intent;end", "market://details?id=x", "tel:1", "file:///sdcard/x")) {
            assertFalse(url, allowedInFrame(url))
        }
    }

    private companion object {
        val LINKS = listOf("https://x.com/tetriogame", "https://ch.tetr.io/u/osk", "https://tetr.io/about/rules/#ap", "http://example.com/", "HTTPS://osk.sh/")
        val NOT_WEB = listOf(
            "intent://x.com/#Intent;scheme=https;end", "market://details?id=x", "tetrio://join", "mailto:a@b.c", "javascript:alert(1)",
            "file:///data/data/io.github.tetrapad/x", "content://x/y", "data:text/html,x", "blob:https://tetr.io/1", "about:blank", "httpsx://y", "",
        )
    }
}
