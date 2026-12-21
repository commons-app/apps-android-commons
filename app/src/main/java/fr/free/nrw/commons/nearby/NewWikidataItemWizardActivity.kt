package fr.free.nrw.commons.nearby

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.ActivityNewWikidataItemWizardBinding
import fr.free.nrw.commons.theme.BaseActivity
import fr.free.nrw.commons.upload.PendingWikidataItem
import fr.free.nrw.commons.utils.applyEdgeToEdgeAllInsets

/**
 * Two-page wizard launched from a long-press on the Nearby map to gather metadata for a new
 * Wikidata item. No Wikidata item is created here; the entered [PendingWikidataItem] is
 * returned to the caller so the item is only created after the photo upload succeeds.
 */
class NewWikidataItemWizardActivity : BaseActivity() {
    @Suppress("ktlint:standard:backing-property-naming")
    private var _binding: ActivityNewWikidataItemWizardBinding? = null
    private val binding get() = _binding!!

    private var latitude: Double = 0.0
    private var longitude: Double = 0.0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        _binding = ActivityNewWikidataItemWizardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeAllInsets(binding.root)

        setSupportActionBar(binding.toolbarBinding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setTitle(R.string.new_wikidata_item_wizard_title)
        binding.toolbarBinding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        latitude = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0)
        longitude = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0)

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    R.id.wikidata_wizard_container,
                    NewWikidataItemIntroFragment.newInstance(latitude, longitude),
                ).commit()
        }
    }

    /**
     * Advances from the introductory guidance page to the item details form.
     */
    fun showFormPage() {
        supportFragmentManager
            .beginTransaction()
            .replace(
                R.id.wikidata_wizard_container,
                NewWikidataItemFormFragment.newInstance(latitude, longitude),
            ).addToBackStack(null)
            .commit()
    }

    /**
     * Finishes the wizard with [pendingItem] so the caller can launch the upload flow.
     */
    fun completeWithItem(pendingItem: PendingWikidataItem) {
        val result = Intent().putExtra(EXTRA_PENDING_ITEM, pendingItem)
        setResult(Activity.RESULT_OK, result)
        finish()
    }

    /**
     * Cancels the wizard without returning a pending item.
     */
    fun cancelWizard() {
        setResult(Activity.RESULT_CANCELED)
        finish()
    }

    override fun onDestroy() {
        _binding = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_LATITUDE: String = "extra_latitude"
        const val EXTRA_LONGITUDE: String = "extra_longitude"
        const val EXTRA_PENDING_ITEM: String = "extra_pending_wikidata_item"

        /**
         * Builds an [Intent] to start the wizard for the coordinates pressed on the map.
         */
        fun createIntent(
            context: Context,
            latitude: Double,
            longitude: Double,
        ): Intent =
            Intent(context, NewWikidataItemWizardActivity::class.java)
                .putExtra(EXTRA_LATITUDE, latitude)
                .putExtra(EXTRA_LONGITUDE, longitude)
    }
}
