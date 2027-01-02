package fr.free.nrw.commons.upload.mediaDetails

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView.ScaleType
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.LinearLayoutManager
import com.github.chrisbanes.photoview.PhotoView
import fr.free.nrw.commons.R
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.kvstore.BasicKvStore
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.recentlanguages.RecentLanguagesDao
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.upload.PendingWikidataItem
import fr.free.nrw.commons.upload.UploadBaseFragment
import fr.free.nrw.commons.upload.UploadMediaDetail
import fr.free.nrw.commons.upload.UploadMediaDetailAdapter
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaPresenter.Companion.presenterCallback
import fr.free.nrw.commons.utils.ActivityUtils.startActivityWithFlags
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import fr.free.nrw.commons.utils.handleKeyboardInsets
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.ArrayList
import java.util.Objects
import javax.inject.Inject
import javax.inject.Named

/** First two bytes (SOI marker) of a well-formed JPEG file. */
private const val JPEG_SOI_MARKER = 0xFFD8
private const val PHOTO_VIEW_MAX_SCALE = 10.0f
private const val DISABLED_VIEW_ALPHA = 0.5f

// File, EXIF and dialog helpers can fail with IO or platform-specific runtime errors at this UI boundary.

/** Owns the lifecycle and setup of one upload media details step. */
@Suppress("TooGenericExceptionCaught")
class UploadMediaDetailFragment private constructor(
    private val mediaView: UploadMediaDetailView,
) : UploadBaseFragment(),
    UploadMediaDetailsContract.View by mediaView,
    UploadMediaDetailAdapter.EventListener by mediaView.metadata {
    /** Creates a fragment with its own upload view state. */
    constructor() : this(UploadMediaDetailView())

    init {
        mediaView.fragment = this
        mediaView.bindingProvider = { _binding }
        mediaView.adapterProvider = { uploadMediaDetailAdapter }
        mediaView.storeProvider = { basicKvStore }
        mediaView.editLauncher = { startForEditActivityResult.launch(it) }
        mediaView.locationLauncher = { startForResult.launch(it) }
    }

    private lateinit var startForResult: ActivityResultLauncher<Intent>
    private lateinit var startForEditActivityResult: ActivityResultLauncher<Intent>
    private lateinit var voiceInputResultLauncher: ActivityResultLauncher<Intent>

    @Inject
    lateinit var presenter: UploadMediaDetailsContract.UserActionListener

    @Inject
    @field:Named("default_preferences")
    lateinit var defaultKvStore: JsonKvStore

    @Inject
    lateinit var recentLanguagesDao: RecentLanguagesDao

    @Inject
    @field:Named("media_playback")
    lateinit var playbackHttpClient: OkHttpClient

    /** Plays audio and video files after the user taps Play. */
    internal val filePlayer = UploadFilePlayer(::requireContext, { _binding }, { playbackHttpClient })

    /**
     * True when user removes location from the current image
     */
    var hasUserRemovedLocation = false

    /**
     * inAppPictureLocation: use location recorded while using the in-app camera if device camera
     * does not record it in the EXIF
     */
    var inAppPictureLocation: LatLng? = null

    @Suppress("ktlint:standard:backing-property-naming")
    private var _binding: FragmentUploadMediaDetailFragmentBinding? = null
    private val binding: FragmentUploadMediaDetailFragmentBinding get() = _binding!!

    /** True when the user has entered a primary caption on this media step. */
    internal val hasPrimaryCaption: Boolean get() = _binding?.btnNext?.isEnabled == true
    internal val headerBinding: FragmentUploadMediaDetailFragmentBinding? get() = _binding

    private var basicKvStore: BasicKvStore? = null
    internal var uploadableFile: UploadableFile? = null
    internal var hasChangedTrim = false
    internal var place: Place? = null
    internal var pendingWikidataItem: PendingWikidataItem? = null
    private lateinit var uploadMediaDetailAdapter: UploadMediaDetailAdapter
    var indexOfFragment = 0
    var isExpanded = true
    var fragmentCallback: UploadMediaDetailFragmentCallback? = null
        set(value) {
            field = value
            UploadMediaPresenter.presenterCallback = value
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(filePlayer)
        mediaView.listenForTrim()

        if (savedInstanceState != null && uploadableFile == null) {
            uploadableFile = savedInstanceState.getParcelable(UPLOADABLE_FILE)
        }
        if (savedInstanceState != null && place == null) {
            place = savedInstanceState.getParcelable(PLACE)
        }
        if (savedInstanceState != null && pendingWikidataItem == null) {
            pendingWikidataItem = savedInstanceState.getParcelable(PENDING_WIKIDATA_ITEM)
        }
        if (savedInstanceState != null && savedInstanceState.isStateOf(uploadableFile)) {
            mediaView.editedImageUri = savedInstanceState.getParcelable(EDITED_IMAGE_URI)
        }
        // Register the ActivityResultLauncher for LocationPickerActivity
        startForResult =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                mediaView.locationController.onCameraPosition(result)
            }
        startForEditActivityResult =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult(), ::onEditActivityResult)
        voiceInputResultLauncher =
            registerForActivityResult(
                ActivityResultContracts.StartActivityForResult(),
                mediaView::onVoiceInput,
            )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentUploadMediaDetailFragmentBinding.inflate(inflater, container, false)
        _binding!!.mediaDetailCardView.handleKeyboardInsets()
        val preview = binding.backgroundImage
        preview.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val image = preview.drawable ?: return@addOnLayoutChangeListener
            val fillsWidth =
                image.intrinsicWidth.toLong() * preview.height >= image.intrinsicHeight.toLong() * preview.width
            preview.scaleType = if (fillsWidth) ScaleType.FIT_START else ScaleType.FIT_CENTER
        }
        // intialise the adapter early to prevent uninitialized access
        uploadMediaDetailAdapter =
            UploadMediaDetailAdapter(
                this,
                defaultKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, "")!!,
                recentLanguagesDao,
                voiceInputResultLauncher,
            )
        uploadMediaDetailAdapter.callback =
            UploadMediaDetailAdapter.Callback { titleStringID: Int, messageStringId: Int ->
                mediaView.dialogs.showInfoAlert(titleStringID, messageStringId)
            }
        uploadMediaDetailAdapter.eventListener = mediaView.metadata
        binding.rvDescriptions.layoutManager = LinearLayoutManager(context)
        binding.rvDescriptions.adapter = uploadMediaDetailAdapter
        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        basicKvStore = BasicKvStore(requireActivity(), "CurrentUploadImageQualities")

        // restore adapter items from savedInstanceState if available
        if (savedInstanceState != null && savedInstanceState.isStateOf(uploadableFile)) {
            val savedItems = savedInstanceState.getParcelableArrayList<UploadMediaDetail>(UPLOAD_MEDIA_DETAILS)
            Timber.d("Restoring state: savedItems size = %s", savedItems?.size ?: "null")
            if (savedItems != null && savedItems.isNotEmpty()) {
                uploadMediaDetailAdapter.items = savedItems
                mediaView.metadata.restoredDetailsPending = true
                mediaView.metadata.onMediaDetailsChanged()
            } else {
                // initialize with a default UploadMediaDetail if saved state is empty or null
                uploadMediaDetailAdapter.items = mutableListOf(UploadMediaDetail())
                Timber.d("Initialized default UploadMediaDetail due to empty or null savedItems")
            }
        } else {
            // intitialise with a default UploadMediaDetail for fresh fragment
            if (uploadMediaDetailAdapter.items.isEmpty()) {
                uploadMediaDetailAdapter.items = mutableListOf(UploadMediaDetail())
                Timber.d("Initialized default UploadMediaDetail for new fragment")
            }
        }

        if (fragmentCallback != null) {
            indexOfFragment = fragmentCallback!!.getIndexInViewFlipper(this)
            Timber.d("Fragment callback present, indexOfFragment = %d", indexOfFragment)
            initializeFragment()
        } else {
            Timber.w("Fragment callback is null, skipping initializeFragment")
        }

        try {
            // A video being converted is checked once it WebM is complete
            if (indexOfFragment >= 0 &&
                uploadableFile?.convertsFromVideo != true &&
                !presenter.getImageQuality(indexOfFragment, inAppPictureLocation, requireActivity())
            ) {
                Timber.d("Image quality check failed, redirecting to MainActivity")
                startActivityWithFlags(
                    requireActivity(),
                    MainActivity::class.java,
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            }
        } catch (e: Exception) {
            Timber.e(e, "Error during image quality check")
        }
    }

    /** "Edit Image", "Add Location" and the picture texts are only for pictures, not for audio or video */
    private val isImage get() = uploadableFile?.getMimeType(requireContext())?.startsWith("image/") ?: true

    internal fun initializeFragment() {
        if (_binding == null) return
        refreshStepHeader()
        if (!isImage) {
            uploadMediaDetailAdapter.captionInfo = R.string.caption_info_file
        }
        binding.tooltip.setOnClickListener {
            mediaView.dialogs.showInfoAlert(
                R.string.media_detail_step_title,
                mediaDetailsTooltip(uploadableFile?.getMimeType(requireContext()), uploadableFile?.getFilePath()),
            )
        }
        presenter.onAttachView(mediaView)
        presenter.setupBasicKvStoreFactory { BasicKvStore(requireActivity(), it) }

        presenter.pendingWikidataItem = pendingWikidataItem
        presenter.receiveImage(uploadableFile, place, inAppPictureLocation)

        if (binding.backgroundImage is PhotoView) {
            (binding.backgroundImage as PhotoView).setMaximumScale(PHOTO_VIEW_MAX_SCALE)
            Timber.d("PhotoView max scale set to 10.0f for deeper zoom.")
        }

        with(binding) {
            btnPrevious.isEnabled = indexOfFragment != 0
            btnPrevious.alpha = if (indexOfFragment == 0) DISABLED_VIEW_ALPHA else 1.0f

            mediaView.locationController.setupLocationStatus()

            // Jpegtran only supports lossless JPEG rotation, so we disable editing for other
            // formats. The cached file's extension isn't trustworthy: PickedFiles defaults it to
            // ".jpg" whenever the source content URI's MIME type can't be resolved, even though
            // the bytes may be some other format (see #6622). Check the actual file content (its
            // SOI marker) instead of trusting the extension.
            val filePath = uploadableFile?.getFilePath()?.toString() ?: ""
            val isJpeg = isJpegFile(filePath)
            // "Edit Image" and "Add Location" are only for pictures, not for audio or video
            llContainerActions.visibility = if (isImage) View.VISIBLE else View.GONE
            // Audio and video need the room above the card for their preview and progress
            mediaDetailCardView.limitHeight = !isImage
            llEditImage.alpha = if (isJpeg) 1.0f else DISABLED_VIEW_ALPHA
            // update the click listener to handle the both cases
            llEditImage.setOnClickListener {
                if (isJpeg) {
                    presenter.onEditButtonClicked(indexOfFragment)
                } else {
                    // dialog for non jpg formats
                    mediaView.dialogs.showInfoAlert(R.string.edit_image, R.string.edit_unsupported_format_explanation)
                }
            }

            btnNext.setOnClickListener {
                fragmentCallback?.clearPendingThumbnailNavigation()
                validateForNavigation()
            }
            btnPrevious.setOnClickListener { fragmentCallback?.onPreviousButtonClicked(indexOfFragment) }
            llContainerTitle.setOnClickListener { mediaView.metadata.expandCollapseLlMediaDetail(!isExpanded) }
            llLocationStatus.setOnClickListener { presenter.onMapIconClicked(indexOfFragment) }
            btnCopySubsequentMedia.setOnClickListener { mediaView.metadata.onButtonCopyTitleDescToSubsequentMedia() }
        }

        mediaView.metadata.attachImageViewScaleChangeListener()
    }

    private fun onEditActivityResult(result: ActivityResult) {
        if (result.resultCode == Activity.RESULT_OK) {
            val path = result.data!!.getStringExtra("editedImageFilePath")

            if (Objects.equals(path, "Error")) {
                Timber.e("Error in editing image")
                return
            }
            val uploadItem = mediaView.currentUploadItem()
            if (uploadItem == null) {
                Timber.e("No upload item for this fragment, the edited image was not applied")
                return
            }
            try {
                val editedFile = File(path!!)
                val editedUri = Uri.fromFile(editedFile)
                uploadItem.setContentAndMediaUri(editedUri)
                // Update uploadableFile so re-opening the edit screen loads
                // the already-edited image instead of the original
                uploadableFile = UploadableFile(editedUri, editedFile)

                // Store the edited URI so that any future onImageProcessed callback
                // (e.g. from an async receiveImage after activity recreation) won't
                // overwrite the preview with the original image.
                mediaView.editedImageUri = editedUri

                if (_binding != null) {
                    binding.backgroundImage.setImageURI(editedUri)
                }
                fragmentCallback!!.changeThumbnail(
                    indexOfFragment,
                    path,
                )
            } catch (e: Exception) {
                Timber.e(e)
            }
        }
    }

    /** Preserves the upload UI's exception handling around file and dialog operations. */
    internal fun handleUploadExceptions(
        action: () -> Unit,
        onError: (Exception) -> Unit,
    ) {
        try {
            action()
        } catch (e: Exception) {
            onError(e)
        }
    }

    /** Refreshes metadata when this upload step becomes visible. */
    override fun onBecameVisible() {
        super.onBecameVisible()
        mediaView.metadata.onBecameVisible()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        presenter.onDetachView()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        if (uploadableFile != null) {
            outState.putParcelable(UPLOADABLE_FILE, uploadableFile)
        }
        if (place != null) {
            outState.putParcelable(PLACE, place)
        }
        if (mediaView.editedImageUri != null) {
            outState.putParcelable(EDITED_IMAGE_URI, mediaView.editedImageUri)
        }
        if (pendingWikidataItem != null) {
            outState.putParcelable(PENDING_WIKIDATA_ITEM, pendingWikidataItem)
        }
        outState.putParcelableArrayList(
            UPLOAD_MEDIA_DETAILS,
            ArrayList(uploadMediaDetailAdapter.items),
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        _binding = null
    }

    interface UploadMediaDetailFragmentCallback : Callback {
        fun deletePictureAtIndex(index: Int)

        fun changeThumbnail(
            index: Int,
            uri: String,
        )
    }

    companion object {
        /**
         * A key for applicationKvStore. By this key we can retrieve the location of last UploadItem ex.
         * 12.3433,54.78897 from applicationKvStore.
         */
        const val LAST_LOCATION: String = "last_location_while_uploading"
        const val LAST_ZOOM: String = "last_zoom_level_while_uploading"
        const val UPLOADABLE_FILE: String = "uploadable_file"
        const val PLACE: String = "nearby_place"
        const val PENDING_WIKIDATA_ITEM: String = "pending_wikidata_item"
        const val UPLOAD_MEDIA_DETAILS: String = "upload_media_detail_adapter"
        private const val EDITED_IMAGE_URI: String = "edited_image_uri"
    }
}

private const val SHARED_STEP_OFFSET = 4

/** Refreshes the step counter and copy button visibility when upload files change. */
internal fun UploadMediaDetailFragment.refreshStepHeader() {
    val currentBinding = headerBinding ?: return
    val callback = fragmentCallback ?: return
    currentBinding.tvTitle.text =
        getString(
            R.string.step_count,
            indexOfFragment + 1,
            callback.totalNumberOfSteps,
            getString(R.string.media_detail_step_title),
        )
    currentBinding.btnCopySubsequentMedia.visibility =
        if (indexOfFragment == callback.totalNumberOfSteps - SHARED_STEP_OFFSET) View.GONE else View.VISIBLE
}

/** Runs the same validation checks as pressing Next before leaving this media step. */
internal fun UploadMediaDetailFragment.validateForNavigation() {
    // A trimmed video has no WebM until its new conversion is complete
    if (isTrimPending) {
        fragmentCallback?.clearPendingThumbnailNavigation()
        showLongToast(requireContext(), R.string.upload_trim_not_ready)
        return
    }
    presenter.displayLocDialog(
        indexOfFragment,
        inAppPictureLocation,
        hasUserRemovedLocation,
    )
}

/** True when this saved state was written by the fragment that shows [file]. */
private fun Bundle.isStateOf(file: UploadableFile?): Boolean =
    getParcelable<UploadableFile>(UploadMediaDetailFragment.UPLOADABLE_FILE)?.getFilePath() ==
        file?.getFilePath()

/** True if [filePath] starts with a JPEG SOI marker, regardless of its file extension. */
private fun isJpegFile(filePath: String): Boolean =
    try {
        RandomAccessFile(filePath, "r").use { raf ->
            raf.length() >= 2 && raf.readUnsignedShort() == JPEG_SOI_MARKER
        }
    } catch (e: IOException) {
        Timber.e(e, "Failed to read file content to check for JPEG SOI marker")
        false
    }
