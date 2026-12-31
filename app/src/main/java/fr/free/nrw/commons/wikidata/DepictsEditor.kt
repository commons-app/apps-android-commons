package fr.free.nrw.commons.wikidata

import android.annotation.SuppressLint
import android.content.Context
import com.google.gson.Gson
import fr.free.nrw.commons.R
import fr.free.nrw.commons.media.PAGE_ID_PREFIX
import fr.free.nrw.commons.utils.ConfigUtils.isBetaFlavour
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import fr.free.nrw.commons.wikidata.WikidataProperties.DEPICTS
import fr.free.nrw.commons.wikidata.WikidataProperties.LOCATION_OF_CREATION
import fr.free.nrw.commons.wikidata.model.EditClaim
import io.reactivex.Observable
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject

class DepictsEditor
    @Inject
    constructor(
        private val context: Context,
        private val wikiBaseClient: WikiBaseClient,
        private val gson: Gson,
    ) {
        @SuppressLint("CheckResult")
        fun addDepictsProperty(
            fileEntityId: String,
            depictedItems: List<String>,
        ): Observable<Boolean> {
            val uniqueItems = depictedItems.distinct()
            val data =
                EditClaim.from(
                    if (isBetaFlavour) listOf("Q10") else uniqueItems,
                    DEPICTS.propertyName,
                )

            return wikiBaseClient
                .postEditEntity(PAGE_ID_PREFIX + fileEntityId, gson.toJson(data))
                .doOnNext { success: Boolean ->
                    if (success) {
                        Timber.d("DEPICTS property was set successfully for %s", fileEntityId)
                    } else {
                        Timber.d("Unable to set DEPICTS property for %s", fileEntityId)
                    }
                }.doOnError { throwable: Throwable ->
                    Timber.e(throwable, "Error occurred while setting DEPICTS property")
                    showLongToast(context, throwable.toString())
                }.subscribeOn(Schedulers.io())
        }

        /**
         * Adds a "location of creation" (P1071) statement to the file, for a place where the
         * picture was taken but which the picture does not really depict.
         *
         * @param fileEntityId the MediaInfo entity id of the file, without the "M" prefix
         * @param locationId the Wikidata item id (for example Q12439) of the place
         * @return emits true if the statement was saved
         */
        fun addLocationOfCreationProperty(
            fileEntityId: String,
            locationId: String,
        ): Observable<Boolean> {
            // Beta Commons does not know real Wikidata items, so it uses the same placeholder
            // item as the depicts statement
            val data =
                EditClaim.from(
                    listOf(if (isBetaFlavour) "Q10" else locationId),
                    LOCATION_OF_CREATION.propertyName,
                )

            return wikiBaseClient
                .postEditEntity(PAGE_ID_PREFIX + fileEntityId, gson.toJson(data))
                .doOnNext { success: Boolean ->
                    if (success) {
                        Timber.d("LOCATION_OF_CREATION property was set successfully for %s", fileEntityId)
                    } else {
                        Timber.d("Unable to set LOCATION_OF_CREATION property for %s", fileEntityId)
                    }
                }.doOnError { throwable: Throwable ->
                    Timber.e(throwable, "Error occurred while setting LOCATION_OF_CREATION property")
                }.subscribeOn(Schedulers.io())
        }

        /**
         * Adds the location if the published file does not already have the selected claim.
         */
        fun addMissingLocationOfCreationProperty(
            fileEntityId: String,
            locationId: String,
        ): Observable<Boolean> =
            wikiBaseClient
                .getClaimItemIdsByProperty(PAGE_ID_PREFIX + fileEntityId, LOCATION_OF_CREATION.propertyName)
                .switchMap { existingItems ->
                    val itemId = if (isBetaFlavour) "Q10" else locationId
                    if (itemId in existingItems) {
                        Observable.just(true)
                    } else {
                        addLocationOfCreationProperty(fileEntityId, locationId)
                    }
                }

        /**
         * Adds only the items the file does not depict yet, so retrying an upload adds no
         * duplicate claims
         */
        fun addMissingDepicts(
            fileEntityId: String,
            depictedItems: List<String>,
        ): Observable<Boolean> =
            wikiBaseClient
                .getClaimItemIdsByProperty(PAGE_ID_PREFIX + fileEntityId, DEPICTS.propertyName)
                .switchMap { existingItems ->
                    val missingItems =
                        (if (isBetaFlavour) listOf("Q10") else depictedItems.distinct()) - existingItems.toSet()
                    if (missingItems.isEmpty()) {
                        Observable.just(true)
                    } else {
                        addDepictsProperty(fileEntityId, missingItems)
                    }
                }

        /**
         * Saves changes to the depictions shown when the editor was opened. Retained statements
         * keep their IDs, qualifiers, references and ranks, and the changes are saved together.
         */
        fun updateDepictsProperty(
            fileEntityId: String?,
            depictedItems: List<String>,
            previousDepictedItems: List<String>,
        ): Observable<Boolean> {
            val entityId = PAGE_ID_PREFIX + fileEntityId
            val previousItems = previousDepictedItems.toSet()
            val selectedItems = depictedItems.toSet()
            // Beta Commons uses Q10 for new depictions, but existing items are still selectable.
            val requestedItems =
                if (isBetaFlavour && (selectedItems - previousItems).isNotEmpty()) {
                    (selectedItems intersect previousItems) + "Q10"
                } else {
                    selectedItems
                }
            val removedItems = previousItems - requestedItems
            val addedItems = requestedItems - previousItems

            return wikiBaseClient
                .getClaimsForEdit(entityId, DEPICTS.propertyName)
                .switchMap { current ->
                    // Statements without an item cannot be selected in the depicts editor.
                    val existingClaims = current.claims.mapNotNull { claim -> claim.itemId?.let { it to claim.id } }
                    val existingItems = existingClaims.map { it.first }.toSet()
                    val itemsToAdd = addedItems - existingItems
                    // An item added by someone else while the editor was open is also retained.
                    val claimIdsToRemove = existingClaims.filter { it.first in removedItems }.mapNotNull { it.second }
                    if (itemsToAdd.isEmpty() && claimIdsToRemove.isEmpty()) {
                        Observable.just(true)
                    } else {
                        val data = EditClaim.from(itemsToAdd.toList(), DEPICTS.propertyName, claimIdsToRemove)
                        wikiBaseClient.postEditEntity(entityId, gson.toJson(data), current.revisionId)
                    }
                }.doOnNext { success ->
                    if (success) {
                        Timber.d("DEPICTS property was updated successfully for %s", fileEntityId)
                    } else {
                        Timber.d("Unable to update DEPICTS property for %s", fileEntityId)
                    }
                }.doOnError { throwable: Throwable? ->
                    Timber.e(throwable, "Error occurred while updating claims for DEPICTS property")
                    showLongToast(
                        context,
                        context.getString(R.string.wikidata_edit_failure),
                    )
                }
        }
    }
