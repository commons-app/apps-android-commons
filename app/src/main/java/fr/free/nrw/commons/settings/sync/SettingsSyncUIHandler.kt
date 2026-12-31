package fr.free.nrw.commons.settings.sync

import android.content.Context
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.FragmentActivity
import androidx.preference.Preference
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.databinding.ProgressDialogBinding
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.kvstore.loginSkipped
import fr.free.nrw.commons.utils.ViewUtil
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Provider
import javax.inject.Singleton

/**
 * UI context holder for sync preferences operations.
 */
data class SyncUIContext(
    val context: Context,
    val activity: FragmentActivity,
    val layoutInflater: LayoutInflater,
    val compositeDisposable: CompositeDisposable,
    val isFragmentAdded: () -> Boolean,
)

/**
 * UI delegate handling the backup/restore preferences and progress for SettingsFragment.
 */
@Singleton
class SettingsSyncUIHandler
    @Inject
    constructor(
        private val sessionManager: SessionManager,
        @param:Named("default_preferences") private val defaultKvStore: JsonKvStore,
        private val userSettingsSyncManagerProvider: Provider<UserSettingsSyncManager>,
    ) {
        private var activeProgressDialog: AlertDialog? = null

        /** The sync that is running, kept here so that it survives the screen being recreated. */
        private var activeSync: ActiveSync? = null

        /**
         * Sets up the backup and restore preferences, and shows the progress again if a sync is
         * still running, e.g. after a rotation.
         *
         * @param confirm asks the user to confirm the operation on the page of the given user
         */
        fun setupSyncPreferences(
            backupPref: Preference?,
            restorePref: Preference?,
            uiContext: SyncUIContext,
            confirm: (operation: SyncOperation, userName: String) -> Unit,
        ) {
            if (defaultKvStore.loginSkipped || !sessionManager.isUserLoggedIn) {
                backupPref?.isEnabled = false
                restorePref?.isEnabled = false
                return
            }

            backupPref?.setOnPreferenceClickListener {
                confirm(SyncOperation.BACKUP, sessionManager.userName ?: "")
                true
            }

            restorePref?.setOnPreferenceClickListener {
                confirm(SyncOperation.RESTORE, sessionManager.userName ?: "")
                true
            }

            activeSync?.let { observeSync(it, uiContext) }
        }

        /** Starts the operation and shows its progress and result. */
        fun startSync(
            operation: SyncOperation,
            uiContext: SyncUIContext,
        ) {
            val syncManager = userSettingsSyncManagerProvider.get()
            val result =
                when (operation) {
                    SyncOperation.BACKUP -> syncManager.backupToUserPage()
                    SyncOperation.RESTORE -> syncManager.restoreFromUserPage()
                }
            // Cached, so that a recreated screen gets the result of the same sync, and so that
            // the sync isn't cancelled halfway when the old screen stops waiting for it
            val sync = ActiveSync(operation, result.cache())
            activeSync = sync
            observeSync(sync, uiContext)
        }

        fun dismissProgressDialog() {
            activeProgressDialog?.dismiss()
            activeProgressDialog = null
        }

        private fun observeSync(
            sync: ActiveSync,
            uiContext: SyncUIContext,
        ) {
            showProgressDialog(uiContext)
            uiContext.compositeDisposable.add(
                sync.result
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe(
                        { success ->
                            finishSync()
                            if (!uiContext.isFragmentAdded()) return@subscribe
                            if (success) {
                                ViewUtil.showLongToast(
                                    uiContext.context,
                                    uiContext.context.getString(sync.operation.successMsgRes),
                                )
                                if (sync.operation == SyncOperation.RESTORE) {
                                    uiContext.activity.recreate()
                                }
                            } else {
                                showFailure(sync.operation, "", uiContext)
                            }
                        },
                        { throwable ->
                            finishSync()
                            if (!uiContext.isFragmentAdded()) return@subscribe
                            showFailure(sync.operation, throwable.localizedMessage ?: "", uiContext)
                        },
                    ),
            )
        }

        private fun showProgressDialog(uiContext: SyncUIContext) {
            val dialogBinding = ProgressDialogBinding.inflate(uiContext.layoutInflater)
            dialogBinding.progressDialogText.text = uiContext.context.getString(R.string.sync_in_progress)
            activeProgressDialog =
                AlertDialog
                    .Builder(uiContext.context)
                    .setView(dialogBinding.root)
                    .setCancelable(false)
                    .create()
            activeProgressDialog?.show()
        }

        private fun finishSync() {
            activeSync = null
            dismissProgressDialog()
        }

        private fun showFailure(
            operation: SyncOperation,
            reason: String,
            uiContext: SyncUIContext,
        ) {
            ViewUtil.showLongToast(
                uiContext.context,
                uiContext.context.getString(operation.failedMsgRes, reason),
            )
        }

        private class ActiveSync(
            val operation: SyncOperation,
            val result: Single<Boolean>,
        )
    }
