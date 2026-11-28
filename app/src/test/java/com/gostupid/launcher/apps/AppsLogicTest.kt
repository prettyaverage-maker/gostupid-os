package com.gostupid.launcher.apps

import android.graphics.Bitmap
import android.graphics.Color
import com.gostupid.launcher.camera.Photos
import com.gostupid.launcher.contacts.Contact
import com.gostupid.launcher.contacts.ContactsRepository
import com.gostupid.launcher.contacts.PhoneNumber
import com.gostupid.launcher.phone.formatCallTimer
import com.gostupid.launcher.system.SystemTheme
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router
import com.gostupid.launcher.ui.shortTime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppsLogicTest {

    private val people = listOf(
        Contact(1, "Toni McNally", listOf(PhoneNumber("+61 412 555 019", "Mobile"))),
        Contact(2, "Mum", listOf(PhoneNumber("0400 111 222", "Mobile"))),
    )

    @Test
    fun filtersContactsByNameOrDigits() {
        assertEquals(listOf("Toni McNally"), ContactsRepository.filter(people, "toni").map { it.name })
        assertEquals(listOf("Mum"), ContactsRepository.filter(people, "111").map { it.name })
        assertEquals(2, ContactsRepository.filter(people, "  ").size)
        assertEquals('T', people[0].initial)
        assertEquals('#', Contact(3, "+61 400", emptyList()).initial)
    }

    @Test
    fun formatsTimes() {
        assertEquals("04:32", formatCallTimer(272))
        val now = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 28, 15, 0) }.timeInMillis
        val earlierToday = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 28, 9, 5) }.timeInMillis
        val lastMonth = Calendar.getInstance().apply { set(2026, Calendar.OCTOBER, 3, 9, 5) }.timeInMillis
        assertEquals("09:05", shortTime(earlierToday, now))
        assertEquals("Oct 3", shortTime(lastMonth, now))
    }

    @Test
    fun routerHandsOverMatchingRoutesOnce() {
        Router.go(Route.Dial("0412"))
        assertNull(Router.take<Route.Conversation>())
        assertEquals(Route.Dial("0412"), Router.take<Route.Dial>())
        assertNull(Router.pending)
    }

    @Test
    fun monoPhotoHasNoColour() {
        val red = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(220, 30, 30)) }
        val pixel = Photos.mono(red).getPixel(1, 1)
        assertEquals(Color.red(pixel), Color.green(pixel))
        assertEquals(Color.green(pixel), Color.blue(pixel))
    }

    @Test
    fun monochromeThemeIsValidJson() {
        assertEquals("MONOCHROMATIC", JSONObject(SystemTheme.MONOCHROME).getString("android.theme.customization.theme_style"))
    }
}
