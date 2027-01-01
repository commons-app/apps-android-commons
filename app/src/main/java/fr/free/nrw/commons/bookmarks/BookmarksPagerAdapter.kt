package fr.free.nrw.commons.bookmarks

import android.content.Context
import android.widget.ListAdapter
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentPagerAdapter
import fr.free.nrw.commons.R
import fr.free.nrw.commons.bookmarks.pictures.BookmarkPicturesFragment

internal const val PICTURES_PAGE_ORDER = 0
internal const val LOCATIONS_PAGE_ORDER = 1
internal const val ITEMS_PAGE_ORDER_ITEM = 2
internal const val CATEGORIES_PAGE_ORDER = 3

class BookmarksPagerAdapter internal constructor(
    private val fm: FragmentManager,
    context: Context,
    onlyPictures: Boolean,
) : FragmentPagerAdapter(fm) {
    private val pages = mutableListOf<BookmarkPages>()

    /**
     * Default Constructor
     * @param fm
     * @param context
     * @param onlyPictures is true if the fragment requires only BookmarkPictureFragment
     * (i.e. when no user is logged in).
     */
    init {
        pages.add(
            BookmarkPages(
                restoredRootFragment(PICTURES_PAGE_ORDER) ?: BookmarkListRootFragment(
                    bundleOf(
                        "categoryName" to context.getString(R.string.title_page_bookmarks_pictures),
                        "order" to PICTURES_PAGE_ORDER,
                    ),
                    this,
                ),
                context.getString(R.string.title_page_bookmarks_pictures),
            ),
        )
        if (!onlyPictures) {
            // if onlyPictures is false we also add the location fragment.
            val locationBundle =
                bundleOf(
                    "categoryName" to context.getString(R.string.title_page_bookmarks_locations),
                    "order" to LOCATIONS_PAGE_ORDER,
                )

            pages.add(
                BookmarkPages(
                    restoredRootFragment(LOCATIONS_PAGE_ORDER)
                        ?: BookmarkListRootFragment(locationBundle, this),
                    context.getString(R.string.title_page_bookmarks_locations),
                ),
            )

            locationBundle.putInt("orderItem", ITEMS_PAGE_ORDER_ITEM)
            pages.add(
                BookmarkPages(
                    restoredRootFragment(LOCATIONS_PAGE_ORDER, ITEMS_PAGE_ORDER_ITEM)
                        ?: BookmarkListRootFragment(locationBundle, this),
                    context.getString(R.string.title_page_bookmarks_items),
                ),
            )
        }
        pages.add(
            BookmarkPages(
                restoredRootFragment(CATEGORIES_PAGE_ORDER) ?: BookmarkListRootFragment(
                    bundleOf(
                        "categoryName" to context.getString(R.string.title_page_bookmarks_categories),
                        "order" to CATEGORIES_PAGE_ORDER,
                    ),
                    this,
                ),
                context.getString(R.string.title_page_bookmarks_categories),
            ),
        )
        notifyDataSetChanged()
    }

    /**
     * Returns the root fragment Android restored for the given page, if any, so recreated
     * adapters keep pointing at the attached fragments instead of new orphan instances.
     */
    private fun restoredRootFragment(
        order: Int,
        orderItem: Int = 0,
    ): BookmarkListRootFragment? =
        fm.fragments
            .filterIsInstance<BookmarkListRootFragment>()
            .firstOrNull { fragment ->
                fragment.arguments?.getInt("order") == order &&
                    fragment.arguments?.getInt("orderItem") == orderItem
            }?.also { it.bookmarksPagerAdapter = this }

    override fun getItem(position: Int): Fragment = pages[position].page!!

    override fun getCount(): Int = pages.size

    override fun getPageTitle(position: Int): CharSequence? = pages[position].title

    /**
     * Return the Adapter used to display the picture gridview
     * @return adapter
     */
    val mediaAdapter: ListAdapter?
        get() {
            val rootFragment = pages.firstOrNull()?.page as? BookmarkListRootFragment
            val picturesFragment = rootFragment?.listFragment as? BookmarkPicturesFragment
            return picturesFragment?.getAdapter()
        }
}
