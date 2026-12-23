package com.syed.slate

import com.syed.slate.content.Item
import com.syed.slate.ui.web.AnswerAnimation
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnswerAnimationTest {
    private val rows = mapOf(
        "_player" to JSONObject("""{"css":"","js":""}"""),
        "written/cn_058" to JSONObject("""{"title":"loop","steps":7,"js":"Anim({})"}"""),
    )
    private fun item(uid: String?, data: String) = Item("row", uid, "written", "computer_network", 0, JSONObject(data))

    @Test fun findsTheAnimationByModuleAndQuestionId() {
        val a = AnswerAnimation.of(item("written:abc", """{"id":"cn_058"}"""), rows::get)
        assertEquals("loop", a?.title); assertEquals(7, a?.steps)
    }

    @Test fun otherQuestionsHaveNone() {
        assertNull(AnswerAnimation.of(item("written:abc", """{"id":"cn_059"}"""), rows::get))
        assertNull(AnswerAnimation.of(item("viva:abc", """{"id":"cn_058"}"""), rows::get))
        assertNull(AnswerAnimation.of(item("written:abc", "{}"), rows::get))
        assertNull(AnswerAnimation.of(item(null, """{"id":"cn_058"}"""), rows::get))
    }

    @Test fun nothingShowsWithoutThePlayer() {
        assertNull(AnswerAnimation.of(item("written:abc", """{"id":"cn_058"}"""), (rows - "_player")::get))
    }
}
