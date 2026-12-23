package fr.free.nrw.commons.wikidata

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import fr.free.nrw.commons.R
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.kvstore.pictureHasCorrectLocation
import fr.free.nrw.commons.upload.WikidataItem
import fr.free.nrw.commons.upload.WikidataPlace
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import fr.free.nrw.commons.wikidata.WikidataConstants.PENDING_WIKIDATA_PLACE_ID
import fr.free.nrw.commons.wikidata.WikidataProperties.IMAGE
import fr.free.nrw.commons.wikidata.WikidataProperties.MEDIA_LEGENDS
import fr.free.nrw.commons.wikidata.model.DataValue.MonoLingualText
import fr.free.nrw.commons.wikidata.model.DataValue.ValueString
import fr.free.nrw.commons.wikidata.model.NewWikidataItemRequest
import fr.free.nrw.commons.wikidata.model.SnakPartial
import fr.free.nrw.commons.wikidata.model.StatementPartial
import fr.free.nrw.commons.wikidata.model.WikiBaseMonolingualTextValue
import fr.free.nrw.commons.wikidata.mwapi.MwPostResponse
import io.reactivex.Observable
import timber.log.Timber
import java.util.Arrays
import java.util.Collections
import java.util.Locale
import java.util.Objects
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/** Outcome of the optional Wikidata image edit after a Commons upload. */
internal data class ImageClaimResult(
    val revisionId: Long? = null,
    val skipped: Boolean = false,
)

/**
 * This class is meant to handle the Wikidata edits made through the app It will talk with MediaWiki
 * Apis to make the necessary calls, log the edits and fire listeners on successful edits
 */
@Singleton
@Suppress("TooManyFunctions") // Keeps createItem with existing P18, caption, and depiction edits.
class WikidataEditService
    @Inject
    constructor(
        private val context: Context,
        private val wikidataEditListener: WikidataEditListener?,
        @param:Named("default_preferences") private val directKvStore: JsonKvStore,
        private val wikiBaseClient: WikiBaseClient,
        private val wikidataClient: WikidataClient,
        private val depictsEditor: DepictsEditor,
    ) {
        /** Saves changes between the previous and updated selection of depictions. */
        fun updateDepictsProperty(
            fileEntityId: String?,
            depictedItems: List<String>,
            previousDepictedItems: List<String>,
        ): Observable<Boolean> = depictsEditor.updateDepictsProperty(fileEntityId, depictedItems, previousDepictedItems)

        @SuppressLint("StringFormatInvalid")
        private fun showSuccessToast(wikiItemName: String) {
            val successStringTemplate = context.getString(R.string.successful_wikidata_edit)
            val successMessage = String.format(Locale.getDefault(), successStringTemplate, wikiItemName)
            showLongToast(context, successMessage)
        }

        @RequiresApi(Build.VERSION_CODES.N)
        @SuppressLint("CheckResult")
        private fun addCaption(
            fileEntityId: Long,
            languageCode: String,
            captionValue: String,
        ): Observable<Boolean> =
            wikiBaseClient
                .addLabelsToWikidata(fileEntityId, languageCode, captionValue)
                .doOnNext { mwPostResponse: MwPostResponse? ->
                    onAddCaptionResponse(
                        fileEntityId,
                        mwPostResponse,
                    )
                }.doOnError { throwable: Throwable? ->
                    Timber.e(throwable, "Error occurred while setting Captions")
                    showLongToast(
                        context,
                        context.getString(R.string.wikidata_edit_failure),
                    )
                }.map(Objects::nonNull)

        private fun onAddCaptionResponse(
            fileEntityId: Long,
            response: MwPostResponse?,
        ) {
            if (response != null) {
                Timber.d("Caption successfully set, revision id = %s", response)
            } else {
                Timber.d("Error occurred while setting Captions, fileEntityId = %s", fileEntityId)
            }
        }

        /**
         * Checks the current item before writing a claim because saved places can be stale.
         * Only pictures are set as the item's image (P18), so sounds and videos are skipped.
         */
        internal fun createClaim(
            wikidataPlace: WikidataPlace?,
            fileName: String,
            captions: Map<String, String>,
            mimeType: String?,
        ): ImageClaimResult =
            when {
                !isPicture(mimeType) -> {
                    Timber.d("%s is not a picture, so it is not set as the image of the Wikidata item", fileName)
                    ImageClaimResult(skipped = true)
                }
                !directKvStore.pictureHasCorrectLocation -> {
                    Timber.d(
                        "Image location and nearby place location mismatched, so Wikidata item won't be edited",
                    )
                    ImageClaimResult()
                }
                else -> {
                    val place = checkNotNull(wikidataPlace)
                    val entity = wikidataClient.getItemForImageEdit(place.id)
                    val statements = checkNotNull(entity.statements)
                    if (!statements[IMAGE.propertyName].isNullOrEmpty()) {
                        ImageClaimResult(skipped = true)
                    } else {
                        val baseRevision = checkNotNull(entity.lastRevisionId)
                        ImageClaimResult(addImageAndMediaLegends(place, fileName, captions, baseRevision))
                    }
                }
            }

        private fun addImageAndMediaLegends(
            wikidataItem: WikidataItem,
            fileName: String,
            captions: Map<String, String>,
            baseRevision: Long,
        ): Long {
            val p18 =
                SnakPartial(
                    "value",
                    IMAGE.propertyName,
                    ValueString(fileName.replace("File:", "")),
                )

            val snaks: MutableList<SnakPartial> = ArrayList()
            for ((key, value) in captions) {
                snaks.add(
                    SnakPartial(
                        "value",
                        MEDIA_LEGENDS.propertyName,
                        MonoLingualText(
                            WikiBaseMonolingualTextValue(value, key),
                        ),
                    ),
                )
            }

            val id = wikidataItem.id + "$" + UUID.randomUUID().toString()
            val claim =
                StatementPartial(
                    p18,
                    "statement",
                    "normal",
                    id,
                    Collections.singletonMap<String, List<SnakPartial>>(
                        MEDIA_LEGENDS.propertyName,
                        snaks,
                    ),
                    Arrays.asList(MEDIA_LEGENDS.propertyName),
                )

            return wikidataClient.setClaim(claim, COMMONS_APP_TAG, baseRevision).blockingSingle()
        }

        fun handleImageClaimResult(
            wikidataItem: WikidataItem,
            revisionId: Long?,
            p18WasSkipped: Boolean = false,
        ) {
            if (revisionId != null) {
                wikidataEditListener?.onSuccessfulWikidataEdit()
                showSuccessToast(wikidataItem.name)
            } else if (!p18WasSkipped) {
                Timber.d("Unable to make wiki data edit for entity %s", wikidataItem)
                showLongToast(context, context.getString(R.string.wikidata_edit_failure))
            } else {
                Timber.d("Wikidata edit skipped for entity %s (P18 already set, or not a picture)", wikidataItem)
                // No error shown to user, as this is not a failure
            }
        }

        /**
         * @param retrying true when depicts may already be on the file from an earlier attempt
         */
        fun addDepictionsAndCaptions(
            filename: String,
            contribution: Contribution,
            retrying: Boolean = false,
        ): Observable<Boolean> {
            return wikiBaseClient
                .getFileEntityId(filename)
                .doOnError { throwable: Throwable? ->
                    Timber.e(
                        throwable,
                        "Error occurred while getting EntityID to set DEPICTS property",
                    )
                    showLongToast(
                        context,
                        context.getString(R.string.wikidata_edit_failure),
                    )
                }.switchMap { fileEntityId: Long? ->
                    if (fileEntityId != null) {
                        Timber.d("EntityId for image was received successfully: %s", fileEntityId)
                        return@switchMap Observable.concat<Boolean>(
                            depictionEdits(contribution, fileEntityId, retrying),
                            captionEdits(contribution, fileEntityId),
                            // The optional place where the picture was taken goes last. A
                            // failure is logged and ignored so that it cannot undo the
                            // depictions and captions that were already saved.
                            contribution.locationOfCreation
                                ?.let {
                                    val edit =
                                        if (retrying) {
                                            depictsEditor.addMissingLocationOfCreationProperty(
                                                fileEntityId.toString(),
                                                it.id,
                                            )
                                        } else {
                                            depictsEditor.addLocationOfCreationProperty(fileEntityId.toString(), it.id)
                                        }
                                    edit.onErrorReturnItem(false)
                                } ?: Observable.empty(),
                        )
                    } else {
                        Timber.d("Error acquiring EntityId for image: %s", filename)
                        return@switchMap Observable.empty<Boolean>()
                    }
                }
        }

        private fun captionEdits(
            contribution: Contribution,
            fileEntityId: Long,
        ): Observable<Boolean> =
            Observable
                .fromIterable(contribution.media.captions.entries)
                .concatMap { addCaption(fileEntityId, it.key, it.value) }

        /**
         * Creates a new Wikidata item and returns its assigned QID.
         */
        fun createItem(request: NewWikidataItemRequest): String =
            wikidataClient
                .createItem(
                    request = request,
                    tags = COMMONS_APP_TAG,
                    summary = CREATE_ITEM_SUMMARY,
                ).blockingSingle()

        private fun depictionEdits(
            contribution: Contribution,
            fileEntityId: Long,
            retrying: Boolean,
        ): Observable<Boolean> {
            val depictedItems =
                contribution.depictedItems
                    .map { it.id }
                    .filter { it != PENDING_WIKIDATA_PLACE_ID }
            return if (retrying) {
                depictsEditor.addMissingDepicts(fileEntityId.toString(), depictedItems)
            } else {
                depictsEditor.addDepictsProperty(fileEntityId.toString(), depictedItems)
            }
        }

        companion object {
            const val COMMONS_APP_TAG: String = "wikimedia-commons-app"
            const val CREATE_ITEM_SUMMARY: String = "Created item from Wikimedia Commons Android app"
        }
    }

/**
 * True for pictures, which can be the image (P18) of a Wikidata item. An unknown type counts as a
 * picture, as before audio and video could be uploaded.
 */
internal fun isPicture(mimeType: String?): Boolean = mimeType.isNullOrBlank() || mimeType.startsWith("image/")
