package fr.free.nrw.commons.media

import fr.free.nrw.commons.Media
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber

// Each part of the file page details: shown from MediaDetailViewModel.loadedDetails when it was
// loaded already (right after a recreate), otherwise loaded from Commons and saved there.

internal fun MediaDetailFragment.showRefreshedMedia(details: MediaDetailViewModel.LoadedDetails) {
    val loaded = details.media
    if (loaded != null) {
        // displayMediaDetails() has just set up the picture of this same file
        onMediaRefreshed(loaded, setUpMediaView = false)
        return
    }
    viewDisposables.add(
        mediaDataExtractor
            .refresh(media!!)
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { media: Media ->
                    details.media = media
                    onMediaRefreshed(media)
                },
                { t: Throwable? ->
                    if (t.isFileDeletedOnCommons()) {
                        onFileDeletedFromCommons()
                    } else {
                        Timber.e(t)
                    }
                },
            ),
    )
}

internal fun MediaDetailFragment.showCategories(details: MediaDetailViewModel.LoadedDetails) {
    val loaded = details.wikiText
    if (loaded != null) {
        updateCategoryList(loaded)
        onSpeedyDeletionTagChecked(loaded)
        return
    }
    viewDisposables.add(
        mediaDataExtractor
            .getCurrentWikiText(details.filename)
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { s: String? ->
                    details.wikiText = s
                    updateCategoryList(s!!)
                    onSpeedyDeletionTagChecked(s)
                },
                { t: Throwable? -> Timber.e(t) },
            ),
    )
}

internal fun MediaDetailFragment.showDeletionState(details: MediaDetailViewModel.LoadedDetails) {
    val loaded = details.deletionPageExists
    if (loaded != null) {
        onDeletionPageExists(loaded)
        return
    }
    viewDisposables.add(
        mediaDataExtractor
            .checkDeletionRequestExists(media!!)
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { exists: Boolean ->
                    details.deletionPageExists = exists
                    onDeletionPageExists(exists)
                },
                { t: Throwable? -> Timber.e(t) },
            ),
    )
}

internal fun MediaDetailFragment.showDiscussion(details: MediaDetailViewModel.LoadedDetails) {
    val loaded = details.discussion
    if (loaded != null) {
        onDiscussionLoaded(loaded)
        return
    }
    viewDisposables.add(
        mediaDataExtractor
            .fetchDiscussion(media!!)
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { discussion: String ->
                    details.discussion = discussion
                    onDiscussionLoaded(discussion)
                },
                { t: Throwable? -> Timber.e(t) },
            ),
    )
}

/**
 * Returns the details loaded before the screen was recreated, if they are for this file. Any other
 * time it returns null, so fresh details are loaded and recent changes on Commons show up.
 */
internal fun MediaDetailFragment.takeSavedDetails(filename: String): MediaDetailViewModel.LoadedDetails? {
    val justRecreated = showSavedDetailsOnce
    showSavedDetailsOnce = false
    return viewModel.loadedDetails?.takeIf { justRecreated && it.filename == filename }
}

/** Forgets the loaded details, so an edit the user starts is never followed by old details. */
internal fun MediaDetailFragment.forgetLoadedDetails() {
    viewModel.loadedDetails = null
}
