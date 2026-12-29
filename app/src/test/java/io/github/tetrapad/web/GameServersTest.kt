package io.github.tetrapad.web

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameServersTest {
    @Test fun `the game gets everything it needs`() {
        for (url in listOf(
            "https://tetr.io/res/bgm/suiu.mp3", "https://tetr.io", "https://na-mid-maho.spool.tetr.io/spool?ping-1", "HTTPS://CH.TETR.IO/api",
            "https://moon.kagari.moe/satellite.php?e_c=Ribbon", "https://browser.sentry-cdn.com/8.26.0/browserprofiling.min.js",
            "https://challenges.cloudflare.com/turnstile/v0/api.js", "https://newassets.hcaptcha.com/x", "https://tetr.io:443/#A",
            "blob:https://tetr.io/1", "data:image/png;base64,AA", "about:blank",
        )) assertTrue(url, GameServers.serve(url))
    }

    @Test fun `nobody else is let in`() {
        for (url in listOf(
            "https://c.pub.network/x.js", "https://securepubads.g.doubleclick.net/gampad/ads?iu=tetr.io", "https://ib.adnxs.com/", "https://cdnjs.cloudflare.com/x",
            "https://nottetr.io/", "https://tetr.io.ads.example/", "https://ads.example/https://tetr.io/", "https://ads.example?u=.tetr.io",
            "https://tetr.io@ads.example/", "https://ads.example#.tetr.io", "http://io/", "https://", "https://.",
        )) assertFalse(url, GameServers.serve(url))
    }
}
