package fr.free.nrw.commons.media

import android.content.Intent
import android.os.Bundle
import android.view.View
import fr.free.nrw.commons.R
import fr.free.nrw.commons.actions.PageWikiText
import fr.free.nrw.commons.description.DescriptionEditActivity
import fr.free.nrw.commons.description.EditDescriptionConstants.BASE_REVISION
import fr.free.nrw.commons.description.EditDescriptionConstants.LIST_OF_DESCRIPTION_AND_CAPTION
import fr.free.nrw.commons.description.EditDescriptionConstants.WIKITEXT
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.upload.UploadMediaDetail
import fr.free.nrw.commons.utils.ViewUtil.showShortToast
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.util.Objects

/** Loads the descriptions and captions for editing. */
internal fun MediaDetailFragment.onDescriptionEditClicked() {
    forgetLoadedDetails()
    binding.progressBarEdit.visibility = View.VISIBLE
    binding.descriptionEdit.visibility = View.GONE
    descriptionList
}

internal val MediaDetailFragment.descriptionList: Unit
    /**
     * Gets descriptions from wikitext
     */
    get() {
        viewDisposables.add(
            mediaDataExtractor
                .getCurrentPage(
                    Objects.requireNonNull(media?.filename!!),
                ).subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .doOnSuccess { page -> extractCaptionDescription(page) }
                .subscribe({}, { t -> onDescriptionLoadFailed(t) }),
        )
    }

/** Hides the spinner and shows the edit button again, so the user can retry. */
private fun MediaDetailFragment.onDescriptionLoadFailed(t: Throwable) {
    Timber.e(t)
    val binding = currentBinding ?: return
    binding.progressBarEdit.visibility = View.GONE
    binding.descriptionEdit.visibility = View.VISIBLE
    showShortToast(context, R.string.error_occurred)
}

/**
 * Gets captions and descriptions and merge them according to language code and arranges it in a
 * single list.
 * Send the list to DescriptionEditActivity
 * @param page wikitext and its revision
 */
internal fun MediaDetailFragment.extractCaptionDescription(page: PageWikiText) {
    val s = page.text
    // A blank wikitext means the page content failed to load (the API mapping
    // falls back to an empty string). Opening the editor anyway would show the
    // captions with no description, and saving would post the empty text back
    // as the whole file page, wiping description, location and categories.
    if (s.isBlank()) {
        onDescriptionLoadFailed(IllegalStateException("Loaded wikitext is blank"))
        return
    }
    val descriptions: LinkedHashMap<String, String> = MediaDetailDescriptionParser.parse(s)
    val captions: LinkedHashMap<String, String> = captionsList

    val descriptionAndCaptions: ArrayList<UploadMediaDetail> = ArrayList()

    if (captions.size >= descriptions.size) {
        appendCaptionsFirst(captions, descriptions, descriptionAndCaptions)
    } else {
        appendDescriptionsFirst(captions, descriptions, descriptionAndCaptions)
    }
    val intent = Intent(requireContext(), DescriptionEditActivity::class.java)
    val bundle = Bundle()
    bundle.putParcelableArrayList(LIST_OF_DESCRIPTION_AND_CAPTION, descriptionAndCaptions)
    bundle.putString(WIKITEXT, s)
    bundle.putLong(BASE_REVISION, page.revisionId)
    bundle.putString(
        Prefs.DESCRIPTION_LANGUAGE,
        applicationKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, ""),
    )
    bundle.putParcelable("media", media)
    intent.putExtras(bundle)
    startActivity(intent)
}

private val MediaDetailFragment.captionsList: LinkedHashMap<String, String>
    /**
     * Gets list of caption and arranges it in a LinkedHashmap according to the language code
     * @return LinkedHashMap<LanguageCode></LanguageCode>,Caption>
     */
    get() {
        val captionList: LinkedHashMap<String, String> =
            LinkedHashMap()
        val captions: Map<String, String> = media!!.captions
        for (map: Map.Entry<String, String> in captions.entries) {
            val language: String = map.key
            val languageCaption: String = map.value
            captionList[language] = languageCaption
        }
        return captionList
    }

/** Adds captions in order and then appends descriptions without captions. */
private fun appendCaptionsFirst(
    captions: Map<String, String>,
    descriptions: Map<String, String>,
    descriptionAndCaptions: MutableList<UploadMediaDetail>,
) {
    for (mapElement: Map.Entry<*, *> in captions.entries) {
        val language: String = mapElement.key as String
        if (descriptions.containsKey(language)) {
            descriptionAndCaptions.add(
                UploadMediaDetail(
                    language,
                    Objects.requireNonNull(descriptions[language]!!),
                    (mapElement.value as String?)!!,
                ),
            )
        } else {
            descriptionAndCaptions.add(
                UploadMediaDetail(
                    language,
                    "",
                    (mapElement.value as String?)!!,
                ),
            )
        }
    }
    for (mapElement: Map.Entry<*, *> in descriptions.entries) {
        val language: String = mapElement.key as String
        if (!captions.containsKey(language)) {
            descriptionAndCaptions.add(
                UploadMediaDetail(
                    language,
                    Objects.requireNonNull(descriptions[language]!!),
                    "",
                ),
            )
        }
    }
}

/** Adds descriptions in order and then appends captions without descriptions. */
private fun appendDescriptionsFirst(
    captions: Map<String, String>,
    descriptions: Map<String, String>,
    descriptionAndCaptions: MutableList<UploadMediaDetail>,
) {
    for (mapElement: Map.Entry<*, *> in descriptions.entries) {
        val language: String = mapElement.key as String
        if (captions.containsKey(language)) {
            descriptionAndCaptions.add(
                UploadMediaDetail(
                    language,
                    (mapElement.value as String?)!!,
                    Objects.requireNonNull(captions[language]!!),
                ),
            )
        } else {
            descriptionAndCaptions.add(
                UploadMediaDetail(
                    language,
                    (mapElement.value as String?)!!,
                    "",
                ),
            )
        }
    }
    for (mapElement: Map.Entry<*, *> in captions.entries) {
        val language: String = mapElement.key as String
        if (!descriptions.containsKey(language)) {
            descriptionAndCaptions.add(
                UploadMediaDetail(
                    language,
                    "",
                    Objects.requireNonNull(captions[language]!!),
                ),
            )
        }
    }
}
