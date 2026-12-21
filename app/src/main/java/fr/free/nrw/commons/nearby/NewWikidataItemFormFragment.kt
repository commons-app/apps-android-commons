package fr.free.nrw.commons.nearby

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jakewharton.rxbinding2.view.RxView
import com.jakewharton.rxbinding2.widget.RxTextView
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentNewWikidataItemFormBinding
import fr.free.nrw.commons.databinding.LayoutUploadDepictsItemBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment
import fr.free.nrw.commons.upload.LanguagesAdapter
import fr.free.nrw.commons.upload.PendingWikidataItem
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import fr.free.nrw.commons.utils.AbstractTextWatcher
import fr.free.nrw.commons.utils.LangCodeUtils
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers
import org.apache.commons.lang3.StringUtils
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Second page of [NewWikidataItemWizardActivity] collecting label, description, language,
 * and Wikidata class (`instance of` / P31) for the new place.
 */
class NewWikidataItemFormFragment : CommonsDaggerSupportFragment() {
    @Inject
    lateinit var classSearchClient: WikidataClassSearchClient

    @Suppress("ktlint:standard:backing-property-naming")
    private var _binding: FragmentNewWikidataItemFormBinding? = null
    private val binding get() = _binding!!

    private val disposables = CompositeDisposable()
    private val classAdapter = ClassSearchAdapter(::onClassSelected)

    private var selectedLanguageCode: String = DEFAULT_LANGUAGE_CODE
    private var selectedLanguageName: String = ""
    private var selectedClass: DepictedItem? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentNewWikidataItemFormBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        if (savedInstanceState != null) {
            selectedLanguageCode = savedInstanceState.getString(STATE_LANG_CODE, DEFAULT_LANGUAGE_CODE)
            selectedLanguageName = savedInstanceState.getString(STATE_LANG_NAME, "")
            @Suppress("DEPRECATION")
            selectedClass = savedInstanceState.getParcelable(STATE_SELECTED_CLASS)
        } else {
            val languagesAdapter = LanguagesAdapter(requireContext(), mutableMapOf())
            val defaultIndex = languagesAdapter.getIndexOfUserDefaultLocale(requireContext())
            selectedLanguageCode = languagesAdapter.getLanguageCode(defaultIndex)
            selectedLanguageName = languagesAdapter.getLanguageName(defaultIndex)
        }
        updateLanguageButton()
        updateSelectedClassLabel()

        binding.rvClassResults.layoutManager = LinearLayoutManager(requireContext())
        binding.rvClassResults.adapter = classAdapter

        binding.etItemLabel.addTextChangedListener(
            AbstractTextWatcher { text ->
                if (text.isNotBlank()) {
                    binding.tilItemLabel.error = null
                    binding.tilItemLabel.isErrorEnabled = false
                }
            },
        )
        binding.etItemDescription.addTextChangedListener(
            AbstractTextWatcher { text ->
                if (text.isNotBlank()) {
                    binding.tilItemDescription.error = null
                    binding.tilItemDescription.isErrorEnabled = false
                }
            },
        )

        binding.btnSelectLanguage.setOnClickListener { showLanguagePickerDialog() }
        observeClassSearch()

        val wizardActivity = activity as? NewWikidataItemWizardActivity
        binding.btnWizardFormCancel.setOnClickListener { wizardActivity?.cancelWizard() }
        binding.btnWizardFormContinue.setOnClickListener { submitIfValid(wizardActivity) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_LANG_CODE, selectedLanguageCode)
        outState.putString(STATE_LANG_NAME, selectedLanguageName)
        outState.putParcelable(STATE_SELECTED_CLASS, selectedClass)
    }

    private fun observeClassSearch() {
        val searchDisposable =
            RxTextView
                .textChanges(binding.etClassSearch)
                .takeUntil(RxView.detaches(binding.etClassSearch))
                .debounce(SEARCH_DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS)
                .map { it.toString().trim() }
                .observeOn(AndroidSchedulers.mainThread())
                .doOnNext { query ->
                    binding.tilClassSearch.error = null
                    binding.tilClassSearch.isErrorEnabled = false
                    if (query.isEmpty()) {
                        binding.pbClassSearch.visibility = View.GONE
                        classAdapter.submit(emptyList())
                    } else {
                        binding.pbClassSearch.visibility = View.VISIBLE
                    }
                }.filter { it.isNotEmpty() }
                .switchMap { query ->
                    classSearchClient
                        .searchForClasses(query)
                        .toObservable()
                        .subscribeOn(Schedulers.io())
                        .onErrorReturn { error ->
                            Timber.e(error, "Failed to search Wikidata classes for %s", query)
                            emptyList()
                        }
                }.observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { results ->
                        if (_binding != null) {
                            binding.pbClassSearch.visibility = View.GONE
                            classAdapter.submit(results)
                        }
                    },
                    { error -> Timber.e(error, "Class search stream error") },
                )
        disposables.add(searchDisposable)
    }

    private fun onClassSelected(item: DepictedItem) {
        selectedClass = item
        binding.tilClassSearch.error = null
        binding.tilClassSearch.isErrorEnabled = false
        updateSelectedClassLabel()
        classAdapter.submit(emptyList())
    }

    private fun updateSelectedClassLabel() {
        val chosen = selectedClass
        if (chosen == null) {
            binding.tvSelectedClass.visibility = View.GONE
        } else {
            binding.tvSelectedClass.visibility = View.VISIBLE
            binding.tvSelectedClass.text =
                getString(R.string.new_wikidata_item_selected_class, chosen.name, chosen.id)
        }
    }

    private fun updateLanguageButton() {
        val display =
            if (selectedLanguageName.isNotBlank()) {
                val name = StringUtils.capitalize(selectedLanguageName)
                val code = LangCodeUtils.fixLanguageCode(selectedLanguageCode)
                "$name [$code]"
            } else {
                selectedLanguageCode
            }
        binding.btnSelectLanguage.text = display
    }

    private fun showLanguagePickerDialog() {
        val context = requireContext()
        val dialog = Dialog(context)
        dialog.setContentView(R.layout.dialog_select_language)
        dialog.setCancelable(true)
        val metrics = context.resources.displayMetrics
        dialog.window?.setLayout(
            (metrics.widthPixels * DIALOG_WIDTH_FRACTION).toInt(),
            (metrics.heightPixels * DIALOG_HEIGHT_FRACTION).toInt(),
        )

        // Hide the recent section to reuse the shared language dialog without extra DB state.
        dialog.findViewById<TextView>(R.id.recent_searches).visibility = View.GONE
        dialog.findViewById<ListView>(R.id.language_history_list).visibility = View.GONE
        dialog.findViewById<View>(R.id.separator).visibility = View.GONE

        val adapter =
            LanguagesAdapter(context, mutableMapOf()).apply {
                selectedLangCode = selectedLanguageCode
            }
        val listView = dialog.findViewById<ListView>(R.id.language_list)
        listView.adapter = adapter
        listView.onItemClickListener =
            AdapterView.OnItemClickListener { _, _, position, _ ->
                selectedLanguageCode = adapter.getLanguageCode(position)
                selectedLanguageName = adapter.getLanguageName(position)
                updateLanguageButton()
                dialog.dismiss()
            }

        dialog.findViewById<EditText>(R.id.search_language).addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) = Unit

                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int,
                ) {
                    adapter.filter.filter(s)
                }

                override fun afterTextChanged(s: Editable?) = Unit
            },
        )
        dialog.findViewById<Button>(R.id.cancel_button).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun submitIfValid(wizardActivity: NewWikidataItemWizardActivity?) {
        val label =
            binding.etItemLabel.text
                ?.toString()
                ?.trim()
                .orEmpty()
        val description =
            binding.etItemDescription.text
                ?.toString()
                ?.trim()
                .orEmpty()
        val chosenClass = selectedClass

        var valid = true
        if (label.isEmpty()) {
            binding.tilItemLabel.error = getString(R.string.new_wikidata_item_error_label_required)
            valid = false
        } else {
            binding.tilItemLabel.error = null
            binding.tilItemLabel.isErrorEnabled = false
        }
        if (description.isEmpty()) {
            binding.tilItemDescription.error = getString(R.string.new_wikidata_item_error_description_required)
            valid = false
        } else {
            binding.tilItemDescription.error = null
            binding.tilItemDescription.isErrorEnabled = false
        }
        if (chosenClass == null) {
            binding.tilClassSearch.error = getString(R.string.new_wikidata_item_error_class_required)
            valid = false
        } else {
            binding.tilClassSearch.error = null
            binding.tilClassSearch.isErrorEnabled = false
        }
        if (!valid) {
            return
        }

        val lat = arguments?.getDouble(ARG_LATITUDE) ?: 0.0
        val lon = arguments?.getDouble(ARG_LONGITUDE) ?: 0.0
        val pending =
            PendingWikidataItem(
                label = label,
                description = description,
                languageCode = selectedLanguageCode,
                instanceOfQid = chosenClass!!.id,
                instanceOfLabel = chosenClass.name,
                latitude = lat,
                longitude = lon,
            )
        wizardActivity?.completeWithItem(pending)
    }

    override fun onDestroyView() {
        disposables.clear()
        _binding = null
        super.onDestroyView()
    }

    private class ClassSearchAdapter(
        private val onClick: (DepictedItem) -> Unit,
    ) : RecyclerView.Adapter<ClassSearchAdapter.ViewHolder>() {
        private var items: List<DepictedItem> = emptyList()

        fun submit(newItems: List<DepictedItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(
            parent: ViewGroup,
            viewType: Int,
        ): ViewHolder =
            ViewHolder(
                LayoutUploadDepictsItemBinding.inflate(LayoutInflater.from(parent.context), parent, false),
            )

        override fun onBindViewHolder(
            holder: ViewHolder,
            position: Int,
        ) {
            holder.bind(items[position], onClick)
        }

        override fun getItemCount(): Int = items.size

        class ViewHolder(
            private val binding: LayoutUploadDepictsItemBinding,
        ) : RecyclerView.ViewHolder(binding.root) {
            fun bind(
                item: DepictedItem,
                onClick: (DepictedItem) -> Unit,
            ) {
                binding.depictCheckbox.visibility = View.GONE
                binding.depictsLabel.text = item.name
                binding.description.text = item.description
                val thumb = item.thumbnailUrl
                if (thumb.isNullOrEmpty()) {
                    binding.depictedImage.setActualImageResource(R.drawable.ic_wikidata_logo_24dp)
                } else {
                    binding.depictedImage.setImageURI(Uri.parse(thumb))
                }
                binding.root.setOnClickListener { onClick(item) }
            }
        }
    }

    companion object {
        private const val ARG_LATITUDE = "arg_latitude"
        private const val ARG_LONGITUDE = "arg_longitude"
        private const val STATE_LANG_CODE = "state_lang_code"
        private const val STATE_LANG_NAME = "state_lang_name"
        private const val STATE_SELECTED_CLASS = "state_selected_class"
        private const val DEFAULT_LANGUAGE_CODE = "en"
        private const val SEARCH_DEBOUNCE_MILLIS = 500L
        private const val DIALOG_WIDTH_FRACTION = 0.90
        private const val DIALOG_HEIGHT_FRACTION = 0.90

        /**
         * Creates page 2 pre-bound with the coordinates pressed on the Nearby map.
         */
        fun newInstance(
            latitude: Double,
            longitude: Double,
        ): NewWikidataItemFormFragment =
            NewWikidataItemFormFragment().apply {
                arguments =
                    Bundle().apply {
                        putDouble(ARG_LATITUDE, latitude)
                        putDouble(ARG_LONGITUDE, longitude)
                    }
            }
    }
}
