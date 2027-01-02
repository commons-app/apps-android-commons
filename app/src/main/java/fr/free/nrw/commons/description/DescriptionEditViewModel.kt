package fr.free.nrw.commons.description

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import timber.log.Timber

/** State of the description and caption edits being sent to Commons. */
sealed class DescriptionEditState {
    object Idle : DescriptionEditState()

    object Saving : DescriptionEditState()

    object Finished : DescriptionEditState()
}

/**
 * Keeps the pending description and caption edits alive across configuration changes, so a
 * recreated editor still shows the progress and closes once the edits finish.
 */
class DescriptionEditViewModel : ViewModel() {
    private val _state = MutableLiveData<DescriptionEditState>(DescriptionEditState.Idle)

    /** The current state of the edits, observed by the editor. */
    val state: LiveData<DescriptionEditState> = _state

    /** True while edits are being sent, so a second tap is ignored. */
    val isSaving: Boolean
        get() = _state.value == DescriptionEditState.Saving

    private var editsDisposable: Disposable? = null

    /**
     * Sends the edits one after the other. The subscription lives in the ViewModel, not in the
     * activity, so rotation and theme changes do not cancel it.
     * @param edits edits to send, in order
     */
    fun sendOneAfterTheOther(edits: List<Single<Boolean>>) {
        if (isSaving) return

        _state.value = DescriptionEditState.Saving
        editsDisposable =
            Single
                .concat(edits)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    { Timber.d("Description or caption edit finished") },
                    { error ->
                        Timber.e(error, "Description or caption edit failed")
                        _state.value = DescriptionEditState.Finished
                    },
                    { _state.value = DescriptionEditState.Finished },
                )
    }

    override fun onCleared() {
        editsDisposable?.dispose()
        super.onCleared()
    }
}
