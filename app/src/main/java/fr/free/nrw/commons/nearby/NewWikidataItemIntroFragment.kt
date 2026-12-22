package fr.free.nrw.commons.nearby

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentNewWikidataItemIntroBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment
import java.util.Locale

/**
 * First page of [NewWikidataItemWizardActivity], explaining what makes a good, on-topic
 * Wikidata place before the user enters details.
 */
class NewWikidataItemIntroFragment : CommonsDaggerSupportFragment() {
    @Suppress("ktlint:standard:backing-property-naming")
    private var _binding: FragmentNewWikidataItemIntroBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentNewWikidataItemIntroBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        val lat = arguments?.getDouble(ARG_LATITUDE) ?: 0.0
        val lon = arguments?.getDouble(ARG_LONGITUDE) ?: 0.0
        binding.tvWizardIntroCoordinates.text =
            getString(
                R.string.new_wikidata_item_coordinates,
                String.format(Locale.US, "%.4f, %.4f", lat, lon),
            )
        val wizardActivity = activity as? NewWikidataItemWizardActivity
        binding.btnWizardIntroCancel.setOnClickListener { wizardActivity?.cancelWizard() }
        binding.btnWizardIntroContinue.setOnClickListener { wizardActivity?.showFormPage() }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_LATITUDE = "arg_latitude"
        private const val ARG_LONGITUDE = "arg_longitude"

        /**
         * Creates page 1 displaying the coordinates pressed on the Nearby map.
         */
        fun newInstance(
            latitude: Double,
            longitude: Double,
        ): NewWikidataItemIntroFragment =
            NewWikidataItemIntroFragment().apply {
                arguments =
                    Bundle().apply {
                        putDouble(ARG_LATITUDE, latitude)
                        putDouble(ARG_LONGITUDE, longitude)
                    }
            }
    }
}
