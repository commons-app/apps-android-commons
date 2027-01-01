package fr.free.nrw.commons.media

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.fileusages.FileUsagesUiModel
import fr.free.nrw.commons.fileusages.toUiModel
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

private const val FILE_USAGE_RESULT_LIMIT = 10

/**
 * Show where file is being used on Commons and oher wikis.
 */
class MediaDetailViewModel(
    private val applicationContext: Context,
    private val okHttpJsonApiClient: OkHttpJsonApiClient,
) : ViewModel() {
    private val _commonsContainerState =
        MutableStateFlow<FileUsagesContainerState>(FileUsagesContainerState.Initial)
    val commonsContainerState = _commonsContainerState.asStateFlow()

    private val _globalContainerState =
        MutableStateFlow<FileUsagesContainerState>(FileUsagesContainerState.Initial)
    val globalContainerState = _globalContainerState.asStateFlow()

    private var commonsUsagesJob: Job? = null
    private var globalUsagesJob: Job? = null

    /**
     * The details last loaded for the file shown. This ViewModel survives a recreate
     * so the file page can show them again without loading them again.
     */
    var loadedDetails: LoadedDetails? = null

    /** What was loaded for one file. A part that hasn't finished loading yet is null. */
    class LoadedDetails(
        val filename: String,
    ) {
        var media: Media? = null
        var wikiText: String? = null
        var deletionPageExists: Boolean? = null
        var discussion: String? = null
        var depictions: List<IdAndLabels>? = null
    }

    /**
     * Cancels in-flight file usage queries and resets both usage containers to
     * [FileUsagesContainerState.Initial].
     */
    fun resetFileUsages() {
        commonsUsagesJob?.cancel()
        commonsUsagesJob = null
        globalUsagesJob?.cancel()
        globalUsagesJob = null
        _commonsContainerState.value = FileUsagesContainerState.Initial
        _globalContainerState.value = FileUsagesContainerState.Initial
    }

    fun loadFileUsagesCommons(fileName: String) {
        commonsUsagesJob?.cancel()
        commonsUsagesJob =
            viewModelScope.launch {
                _commonsContainerState.update { FileUsagesContainerState.Loading }

                val result =
                    runCatching {
                        okHttpJsonApiClient
                            .getFileUsagesOnCommons(fileName, FILE_USAGE_RESULT_LIMIT)
                            ?.query
                            ?.pages
                            ?.firstOrNull()
                            ?.fileUsage
                            ?.map { it.toUiModel() }
                    }

                if (result.isFailure) {
                    val throwable = result.exceptionOrNull()
                    if (throwable is CancellationException) {
                        throw throwable
                    }
                    Timber.e(throwable, javaClass.simpleName)
                    _commonsContainerState.update {
                        FileUsagesContainerState.Error(
                            errorMessage =
                                applicationContext.getString(
                                    R.string.error_while_loading,
                                ),
                        )
                    }
                    return@launch
                }

                _commonsContainerState.update { FileUsagesContainerState.Success(data = result.getOrNull()) }
            }
    }

    fun loadGlobalFileUsages(fileName: String) {
        globalUsagesJob?.cancel()
        globalUsagesJob =
            viewModelScope.launch {
                _globalContainerState.update { FileUsagesContainerState.Loading }

                val result =
                    runCatching {
                        okHttpJsonApiClient
                            .getGlobalFileUsages(fileName, FILE_USAGE_RESULT_LIMIT)
                            ?.query
                            ?.pages
                            ?.firstOrNull()
                            ?.fileUsage
                            ?.map { it.toUiModel() }
                    }

                if (result.isFailure) {
                    val throwable = result.exceptionOrNull()
                    if (throwable is CancellationException) {
                        throw throwable
                    }
                    Timber.e(throwable, javaClass.simpleName)
                    _globalContainerState.update {
                        FileUsagesContainerState.Error(
                            errorMessage =
                                applicationContext.getString(
                                    R.string.error_while_loading,
                                ),
                        )
                    }
                    return@launch
                }

                _globalContainerState.update { FileUsagesContainerState.Success(data = result.getOrNull()) }
            }
    }

    sealed class FileUsagesContainerState {
        object Initial : FileUsagesContainerState()

        object Loading : FileUsagesContainerState()

        data class Success(
            val data: List<FileUsagesUiModel>?,
        ) : FileUsagesContainerState()

        data class Error(
            val errorMessage: String,
        ) : FileUsagesContainerState()
    }

    class MediaDetailViewModelProviderFactory
        @Inject
        constructor(
            private val okHttpJsonApiClient: OkHttpJsonApiClient,
            private val applicationContext: Context,
        ) : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(MediaDetailViewModel::class.java)) {
                    @Suppress("UNCHECKED_CAST")
                    return MediaDetailViewModel(applicationContext, okHttpJsonApiClient) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class")
            }
        }
}
