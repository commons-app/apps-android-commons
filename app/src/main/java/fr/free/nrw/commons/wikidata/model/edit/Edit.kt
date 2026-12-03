package fr.free.nrw.commons.wikidata.model.edit

import com.google.gson.annotations.SerializedName
import fr.free.nrw.commons.wikidata.mwapi.MwPostResponse

class Edit : MwPostResponse() {
    @SerializedName("edit")
    private val editResult: Result? = null

    fun getEditResult(): Result? = editResult

    class Result {
        @SerializedName("result")
        private val resultStatus: String? = null
        private val code: String? = null
        private val info: String? = null
        private val warning: String? = null
        private val captcha: Captcha? = null

        fun editSucceeded(): Boolean = "Success" == resultStatus

        fun code(): String? = code

        fun info(): String? = info

        fun warning(): String? = warning

        /**
         * Site key to show hCaptcha with, when the edit was refused until one is solved.
         */
        fun hCaptchaSiteKey(): String? = captcha?.key?.takeIf { captcha.type == "hcaptcha" && it.isNotEmpty() }
    }

    class Captcha {
        val type: String? = null
        val key: String? = null
    }
}
