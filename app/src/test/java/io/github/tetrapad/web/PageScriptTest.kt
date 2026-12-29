package io.github.tetrapad.web

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageScriptTest {
    @Test fun `css survives as one string literal`() {
        val css = "a::after { content: \"\\201C\"; }\n/* it's `odd` \${x} */"
        val script = PageScript.install("run(CSS)", css)
        val literal = script.substringAfter("const CSS=").substringBefore(";\nrun(CSS)\n})()")
        assertEquals(css, JSONObject("{\"v\":$literal}").getString("v"))
    }

    @Test fun `runs once and only in the main frame`() {
        assertTrue(PageScript.install("", "").startsWith("if(window===window.top&&!window.__tetrapad)(()=>{"))
    }

    @Test fun `announces itself before anything else`() {
        val announcement = PageScript.install("run()", "").substringAfter("postMessage('").substringBefore("')")
        assertEquals(PageMessage.Started, PageMessage.parse(announcement))
        assertTrue(PageScript.install("run()", "").let { it.indexOf("postMessage") < it.indexOf("run()") })
    }

    @Test fun `calls are guarded and arguments quoted`() {
        assertEquals("window.__tetrapad&&__tetrapad.back()", PageScript.back())
        val script = PageScript.saveBlob("blob:https://tetr.io/\"+alert(1)+\"")
        val argument = script.removePrefix("window.__tetrapad&&__tetrapad.saveBlob(").removeSuffix(")")
        assertEquals("blob:https://tetr.io/\"+alert(1)+\"", JSONObject("{\"v\":$argument}").getString("v"))
    }

    @Test fun `environment`() {
        val script = PageScript.setEnv(left = 48f, top = 0f, right = 1.5f, bottom = 0f, keyboard = 210f, scale = 1.25f)
        val env = JSONObject(script.removePrefix("window.__tetrapad&&__tetrapad.setEnv(").removeSuffix(")"))
        assertEquals(setOf("l", "t", "r", "b", "ime", "scale"), env.keys().asSequence().toSet())
        assertEquals(listOf(48.0, 0.0, 1.5, 0.0, 210.0, 1.25), listOf("l", "t", "r", "b", "ime", "scale").map { env.getDouble(it) })
    }
}
