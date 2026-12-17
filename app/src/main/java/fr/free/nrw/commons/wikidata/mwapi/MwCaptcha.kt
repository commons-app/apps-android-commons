package fr.free.nrw.commons.wikidata.mwapi

/**
 * CAPTCHA the wiki wants solved before it accepts an edit.
 */
class MwCaptcha {
    val type: String? = null
    val key: String? = null

    /**
     * Site key to show hCaptcha with, or null for other kinds of CAPTCHA.
     */
    fun hCaptchaSiteKey(): String? = key?.takeIf { type == "hcaptcha" && it.isNotEmpty() }
}
