package fr.free.nrw.commons.media

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.StringRes
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.dispose
import coil3.load
import coil3.request.Disposable
import coil3.request.ImageRequest
import fr.free.nrw.commons.R
import fr.free.nrw.commons.customselector.database.NotForUploadStatus
import fr.free.nrw.commons.customselector.database.NotForUploadStatusDao
import fr.free.nrw.commons.customselector.database.UploadedStatusDao
import fr.free.nrw.commons.customselector.helper.CustomSelectorConstants
import fr.free.nrw.commons.customselector.helper.CustomSelectorConstants.SHOULD_REFRESH
import fr.free.nrw.commons.customselector.helper.ImageHelper
import fr.free.nrw.commons.customselector.helper.OnSwipeTouchListener
import fr.free.nrw.commons.customselector.model.CallbackStatus
import fr.free.nrw.commons.customselector.model.Image
import fr.free.nrw.commons.customselector.model.Result
import fr.free.nrw.commons.customselector.ui.selector.CustomSelectorViewModel
import fr.free.nrw.commons.customselector.ui.selector.CustomSelectorViewModelFactory
import fr.free.nrw.commons.databinding.ActivityZoomableBinding
import fr.free.nrw.commons.theme.BaseActivity
import fr.free.nrw.commons.upload.FileProcessor
import fr.free.nrw.commons.upload.FileUtilsWrapper
import fr.free.nrw.commons.utils.CustomSelectorUtils
import fr.free.nrw.commons.utils.applyEdgeToEdgeTopPaddingInsets
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import kotlin.collections.ArrayList

private const val MAX_ZOOM_DECODE_DIMENSION = 4096

/**
 * Activity for helping to view an image in full-screen mode with some other features
 * like zoom, and swap gestures
 */
class ZoomableActivity : BaseActivity() {
    private lateinit var imageUri: Uri

    /**
     * View model.
     */
    private lateinit var viewModel: CustomSelectorViewModel

    /**
     * Pref for saving states.
     */
    private lateinit var prefs: SharedPreferences

    private lateinit var binding: ActivityZoomableBinding

    var photoBackgroundColor: Int? = null

    /**
     * Total images present in folder
     */
    private var images: ArrayList<Image>? = null

    /**
     * Total selected images present in folder
     */
    private var selectedImages: ArrayList<Image>? = null

    /**
     * Present position of the image
     */
    private var position = 0

    /**
     * Present bucket ID
     */
    private var bucketId: Long = 0L

    /**
     * Determines whether the adapter should refresh
     */
    private var shouldRefresh = false

    /**
     * Asks Commons for a sharper preview of an SVG.
     */
    @Inject
    lateinit var mediaClient: MediaClient

    /**
     * FileUtilsWrapper class to get imageSHA1 from uri
     */
    @Inject
    lateinit var fileUtilsWrapper: FileUtilsWrapper

    /**
     * FileProcessor to pre-process the file.
     */
    @Inject
    lateinit var fileProcessor: FileProcessor

    /**
     * NotForUploadStatus Dao class for database operations
     */
    @Inject
    lateinit var notForUploadStatusDao: NotForUploadStatusDao

    /**
     * UploadedStatus Dao class for database operations
     */
    @Inject
    lateinit var uploadedStatusDao: UploadedStatusDao

    /**
     * View Model Factory.
     */
    @Inject
    lateinit var customSelectorViewModelFactory: CustomSelectorViewModelFactory

    /**
     * Coroutine Dispatchers and Scope.
     */
    private var defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
    private var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    private val scope: CoroutineScope = MainScope()
    private var isSystemBarsVisible = true
    private var sharpPreviewRequest: Disposable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityZoomableBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.topBar.applyEdgeToEdgeTopPaddingInsets(WindowInsetsCompat.Type.statusBars())
        binding.btnBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!images.isNullOrEmpty()) {
                        val returnIntent = Intent()
                        returnIntent.putParcelableArrayListExtra(
                            CustomSelectorConstants.NEW_SELECTED_IMAGES,
                            selectedImages,
                        )
                        returnIntent.putExtra(SHOULD_REFRESH, shouldRefresh)
                        setResult(Activity.RESULT_OK, returnIntent)
                        finish()
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            },
        )
        prefs =
            applicationContext.getSharedPreferences(
                ImageHelper.CUSTOM_SELECTOR_PREFERENCE_KEY,
                MODE_PRIVATE,
            )

        selectedImages =
            intent.getParcelableArrayListExtra(
                CustomSelectorConstants.TOTAL_SELECTED_IMAGES,
            )
        position = intent.getIntExtra(CustomSelectorConstants.PRESENT_POSITION, 0)
        bucketId = intent.getLongExtra(CustomSelectorConstants.BUCKET_ID, 0L)
        viewModel =
            ViewModelProvider(this, customSelectorViewModelFactory).get(
                CustomSelectorViewModel::class.java,
            )
        val origin = intent.getStringExtra(ZoomableActivityConstants.ORIGIN)

        /**
         * If origin is "null" it means that ZoomableActivity was created by the custom picker
         * (rather than by MediaDetailsFragment) so we need to show the first time popup in
         * full screen mode if needed.
         */
        if (origin == null) {
            if (prefs.getBoolean(CustomSelectorConstants.FULL_SCREEN_MODE_FIRST_LUNCH, true)) {
                // show welcome dialog on first launch
                showWelcomeDialog()
                prefs
                    .edit()
                    .putBoolean(
                        CustomSelectorConstants.FULL_SCREEN_MODE_FIRST_LUNCH,
                        false,
                    ).apply()
            }
        }

        val backgroundColor =
            intent.getIntExtra(
                ZoomableActivityConstants.PHOTO_BACKGROUND_COLOR,
                MediaDetailFragment.DEFAULT_IMAGE_BACKGROUND_COLOR,
            )

        if (backgroundColor != MediaDetailFragment.DEFAULT_IMAGE_BACKGROUND_COLOR) {
            photoBackgroundColor = backgroundColor
        }

        if (origin == "MediaDetails") {
            loadMediaDetailsImage()
        } else {
            viewModel.fetchImages()
            viewModel.result.observe(this) {
                handleResult(it)
            }
        }
    }

    private fun loadMediaDetailsImage() {
        if (intent.hasExtra(ZoomableActivityConstants.SVG_FILE_NAME) &&
            !intent.getBooleanExtra(ZoomableActivityConstants.SVG_HAS_PREVIEW, true)
        ) {
            init(null)
            onZoomImageLoadStarted()
            loadSharperSvgPreviewIfSvg(null)
        } else {
            init(intent.data)
        }
    }

    /**
     * Show Full Screen Mode Welcome Dialog.
     */
    private fun showWelcomeDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.full_screen_mode_info_dialog)
        dialog.setCancelable(false)
        (dialog.findViewById(R.id.btn_ok) as Button).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    /**
     * Handle view model result.
     */
    private fun handleResult(result: Result) {
        if (result.status is CallbackStatus.SUCCESS) {
            val filteredImages = ImageHelper.filterImages(result.images, bucketId)
            this.images = filteredImages
            if (filteredImages.isEmpty()) {
                finish()
            } else {
                position = position.coerceIn(0, filteredImages.size - 1)
                imageUri = filteredImages[position].uri
                Timber.d("URL = $imageUri")
                init(imageUri)
                onSwipe()
            }
        } else {
            binding.zoomProgressBar.visibility =
                if (result.status is CallbackStatus.FETCHING) View.VISIBLE else View.GONE
        }
    }

    /**
     * Handle swap gestures. Ex. onSwipeLeft, onSwipeRight, onSwipeUp, onSwipeDown
     */
    private fun onSwipe() {
        val sharedPreferences: SharedPreferences =
            getSharedPreferences(ImageHelper.CUSTOM_SELECTOR_PREFERENCE_KEY, 0)
        val showAlreadyActionedImages =
            sharedPreferences.getBoolean(ImageHelper.SHOW_ALREADY_ACTIONED_IMAGES_PREFERENCE_KEY, true)

        if (!images.isNullOrEmpty()) {
            binding.zoomable.setOnTouchListener(
                object : OnSwipeTouchListener(this) {
                    // Swipe left to view next image in the folder. (if available)
                    override fun onSwipeLeft() {
                        super.onSwipeLeft()
                        onLeftSwiped(showAlreadyActionedImages)
                    }

                    // Swipe right to view previous image in the folder. (if available)
                    override fun onSwipeRight() {
                        super.onSwipeRight()
                        onRightSwiped(showAlreadyActionedImages)
                    }

                    // Swipe up to select the picture (the equivalent of tapping it in non-fullscreen mode)
                    // and show the next picture skipping pictures that have either already been uploaded or
                    // marked as not for upload
                    override fun onSwipeUp() {
                        super.onSwipeUp()
                        onUpSwiped()
                    }

                    // Swipe down to mark that picture as "Not for upload" (the equivalent of selecting it then
                    // tapping "Mark as not for upload" in non-fullscreen mode), and show the next picture.
                    override fun onSwipeDown() {
                        super.onSwipeDown()
                        onDownSwiped()
                    }
                },
            )
        }
    }

    /**
     * Handles down swipe action
     */
    @Suppress("LongMethod")
    private fun onDownSwiped() {
        if (binding.zoomable.scale > 1.0f) {
            return
        }
        val currentImages = images
        if (currentImages.isNullOrEmpty()) {
            return
        }
        position = position.coerceIn(0, currentImages.size - 1)

        scope.launch {
            val imageSHA1 =
                CustomSelectorUtils.getImageSHA1(
                    currentImages[position].uri,
                    ioDispatcher,
                    fileUtilsWrapper,
                    contentResolver,
                )
            var isUploaded = uploadedStatusDao.countUploadedBySourceSHA1(imageSHA1)
            if (isUploaded > 0) {
                showShortToast(R.string.this_image_is_already_uploaded)
            } else {
                val imageModifiedSHA1 =
                    CustomSelectorUtils.generateModifiedSHA1(
                        currentImages[position],
                        defaultDispatcher,
                        this@ZoomableActivity,
                        fileProcessor,
                        fileUtilsWrapper,
                    )
                isUploaded =
                    uploadedStatusDao.findByModifiedImageSHA1(
                        imageModifiedSHA1,
                        true,
                    )
                if (isUploaded > 0) {
                    showShortToast(R.string.this_image_is_already_uploaded)
                } else {
                    insertInNotForUpload(currentImages[position])
                    showShortToast(R.string.image_marked_as_not_for_upload)
                    shouldRefresh = true
                    if (position < currentImages.size - 1) {
                        position++
                        init(currentImages[position].uri)
                    } else {
                        showShortToast(R.string.no_more_images_found)
                    }
                }
            }
        }
    }

    /**
     * Handles up swipe action
     */
    @Suppress("LongMethod")
    private fun onUpSwiped() {
        if (binding.zoomable.scale > 1.0f) {
            return
        }
        val currentImages = images
        if (currentImages.isNullOrEmpty()) {
            return
        }
        position = position.coerceIn(0, currentImages.size - 1)

        scope.launch {
            val imageSHA1 =
                CustomSelectorUtils.getImageSHA1(
                    currentImages[position].uri,
                    ioDispatcher,
                    fileUtilsWrapper,
                    contentResolver,
                )
            var isNonActionable = notForUploadStatusDao.find(imageSHA1)
            if (isNonActionable > 0) {
                showShortToast(R.string.can_not_select_this_image_for_upload)
            } else {
                isNonActionable =
                    uploadedStatusDao.countUploadedBySourceSHA1(imageSHA1)
                if (isNonActionable > 0) {
                    showShortToast(R.string.this_image_is_already_uploaded)
                } else {
                    val imageModifiedSHA1 =
                        CustomSelectorUtils.generateModifiedSHA1(
                            currentImages[position],
                            defaultDispatcher,
                            this@ZoomableActivity,
                            fileProcessor,
                            fileUtilsWrapper,
                        )
                    isNonActionable =
                        uploadedStatusDao.findByModifiedImageSHA1(
                            imageModifiedSHA1,
                            true,
                        )
                    if (isNonActionable > 0) {
                        showShortToast(R.string.this_image_is_already_uploaded)
                    } else {
                        val selected = selectedImages
                        if (selected != null && !selected.contains(currentImages[position])) {
                            selected.add(currentImages[position])
                            showShortToast(R.string.image_selected)
                        }
                        position = getNextActionableImage(position + 1)
                        position = position.coerceIn(0, currentImages.size - 1)
                        init(currentImages[position].uri)
                    }
                }
            }
        }
    }

    private fun showShortToast(
        @StringRes messageId: Int,
    ) {
        Toast.makeText(this, getString(messageId), Toast.LENGTH_SHORT).show()
    }

    /**
     * Handles right swipe action
     */
    private fun onRightSwiped(showAlreadyActionedImages: Boolean) {
        if (binding.zoomable.scale > 1.0f) {
            return
        }
        val currentImages = images
        if (currentImages.isNullOrEmpty()) {
            return
        }
        position = position.coerceIn(0, currentImages.size - 1)

        if (showAlreadyActionedImages) {
            if (position > 0) {
                position--
                init(currentImages[position].uri)
            } else {
                Toast
                    .makeText(
                        this@ZoomableActivity,
                        getString(R.string.no_more_images_found),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
        } else {
            if (position > 0) {
                scope.launch {
                    position = getPreviousActionableImage(position - 1)
                    position = position.coerceIn(0, currentImages.size - 1)
                    init(currentImages[position].uri)
                }
            } else {
                Toast
                    .makeText(
                        this@ZoomableActivity,
                        getString(R.string.no_more_images_found),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
        }
    }

    /**
     * Handles left swipe action
     */
    private fun onLeftSwiped(showAlreadyActionedImages: Boolean) {
        if (binding.zoomable.scale > 1.0f) {
            return
        }
        val currentImages = images
        if (currentImages.isNullOrEmpty()) {
            return
        }
        position = position.coerceIn(0, currentImages.size - 1)

        if (showAlreadyActionedImages) {
            if (position < currentImages.size - 1) {
                position++
                init(currentImages[position].uri)
            } else {
                Toast
                    .makeText(
                        this@ZoomableActivity,
                        getString(R.string.no_more_images_found),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
        } else {
            if (position < currentImages.size - 1) {
                scope.launch {
                    position = getNextActionableImage(position + 1)
                    position = position.coerceIn(0, currentImages.size - 1)
                    init(currentImages[position].uri)
                }
            } else {
                Toast
                    .makeText(
                        this@ZoomableActivity,
                        getString(R.string.no_more_images_found),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
        }
    }

    /**
     * Gets next actionable image.
     * Iterates from an index to the end of the folder and check whether the current image is
     * present in already uploaded table or in not for upload table,
     * and returns the first actionable image it can find.
     */
    private suspend fun getNextActionableImage(index: Int): Int {
        var nextPosition = position
        for (i in index until images!!.size) {
            nextPosition = i
            if (isActionable(i)) return i
        }
        return nextPosition
    }

    /**
     * Gets previous actionable image.
     * Iterates from an index to the first image of the folder and check whether the current image
     * is present in already uploaded table or in not for upload table,
     * and returns the first actionable image it can find
     */
    private suspend fun getPreviousActionableImage(index: Int): Int {
        var previousPosition = position
        for (i in index downTo 0) {
            previousPosition = i
            if (isActionable(i)) return i
        }
        return previousPosition
    }

    private suspend fun isActionable(index: Int): Boolean {
        val imageSHA1 =
            CustomSelectorUtils.getImageSHA1(
                images!![index].uri,
                ioDispatcher,
                fileUtilsWrapper,
                contentResolver,
            )
        if (notForUploadStatusDao.find(imageSHA1) > 0 ||
            uploadedStatusDao.countUploadedBySourceSHA1(imageSHA1) > 0
        ) {
            return false
        }
        val imageModifiedSHA1 =
            CustomSelectorUtils.generateModifiedSHA1(
                images!![index],
                defaultDispatcher,
                this@ZoomableActivity,
                fileProcessor,
                fileUtilsWrapper,
            )
        return uploadedStatusDao.findByModifiedImageSHA1(imageModifiedSHA1, true) <= 0
    }

    /**
     * Unselect item UI
     */
    private fun itemUnselected() {
        binding.selectionCount.visibility = View.INVISIBLE
    }

    /**
     * Select item UI
     */
    private fun itemSelected(i: Int) {
        binding.selectionCount.visibility = View.VISIBLE
        binding.selectionCount.text = i.toString()
    }

    /**
     * Get position of an image from list
     */
    private fun getImagePosition(
        list: ArrayList<Image>?,
        image: Image,
    ): Int = list?.indexOf(image) ?: -1

    /**
     * An SVG is initially opened through its small PNG preview. Ask Commons for a wider preview
     * so it remains sharp after PhotoView zoom. Failure leaves the small preview visible.
     */
    private fun loadSharperSvgPreviewIfSvg(preview: Drawable?) {
        if (isDestroyed || isFinishing) return
        val svgFileName = intent.getStringExtra(ZoomableActivityConstants.SVG_FILE_NAME)
        if (svgFileName.isNullOrBlank() || intent.data == null) {
            if (preview == null) onZoomImageLoadError()
            return
        }
        val sharpWidth =
            (resources.displayMetrics.widthPixels * binding.zoomable.maximumScale)
                .toInt()
                .coerceIn(1, MAX_ZOOM_DECODE_DIMENSION)
        compositeDisposable.add(
            mediaClient
                .getPreviewUrl(svgFileName, sharpWidth)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { sharperPreview ->
                        if (isDestroyed || isFinishing) return@subscribe
                        val request =
                            ImageRequest
                                .Builder(this)
                                .data(sharperPreview)
                                .size(zoomDecodeSize())
                                .target(
                                    onSuccess = { image ->
                                        if (!isDestroyed && !isFinishing) {
                                            val matrix = Matrix()
                                            binding.zoomable.attacher.getSuppMatrix(matrix)
                                            binding.zoomable.setImageDrawable(image.asDrawable(resources))
                                            binding.zoomable.setDisplayMatrix(matrix)
                                            onZoomImageLoadSuccess()
                                        }
                                    },
                                    onError = {
                                        if (preview == null) onZoomImageLoadError()
                                    },
                                ).build()
                        sharpPreviewRequest = SingletonImageLoader.get(this).enqueue(request)
                    },
                    {
                        Timber.w(it, "Could not get a sharper preview of %s", svgFileName)
                        if (preview == null) onZoomImageLoadError()
                    },
                ),
        )
    }

    private fun zoomDecodeSize(): Int {
        val metrics = resources.displayMetrics
        val screenSize = maxOf(metrics.widthPixels, metrics.heightPixels)
        return (screenSize * binding.zoomable.maximumScale).toInt().coerceIn(1, MAX_ZOOM_DECODE_DIMENSION)
    }

    private fun init(imageUri: Uri?) {
        binding.zoomable.dispose()
        binding.zoomable.setOnPhotoTapListener { _, _, _ ->
            toggleSystemBars()
        }
        if (imageUri == null) {
            binding.zoomProgressBar.visibility = View.GONE
            return
        }
        binding.zoomProgressBar.visibility = View.VISIBLE

        binding.zoomable.load(imageUri) {
            size(zoomDecodeSize())
            listener(
                onStart = { onZoomImageLoadStarted() },
                onSuccess = { _, result ->
                    onZoomImageLoadSuccess()
                    if (intent.hasExtra(ZoomableActivityConstants.SVG_FILE_NAME)) {
                        loadSharperSvgPreviewIfSvg(result.image.asDrawable(resources))
                    }
                },
                onError = { _, _ ->
                    onZoomImageLoadError()
                    if (intent.hasExtra(ZoomableActivityConstants.SVG_FILE_NAME)) {
                        loadSharperSvgPreviewIfSvg(null)
                    }
                },
            )
        }

        if (photoBackgroundColor != null) {
            binding.zoomable.setBackgroundColor(photoBackgroundColor!!)
        }

        if (!images.isNullOrEmpty()) {
            val selectedIndex = getImagePosition(selectedImages, images!![position])
            val isSelected = selectedIndex != -1
            if (isSelected) {
                itemSelected(selectedImages!!.size)
            } else {
                itemUnselected()
            }
        }
    }

    internal fun onZoomImageLoadStarted() {
        if (!isDestroyed && !isFinishing) {
            binding.zoomProgressBar.visibility = View.VISIBLE
        }
    }

    internal fun onZoomImageLoadSuccess() {
        if (!isDestroyed && !isFinishing) {
            binding.zoomProgressBar.visibility = View.GONE
        }
    }

    internal fun onZoomImageLoadError() {
        if (!isDestroyed && !isFinishing) {
            binding.zoomProgressBar.visibility = View.GONE
            Toast.makeText(this, R.string.error_loading_images, Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleSystemBars() {
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        if (isSystemBarsVisible) {
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
            windowInsetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            binding.topBar.visibility = View.GONE
        } else {
            windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
            binding.topBar.visibility = View.VISIBLE
        }
        isSystemBarsVisible = !isSystemBarsVisible
    }

    /**
     * Inserts an image in Not For Upload table
     */
    private suspend fun insertInNotForUpload(it: Image) {
        val imageSHA1 =
            CustomSelectorUtils.getImageSHA1(
                it.uri,
                ioDispatcher,
                fileUtilsWrapper,
                contentResolver,
            )
        notForUploadStatusDao.insert(
            NotForUploadStatus(
                imageSHA1,
            ),
        )
    }

    override fun onDestroy() {
        sharpPreviewRequest?.dispose()
        if (::binding.isInitialized) {
            binding.zoomable.dispose()
        }
        scope.cancel()
        super.onDestroy()
    }

    object ZoomableActivityConstants {
        /**
         * Key for Accessing Intent Data Named "Origin", The value indicates what fragment
         * ZoomableActivity was created by. It is null if ZoomableActivity was created by
         * the custom picker.
         */
        const val ORIGIN = "Origin"

        const val PHOTO_BACKGROUND_COLOR = "photo_background_color"

        const val SVG_FILE_NAME = "svg_file_name"

        const val SVG_HAS_PREVIEW = "svg_has_preview"
    }
}
