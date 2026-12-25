package fr.free.nrw.commons.nearby

import android.graphics.drawable.ColorDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import androidx.annotation.ColorRes
import androidx.annotation.StyleRes
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.databinding.BottomSheetNearbyBinding
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestCommonsApplication::class)
class NearbyListEmptyStateThemeTest {
    @Test
    fun emptyStateIsDarkInTheDarkTheme() {
        assertEmptyStateBackground(R.style.DarkAppTheme, R.color.contributionListDarkBackground)
    }

    @Test
    fun emptyStateIsWhiteInTheLightTheme() {
        assertEmptyStateBackground(R.style.LightAppTheme, R.color.white)
    }

    private fun assertEmptyStateBackground(
        @StyleRes theme: Int,
        @ColorRes expectedColor: Int,
    ) {
        val context = ContextThemeWrapper(ApplicationProvider.getApplicationContext(), theme)
        val binding = BottomSheetNearbyBinding.inflate(LayoutInflater.from(context))
        val panel = binding.noResultsMessage.parent as View

        assertEquals(context.getColor(expectedColor), (panel.background as ColorDrawable).color)
    }
}
