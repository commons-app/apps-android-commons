package fr.free.nrw.commons.explore.paging

import androidx.lifecycle.ViewModel

/**
 * Keeps a list's presenter, and with it the items the list already loaded, when the screen is
 * recreated (for example by a dark/light mode switch). Android keeps a ViewModel through that.
 */
class PagingPresenterHolder : ViewModel() {
    var presenter: PagingContract.Presenter<*>? = null
}
