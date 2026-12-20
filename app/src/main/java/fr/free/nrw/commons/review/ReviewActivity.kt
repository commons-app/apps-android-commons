package fr.free.nrw.commons.review

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PorterDuff
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.viewpager.widget.ViewPager
import coil3.load
import coil3.request.error
import coil3.request.fallback
import coil3.request.placeholder
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.getUserName
import fr.free.nrw.commons.databinding.ActivityReviewBinding
import fr.free.nrw.commons.delete.DeleteHelper
import fr.free.nrw.commons.theme.BaseActivity
import fr.free.nrw.commons.utils.ViewUtil
import fr.free.nrw.commons.utils.applyEdgeToEdgeAllInsets
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject

class ReviewActivity : BaseActivity() {
    private lateinit var binding: ActivityReviewBinding

    private lateinit var screenUi: ReviewScreenUi
    lateinit var reviewPagerAdapter: ReviewPagerAdapter
    lateinit var reviewController: ReviewController

    @Inject
    lateinit var reviewHelper: ReviewHelper

    @Inject
    lateinit var deleteHelper: DeleteHelper

    /**
     * Represent fragment for ReviewImage
     * Use to call some methods of ReviewImage fragment
     */
    private var reviewImageFragment: ReviewImageFragment? = null
    private var hasNonHiddenCategories = false
    var media: Media? = null

    /**
     * Whether the questions are about the image which is shown, so they can be swiped and answered.
     * False while the next image loads or while a nomination for deletion or a category report is sent.
     */
    var questionsEnabled = false
        set(value) {
            field = value
            binding.viewPagerReview.isSwipeEnabled = value
        }

    /**
     * Goes over the category question, in the direction of the swipe, if the media has no
     * non-hidden category. Such media are already flagged by server-side bots, so no need to
     * review manually.
     */
    private val categoryQuestionSkipper =
        object : ViewPager.SimpleOnPageChangeListener() {
            private var previousPosition = 0

            override fun onPageSelected(position: Int) {
                if (position == ReviewImageFragment.CATEGORY && !hasNonHiddenCategories) {
                    binding.viewPagerReview.currentItem =
                        if (previousPosition < position) position + 1 else position - 1
                } else {
                    previousPosition = position
                }
            }
        }

    private val savedMedia = "saved_media"

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        media?.let {
            outState.putParcelable(savedMedia, it)
        }
    }

    /**
     * Starts the ReviewActivity.
     *
     * @param context The context used to start the activity.
     */
    companion object {
        fun startYourself(context: Context) {
            val reviewActivity = Intent(context, ReviewActivity::class.java)
            reviewActivity.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            reviewActivity.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            context.startActivity(reviewActivity)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReviewBinding.inflate(layoutInflater)
        screenUi = ReviewScreenUi(this, binding)
        applyEdgeToEdgeAllInsets(binding.root)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbarBinding?.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        reviewController = ReviewController(deleteHelper, this)

        reviewPagerAdapter = ReviewPagerAdapter(supportFragmentManager)
        binding.viewPagerReview.adapter = reviewPagerAdapter
        binding.pagerIndicatorReview.setViewPager(binding.viewPagerReview)
        binding.viewPagerReview.addOnPageChangeListener(categoryQuestionSkipper)
        binding.pbReviewImage.visibility = View.VISIBLE

        binding.skipImage.compoundDrawablesRelative[2]?.setColorFilter(
            resources.getColor(R.color.button_blue),
            PorterDuff.Mode.SRC_IN,
        )

        if (savedInstanceState?.getParcelable<Media>(savedMedia) != null) {
            updateImage(savedInstanceState.getParcelable(savedMedia)!!)
            screenUi.setUpMediaDetailOnOrientation()
        } else {
            runRandomizer()
        }

        binding.skipImage.setOnClickListener {
            reviewImageFragment = screenUi.getInstanceOfReviewImageFragment(reviewPagerAdapter)
            reviewImageFragment?.disableButtons()
            runRandomizer()
        }

        binding.reviewImageView.setOnClickListener {
            screenUi.setUpMediaDetailFragment(media)
        }

        binding.skipImageInfo?.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                screenUi.showSkipImageInfo()
                true
            } else {
                false
            }
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (binding.mediaDetailContainer.isVisible) {
                        binding.mediaDetailContainer.visibility = View.GONE
                        binding.reviewActivityContainer.visibility = View.VISIBLE
                    }
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            },
        )
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    @SuppressLint("CheckResult")
    fun runRandomizer(): Boolean {
        hasNonHiddenCategories = false
        questionsEnabled = false
        binding.pbReviewImage.visibility = View.VISIBLE
        binding.viewPagerReview.currentItem = 0

        compositeDisposable.add(
            reviewHelper
                .getRandomMedia()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(::checkWhetherFileIsUsedInWikis, showReviewLoadError),
        )
        return true
    }

    /**
     * Stops the spinner and tells the user when the next file could not be loaded
     */
    private val showReviewLoadError: (Throwable) -> Unit = {
        Timber.e(it)
        binding.pbReviewImage.visibility = View.GONE
        ViewUtil.showShortSnackbar(binding.drawerLayout, R.string.error_review)
    }

    /**
     * Check whether media is used or not in any Wiki Page
     */
    @SuppressLint("CheckResult")
    private fun checkWhetherFileIsUsedInWikis(media: Media) {
        compositeDisposable.add(
            reviewHelper
                .checkFileUsage(media.filename)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ result ->
                    if (!result) {
                        findNonHiddenCategories(media)
                    } else {
                        runRandomizer()
                    }
                }, showReviewLoadError),
        )
    }

    /**
     * Finds non-hidden categories and updates current image
     */
    private fun findNonHiddenCategories(media: Media) {
        this.media = media
        reviewImageFragment = screenUi.getInstanceOfReviewImageFragment(reviewPagerAdapter)
        reviewImageFragment?.disableButtons()
        updateImage(media)
    }

    @SuppressLint("CheckResult")
    private fun updateImage(media: Media) {
        reviewHelper.addViewedImagesToDB(media.pageId)
        this.media = media
        // If non-hidden category is found then set hasNonHiddenCategories to true
        // so that category review cannot be skipped
        hasNonHiddenCategories = media.categoriesHiddenStatus.values.any { !it }
        val fileName = media.filename

        if (fileName.isNullOrEmpty()) {
            ViewUtil.showShortSnackbar(binding.drawerLayout, R.string.error_review)
            return
        }

        // If The Media User and Current Session Username is same then Skip the Image
        if (media.user == getUserName(applicationContext)) {
            runRandomizer()
            return
        }

        binding.reviewImageView.load(media.thumbUrl) {
            placeholder(R.drawable.image_placeholder)
            error(R.drawable.image_placeholder)
            fallback(R.drawable.image_placeholder)
        }

        reviewController.onImageRefreshed(media) // filename is updated
        compositeDisposable.add(
            reviewHelper
                .getFirstRevisionOfFile(fileName)
                .subscribeOn(Schedulers.io())
                .zipWith(
                    reviewHelper.getCategoriesFromLeastUsed(media).subscribeOn(Schedulers.io()),
                    { revision, categories -> revision to categories },
                ).observeOn(AndroidSchedulers.mainThread())
                .subscribe { (revision, categories) ->
                    media.categoriesHiddenStatus = categories
                    reviewController.firstRevision = revision
                    reviewPagerAdapter.updateFileInformation()
                    val caption =
                        getString(
                            R.string.review_is_uploaded_by,
                            fileName,
                            revision.user(),
                        )
                    binding.tvImageCaption.text = caption
                    binding.pbReviewImage.visibility = View.GONE
                    questionsEnabled = true
                    supportFragmentManager.fragments
                        .filterIsInstance<ReviewImageFragment>()
                        .forEach { it.enableButtons() }
                },
        )
        binding.viewPagerReview.currentItem = 0
    }

    fun swipeToNext() {
        val nextPos = binding.viewPagerReview.currentItem + 1

        if (nextPos <= 3) {
            binding.viewPagerReview.currentItem = nextPos
        } else {
            runRandomizer()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_review_activty, menu)
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            R.id.menu_image_info -> {
                screenUi.showReviewImageInfo()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
}
