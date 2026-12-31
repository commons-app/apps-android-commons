package fr.free.nrw.commons.wikidata

import com.google.gson.Gson
import fr.free.nrw.commons.actions.CaptchaSolver
import fr.free.nrw.commons.actions.postSolvingWikibaseCaptcha
import fr.free.nrw.commons.di.NetworkingModule
import fr.free.nrw.commons.wikidata.model.Entities
import fr.free.nrw.commons.wikidata.model.NewWikidataItemPayload
import fr.free.nrw.commons.wikidata.model.NewWikidataItemRequest
import fr.free.nrw.commons.wikidata.model.StatementPartial
import fr.free.nrw.commons.wikidata.model.WbCreateClaimResponse
import fr.free.nrw.commons.wikidata.model.WbCreateEntityResponse
import io.reactivex.Observable
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class WikidataClient
    @Inject
    constructor(
        private val wikidataInterface: WikidataInterface,
        private val gson: Gson,
        @param:Named(NetworkingModule.NAMED_CAPTCHA_WHILE_APP_OPEN) private val captchaSolver: CaptchaSolver,
    ) {
        /** Returns the entity from the current Wikidata response for this item. */
        internal fun getItemForImageEdit(id: String): Entities.Entity =
            checkNotNull(wikidataInterface.getItemForImageEdit(id).blockingGet().getEntityMap()[id])

        /**
         * Create wikidata claim to add P18 value
         *
         * @return revisionID of the edit
         */
        fun setClaim(
            claim: StatementPartial?,
            tags: String?,
            baseRevision: Long,
        ): Observable<Long> =
            csrfToken()
                .flatMap { csrfToken: String? ->
                    wikidataInterface.postSetClaim(gson.toJson(claim), tags!!, csrfToken!!, baseRevision)
                }.map { mwPostResponse: WbCreateClaimResponse -> mwPostResponse.pageinfo.lastrevid }

        /**
         * Creates a new Wikidata item and returns its assigned QID.
         */
        fun createItem(
            request: NewWikidataItemRequest,
            tags: String,
            summary: String,
        ): Observable<String> {
            val payloadJson = gson.toJson(NewWikidataItemPayload.fromRequest(request))
            return csrfToken().switchMap { csrfToken: String ->
                postSolvingWikibaseCaptcha(captchaSolver) { captchaWord ->
                    wikidataInterface.postCreateItem(
                        editToken = csrfToken,
                        data = payloadJson,
                        summary = summary,
                        tags = tags,
                        captchaWord = captchaWord,
                    )
                }.map(::extractCreatedEntityId)
            }
        }

        private fun extractCreatedEntityId(response: WbCreateEntityResponse): String {
            val entityId = response.entity?.id
            if (response.successVal != 1 || entityId.isNullOrBlank()) {
                throw IOException("Wikidata did not return a created item ID")
            }
            return entityId
        }

        /**
         * Get csrf token for wikidata edit
         */
        private fun csrfToken(): Observable<String> =
            wikidataInterface.getCsrfToken().map {
                val token = it.query()?.csrfToken()
                if (token.isNullOrBlank()) {
                    throw IOException("Could not obtain Wikidata CSRF token")
                }
                token
            }
    }
