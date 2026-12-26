package com.aritraflix.app

import com.aritraflix.app.data.remote.PollDecision
import com.aritraflix.app.data.remote.TrackingErrorParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingErrorParserTest {

    @Test
    fun `trakt poll maps 400 to pending and 429 to slow down`() {
        assertEquals(PollDecision.Pending, TrackingErrorParser.parseTraktPollStatus(400, null))
        assertEquals(PollDecision.SlowDown, TrackingErrorParser.parseTraktPollStatus(429, null))
    }

    @Test
    fun `trakt poll maps auth failures to readable errors`() {
        val unauthorized = TrackingErrorParser.parseTraktPollStatus(401, null)
        assertTrue(unauthorized is PollDecision.Error)
        assertTrue((unauthorized as PollDecision.Error).message.contains("Client ID", ignoreCase = true))

        val denied = TrackingErrorParser.parseTraktPollStatus(418, null)
        assertTrue(denied is PollDecision.Error)
        assertTrue((denied as PollDecision.Error).message.contains("denied", ignoreCase = true))

        val expired = TrackingErrorParser.parseTraktPollStatus(410, null)
        assertTrue(expired is PollDecision.Error)
        assertTrue((expired as PollDecision.Error).message.contains("expired", ignoreCase = true))
    }

    @Test
    fun `simkl start error explains http 412 invalid client id`() {
        val msg = TrackingErrorParser.parseSimklStartError(412, null)
        assertTrue(msg.contains("412"))
        assertTrue(msg.contains("Client ID", ignoreCase = true))
    }

    @Test
    fun `simkl poll handles authorization pending KO response`() {
        val decision = TrackingErrorParser.parseSimklPollStatus(
            httpCode = 200,
            resultField = "KO",
            messageField = "Authorization pending",
            errorBody = null
        )
        assertEquals(PollDecision.Pending, decision)
    }

    @Test
    fun `simkl poll surfaces non-pending KO error message`() {
        val decision = TrackingErrorParser.parseSimklPollStatus(
            httpCode = 200,
            resultField = "KO",
            messageField = "Invalid code",
            errorBody = null
        )
        assertTrue(decision is PollDecision.Error)
        assertTrue((decision as PollDecision.Error).message.contains("Invalid code"))
    }

    @Test
    fun `extracts json error description cleanly`() {
        val msg = TrackingErrorParser.parseTraktStartError(
            422,
            """{"error":"invalid_request","error_description":"Missing client_id parameter"}"""
        )
        assertTrue(msg.contains("Missing client_id parameter"))
    }

    @Test
    fun `simkl oauth2 poll maps rfc8628 errors accurately`() {
        assertEquals(
            PollDecision.Pending,
            TrackingErrorParser.parseSimklOAuth2PollStatus(400, """{"error":"authorization_pending"}""")
        )
        assertEquals(
            PollDecision.SlowDown,
            TrackingErrorParser.parseSimklOAuth2PollStatus(400, """{"error":"slow_down"}""")
        )
        val expired = TrackingErrorParser.parseSimklOAuth2PollStatus(400, """{"error":"expired_token"}""")
        assertTrue(expired is PollDecision.Error)
        assertTrue((expired as PollDecision.Error).message.contains("expired", ignoreCase = true))

        val denied = TrackingErrorParser.parseSimklOAuth2PollStatus(400, """{"error":"access_denied"}""")
        assertTrue(denied is PollDecision.Error)
    }

    @Test
    fun `detects legacy simkl v1 only client id for automatic fallback`() {
        assertTrue(
            TrackingErrorParser.isSimklV1OnlyClientError(
                401,
                """{"error":"invalid_client","error_description":"This client_id is not enabled for OAuth 2.0"}"""
            )
        )
        assertTrue(!TrackingErrorParser.isSimklV1OnlyClientError(429, """{"error":"rate_limit"}"""))
    }
}
