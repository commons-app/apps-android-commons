package fr.free.nrw.commons.actions

/**
 * Asks the user to solve a CAPTCHA that the wiki wants before it accepts an edit.
 */
fun interface CaptchaSolver {
    /**
     * Blocks until the user solved or closed the CAPTCHA.
     * @param siteKey hCaptcha site key from the refused edit
     * @return the token to send as captchaword, or null when there is none
     */
    fun solve(siteKey: String): String?
}
