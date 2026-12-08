package fr.free.nrw.commons.wikidata.mwapi

import fr.free.nrw.commons.wikidata.model.BaseModel

/**
 * Gson POJO for a MediaWiki API error.
 */
class MwServiceError : BaseModel() {
    val code: String? = null
    private val text: String? = null
    private val data: Data? = null

    val title: String
        get() = code ?: ""

    val details: String
        get() = text ?: ""

    /**
     * Site key to show hCaptcha with, when Wikibase refused the edit until one is solved.
     */
    fun hCaptchaSiteKey(): String? = data?.captcha?.hCaptchaSiteKey()

    private class Data {
        val captcha: MwCaptcha? = null
    }
}
