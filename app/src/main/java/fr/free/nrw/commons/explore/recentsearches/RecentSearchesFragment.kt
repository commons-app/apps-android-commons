package fr.free.nrw.commons.explore.recentsearches

import android.content.Context
import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.AdapterView.OnItemClickListener
import android.widget.AdapterView.OnItemLongClickListener
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentSearchHistoryBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment
import fr.free.nrw.commons.explore.SearchActivity
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject

/**
 * Displays the recent searches screen.
 */
class RecentSearchesFragment : CommonsDaggerSupportFragment() {
    @JvmField
    @Inject
    var recentSearchesDao: RecentSearchesRoomDao? = null

    private var recentSearches: List<String> = emptyList()
    private lateinit var adapter: ArrayAdapter<String>
    private var binding: FragmentSearchHistoryBinding? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = FragmentSearchHistoryBinding.inflate(inflater, container, false)

        binding!!.recentSearchesDeleteButton.setOnClickListener { v: View? ->
            showDeleteRecentAlertDialog(requireContext())
        }

        adapter = ArrayAdapter(requireContext(), R.layout.item_recent_searches, recentSearches)
        binding!!.recentSearchesList.adapter = adapter
        binding!!.recentSearchesList.onItemClickListener =
            OnItemClickListener { _: AdapterView<*>?, _: View?, position: Int, _: Long ->
                (context as SearchActivity).updateText(recentSearches[position])
            }
        binding!!.recentSearchesList.onItemLongClickListener =
            OnItemLongClickListener { _: AdapterView<*>?, _: View?, position: Int, _: Long ->
                showDeleteAlertDialog(requireContext(), position)
                true
            }
        updateRecentSearches()

        return binding!!.root
    }

    private fun showDeleteRecentAlertDialog(context: Context) {
        AlertDialog
            .Builder(context)
            .setMessage(getString(R.string.delete_recent_searches_dialog))
            .setPositiveButton(R.string.yes) { dialog: DialogInterface, _: Int ->
                setDeleteRecentPositiveButton(context, dialog)
            }.setNegativeButton(R.string.no, null)
            .setCancelable(false)
            .create()
            .show()
    }

    private fun setDeleteRecentPositiveButton(
        context: Context,
        dialog: DialogInterface,
    ) {
        compositeDisposable.add(
            recentSearchesDao!!
                .deleteTable()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({
                    Toast
                        .makeText(
                            context,
                            getString(R.string.search_history_deleted),
                            Toast.LENGTH_SHORT,
                        ).show()
                    updateRecentSearches()
                }, Timber::e),
        )
        dialog.dismiss()
    }

    private fun showDeleteAlertDialog(
        context: Context,
        position: Int,
    ) {
        AlertDialog
            .Builder(context)
            .setMessage(R.string.delete_search_dialog)
            .setPositiveButton(
                getString(R.string.delete).uppercase(),
                { dialog: DialogInterface, _: Int ->
                    setDeletePositiveButton(dialog, position)
                },
            ).setNegativeButton(R.string.cancel, null)
            .setCancelable(false)
            .create()
            .show()
    }

    private fun setDeletePositiveButton(
        dialog: DialogInterface,
        position: Int,
    ) {
        compositeDisposable.add(
            recentSearchesDao!!
                .delete(recentSearches[position])
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ updateRecentSearches() }, Timber::e),
        )
        dialog.dismiss()
    }

    /**
     * This method is called on back press of activity so we are updating the list from database to
     * refresh the recent searches list.
     */
    override fun onResume() {
        updateRecentSearches()
        super.onResume()
    }

    /**
     * This method is called when search query is null to update Recent Searches
     */
    fun updateRecentSearches() {
        compositeDisposable.add(
            recentSearchesDao!!
                .recentSearches(10)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ searches ->
                    recentSearches = searches
                    if (binding != null) {
                        adapter = ArrayAdapter(requireContext(), R.layout.item_recent_searches, recentSearches)
                        binding!!.recentSearchesList.adapter = adapter
                        if (recentSearches.isEmpty()) {
                            binding!!.recentSearchesDeleteButton.visibility = View.GONE
                            binding!!.recentSearchesTextView.setText(R.string.no_recent_searches)
                        } else {
                            binding!!.recentSearchesDeleteButton.visibility = View.VISIBLE
                            binding!!.recentSearchesTextView.setText(R.string.search_recent_header)
                        }
                    }
                }, Timber::e),
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        binding = null
    }
}
