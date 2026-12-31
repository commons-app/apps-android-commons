package fr.free.nrw.commons.delete

import android.annotation.SuppressLint
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.CheckBox
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.google.android.material.textfield.TextInputEditText
import fr.free.nrw.commons.BuildConfig
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.actions.PageEditClient
import fr.free.nrw.commons.auth.csrf.InvalidLoginTokenException
import fr.free.nrw.commons.notification.NotificationHelper
import fr.free.nrw.commons.notification.NotificationHelper.Companion.NOTIFICATION_DELETE
import fr.free.nrw.commons.review.ReviewController
import fr.free.nrw.commons.utils.LangCodeUtils.getLocalizedResources
import fr.free.nrw.commons.utils.ViewUtilWrapper
import fr.free.nrw.commons.wikidata.mwapi.MwException
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Refactored async task to Rx
 */
@Singleton
class DeleteHelper
    @Inject
    constructor(
        private val notificationHelper: NotificationHelper,
        @Named("commons-page-edit") private val pageEditClient: PageEditClient,
        private val viewUtil: ViewUtilWrapper,
        @Suppress("UnusedPrivateProperty") // Injected by Dagger, may be used in future
        @Named("username") private val username: String,
    ) {
        private var d: AlertDialog? = null
        private var listener: DialogInterface.OnMultiChoiceClickListener? = null

        /**
         * Public interface to nominate a particular media file for deletion
         * @param context
         * @param media
         * @param reason
         * @return
         */
        fun makeDeletion(
            context: Context?,
            media: Media?,
            reason: String?,
        ): Single<Boolean>? {
            if (context == null && media == null) {
                return null
            }

            viewUtil.showShortToast(
                context!!,
                "Trying to nominate ${media?.displayTitle} for deletion",
            )

            return reason?.let {
                delete(media!!, it)
                    .flatMapSingle { result ->
                        Single.just(showDeletionNotification(context, media, result))
                    }.firstOrError()
                    .onErrorResumeNext { throwable ->
                        if (throwable is InvalidLoginTokenException) {
                            Single.error(throwable)
                        } else {
                            Single.error(throwable)
                        }
                    }
            }
        }

        /**
         * Build the file-page tag using the nomination date and an English month name.
         */
        private fun deletionTemplate(
            filename: String?,
            reason: String,
            calendar: Calendar,
        ): String =
            """
            {{delete|reason=$reason|subpage=$filename|day=
            ${calendar.get(Calendar.DAY_OF_MONTH)}|month=${
                calendar.getDisplayName(
                    Calendar.MONTH,
                    Calendar.LONG,
                    Locale.ENGLISH,
                )
            }|year=${calendar.get(Calendar.YEAR)}}}
            """.trimIndent()

        /**
         * Makes several API calls to nominate the file for deletion
         * @param media
         * @param reason
         * @return
         */
        private fun delete(
            media: Media,
            reason: String,
        ): Observable<Boolean> {
            val summary = "Nominating ${media.filename} for deletion."
            val calendar = Calendar.getInstance()
            val fileDeleteString = deletionTemplate(media.filename, reason, calendar)

            val subpageString =
                """
                === [[:${media.filename}]] ===
                $reason ~~~~
                """.trimIndent()

            val logPageString = "\n{{Commons:Deletion requests/${media.filename}}}\n"
            // The log page title needs Western digits whatever the device language is.
            // Bad:  https://commons.wikimedia.org/wiki/Commons:Deletion_requests/২০২৩/০৭/০৬
            // Good: https://commons.wikimedia.org/wiki/Commons:Deletion_requests/2023/07/06
            val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH)
            val date = sdf.format(calendar.time)

            val userPageString = "\n{{subst:idw|${media.filename}}} ~~~~"

            val creator =
                media.getAuthorOrUser()
                    ?: error("Failed to nominate for deletion")

            // Reserve the discussion first. A stale screen must never overwrite another nomination
            // or add a second deletion tag when the request already exists.
            return pageEditClient
                .createOnly(
                    "Commons:Deletion_requests/${media.filename}",
                    "$subpageString\n",
                    summary,
                ).flatMap { result: Boolean ->
                    if (result) {
                        pageEditClient.prependEdit(media.filename!!, "$fileDeleteString\n", summary)
                    } else {
                        Observable.error(RuntimeException("Failed to create deletion request"))
                    }
                }.flatMap { result: Boolean ->
                    if (result) {
                        pageEditClient.appendEdit(
                            "Commons:Deletion_requests/$date",
                            "$logPageString\n",
                            summary,
                        )
                    } else {
                        Observable.error(RuntimeException("Failed to nominate for deletion"))
                    }
                }.flatMap { result: Boolean ->
                    if (result) {
                        pageEditClient.appendEdit("User_Talk:$creator", "$userPageString\n", summary)
                    } else {
                        Observable.error(RuntimeException("Failed to nominate for deletion"))
                    }
                }
        }

        @SuppressLint("StringFormatInvalid")
        private fun showDeletionNotification(
            context: Context,
            media: Media,
            result: Boolean,
        ): Boolean {
            val title: String
            val message: String
            var baseTitle = context.getString(R.string.delete_helper_show_deletion_title)

            if (result) {
                baseTitle += ": ${
                    context.getString(R.string.delete_helper_show_deletion_title_success)
                }"
                title = baseTitle
                message =
                    context
                        .getString(R.string.delete_helper_show_deletion_message_if, media.displayTitle)
            } else {
                baseTitle += ": ${context.getString(R.string.delete_helper_show_deletion_title_failed)}"
                title = baseTitle
                message = context.getString(R.string.delete_helper_show_deletion_message_else)
            }

            val urlForDelete = "${BuildConfig.COMMONS_URL}/wiki/Commons:Deletion_requests/${
                media.filename
            }"
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(urlForDelete))
            notificationHelper
                .showNotification(context, title, message, NOTIFICATION_DELETE, browserIntent)
            return result
        }

        /**
         * Invoked when a reason needs to be asked before nominating for deletion
         * @param media
         * @param context
         * @param question
         * @param problem
         */
        @SuppressLint("CheckResult")
        fun askReasonAndExecute(
            media: Media?,
            context: Context,
            question: String,
            problem: ReviewController.DeleteReason,
            reviewCallback: ReviewController.ReviewCallback,
        ) {
            val alert = AlertDialog.Builder(context)
            alert.setCancelable(false)
            alert.setTitle(question)

            val mUserReason = arrayListOf<Int>()

            val reasonIds = deletionReasonIds(problem)
            val reasonList = reasonIds.map(context::getString)
            val reasonListEnglish = reasonIds.map { getLocalizedResources(context, Locale.ENGLISH).getString(it) }

            // Inflate custom layout
            val inflater = LayoutInflater.from(context)
            val customView = inflater.inflate(R.layout.dialog_deletion_reason, null)
            val checkboxContainer = customView.findViewById<LinearLayout>(R.id.checkboxContainer)
            val otherNotesEditText = customView.findViewById<TextInputEditText>(R.id.otherNotesEditText)

            // Function to update OK button state
            fun updateOkButtonState() {
                val hasSelection = mUserReason.isNotEmpty()
                val hasText = !otherNotesEditText?.text.isNullOrBlank()

                d?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = hasSelection && hasText
            }

            addReasonCheckboxes(context, checkboxContainer, reasonList, mUserReason, ::updateOkButtonState)

            // Add text watcher for other notes field
            otherNotesEditText?.addTextChangedListener(
                object : TextWatcher {
                    override fun afterTextChanged(s: Editable?) {
                        updateOkButtonState()
                    }

                    override fun beforeTextChanged(
                        s: CharSequence?,
                        start: Int,
                        count: Int,
                        after: Int,
                    ) = Unit

                    override fun onTextChanged(
                        s: CharSequence?,
                        start: Int,
                        before: Int,
                        count: Int,
                    ) = Unit
                },
            )

            alert.setView(customView)

            alert.setPositiveButton(context.getString(R.string.ok)) { _, _ ->
                reviewCallback.disableButtons()

                val reason =
                    formatReason(
                        context,
                        reasonListEnglish,
                        mUserReason,
                        otherNotesEditText?.text?.toString()?.trim(),
                    )

                Timber.d("thread is askReasonAndExecute %s", Thread.currentThread().name)

                if (media != null) {
                    Single
                        .defer { makeDeletion(context, media, reason) }
                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe({ reviewCallback.onSuccess() }, { throwable ->
                            handleReviewNominationFailure(context, viewUtil, reviewCallback, throwable)
                        })
                }
            }
            alert.setNegativeButton(
                context.getString(R.string.cancel),
            ) { _, _ -> reviewCallback.onFailure() }

            d = alert.create()
            d?.setOnShowListener {
                // Safely initialize the OK button state after the dialog is fully shown
                d?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = false
            }
            d?.show()
        }

        /**
         * Use the same option order in the dialog and in the English nomination.
         */
        private fun deletionReasonIds(problem: ReviewController.DeleteReason): List<Int> =
            when (problem) {
                ReviewController.DeleteReason.SPAM ->
                    listOf(
                        R.string.delete_helper_ask_spam_selfie,
                        R.string.delete_helper_ask_spam_blurry,
                        R.string.delete_helper_ask_spam_nonsense,
                        R.string.delete_helper_ask_spam_other,
                    )

                ReviewController.DeleteReason.COPYRIGHT_VIOLATION ->
                    listOf(
                        R.string.delete_helper_ask_reason_copyright_press_photo,
                        R.string.delete_helper_ask_reason_copyright_internet_photo,
                        R.string.delete_helper_ask_reason_copyright_logo,
                        R.string.delete_helper_ask_reason_copyright_no_freedom_of_panorama,
                    )

                else -> emptyList()
            }

        /**
         * Keep the selected indexes aligned with the order of the displayed reason choices.
         */
        private fun addReasonCheckboxes(
            context: Context,
            checkboxContainer: LinearLayout,
            reasonList: List<String>,
            selectedReasons: MutableList<Int>,
            onSelectionChanged: () -> Unit,
        ) {
            // Create checkboxes dynamically
            reasonList.forEachIndexed { index, reason ->
                val checkBox = CheckBox(context)
                checkBox.text = reason
                checkBox.setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked) {
                        selectedReasons.add(index)
                    } else {
                        selectedReasons.remove(index)
                    }
                    onSelectionChanged()
                }
                checkboxContainer.addView(checkBox)
            }
        }

        /**
         * Use English reason labels in display order and append the user's notes.
         */
        private fun formatReason(
            context: Context,
            englishReasons: List<String>,
            selectedReasons: List<Int>,
            otherNotes: String?,
        ): String =
            buildString {
                append(
                    getLocalizedResources(context, Locale.ENGLISH)
                        .getString(R.string.delete_helper_ask_alert_set_positive_button_reason),
                )
                append(" ")

                selectedReasons.sorted().forEachIndexed { index, position ->
                    append(englishReasons[position])
                    if (index != selectedReasons.lastIndex) {
                        append(", ")
                    }
                }

                // Add other notes if provided
                if (!otherNotes.isNullOrBlank()) {
                    if (selectedReasons.isNotEmpty()) {
                        append(". ")
                    }
                    append(otherNotes)
                }
            }

        /**
         * returns the instance of shown AlertDialog,
         * used for taking reference during unit test
         */
        fun getDialog(): AlertDialog? = d

        /**
         * returns the instance of shown DialogInterface.OnMultiChoiceClickListener,
         * used for taking reference during unit test
         */
        fun getListener(): DialogInterface.OnMultiChoiceClickListener? = listener
    }

/** Handles rejected or failed nominations from the peer review screen. */
private fun handleReviewNominationFailure(
    context: Context,
    viewUtil: ViewUtilWrapper,
    reviewCallback: ReviewController.ReviewCallback,
    throwable: Throwable,
) {
    when {
        throwable is InvalidLoginTokenException -> reviewCallback.onTokenException(throwable)
        throwable is MwException && throwable.errorCode == "articleexists" -> {
            viewUtil.showShortToast(context, context.getString(R.string.nominated_for_deletion))
            reviewCallback.onSuccess()
            return
        }
        else -> reviewCallback.onFailure()
    }
    reviewCallback.enableButtons()
}
