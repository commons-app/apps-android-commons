package fr.free.nrw.commons.settings

import android.Manifest.permission
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.appcompat.app.AlertDialog
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.recyclerview.widget.RecyclerView.Adapter
import com.karumi.dexter.Dexter
import com.karumi.dexter.MultiplePermissionsReport
import com.karumi.dexter.PermissionToken
import com.karumi.dexter.listener.PermissionRequest
import com.karumi.dexter.listener.multi.MultiplePermissionsListener
import fr.free.nrw.commons.R
import fr.free.nrw.commons.activity.SingleWebViewActivity
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.campaigns.CampaignView
import fr.free.nrw.commons.contributions.ContributionCameraCoordinator
import fr.free.nrw.commons.contributions.ContributionUploadCoordinator
import fr.free.nrw.commons.di.ApplicationlessInjection
import fr.free.nrw.commons.filepicker.FilePicker
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.kvstore.displayDeletionButton
import fr.free.nrw.commons.kvstore.hasUserManuallyRemovedLocation
import fr.free.nrw.commons.kvstore.loginSkipped
import fr.free.nrw.commons.location.LocationServiceManager
import fr.free.nrw.commons.logging.CommonsLogSender
import fr.free.nrw.commons.recentlanguages.RecentLanguagesDao
import fr.free.nrw.commons.settings.sync.SettingsSyncUIHandler
import fr.free.nrw.commons.settings.sync.SyncUIContext
import fr.free.nrw.commons.utils.DialogOptions
import fr.free.nrw.commons.utils.DialogUtil
import fr.free.nrw.commons.utils.PermissionUtils
import fr.free.nrw.commons.utils.StringUtil
import fr.free.nrw.commons.utils.ViewUtil
import fr.free.nrw.commons.utils.handleWebUrl
import io.reactivex.disposables.CompositeDisposable
import java.util.Locale
import javax.inject.Inject
import javax.inject.Named

class SettingsFragment : PreferenceFragmentCompat() {

    @Inject
    @field: Named("default_preferences")
    lateinit var defaultKvStore: JsonKvStore

    @Inject
    lateinit var commonsLogSender: CommonsLogSender

    @Inject
    lateinit var recentLanguagesDao: RecentLanguagesDao

    @Inject
    lateinit var cameraCoordinator: ContributionCameraCoordinator

    @Inject
    lateinit var uploadCoordinator: ContributionUploadCoordinator

    @Inject
    lateinit var locationManager: LocationServiceManager

    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var settingsSyncUIHandler: SettingsSyncUIHandler

    private val compositeDisposable = CompositeDisposable()

    internal val languageController = SettingsLanguageController(this)

    private var vanishAccountPreference: Preference? = null
    private var themeListPreference: ListPreference? = null
    private var showDeletionButtonPreference: Preference? = null

    private lateinit var inAppCameraLocationPermissionLauncher: ActivityResultLauncher<Array<String>>

    private val cameraPickLauncherForResult: ActivityResultLauncher<Intent> =
        registerForActivityResult(StartActivityForResult()) { result ->
        uploadCoordinator.handleActivityResultWithCallback(
            requireActivity(),
            object: FilePicker.HandleActivityResult {
                override fun onHandleActivityResult(callbacks: FilePicker.Callbacks) {
                    FilePicker.onPictureReturnedFromCamera(
                        result,
                        requireActivity(),
                        callbacks
                    )
                }
        })
    }

    /**
     * to be called when the fragment creates preferences
     * @param savedInstanceState the previously saved state
     * @param rootKey the root key for preferences
     */
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        ApplicationlessInjection
            .getInstance(requireActivity().applicationContext)
            .commonsApplicationComponent
            .inject(this)

        // Set the preferences from an XML resource
        setPreferencesFromResource(R.xml.preferences, rootKey)

        themeListPreference = findPreference(Prefs.KEY_THEME_VALUE)
        prepareTheme()

        inAppCameraLocationPermissionLauncher =
            registerForActivityResult(
                RequestMultiplePermissions(),
            ) { result ->
                if (!result.values.all { it } &&
                    shouldShowRequestPermissionRationale(permission.ACCESS_FINE_LOCATION)
                ) {
                    cameraCoordinator.handleShowRationaleFlowCameraLocation(
                        requireActivity(),
                        inAppCameraLocationPermissionLauncher,
                        cameraPickLauncherForResult,
                    )
                }
            }

        languageController.setupLanguagePreferences()
        setupPreferenceListeners()

        settingsSyncUIHandler.setupSyncPreferences(
            backupPref = findPreference("backupSettings"),
            restorePref = findPreference("restoreSettings"),
            uiContext =
                SyncUIContext(
                    context = requireContext(),
                    activity = requireActivity(),
                    layoutInflater = layoutInflater,
                    compositeDisposable = compositeDisposable,
                    isFragmentAdded = { isAdded },
                ),
        )

        // Disable some settings when not logged in.
        if (defaultKvStore.loginSkipped) {
            LOGGED_OUT_DISABLED_KEYS.forEach { key ->
                findPreference<Preference>(key)?.isEnabled = false
            }
        }
    }

    private fun setupPreferenceListeners() {
        vanishAccountPreference = findPreference(Prefs.VANISHED_ACCOUNT)
        vanishAccountPreference?.setOnPreferenceClickListener {
            AlertDialog
                .Builder(requireContext())
                .setTitle(R.string.account_vanish_request_confirm_title)
                .setMessage(StringUtil.fromHtml(getString(R.string.account_vanish_request_confirm)))
                .setNegativeButton(R.string.cancel) { dialog, _ -> dialog.dismiss() }
                .setPositiveButton(R.string.vanish_account) { dialog, _ ->
                    SingleWebViewActivity.showWebView(
                        context = requireActivity(),
                        url = VANISH_ACCOUNT_URL,
                        successUrl = VANISH_ACCOUNT_SUCCESS_URL,
                    )
                    dialog.dismiss()
                }.show()
            true
        }

        findPreference<MultiSelectListPreference>(Prefs.MANAGED_EXIF_TAGS)
            ?.setOnPreferenceChangeListener { _, newValue ->
                if (newValue is HashSet<*> && !newValue.contains(getString(R.string.exif_tag_location))) {
                    defaultKvStore.hasUserManuallyRemovedLocation = true
                }
                true
            }

        findPreference<Preference>("inAppCameraLocationPref")
            ?.setOnPreferenceChangeListener { _, newValue ->
                if (newValue as Boolean) {
                    createDialogsAndHandleLocationPermissions()
                }
                true
            }

        showDeletionButtonPreference = findPreference("displayDeletionButton")
        showDeletionButtonPreference?.setOnPreferenceChangeListener { _, newValue ->
            // Save preference when user toggles the button
            defaultKvStore.displayDeletionButton = newValue as Boolean
            true
        }

        findPreference<Preference>("becomeBetaTester")
            ?.setOnPreferenceClickListener {
                handleWebUrl(requireActivity(), Uri.parse(getString(R.string.beta_opt_in_link)))
                true
            }

        findPreference<Preference>("sendLogFile")
            ?.setOnPreferenceClickListener {
                checkPermissionsAndSendLogs()
                true
            }

        findPreference<Preference>("openDocumentPhotoPickerPref")
            ?.setOnPreferenceChangeListener { _, newValue ->
                if (!(newValue as Boolean)) {
                    showLocationLossWarning()
                }
                true
            }
    }

    override fun onDestroyView() {
        settingsSyncUIHandler.dismissProgressDialog()
        compositeDisposable.clear()
        super.onDestroyView()
    }

    /**
     * Asks users to provide location access.
     */
    private fun createDialogsAndHandleLocationPermissions() {
        inAppCameraLocationPermissionLauncher.launch(
            arrayOf(
                permission.ACCESS_FINE_LOCATION,
                permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    /**
     * On some devices, the new Photo Picker with GET_CONTENT takeover
     * redacts location tags from EXIF metadata
     *
     * Show warning to the user when ACTION_GET_CONTENT intent is enabled
     */
    private fun showLocationLossWarning() {
        DialogUtil.showAlertDialog(
            requireActivity(),
            DialogOptions(
                message = getString(R.string.location_loss_warning),
                positiveButtonText = getString(R.string.ok),
                negativeButtonText = getString(R.string.read_help_link),
                onPositiveBtnClick = { },
                onNegativeBtnClick = {
                    handleWebUrl(requireContext(), Uri.parse(GET_CONTENT_PICKER_HELP_URL))
                },
                onCancel = null,
            ),
        )
    }

    // Remove the space for icons in the settings menu.
    // This uses an internal API that shouldn't be used in app code,
    // but it appears to be the most robust way to do this at the moment,
    // disable the warning.
    @SuppressLint("RestrictedApi")
    override fun onCreateAdapter(preferenceScreen: PreferenceScreen): Adapter<PreferenceViewHolder>
    {
        return object : PreferenceGroupAdapter(preferenceScreen) {
            override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
                super.onBindViewHolder(holder, position)
                val iconFrame: View? = holder.itemView.findViewById(R.id.icon_frame)
                iconFrame?.visibility = View.GONE
            }
        }
    }

    /**
     * Sets the theme pref
     */
    private fun prepareTheme() {
        themeListPreference?.setOnPreferenceChangeListener { _, _ ->
            requireActivity().recreate()
            true
        }
    }

    /**
     * Changing the default app language with selected one and save it to SharedPreferences
     */
    fun setLocale(activity: Activity, userSelectedValue: String) {
        SettingsLanguageController.setLocale(activity, userSelectedValue)
    }

    @Suppress("LongLine")
    companion object {
        const val GET_CONTENT_PICKER_HELP_URL = "https://commons-app.github.io/docs.html#get-content"
        private const val VANISH_ACCOUNT_URL = "https://meta.m.wikimedia.org/wiki/Special:Contact/accountvanishapps"
        private const val VANISH_ACCOUNT_SUCCESS_URL =
            "https://meta.m.wikimedia.org/wiki/" +
                "Special:GlobalVanishRequest/vanished"
        private val LOGGED_OUT_DISABLED_KEYS =
            listOf(
                "useExternalStorage",
                "useAuthorName",
                "displayNearbyCardView",
                "descriptionDefaultLanguagePref",
                "displayLocationPermissionForCardView",
                CampaignView.CAMPAIGNS_DEFAULT_PREFERENCE,
                "managed_exif_tags",
                "openDocumentPhotoPickerPref",
                "inAppCameraLocationPref",
                "vanishAccount",
                "backupSettings",
                "restoreSettings",
            )

        /**
         * Create Locale based on different types of language codes
         * @param languageCode
         * @return Locale and throws error for invalid language codes
         */
        fun createLocale(languageCode: String): Locale =
            SettingsLanguageController.createLocale(languageCode)
    }

    /**
     * First checks for external storage permissions and then sends logs via email
     */
    private fun checkPermissionsAndSendLogs() {
        if (
            PermissionUtils.hasPermission(
                requireActivity(),
                PermissionUtils.PERMISSIONS_STORAGE
            )
        ) {
            commonsLogSender.sendWithNullable(requireActivity(), null)
        } else {
            requestExternalStoragePermissions()
        }
    }

    /**
     * Requests external storage permissions and shows a toast stating that log collection has
     * started
     */
    private fun requestExternalStoragePermissions() {
        Dexter.withActivity(requireActivity())
            .withPermissions(PermissionUtils.PERMISSIONS_STORAGE.asList())
            .withListener(object : MultiplePermissionsListener {
                override fun onPermissionsChecked(report: MultiplePermissionsReport) {
                    ViewUtil.showLongToast(requireActivity(), getString(R.string.log_collection_started))
                }

                override fun onPermissionRationaleShouldBeShown(
                    permissions: List<PermissionRequest>, token: PermissionToken
                ) {
                    // No action needed
                }
            })
            .onSameThread()
            .check()
    }

}
