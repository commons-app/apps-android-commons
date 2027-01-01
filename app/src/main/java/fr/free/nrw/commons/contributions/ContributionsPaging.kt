package fr.free.nrw.commons.contributions

import androidx.paging.PagedList

private const val CONTRIBUTIONS_PAGE_SIZE = 10
private const val CONTRIBUTIONS_PREFETCH_DISTANCE = 50

/**
 * Paging config shared by the contributions lists (own, other users', pending and failed).
 */
internal fun contributionsPagedListConfig(): PagedList.Config =
    PagedList.Config
        .Builder()
        .setPrefetchDistance(CONTRIBUTIONS_PREFETCH_DISTANCE)
        .setPageSize(CONTRIBUTIONS_PAGE_SIZE)
        .build()
