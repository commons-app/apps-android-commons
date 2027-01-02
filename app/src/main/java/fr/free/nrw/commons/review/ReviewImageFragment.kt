package fr.free.nrw.commons.review

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.AlignmentSpan
import android.text.style.BulletSpan
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import fr.free.nrw.commons.CommonsApplication
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.auth.csrf.InvalidLoginTokenException
import fr.free.nrw.commons.databinding.FragmentReviewImageBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment
import javax.inject.Inject

class ReviewImageFragment : CommonsDaggerSupportFragment() {
    companion object {
        const val CATEGORY = 2
        private const val SPAM = 0
        private const val COPYRIGHT = 1
        private const val THANKS = 3
        private const val DISABLED_REVIEW_BUTTON_ALPHA = 0.5f
        private const val CATEGORY_PREFIX = "Category:"
        private const val BULLET_GAP_DP = 8
        private const val LIST_INDENT_DP = 24

        /**
         * Builds the text of the category question: [intro], then one line per category.
         * Each category is bold and bulleted, so that long category names are easy to tell apart.
         *
         * @param intro sentence shown above the list
         * @param categories category names, without the "Category:" prefix
         * @param bulletGapPx space between a bullet and its category name, in pixels
         * @param indentPx space between the left edge and the bullets, in pixels
         */
        internal fun buildCategoryList(
            intro: String,
            categories: List<String>,
            bulletGapPx: Int,
            indentPx: Int,
        ): CharSequence =
            SpannableStringBuilder(intro).apply {
                categories.forEach { category ->
                    append('\n')
                    val start = length
                    append(category)
                    setSpan(StyleSpan(Typeface.BOLD), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(LeadingMarginSpan.Standard(indentPx), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(BulletSpan(bulletGapPx), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    // The question is centered, but a bullet only lines up with its text when left-aligned.
                    setSpan(
                        AlignmentSpan.Standard(Layout.Alignment.ALIGN_NORMAL),
                        start,
                        length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                    )
                }
            }
    }

    private var position: Int = 0
    private var binding: FragmentReviewImageBinding? = null

    @Inject
    lateinit var sessionManager: SessionManager

    // Constant variable used to store user's key name for onSaveInstanceState method
    private val savedUser = "saved_user"

    // Variable that stores the value of user
    private var user: String? = null

    fun update(position: Int) {
        this.position = position
    }

    private fun updateCategoriesQuestion(): CharSequence {
        val media = reviewActivity.media
        if (media?.categoriesHiddenStatus != null && isAdded) {
            // Filter category name attribute from all categories.
            // Hidden categories are maintenance categories that a reviewer cannot act on, so skip them.
            val categories =
                media.categoriesHiddenStatus.filterValues { isHidden -> !isHidden }.keys.map { key ->
                    var value = key
                    // Each category returned has a format like "Category:<some-category-name>"
                    // so remove the prefix "Category:"
                    if (key.startsWith(CATEGORY_PREFIX)) {
                        value = key.removePrefix(CATEGORY_PREFIX)
                    }
                    value
                }
            val namedCategories = categories.filter { it.isNotEmpty() }

            if (namedCategories.isNotEmpty() && binding?.tvReviewQuestionContext != null) {
                return buildCategoryList(
                    getString(R.string.review_category_list_intro),
                    namedCategories,
                    (BULLET_GAP_DP * resources.displayMetrics.density).toInt(),
                    (LIST_INDENT_DP * resources.displayMetrics.density).toInt(),
                )
            }
        }
        return getString(R.string.review_no_category)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        position = requireArguments().getInt("position")
        binding = FragmentReviewImageBinding.inflate(inflater, container, false)

        val question: String
        var explanation: CharSequence? = null
        var yesButtonText = getString(R.string.yes)
        var noButtonText = getString(R.string.no)

        binding?.buttonYes?.setOnClickListener { onYesButtonClicked() }

        when (position) {
            SPAM -> {
                if (reviewActivity.questionsEnabled) {
                    enableButtons()
                }
                question = getString(R.string.review_spam)
                explanation = getString(R.string.review_spam_explanation)
                binding?.buttonNo?.setOnClickListener {
                    reviewActivity.reviewController.reportSpam(requireActivity(), reviewCallback)
                }
            }
            COPYRIGHT -> {
                enableButtons()
                question = getString(R.string.review_copyright)
                explanation = getString(R.string.review_copyright_explanation)
                binding?.buttonNo?.setOnClickListener {
                    reviewActivity.reviewController.reportPossibleCopyRightViolation(
                        requireActivity(),
                        reviewCallback,
                    )
                }
            }
            CATEGORY -> {
                enableButtons()
                question = getString(R.string.review_category)
                explanation = updateCategoriesQuestion()
                bindCategoryReportButton()
            }
            THANKS -> {
                enableButtons()
                question = getString(R.string.review_thanks)

                explanation = bindThanksQuestion(savedInstanceState)
                // Note that the yes and no buttons are swapped in this section
                yesButtonText = getString(R.string.review_thanks_yes_button_text)
                noButtonText = getString(R.string.review_thanks_no_button_text)
            }
            else -> {
                enableButtons()
                question = "How did we get here?"
                explanation = "No idea."
                yesButtonText = "yes"
                noButtonText = "no"
            }
        }

        binding?.apply {
            tvReviewQuestion.text = question
            tvReviewQuestionContext.text = explanation
            buttonYes.text = yesButtonText
            buttonNo.text = noButtonText
        }
        return binding?.root
    }

    /**
     * Report incorrect categories and prevent returning to this question while the report is pending.
     */
    private fun bindCategoryReportButton() {
        binding?.buttonNo?.setOnClickListener {
            reviewActivity.reviewController.reportWrongCategory(
                requireActivity(),
                reviewCallback,
            )
            // No swiping back to report the categories twice
            reviewActivity.questionsEnabled = false
            reviewActivity.swipeToNext()
        }
    }

    /**
     * Bind the Thanks action and describe who will receive the thanks, if known.
     */
    private fun bindThanksQuestion(savedInstanceState: Bundle?): CharSequence? {
        user = reviewActivity.reviewController.firstRevision?.user()
            ?: savedInstanceState?.getString(savedUser)

        // if the user is null because of whatsoever reason, review will not be sent anyways
        val explanation =
            if (user.isNullOrEmpty()) null else getString(R.string.review_thanks_explanation, user)

        binding?.buttonYes?.setTextColor(Color.parseColor("#116aaa"))
        binding?.buttonNo?.setTextColor(Color.parseColor("#228b22"))
        binding?.buttonNo?.setOnClickListener {
            reviewActivity.reviewController.sendThanks(requireActivity())
            reviewActivity.swipeToNext()
        }
        return explanation
    }

    /**
     * This method will be called when configuration changes happen
     *
     * @param outState
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Save user name when configuration changes happen
        outState.putString(savedUser, user)
    }

    private val reviewCallback: ReviewController.ReviewCallback
        get() =
            object : ReviewController.ReviewCallback {
                override fun onSuccess() {
                    reviewActivity.runRandomizer()
                }

                override fun onFailure() {
                    (activity as? ReviewActivity)?.questionsEnabled = true
                }

                override fun onTokenException(e: Exception) {
                    if (e is InvalidLoginTokenException) {
                        val username = sessionManager.userName
                        val logoutListener =
                            activity?.let {
                                CommonsApplication.BaseLogoutListener(
                                    it,
                                    getString(R.string.invalid_login_message),
                                    username,
                                )
                            }

                        if (logoutListener != null) {
                            CommonsApplication.instance.clearApplicationData(
                                requireActivity(),
                                logoutListener,
                            )
                        }
                    }
                }

                override fun disableButtons() {
                    this@ReviewImageFragment.disableButtons()
                    (activity as? ReviewActivity)?.questionsEnabled = false
                }

                override fun enableButtons() {
                    this@ReviewImageFragment.enableButtons()
                    (activity as? ReviewActivity)?.questionsEnabled = true
                }
            }

    /**
     * This function is called when an image has
     * been loaded to enable the review buttons.
     */
    fun enableButtons() {
        binding?.apply {
            buttonYes.isEnabled = true
            buttonYes.alpha = 1f
            buttonNo.isEnabled = true
            buttonNo.alpha = 1f
        }
    }

    /**
     * This function is called when an image is being loaded
     * to disable the review buttons
     */
    fun disableButtons() {
        binding?.apply {
            buttonYes.isEnabled = false
            buttonYes.alpha = DISABLED_REVIEW_BUTTON_ALPHA
            buttonNo.isEnabled = false
            buttonNo.alpha = DISABLED_REVIEW_BUTTON_ALPHA
        }
    }

    fun onYesButtonClicked() {
        reviewActivity.swipeToNext()
    }

    private val reviewActivity: ReviewActivity
        get() = requireActivity() as ReviewActivity

    override fun onDestroy() {
        super.onDestroy()
        binding = null
    }
}
