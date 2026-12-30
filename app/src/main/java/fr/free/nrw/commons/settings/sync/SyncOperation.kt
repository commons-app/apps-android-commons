package fr.free.nrw.commons.settings.sync

import androidx.annotation.StringRes
import fr.free.nrw.commons.R

/**
 * The ways to sync the settings with the user page, and the texts shown for each of them.
 */
enum class SyncOperation(
    @param:StringRes val titleRes: Int,
    @param:StringRes val messageRes: Int,
    @param:StringRes val successMsgRes: Int,
    @param:StringRes val failedMsgRes: Int,
) {
    BACKUP(
        titleRes = R.string.sync_backup_confirm_title,
        messageRes = R.string.sync_backup_confirm_message,
        successMsgRes = R.string.sync_backup_success,
        failedMsgRes = R.string.sync_backup_failed,
    ),
    RESTORE(
        titleRes = R.string.sync_restore_confirm_title,
        messageRes = R.string.sync_restore_confirm_message,
        successMsgRes = R.string.sync_restore_success,
        failedMsgRes = R.string.sync_restore_failed,
    ),
}
