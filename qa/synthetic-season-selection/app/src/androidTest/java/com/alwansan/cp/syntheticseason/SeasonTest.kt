package com.alwansan.cp.syntheticseason

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso.pressBack
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SeasonTest {
    @get:Rule val ui = createAndroidComposeRule<SeasonActivity>()
    private fun node(tag: String) = ui.onNodeWithTag(tag)
    private fun click(tag: String) { node(tag).assertIsDisplayed().performClick(); ui.waitForIdle() }
    private fun open(w: String = "w1") = click("open-"+w)
    private fun season(key: String, label: String) {
        node("season-"+key).performScrollTo()
        click("season-"+key)
        node("season-"+key).assertIsSelected()
        node("season-label").assertTextEquals(label)
    }
    private fun setQuery(value: String) {
        node("query").performClick()
        node("query").performTextReplacement(value)
        node("query").performImeAction()
        ui.waitForIdle()
    }
    private fun count(selected: Int, hidden: Int = 0) {
        node("selection-count").assertTextEquals(selected.toString())
        node("hidden-count").assertTextEquals(hidden.toString())
    }
    private fun check(id: String, expected: Boolean) {
        node("episode-list").performScrollToKey(id)
        val cb = node("check-"+id)
        cb.assertIsDisplayed()
        if (expected) cb.assertIsOn() else cb.assertIsOff()
    }
    private fun toggle(id: String) {
        node("episode-list").performScrollToKey(id)
        click("check-"+id)
    }

    @Test fun exactSyntheticFixtureShapesAndIds() {
        val works = Fixture.works
        assertEquals(2, works.size)
        assertEquals(10, works.flatMap { it.seasons }.size)
        val rows = works.flatMap { it.seasons }.flatMap { it.rows }
        assertEquals(60, rows.size)
        assertEquals(60, rows.map { it.id }.toSet().size)
        for (w in works) {
            assertEquals(listOf("0","1","01","3","special"), w.seasons.map { it.label })
            for (s in w.seasons) {
                assertEquals(listOf("01","1","2","2","3","4"), s.rows.map { it.number })
                assertEquals(6,s.rows.map { it.id }.toSet().size)
            }
        }
        node("fixture-banner").assertIsDisplayed()
        open()
        season("w1-s0","0")
        node("visible-count").assertTextEquals("6")
    }

    @Test fun filterRetainsHiddenSelectionAndClearIsExact() {
        open()
        click("toggle-selection")
        count(0)
        check("w1-s0-01",false)
        toggle("w1-s0-01")
        check("w1-s0-01",true)
        check("w1-s0-1",false)
        toggle("w1-s0-1")
        count(2)
        setQuery("نجمة")
        node("visible-count").assertTextEquals("2")
        count(2,2)
        node("row-w1-s0-01").assertDoesNotExist()
        toggle("w1-s0-a")
        check("w1-s0-b",false)
        count(3,2)
        setQuery("غير موجود")
        node("no-results").assertIsDisplayed()
        node("visible-count").assertTextEquals("0")
        count(3,3)
        click("clear-query")
        node("no-results").assertDoesNotExist()
        node("visible-count").assertTextEquals("6")
        count(3,0)
        check("w1-s0-01",true)
        check("w1-s0-1",true)
        check("w1-s0-a",true)
        check("w1-s0-b",false)
        click("clear-selection")
        count(0)
        check("w1-s0-01",false)
        check("w1-s0-1",false)
        check("w1-s0-a",false)
        node("selection-toolbar").assertIsDisplayed()
    }

    @Test fun restorationAndSystemBackOrder() {
        open()
        season("w1-s2","01")
        click("toggle-selection")
        toggle("w1-s2-a")
        toggle("w1-s2-b")
        setQuery("نجمة")
        count(2)
        ui.activityRule.scenario.recreate(); ui.waitForIdle()
        node("season-label").assertTextEquals("01")
        node("query").assertTextContains("نجمة")
        node("visible-count").assertTextEquals("2")
        count(2)
        check("w1-s2-a",true)
        check("w1-s2-b",true)
        pressBack(); ui.waitForIdle()
        node("selection-toolbar").assertDoesNotExist()
        node("visible-count").assertTextEquals("2")
        node("query").assertTextContains("نجمة")
        pressBack(); ui.waitForIdle()
        node("visible-count").assertTextEquals("6")
        node("season-label").assertTextEquals("01")
        click("toggle-selection")
        count(0)
        click("toggle-selection")
        pressBack(); ui.waitForIdle()
        node("catalog").assertIsDisplayed()
        open("w2")
        node("season-label").assertTextEquals("0")
        click("toggle-selection")
        count(0)
        check("w2-s0-a",false)
    }

    @Test fun exactSeasonSwitchResetsFilterAndSelection() {
        open()
        season("w1-s1","1")
        click("toggle-selection")
        toggle("w1-s1-01")
        setQuery("01")
        count(1)
        node("visible-count").assertTextEquals("1")
        season("w1-s2","01")
        node("selection-toolbar").assertDoesNotExist()
        node("visible-count").assertTextEquals("6")
        click("toggle-selection")
        count(0)
        check("w1-s2-01",false)
        node("row-w1-s1-01").assertDoesNotExist()
        season("w1-s3","3")
        node("selection-toolbar").assertDoesNotExist()
        season("w1-s4","special")
        node("visible-count").assertTextEquals("6")
        click("toggle-selection")
        count(0)
        check("w1-s4-a",false)
        click("route-back")
        node("selection-toolbar").assertDoesNotExist()
        click("route-back")
        node("catalog").assertIsDisplayed()
    }
}
