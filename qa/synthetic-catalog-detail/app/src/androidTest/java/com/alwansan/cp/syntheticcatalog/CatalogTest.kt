package com.alwansan.cp.syntheticcatalog

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso.pressBack
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.*

@RunWith(AndroidJUnit4::class)
class CatalogTest {
    @get:Rule val ui = createAndroidComposeRule<CatalogActivity>()
    private fun node(tag: String) = ui.onNodeWithTag(tag)
    private fun click(tag: String) { node(tag).assertIsDisplayed().performClick(); ui.waitForIdle() }
    private fun reopenActivity() { ui.activityRule.scenario.recreate(); ui.waitForIdle() }

    @Test fun localFixtureUniqueIds() {
        val works = Fixture.works
        assertEquals(12, works.size)
        val seasons = works.flatMap { it.seasons }
        val episodes = seasons.flatMap { it.episodes }
        assertEquals(36, seasons.size)
        assertEquals(144, episodes.size)
        val ids = works.map { it.id } + seasons.map { it.id } + episodes.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(works.all { w -> w.seasons.all { s ->
            s.id.startsWith(w.id + "-") && s.episodes.all { e -> e.id.startsWith(s.id + "-") }
        } })
    }

    @Test fun selectedEpisodeAndSeasonSurviveRecreationAndBack() {
        node("fixture-banner").assertIsDisplayed()
        click("work-1")
        node("detail-work-1").assertIsDisplayed()
        node("work-1-s1").assertIsSelected()
        click("work-1-s2")
        node("work-1-s2").assertIsSelected()
        node("work-1-s1-e1").assertDoesNotExist()
        click("work-1-s2-e3")
        node("selected-work-1-s2-e3").assertIsDisplayed()
        node("no-engine").assertIsDisplayed()
        reopenActivity()
        node("selected-work-1-s2-e3").assertIsDisplayed()
        pressBack(); ui.waitForIdle()
        node("work-1-s2").assertIsSelected()
        node("work-1-s2-e3").assertIsDisplayed()
        pressBack(); ui.waitForIdle()
        node("catalog-title").assertIsDisplayed()
        click("work-2")
        node("detail-work-2").assertIsDisplayed()
        node("work-2-s1").assertIsSelected()
        node("work-1-s2-e3").assertDoesNotExist()
        click("work-2-s1-e3")
        node("selected-work-2-s1-e3").assertIsDisplayed()
        click("route-back")
        node("work-2-s1").assertIsSelected()
        click("route-back")
        node("catalog-title").assertIsDisplayed()
    }

    @Test fun populatedCatalogueScrollRestoredAcrossDetailAndRecreation() {
        node("catalog-list").performScrollToKey("work-12")
        click("work-12")
        node("detail-work-12").assertIsDisplayed()
        click("work-12-s3")
        reopenActivity()
        node("work-12-s3").assertIsSelected()
        node("work-12-s3-e1").assertIsDisplayed()
        pressBack(); ui.waitForIdle()
        node("work-12").assertIsDisplayed()
        reopenActivity()
        node("work-12").assertIsDisplayed()
    }
}
