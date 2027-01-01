package fr.free.nrw.commons.delete

import android.content.Context
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import fr.free.nrw.commons.utils.ViewUtilWrapper
import io.reactivex.Single
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.rx2.rxSingle
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * This class handles the reason for deleting a Media object
 */
@Singleton
class ReasonBuilder
    @Inject
    constructor(
        private val context: Context,
        private val sessionManager: SessionManager,
        private val okHttpJsonApiClient: OkHttpJsonApiClient,
        private val viewUtilWrapper: ViewUtilWrapper,
    ) {
        /**
         * To process the reason and append the media's upload date and uploaded_by_me string
         * @param media
         * @param reason
         * @return
         */
        fun getReason(
            media: Media?,
            reason: String?,
        ): Single<String> {
            if (media == null || reason == null) {
                return Single.just("Not known")
            }
            return getAndAppendFileUsage(media, reason)
        }

        /**
         * Formats the upload date in English UTC for Commons deletion requests.
         *
         * @return formatted date string (e.g. "16 Sep 2024"), or null if unavailable.
         */
        private fun prettyUploadedDate(media: Media): String? {
            val date = media.dateUploaded ?: return null
            val formatter =
                SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
            return formatter.format(date)
        }

        private fun getAndAppendFileUsage(
            media: Media,
            reason: String,
        ): Single<String> {
            return rxSingle(context = Dispatchers.IO) {
                if (!checkAccount()) return@rxSingle ""

                val globalFileUsage =
                    okHttpJsonApiClient.getGlobalFileUsages(
                        fileName = media.filename,
                        pageSize = DEFAULT_FILE_USAGE_PAGE_SIZE,
                    )
                val globalUsages = globalFileUsage?.query?.pages?.sumOf { it.fileUsage.size } ?: 0

                appendArticlesUsed(globalUsages, media, reason)
            }
        }

        /**
         * Returns true when [uploader] matches [currentUser] using MediaWiki's
         * first-character case-insensitive username rule.
         */
        private fun isOwnUpload(
            uploader: String?,
            currentUser: String?,
        ): Boolean {
            val trimmedUploader = uploader?.trim()
            val trimmedUser = currentUser?.trim()
            if (trimmedUploader.isNullOrEmpty() || trimmedUser.isNullOrEmpty()) {
                return false
            }
            return trimmedUser.first().equals(trimmedUploader.first(), ignoreCase = true) &&
                trimmedUser.drop(1) == trimmedUploader.drop(1)
        }

        /**
         * Appends English uploader, upload date, and global article usage metadata
         * to [reason] for Wikimedia Commons deletion requests.
         *
         * @param fileUsages Number of global article usages returned by the API.
         * @param media Media file whose uploader and upload date are included.
         * @param reason Base deletion reason entered or selected by the user.
         */
        private fun appendArticlesUsed(
            fileUsages: Int,
            media: Media,
            reason: String,
        ): String {
            val uploaderClause =
                when {
                    isOwnUpload(media.user, sessionManager.userName) -> "Uploaded by myself"
                    !media.user.isNullOrBlank() -> "Uploaded by ${media.user?.trim()}"
                    else -> "Uploaded"
                }
            val dateClause = prettyUploadedDate(media)?.let { " on $it" } ?: ""
            val usageClause =
                when (fileUsages) {
                    0 -> "used in 0 articles"
                    1 -> "used in at least 1 article"
                    else -> "used in at least $fileUsages articles"
                }
            val metadata = "$uploaderClause$dateClause, $usageClause."
            val trimmedReason = reason.trim()
            val separator =
                when {
                    trimmedReason.isEmpty() -> ""
                    trimmedReason.last() in SENTENCE_ENDINGS -> " "
                    else -> ". "
                }
            return "$trimmedReason$separator$metadata".also { Timber.i("New Reason %s", it) }
        }

        /**
         * check to ensure that user is logged in
         * @return
         */
        private fun checkAccount(): Boolean =
            if (!sessionManager.doesAccountExist()) {
                Timber.d("Current account is null")
                viewUtilWrapper.showLongToast(context, context.getString(R.string.user_not_logged_in))
                sessionManager.forceLogin(context)
                false
            } else {
                true
            }

        private companion object {
            private const val DEFAULT_FILE_USAGE_PAGE_SIZE = 10
            val SENTENCE_ENDINGS = setOf('.', '!', '?')
        }
    }
