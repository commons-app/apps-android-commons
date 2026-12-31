package fr.free.nrw.commons.media

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.getUserName
import fr.free.nrw.commons.delete.SpeedyDeletionHelper
import fr.free.nrw.commons.media.MediaDetailFragment.Companion.NOMINATING_FOR_DELETION_MEDIA
import fr.free.nrw.commons.utils.DialogUtil.showAlertDialog
import fr.free.nrw.commons.utils.ViewUtil
import fr.free.nrw.commons.wikidata.mwapi.MwException
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import java.lang.String.format

/** Returns true when the current logged-in user is the uploader of the media. */
internal fun MediaDetailFragment.isOwnUpload(): Boolean {
    val currentUser = getUserName(requireContext())?.trim()
    val uploader = media?.user?.trim()

    if (currentUser.isNullOrEmpty() || uploader.isNullOrEmpty()) {
        return false
    }

    return currentUser.first().equals(uploader.first(), ignoreCase = true) &&
        currentUser.drop(1) == uploader.drop(1)
}

/** Updates nomination controls based on the deletion request state. */
internal fun MediaDetailFragment.onDeletionPageExists(deletionPageExists: Boolean) {
    if (fileWasDeletedFromCommons) {
        binding.nominateDeletion.visibility = View.GONE
        binding.nominatedDeletionBanner.visibility = View.GONE
        return
    }
    if (deletionPageExists) {
        if (applicationKvStore.getBoolean(
                String.format(NOMINATING_FOR_DELETION_MEDIA, media!!.imageUrl),
                false,
            )
        ) {
            applicationKvStore.remove(
                String.format(NOMINATING_FOR_DELETION_MEDIA, media!!.imageUrl),
            )
            binding.progressBarDeletion.visibility = View.GONE
        }
        binding.nominateDeletion.visibility = View.GONE

        binding.nominatedDeletionBanner.visibility = View.VISIBLE
    } else if (!isCategoryImage && !isNominatedForDeletion) {
        binding.nominateDeletion.visibility = View.VISIBLE
        binding.nominatedDeletionBanner.visibility = View.GONE
    }
}

/** Opens the file nomination dialog. */
@SuppressLint("StringFormatInvalid")
internal fun MediaDetailFragment.onDeleteButtonClicked() {
    /** Lets Back cancel the dialog while a tap outside still keeps it open. */
    fun AlertDialog.cancelOnBackOnly() {
        setCancelable(true)
        setCanceledOnTouchOutside(false)
    }

    if (isOwnUpload()) {
        val offerSpeedyDeletion = SpeedyDeletionHelper.isWithinTimeLimit(media?.dateUploaded)
        val spinner = ownUploadReasonSpinner(offerSpeedyDeletion)

        val dialog: AlertDialog? =
            showAlertDialog(
                requireActivity(),
                getString(R.string.nominate_delete),
                null,
                getString(R.string.about_translate_proceed),
                getString(R.string.about_translate_cancel),
                {
                    if (offerSpeedyDeletion && spinner.selectedItemPosition == 0) {
                        onSpeedyDeleteClicked()
                    } else {
                        onDeleteClicked(spinner, if (offerSpeedyDeletion) 1 else 0)
                    }
                },
                {
                    // No action needed when the user cancels
                },
                spinner,
            )
        dialog?.cancelOnBackOnly()
        if (isDeleted) {
            dialog!!.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
        }
    } else if (getUserName(requireContext()) != null) {
        val input = EditText(activity)
        input.requestFocus()
        val d: AlertDialog? =
            showAlertDialog(
                requireActivity(),
                null,
                getString(R.string.dialog_box_text_nomination, media!!.displayTitle),
                getString(R.string.ok),
                getString(R.string.cancel),
                {
                    val reason: String = input.text.toString()
                    onDeleteClickedDialogText(reason)
                },
                {
                    // No action needed when the user cancels
                },
                input,
            )
        d?.cancelOnBackOnly()
        input.addTextChangedListener(
            object : TextWatcher {
                fun handleText() {
                    val okButton: Button = d!!.getButton(AlertDialog.BUTTON_POSITIVE)
                    if (input.text.isEmpty() || isDeleted) {
                        okButton.isEnabled = false
                    } else {
                        okButton.isEnabled = true
                    }
                }

                override fun afterTextChanged(arg0: Editable) {
                    handleText()
                }

                override fun beforeTextChanged(
                    s: CharSequence,
                    start: Int,
                    count: Int,
                    after: Int,
                ) = Unit

                override fun onTextChanged(
                    s: CharSequence,
                    start: Int,
                    before: Int,
                    count: Int,
                ) = Unit
            },
        )
        d!!.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
    }
}

/**
 * Submits the selected deletion reason.
 *
 * @param reasonOffset how many entries are shown above the regular reasons in the spinner
 */
@SuppressLint("CheckResult")
internal fun MediaDetailFragment.onDeleteClicked(
    spinner: Spinner,
    reasonOffset: Int = 0,
) {
    applicationKvStore.putBoolean(
        String.format(
            NOMINATING_FOR_DELETION_MEDIA,
            media!!.imageUrl,
        ),
        true,
    )
    enableProgressBar()
    val reason: String = reasonListEnglishMappings[spinner.selectedItemPosition - reasonOffset]
    val resultSingle: Single<Boolean> =
        reasonBuilder
            .getReason(media, reason)
            .flatMap { finalReason ->
                if (finalReason.isBlank()) {
                    Single.just(false)
                } else {
                    deleteHelper.makeDeletion(
                        context,
                        media,
                        finalReason,
                    ) ?: Single.just(false)
                }
            }
    resultSingle
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread())
        .subscribe(this::handleDeletionResult, this::handleDeletionError)
}

/**
 * Disables Progress Bar and Update delete button text.
 */
internal fun MediaDetailFragment.disableProgressBar() {
    activity?.run {
        runOnUiThread(
            Runnable {
                binding.progressBarDeletion.visibility = View.GONE
            },
        )
    } ?: return // Prevent NullPointerException when fragment is not attached to activity
}

/** Updates the controls after the nomination completes. */
internal fun MediaDetailFragment.handleDeletionResult(success: Boolean) {
    if (success) {
        isNominatedForDeletion = true
        binding.nominateDeletion.text = getString(R.string.nominated_for_deletion_btn)
        binding.nominateDeletion.visibility = View.GONE
        binding.nominatedDeletionBanner.visibility = View.VISIBLE
        ViewUtil.showLongSnackbar(requireView(), getString(R.string.nominated_for_deletion))
        disableProgressBar()
        checkAndClearDeletionFlag()
    } else {
        isDeleted = false
        disableProgressBar()
        checkAndClearDeletionFlag()
    }
}

/** Restores the controls and reports a nomination failure. */
internal fun MediaDetailFragment.handleDeletionError(throwable: Throwable) {
    if (throwable is MwException && throwable.errorCode == "articleexists") {
        isNominatedForDeletion = true
        disableProgressBar()
        checkAndClearDeletionFlag()
        if (currentBinding != null) {
            onDeletionPageExists(true)
        }
        view?.let { ViewUtil.showLongSnackbar(it, getString(R.string.nominated_for_deletion)) }
        return
    }
    throwable.printStackTrace()
    // The nomination dialog is blocked while isDeleted is set, so let the user try again
    isDeleted = false
    disableProgressBar()
    checkAndClearDeletionFlag()
}

/** Clears the in-progress nomination flag. */
internal fun MediaDetailFragment.checkAndClearDeletionFlag() {
    if (applicationKvStore
            .getBoolean(format(NOMINATING_FOR_DELETION_MEDIA, media!!.imageUrl), false)
    ) {
        applicationKvStore.remove(format(NOMINATING_FOR_DELETION_MEDIA, media!!.imageUrl))
        callback?.nominatingForDeletion(index)
    }
}

/** Submits a custom deletion reason. */
@SuppressLint("CheckResult")
internal fun MediaDetailFragment.onDeleteClickedDialogText(reason: String) {
    applicationKvStore.putBoolean(
        String.format(
            NOMINATING_FOR_DELETION_MEDIA,
            media!!.imageUrl,
        ),
        true,
    )
    enableProgressBar()
    val resultSingletext: Single<Boolean> =
        reasonBuilder
            .getReason(media, reason)
            .flatMap { finalReason ->
                if (finalReason.isBlank()) {
                    Single.just(false)
                } else {
                    deleteHelper.makeDeletion(
                        context,
                        media,
                        finalReason,
                    ) ?: Single.just(false)
                }
            }
    resultSingletext
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread())
        .subscribe(this::handleDeletionResult, this::handleDeletionError)
}

/**
 * Enable Progress Bar and Update delete button text.
 */
internal fun MediaDetailFragment.enableProgressBar() {
    // A nomination is on it way, so the deletion state loaded before is out of date
    forgetLoadedDetails()
    binding.progressBarDeletion.visibility = View.VISIBLE
    binding.nominateDeletion.text = requireContext().getString(R.string.nominate_deletion)
    isDeleted = true
}
