package com.example.nutridietapp

import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun activitiesScreenShowsLocalizedCurrentDates() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val todayDateId = appContext.resources.getIdentifier(
            "todayDateText",
            "id",
            appContext.packageName
        )
        assertNotEquals("Activities date view must have a stable ID", 0, todayDateId)

        val formatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID"))
        val expectedDate = LocalDate.now().format(formatter)
        ActivityScenario.launch(ActivitiesActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val dateText = activity.findViewById<TextView>(todayDateId).text.toString()
                assertEquals(expectedDate, dateText)
            }
        }
    }

    @Test
    fun tabContentFadesInWithoutMovingBottomNavigation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val content = activity.findViewById<View>(R.id.tabContent)
                val bottomNavigation = activity.findViewById<View>(R.id.bottomNavigation)

                TabNavigation.animateTabContent(activity)

                assertEquals(0f, content.alpha, 0.01f)
                assertEquals(1f, bottomNavigation.alpha, 0.01f)
                assertEquals(0f, bottomNavigation.translationX, 0.01f)
            }

            Thread.sleep(350)
            scenario.onActivity { activity ->
                assertEquals(1f, activity.findViewById<View>(R.id.tabContent).alpha, 0.01f)
                assertEquals(1f, activity.findViewById<View>(R.id.bottomNavigation).alpha, 0.01f)
            }
        }
    }

    @Test
    fun useAppContext() {
        // Context of the app under test.
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.example.nutridietapp", appContext.packageName)
    }
}