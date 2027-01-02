package fr.free.nrw.commons.description

import android.os.Bundle
import android.os.Parcelable
import android.speech.RecognizerIntent
import android.view.View
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.auth.csrf.InvalidLoginTokenException
import fr.free.nrw.commons.databinding.ActivityDescriptionEditBinding
import fr.free.nrw.commons.description.EditDescriptionConstants.BASE_REVISION
import fr.free.nrw.commons.description.EditDescriptionConstants.LIST_OF_DESCRIPTION_AND_CAPTION
import fr.free.nrw.commons.description.EditDescriptionConstants.WIKITEXT
import fr.free.nrw.commons.recentlanguages.RecentLanguagesDao
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.theme.BaseActivity
import fr.free.nrw.commons.utils.applyEdgeToEdgeBottomInsets
import fr.free.nrw.commons.upload.UploadMediaDetail
import fr.free.nrw.commons.upload.UploadMediaDetailAdapter
import fr.free.nrw.commons.utils.applyEdgeToEdgeTopPaddingInsets
import io.reactivex.Single
import timber.log.Timber
import javax.inject.Inject

/**
 * Activity for populating and editing existing description and caption
 */
class DescriptionEditActivity :
    BaseActivity(),
    UploadMediaDetailAdapter.EventListener {
    /**
     * Adapter for showing UploadMediaDetail in the activity
     */
    private lateinit var uploadMediaDetailAdapter: UploadMediaDetailAdapter

    /**
     * Recyclerview for recycling data in views
     */
    @JvmField
    var rvDescriptions: RecyclerView? = null

    /**
     * Current wikitext
     */
    var wikiText: String? = null

    /**
     * Revision that [wikiText] comes from
     */
    private var baseRevision = 0L

    /**
     * Media object
     */
    var media: Media? = null

    /**
     * Saved language
     */
    private lateinit var savedLanguageValue: String

    /**
     * For showing progress dialog
     */
    private val dialogs = DescriptionEditDialogs(this)

    /** Keeps the running edits alive when the activity is recreated. */
    internal lateinit var viewModel: DescriptionEditViewModel

    @Inject
    lateinit var recentLanguagesDao: RecentLanguagesDao

    private lateinit var binding: ActivityDescriptionEditBinding

    private var descriptionAndCaptions: MutableList<UploadMediaDetail>? = null

    private val voiceInputResultLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result: ActivityResult ->
        onVoiceInput(result)
    }

    @Inject lateinit var descriptionEditHelper: DescriptionEditHelper

    @Inject lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityDescriptionEditBinding.inflate(layoutInflater)
        applyEdgeToEdgeBottomInsets(binding.btnEditSubmit)
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = false
        binding.toolbar.applyEdgeToEdgeTopPaddingInsets()
        setContentView(binding.root)

        viewModel = ViewModelProvider(this)[DescriptionEditViewModel::class.java]
        viewModel.state.observe(this) { state ->
            when (state) {
                DescriptionEditState.Saving -> dialogs.showLoggingProgressBar()
                DescriptionEditState.Finished -> {
                    dialogs.dismissLoggingProgressBar()
                    if (!isFinishing && !isDestroyed) {
                        finish()
                    }
                }
                DescriptionEditState.Idle -> Unit
            }
        }

        val bundle = intent.extras

        if (savedInstanceState != null) {
            descriptionAndCaptions = savedInstanceState.getParcelableArrayList(LIST_OF_DESCRIPTION_AND_CAPTION)
            wikiText = savedInstanceState.getString(WIKITEXT)
            baseRevision = savedInstanceState.getLong(BASE_REVISION)
            savedLanguageValue = savedInstanceState.getString(Prefs.DESCRIPTION_LANGUAGE)!!
            media = savedInstanceState.getParcelable("media")
        } else {
            descriptionAndCaptions =
                bundle!!.getParcelableArrayList(LIST_OF_DESCRIPTION_AND_CAPTION)!!
            wikiText = bundle.getString(WIKITEXT)
            baseRevision = bundle.getLong(BASE_REVISION)
            savedLanguageValue = bundle.getString(Prefs.DESCRIPTION_LANGUAGE)!!
            media = bundle.getParcelable("media")
        }
        initRecyclerView(descriptionAndCaptions)

        binding.btnEditSubmit.setOnClickListener(::onSubmitButtonClicked)
        binding.toolbarBackButton.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    /**
     * Initializes the RecyclerView
     * @param descriptionAndCaptions list of description and caption
     */
    private fun initRecyclerView(descriptionAndCaptions: MutableList<UploadMediaDetail>?) {
        uploadMediaDetailAdapter =
            UploadMediaDetailAdapter(
                this,
                savedLanguageValue,
                descriptionAndCaptions ?: mutableListOf(),
                recentLanguagesDao,
                voiceInputResultLauncher
            )

        uploadMediaDetailAdapter.callback = UploadMediaDetailAdapter.Callback(dialogs::showInfoAlert)
        uploadMediaDetailAdapter.eventListener = this
        rvDescriptions = binding.rvDescriptionsCaptions
        rvDescriptions!!.layoutManager = LinearLayoutManager(this)
        rvDescriptions!!.adapter = uploadMediaDetailAdapter
    }

    override fun onPrimaryCaptionTextChange(isNotEmpty: Boolean) = Unit

    override fun onMediaDetailsChanged() = Unit

    private fun onVoiceInput(result: ActivityResult) {
        if (result.resultCode == RESULT_OK && result.data != null) {
            val resultData = result.data!!.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            uploadMediaDetailAdapter.handleSpeechResult(resultData!![0])
        } else {
            Timber.e("Error %s", result.resultCode)
        }
    }

    /**
     * Adds new language item to RecyclerView
     */
    override fun addLanguage() {
        val uploadMediaDetail = UploadMediaDetail()
        uploadMediaDetail.isManuallyAdded = true // This was manually added by the user
        uploadMediaDetailAdapter.addDescription(uploadMediaDetail)
        rvDescriptions!!.smoothScrollToPosition(uploadMediaDetailAdapter.itemCount - 1)
    }

    // View.OnClickListener method reference, see onCreate
    @Suppress("UnusedParameter")
    private fun onSubmitButtonClicked(view: View) {
        if (viewModel.isSaving) return
        val uploadMediaDetails = uploadMediaDetailAdapter.items
        updateDescription(uploadMediaDetails)
    }

    /**
     * Updates newly added descriptions in the wikiText and send to calling fragment
     * @param uploadMediaDetails descriptions and captions
     */
    private fun updateDescription(uploadMediaDetails: List<UploadMediaDetail?>) {
        val details = uploadMediaDetails.filterNotNull()
        val updatedWikiText = replaceDescriptionParameter(wikiText!!, details)
        editDescription(media!!, updatedWikiText, ArrayList(details))
    }

    /**
     * Edits description and caption
     * @param media media object
     * @param updatedWikiText updated wiki text
     * @param uploadMediaDetails descriptions and captions
     */
    private fun editDescription(
        media: Media,
        updatedWikiText: String,
        uploadMediaDetails: ArrayList<UploadMediaDetail>,
    ) {
        // The description and the captions all edit the same file page, so they are sent one
        // after the other. Sent together, the later edit can be refused as an edit conflict,
        // which happens when they all wait for an hCaptcha and are retried at the same time.
        val edits = mutableListOf<Single<Boolean>>()
        // Never post a blank page: if the wikitext failed to load, saving a
        // caption edit must not wipe the file page. Captions are edited through
        // a separate API call below and can still be saved.
        if (updatedWikiText.isBlank()) {
            Timber.e("Skipping description edit: updated wikitext is blank")
        } else try {
            edits +=
                descriptionEditHelper
                    .addDescription(
                        applicationContext,
                        media,
                        updatedWikiText,
                        baseRevision,
                    ).doOnSuccess { Timber.d("Descriptions are added.") }
                    .doOnError { error -> Timber.e(error, "Description edit failed") }
                    // A failed edit must not stop the captions after it
                    .onErrorReturnItem(false)
        } catch (e: InvalidLoginTokenException) {
            Timber.e(e, "Invalid login token while editing the description, logging out")
            val username: String? = sessionManager.userName
            val logoutListener =
                CommonsApplication.BaseLogoutListener(
                    this,
                    getString(R.string.invalid_login_message),
                    username,
                )

            val commonsApplication = CommonsApplication.instance
            if (commonsApplication != null) {
                commonsApplication.clearApplicationData(this, logoutListener)
            }
        }

        for (mediaDetail in uploadMediaDetails) {
            val language = mediaDetail.languageCode ?: continue
            try {
                edits +=
                    descriptionEditHelper
                        .addCaption(
                            applicationContext,
                            media,
                            language,
                            mediaDetail.captionText,
                        ).doOnSuccess { Timber.d("Caption is added.") }
                        .doOnError { error -> Timber.e(error, "Caption edit failed") }
                        .onErrorReturnItem(false)
            } catch (e: InvalidLoginTokenException) {
                Timber.e(e, "Invalid login token while editing a caption, logging out")
                val username = sessionManager.userName
                val logoutListener =
                    CommonsApplication.BaseLogoutListener(
                        this,
                        getString(R.string.invalid_login_message),
                        username,
                    )

                val commonsApplication = CommonsApplication.instance
                if (commonsApplication != null) {
                    commonsApplication.clearApplicationData(this, logoutListener)
                }
            }
        }
        viewModel.sendOneAfterTheOther(edits)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putParcelableArrayList(
            LIST_OF_DESCRIPTION_AND_CAPTION,
            uploadMediaDetailAdapter.items as ArrayList<out Parcelable?>,
        )
        outState.putString(WIKITEXT, wikiText)
        outState.putLong(BASE_REVISION, baseRevision)
        outState.putString(Prefs.DESCRIPTION_LANGUAGE, savedLanguageValue)
        // save Media
        outState.putParcelable("media", media)
    }
}
