package cz.ingelingo.app.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import cz.ingelingo.app.data.remote.FeedbackAndJudgeClient
import cz.ingelingo.app.ui.common.formatCountdownConfirmLabel
import cz.ingelingo.app.ui.session.insertAtCursor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackUrlBuilderTest {

    @Test
    fun `google form body encodes entry fields and defaults empty log`() {
        val body = FeedbackAndJudgeClient.buildGoogleFormEncodedBody(
            popis = "Chyba s přehláskou ä",
            payloadJson = """{"exerciseId":"l01_a_01"}""",
            errorLog = ""
        )

        assertTrue(body.contains("entry.1259707156="))
        assertTrue(body.contains("entry.1724688073="))
        assertTrue(body.contains("entry.1488453809="))
        assertTrue(body.contains("%C3%A4"))
        assertTrue(body.contains("l01_a_01"))
        assertTrue(body.contains("%28bez+chyb+v+logu%29") || body.contains("%28bez%20chyb%20v%20logu%29"))
    }

    @Test
    fun `insertAtCursor inserts special char at caret and advances selection`() {
        val midInserted = insertAtCursor(
            current = TextFieldValue(text = "heie", selection = TextRange(3)),
            inserted = "ß"
        )
        assertEquals("heiße", midInserted.text)
        assertEquals(TextRange(4), midInserted.selection)

        val endInserted = insertAtCursor(
            current = TextFieldValue(text = "F", selection = TextRange(1)),
            inserted = "ü"
        )
        assertEquals("Fü", endInserted.text)
        assertEquals(TextRange(2), endInserted.selection)
    }

    @Test
    fun `formatCountdownConfirmLabel appends remaining seconds until zero`() {
        assertEquals("Smazat postup (5 s)", formatCountdownConfirmLabel("Smazat postup", 5))
        assertEquals("Smazat postup (1 s)", formatCountdownConfirmLabel("Smazat postup", 1))
        assertEquals("Smazat postup", formatCountdownConfirmLabel("Smazat postup", 0))
    }
}
