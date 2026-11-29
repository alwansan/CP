package com.alwansan.cp.syntheticdetailhost

import android.view.View
import android.widget.TextView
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
class DetailHostTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun stage(s: ActivityScenario<HostActivity>, held: Boolean=false): DetailMount {
        lateinit var m: DetailMount
        s.onActivity { m = requireNotNull(it.detail().stage(held)) }
        return m
    }
    private fun await(s: ActivityScenario<HostActivity>, m: DetailMount, predicate: () -> Boolean) {
        try {
            compose.waitUntil(15000) {
                var ok=false
                s.onActivity { ok=predicate() }
                ok
            }
        } catch (failure: Throwable) {
            var diagnosis="unavailable"
            s.onActivity { diagnosis=m.readiness() }
            throw AssertionError("Detail mount readiness: "+diagnosis, failure)
        }
    }
    private fun visible(s: ActivityScenario<HostActivity>, m: DetailMount) {
        await(s,m) { m.committed }
        s.onActivity {
            val f=it.detail()
            assertEquals(View.VISIBLE,m.native.visibility)
            assertEquals(View.INVISIBLE,f.legacy.visibility)
            assertTrue(m.native.isShown)
            assertFalse(f.legacy.isShown)
            assertTrue(m.native.hasComposition)
            assertTrue(m.preDraws>0)
            assertTrue(m.wakeups>0)
            assertTrue(m.readinessListenersReleased)
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,f.legacy.importantForAccessibility)
            assertEquals(2,f.host.childCount)
        }
    }
    private fun closed(m: DetailMount, legacy: TextView) {
        assertTrue(m.closed)
        assertTrue(m.readinessListenersReleased)
        assertEquals(View.GONE,m.native.visibility)
        assertFalse(m.native.hasComposition)
        assertNull(m.native.parent)
        assertEquals(View.VISIBLE,legacy.visibility)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES,legacy.importantForAccessibility)
        assertFalse(m.accept("Late local delivery"))
    }
    @Test fun stagingKeepsLegacyUntilRealPreDraw() {
        ActivityScenario.launch(HostActivity::class.java).use { s ->
            val m=stage(s,true)
            await(s,m) { m.composed && m.native.width>0 && m.native.height>0 }
            s.onActivity {
                val f=it.detail()
                assertFalse(m.committed)
                assertTrue(f.legacy.isShown)
                assertEquals(View.INVISIBLE,m.native.visibility)
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,m.native.importantForAccessibility)
                assertNull(f.stage())
                it.owner.emit("Latest while staged")
                assertEquals("Latest while staged",f.legacy.text.toString())
                m.releaseCommit()
            }
            visible(s,m)
            compose.onNodeWithTag("native-detail-title").assertTextEquals("Latest while staged")
        }
    }
    @Test fun rollbackRestoresSameViewAndRejectsLateDelivery() {
        ActivityScenario.launch(HostActivity::class.java).use { s ->
            lateinit var legacy: TextView
            lateinit var owner: LocalOwner
            var before=0
            s.onActivity { legacy=it.detail().legacy; owner=it.owner; before=it.detail().deliveries }
            val m=stage(s)
            visible(s,m)
            s.onActivity {
                it.owner.emit("One publication")
                assertSame(owner,it.owner)
                assertEquals(before+1,it.detail().deliveries)
                assertEquals(1,m.deliveries)
            }
            compose.onNodeWithTag("native-detail-title").assertTextEquals("One publication")
            s.onActivity {
                val f=it.detail()
                f.rollback()
                f.rollback()
                closed(m,legacy)
                assertSame(legacy,f.legacy)
                assertSame(f.host,legacy.parent)
                assertEquals(1,f.host.childCount)
                it.owner.emit("Restored owner")
                assertEquals("Restored owner",legacy.text.toString())
                assertEquals(1,m.deliveries)
            }
            val second=stage(s)
            visible(s,second)
            compose.onNodeWithTag("native-detail-title").assertTextEquals("Restored owner")
            s.onActivity { assertNotSame(m,second); assertSame(owner,it.owner) }
        }
    }
    @Test fun stopRollsBackWithoutCreatingAnotherOwner() {
        ActivityScenario.launch(HostActivity::class.java).use { s ->
            val m=stage(s)
            visible(s,m)
            lateinit var f: HostFragment
            lateinit var owner: LocalOwner
            var before=0
            s.onActivity { f=it.detail(); owner=it.owner; before=f.deliveries }
            s.moveToState(Lifecycle.State.CREATED)
            s.onActivity {
                assertSame(f,it.detail())
                closed(m,f.legacy)
                assertNull(f.mount)
                assertFalse(owner.values.hasActiveObservers())
                assertNull(f.stage())
                owner.emit("While stopped")
                assertEquals(before,f.deliveries)
            }
            s.moveToState(Lifecycle.State.RESUMED)
            s.onActivity {
                assertSame(owner,it.owner)
                assertSame(f,it.detail())
                assertEquals("While stopped",f.legacy.text.toString())
                assertEquals(before+1,f.deliveries)
                assertEquals(1,f.host.childCount)
                assertNull(f.mount)
            }
            val next=stage(s)
            visible(s,next)
            compose.onNodeWithTag("native-detail-title").assertTextEquals("While stopped")
        }
    }
    @Test fun fragmentReplacementDisposesOldMount() {
        ActivityScenario.launch(HostActivity::class.java).use { s ->
            val m=stage(s)
            visible(s,m)
            lateinit var old: HostFragment
            var before=0
            s.onActivity {
                old=it.detail()
                val lifecycle=old.viewLifecycleOwner.lifecycle
                before=old.deliveries
                it.replaceDetail()
                assertEquals(Lifecycle.State.DESTROYED,lifecycle.currentState)
                closed(m,old.legacy)
                assertNull(old.mount)
                assertNull(old.view)
                assertNotSame(old,it.detail())
                it.owner.emit("New fragment")
                assertEquals(before,old.deliveries)
                assertEquals("New fragment",it.detail().legacy.text.toString())
                assertEquals(1,it.detail().host.childCount)
            }
            val next=stage(s)
            visible(s,next)
            compose.onNodeWithTag("native-detail-title").assertTextEquals("New fragment")
        }
    }
}
