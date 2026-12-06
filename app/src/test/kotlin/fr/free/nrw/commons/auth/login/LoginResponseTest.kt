package fr.free.nrw.commons.auth.login

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginResponseTest {
    private val gson = Gson()

    private fun toLoginResult(clientLoginJson: String): LoginResult? =
        gson
            .fromJson("""{"clientlogin": $clientLoginJson}""", LoginResponse::class.java)
            .toLoginResult("pw")

    @Test
    fun unknownStatusWithoutMessageReturnsNullMessage() {
        val result = toLoginResult("""{"status": "RESTART"}""")

        assertEquals("RESTART", result?.status)
        assertNull(result?.message)
    }

    @Test
    fun unknownStatusKeepsServerMessage() {
        val result = toLoginResult("""{"status": "RESTART", "message": "Server message"}""")

        assertEquals("Server message", result?.message)
    }

    @Test
    fun failStatusKeepsServerMessage() {
        val result =
            toLoginResult(
                """{"status": "FAIL", "message": "Incorrect username or password entered."}""",
            )

        assertEquals("Incorrect username or password entered.", result?.message)
    }

    @Test
    fun captchaRequiredFailIsCaptchaResult() {
        val result =
            toLoginResult(
                """{"status": "FAIL", "message": "Verify", "messagecode": "captcha-login-required"}""",
            )

        assertTrue(result is LoginResult.CaptchaResult)
        assertEquals("Verify", result?.message)
    }

    @Test
    fun otherFailIsPlainResult() {
        val result =
            toLoginResult("""{"status": "FAIL", "message": "Wrong", "messagecode": "wrongpassword"}""")

        assertTrue(result is LoginResult.Result)
    }

    @Test
    fun passStatusIsPass() {
        val result = toLoginResult("""{"status": "PASS", "username": "TestUser"}""")

        assertTrue(result?.pass == true)
        assertEquals("TestUser", result?.userName)
    }

    @Test
    fun apiErrorsArrayGivesErrorMessage() {
        val response =
            gson.fromJson(
                """{"errors":[{"code":"badtoken","text":"Invalid CSRF token."}]}""",
                LoginResponse::class.java,
            )

        assertNull(response.toLoginResult("pw"))
        assertEquals("Invalid CSRF token.", response.errorMessage())
    }

    @Test
    fun apiErrorWithoutTextFallsBackToCode() {
        val response =
            gson.fromJson("""{"errors":[{"code":"badtoken"}]}""", LoginResponse::class.java)

        assertEquals("badtoken", response.errorMessage())
    }

    @Test
    fun responseWithoutApiErrorHasNoErrorMessage() {
        val response =
            gson.fromJson("""{"clientlogin":{"status":"PASS"}}""", LoginResponse::class.java)

        assertNull(response.errorMessage())
    }

    @Test
    fun emptyErrorsArrayHasNoErrorMessage() {
        val response = gson.fromJson("""{"errors":[]}""", LoginResponse::class.java)

        assertNull(response.errorMessage())
    }

    @Test
    fun legacyErrorFieldGivesErrorMessage() {
        val response =
            gson.fromJson(
                """{"error":{"code":"badtoken","text":"Bad token."}}""",
                LoginResponse::class.java,
            )

        assertEquals("Bad token.", response.errorMessage())
    }
}
