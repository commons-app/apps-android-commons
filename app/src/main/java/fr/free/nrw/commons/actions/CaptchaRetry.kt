package fr.free.nrw.commons.actions

import fr.free.nrw.commons.wikidata.mwapi.MwException
import io.reactivex.Observable
import io.reactivex.ObservableSource
import io.reactivex.functions.Function

/**
 * Sends a Wikibase edit, and if the wiki refuses it until an hCaptcha is solved,
 * shows it and sends the same edit once more with the token. Wikibase reports the
 * CAPTCHA as an API error, unlike action=edit which puts it in the edit result.
 */
fun <T : Any> postSolvingWikibaseCaptcha(
    captchaSolver: CaptchaSolver,
    post: (captchaWord: String?) -> Observable<T>,
): Observable<T> =
    post(null).onErrorResumeNext(
        Function<Throwable, ObservableSource<T>> { error ->
            val siteKey = (error as? MwException)?.hCaptchaSiteKey()
            val captchaWord = siteKey?.let { captchaSolver.solve(it) }
            if (captchaWord == null) Observable.error(error) else post(captchaWord)
        },
    )
