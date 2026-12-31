package fr.free.nrw.commons.media

import android.view.View
import androidx.fragment.app.Fragment
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.contributions.ContributionsFragment
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.util.Objects

/** Loads each file usage list when it has not been requested yet. */
internal fun MediaDetailFragment.fetchFileUsages(fileName: String) {
    if (viewModel.commonsContainerState.value == MediaDetailViewModel.FileUsagesContainerState.Initial) {
        viewModel.loadFileUsagesCommons(fileName)
    }

    if (viewModel.globalContainerState.value == MediaDetailViewModel.FileUsagesContainerState.Initial) {
        viewModel.loadGlobalFileUsages(fileName)
    }
}

/**
 * Retrieves the ContributionsFragment that is potentially the parent, grandparent, etc
 * fragment of this fragment.
 *
 * @return The ContributionsFragment instance. If the ContributionsFragment instance could not
 * be found, null is returned.
 */
internal fun MediaDetailFragment.getContributionsFragmentParent(): ContributionsFragment? {
    var fragment: Fragment? = this

    while (fragment != null && fragment !is ContributionsFragment) {
        fragment = fragment.parentFragment
    }

    if (fragment == null) {
        return null
    }

    return fragment as ContributionsFragment
}

/**
 * Renders the supplied media and refreshes its details. Right after the screen is recreated
 * the details loaded before are shown instead, and only the
 * parts that had not finished loading are requested again.
 */
internal fun MediaDetailFragment.displayMediaDetails() {
    if (mediaDetailPlayer.player == null) {
        setupMediaView(media!!)
    }
    setTextFields(media!!)
    val filename = Objects.requireNonNull(media?.filename!!)
    // New details have nothing loaded yet, so each part below is requested from Commons
    val details =
        takeSavedDetails(filename)
            ?: MediaDetailViewModel.LoadedDetails(filename).also { viewModel.loadedDetails = it }
    showRefreshedMedia(details)
    showCategories(details)
    showDeletionState(details)
    showDiscussion(details)
}

/**
 * Renders the refreshed media and requests its depictions, unless they were loaded already.
 *
 * @param setUpMediaView false when the picture of this file was set up just before. Setting it up
 * again right away cancels its loading, and the picture is then downloaded again.
 */
internal fun MediaDetailFragment.onMediaRefreshed(
    media: Media,
    setUpMediaView: Boolean = true,
) {
    media.categories = this.media!!.categories
    this.media = media
    setTextFields(media)
    if (setUpMediaView && mediaDetailPlayer.player == null) {
        setupMediaView(media)
    }
    val details = viewModel.loadedDetails?.takeIf { it.filename == media.filename }
    val depictions = details?.depictions
    if (depictions != null) {
        onDepictionsLoaded(depictions)
        return
    }
    viewDisposables.add(
        mediaDataExtractor
            .fetchDepictionIdsAndLabels(media)
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { idAndCaptions: List<IdAndLabels> ->
                    details?.depictions = idAndCaptions
                    onDepictionsLoaded(idAndCaptions)
                },
                { t: Throwable? -> Timber.e(t) },
            ),
    )
}

/** Renders the loaded file discussion. */
internal fun MediaDetailFragment.onDiscussionLoaded(discussion: String) {
    binding.mediaDetailDisc.text = prettyDiscussion(discussion.trim { it <= ' ' })
}

/** Renders the loaded depictions and restores the edit control. */
internal fun MediaDetailFragment.onDepictionsLoaded(idAndCaptions: List<IdAndLabels>) {
    binding.depictsLayout.visibility = View.VISIBLE
    binding.depictionsEditButton.visibility = View.VISIBLE
    buildDepictionList(idAndCaptions)
}

/**
 * The media load this screen already makes reported the file page as missing.
 * Explain the deletion once, and keep the row so the gallery can show it as deleted.
 */
internal fun MediaDetailFragment.onFileDeletedFromCommons() {
    val currentMedia = media
    if (currentBinding != null && currentMedia != null) {
        val alreadyShown = fileWasDeletedFromCommons
        fileWasDeletedFromCommons = true
        revealMediaDetailWithoutImage()
        binding.deletedFileBanner.visibility = View.VISIBLE
        binding.nominateDeletion.visibility = View.GONE
        binding.nominatedDeletionBanner.visibility = View.GONE
        val filename = currentMedia.filename
        if (!alreadyShown && !filename.isNullOrEmpty()) {
            contributionsRepository
                .markCompletedContributionDeleted(filename)
                .subscribeOn(Schedulers.io())
                .subscribe(
                    {
                        // No action needed after successful deletion
                    },
                    { t: Throwable -> Timber.e(t, "Failed to mark contribution deleted") },
                )
            if (isAdded) {
                DeletedFileActivity.start(requireContext(), filename)
            }
        }
    }
}
