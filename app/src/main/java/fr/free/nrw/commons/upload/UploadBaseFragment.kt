package fr.free.nrw.commons.upload

import fr.free.nrw.commons.di.CommonsDaggerSupportFragment

/**
 * The base fragment of the fragments in upload
 */
abstract class UploadBaseFragment : CommonsDaggerSupportFragment() {
    var callback: Callback? = null

    open fun onBecameVisible() = Unit

    interface Callback {
        val totalNumberOfSteps: Int
        val isWLMUpload: Boolean

        /** True if at least one file is not a picture, for example audio or video */
        val hasNonImageFiles: Boolean

        fun onNextButtonClicked(index: Int)

        fun onPreviousButtonClicked(index: Int)

        fun showProgress(shouldShow: Boolean)

        fun getIndexInViewFlipper(fragment: UploadBaseFragment?): Int

        fun clearPendingThumbnailNavigation() = Unit
    }

    companion object {
        const val CALLBACK: String = "callback"
    }
}
