package com.alwansan.cp.syntheticdetailowner

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DetailLifecycleTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val a = Stamp("01", 1)
    private val b = Stamp("1", 2)
    private fun rows(stamp: Stamp, vararg ids: String) = Episodes(stamp, ids.map { Episode(it, stamp.root) })
    private fun assertUi(phase: Phase, title: String = "", count: Int = 0) {
        compose.onNodeWithTag("detail-phase").assertTextEquals(phase.name)
        compose.onNodeWithTag("detail-title").assertTextEquals(title)
        compose.onNodeWithTag("detail-count").assertTextEquals(count.toString())
    }
    @Test fun ownerEmissionsRenderWithoutLoader() {
        ActivityScenario.launch(DetailActivity::class.java).use { s ->
            assertUi(Phase.WAITING)
            s.onActivity { it.source.emitModel(Model(a, "Local A")) }
            assertUi(Phase.WAITING)
            s.onActivity { it.source.emitEpisodes(rows(b, "other")) }
            assertUi(Phase.WAITING)
            s.onActivity { it.source.emitEpisodes(rows(a, "01", "1")) }
            assertUi(Phase.OBSERVED, "Local A", 2)
            s.onActivity { it.source.emitEpisodes(rows(a)) }
            assertUi(Phase.EMPTY, "Local A")
            s.onActivity { it.source.emitEpisodes(null) }
            assertUi(Phase.WAITING)
        }
    }
    @Test fun stoppedViewDoesNotRenderUntilResume() {
        ActivityScenario.launch(DetailActivity::class.java).use { s ->
            s.onActivity { it.source.emitModel(Model(a,"Before")); it.source.emitEpisodes(rows(a,"x")) }
            assertUi(Phase.OBSERVED,"Before",1)
            var n = 0
            s.onActivity { n = it.renders.size }
            s.moveToState(Lifecycle.State.CREATED)
            s.onActivity {
                assertEquals(Lifecycle.State.CREATED, it.detail().viewLifecycleOwner.lifecycle.currentState)
                assertFalse(it.source.model.hasActiveObservers())
                assertFalse(it.source.episodes.hasActiveObservers())
                it.source.emitModel(Model(a,"Intermediate"))
                it.source.emitEpisodes(rows(a,"x","y"))
                it.source.emitModel(Model(a,"Latest"))
                it.source.emitEpisodes(rows(a,"x","y","z"))
                assertEquals(n,it.renders.size)
            }
            s.moveToState(Lifecycle.State.RESUMED)
            assertUi(Phase.OBSERVED,"Latest",3)
            s.onActivity { assertEquals(listOf(Render(Phase.OBSERVED,"Latest",3)), it.renders.drop(n)) }
        }
    }
    @Test fun destroyedViewUnsubscribesAndRecreates() {
        ActivityScenario.launch(DetailActivity::class.java).use { s ->
            s.onActivity { it.source.emitModel(Model(a,"Before")); it.source.emitEpisodes(rows(a,"x")) }
            assertUi(Phase.OBSERVED,"Before",1)
            var n = 0
            s.onActivity {
                val f = it.detail()
                val oldLife = f.viewLifecycleOwner.lifecycle
                n = it.renders.size
                assertTrue(it.source.model.hasObservers())
                assertTrue(it.source.episodes.hasObservers())
                it.supportFragmentManager.beginTransaction().detach(f).commitNow()
                assertEquals(Lifecycle.State.DESTROYED,oldLife.currentState)
                assertNull(f.view)
                assertFalse(it.source.model.hasObservers())
                assertFalse(it.source.episodes.hasObservers())
                it.source.emitModel(Model(a,"Recreated"))
                it.source.emitEpisodes(rows(a,"x","y"))
                assertEquals(n,it.renders.size)
                it.supportFragmentManager.beginTransaction().attach(f).commitNow()
                assertNotSame(oldLife,f.viewLifecycleOwner.lifecycle)
            }
            assertUi(Phase.OBSERVED,"Recreated",2)
            s.onActivity {
                assertTrue(it.source.model.hasActiveObservers())
                assertTrue(it.source.episodes.hasActiveObservers())
                assertEquals(listOf(Render(Phase.OBSERVED,"Recreated",2)),it.renders.drop(n))
            }
        }
    }
    @Test fun routeReplacementRejectsStaleAndMalformed() {
        ActivityScenario.launch(DetailActivity::class.java).use { s ->
            s.onActivity { it.source.emitModel(Model(a,"Old")); it.source.emitEpisodes(rows(a,"x")) }
            assertUi(Phase.OBSERVED,"Old",1)
            s.onActivity {
                val old = it.detail().viewLifecycleOwner.lifecycle
                it.open(b)
                assertEquals(Lifecycle.State.DESTROYED,old.currentState)
                it.source.emitEpisodes(rows(a,"late"))
            }
            assertUi(Phase.WAITING)
            s.onActivity { it.source.emitModel(Model(b,"New")) }
            assertUi(Phase.WAITING)
            s.onActivity { it.source.emitEpisodes(rows(b,"x","x")) }
            assertUi(Phase.UNAVAILABLE)
            s.onActivity { it.source.emitEpisodes(Episodes(b,listOf(Episode("x",a.root)))) }
            assertUi(Phase.UNAVAILABLE)
            s.onActivity { it.source.emitEpisodes(rows(b,*Array(25){i -> "row"+i})) }
            assertUi(Phase.UNAVAILABLE)
            s.onActivity { it.source.emitEpisodes(rows(b,"01","1")) }
            assertUi(Phase.OBSERVED,"New",2)
            val again = Stamp(a.root,3)
            s.onActivity { it.open(again); it.source.emitModel(Model(a,"Old")); it.source.emitEpisodes(rows(a,"x")) }
            assertUi(Phase.WAITING)
            s.onActivity { it.source.emitModel(Model(again,"Again")); it.source.emitEpisodes(rows(again)) }
            assertUi(Phase.EMPTY,"Again")
        }
    }
}
