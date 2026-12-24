package com.safesip.um

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isNotChecked
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.safesip.um.activities.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapScreenTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun testMapAndHeaderComponentsAreDisplayed() {
        onView(withId(R.id.map)).check(matches(isDisplayed()))
        onView(withId(R.id.tvStationCount)).check(matches(isDisplayed()))
        onView(withId(R.id.etMapSearch)).check(matches(isDisplayed()))
        onView(withId(R.id.chipWorking)).check(matches(isDisplayed()))
        onView(withId(R.id.chipLowPressure)).check(matches(isDisplayed()))
        onView(withId(R.id.chipOutOfOrder)).check(matches(isDisplayed()))
    }

    @Test
    fun testFilterChipsStateToggleAndSearchInput() {
        // Initially chips are unchecked
        onView(withId(R.id.chipWorking)).check(matches(isNotChecked()))
        onView(withId(R.id.chipLowPressure)).check(matches(isNotChecked()))
        onView(withId(R.id.chipOutOfOrder)).check(matches(isNotChecked()))

        // Click Working chip and assert checked
        onView(withId(R.id.chipWorking)).perform(click())
        onView(withId(R.id.chipWorking)).check(matches(isChecked()))

        // Click Low Pressure chip and assert checked
        onView(withId(R.id.chipLowPressure)).perform(click())
        onView(withId(R.id.chipLowPressure)).check(matches(isChecked()))

        // Click Out of Order chip and assert checked
        onView(withId(R.id.chipOutOfOrder)).perform(click())
        onView(withId(R.id.chipOutOfOrder)).check(matches(isChecked()))

        // Type search query into search bar and verify text
        onView(withId(R.id.etMapSearch))
            .perform(typeText("Library"), closeSoftKeyboard())
            .check(matches(withText("Library")))
    }
}
