package fr.free.nrw.commons.nearby

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import com.hannesdorfmann.adapterdelegates4.AdapterDelegatesManager
import com.nhaarman.mockitokotlin2.mock
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class PlaceAdapterDelegateTest {
    @Test
    fun clickReportsThePlaceCurrentlyBoundToTheRow() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        SoLoader.setInTestMode()
        Fresco.initialize(activity.applicationContext)
        val firstPlace = place("Q1")
        val secondPlace = place("Q2")
        val clickedPlaces = mutableListOf<Place>()
        val manager = AdapterDelegatesManager<List<Place>>()
        manager.addDelegate(
            placeAdapterDelegate(
                bookmarkLocationDao = mock(),
                scope = null,
                onItemClick = { clickedPlaces.add(it) },
                onCameraClicked = { _, _, _ -> },
                onCameraLongPressed = { false },
                onGalleryClicked = { _, _ -> },
                onGalleryLongPressed = { false },
                onBookmarkClicked = { _, _ -> },
                onBookmarkLongPressed = { false },
                onOverflowIconClicked = { _, _ -> },
                onOverFlowLongPressed = { false },
                onDirectionsClicked = {},
                onDirectionsLongPressed = { false },
                inAppCameraLocationPermissionLauncher = mock(),
                cameraPickLauncherForResult = mock(),
                galleryPickLauncherForResult = mock(),
            ),
        )
        val list = RecyclerView(activity)
        list.layoutManager = LinearLayoutManager(activity)
        list.adapter =
            object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount() = 1

                override fun getItemViewType(position: Int) = manager.getItemViewType(listOf(firstPlace), position)

                override fun onCreateViewHolder(
                    parent: ViewGroup,
                    viewType: Int,
                ) = manager.onCreateViewHolder(parent, viewType)

                override fun onBindViewHolder(
                    holder: RecyclerView.ViewHolder,
                    position: Int,
                ) {
                    manager.onBindViewHolder(listOf(firstPlace), position, holder)
                }
            }
        // The row's click listener expects the same parent structure as the Nearby list.
        activity.setContentView(FrameLayout(activity).apply { addView(list) })
        val size = View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY)
        list.measure(size, size)
        list.layout(0, 0, 800, 800)

        val holder = requireNotNull(list.findViewHolderForAdapterPosition(0))
        manager.onBindViewHolder(listOf(secondPlace), 0, holder)
        clickedPlaces.clear()
        holder.itemView.performClick()

        assertSame(secondPlace, clickedPlaces.single())
    }

    private fun place(id: String) = Place("en", id, Label.values().first(), "?", null, null, null, null, true, id)
}
