package fr.free.nrw.commons.media

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.doAnswer
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class MediaDetailAdapterTest {
    @Test
    fun savedStateKeepsOpenPagesButNotTheSwipeHistory() {
        val openPage = mock<Fragment>()
        whenever(openPage.isAdded).thenReturn(true)
        val fragmentManager = mock<FragmentManager>()
        whenever(fragmentManager.getFragment(any(), eq("f2"))).thenReturn(openPage)
        doAnswer { it.getArgument<Bundle>(0).putString(it.getArgument(1), "open page") }
            .`when`(fragmentManager)
            .putFragment(any(), any(), any())
        val adapter = MediaDetailAdapter(mock(), fragmentManager)
        // Two pages already swiped past, and the one that is on screen
        val history =
            Bundle().apply {
                putParcelableArray("states", arrayOf(mock<Fragment.SavedState>(), mock()))
                putString("f2", "open page")
            }
        adapter.restoreState(history, javaClass.classLoader)

        val saved = adapter.saveState() as Bundle

        assertFalse(saved.containsKey("states"))
        assertTrue(saved.containsKey("f2"))
    }
}
