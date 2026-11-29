package com.alwansan.cinemana.composelab

import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeDockTest {
    @get:Rule val rule = createComposeRule()
    // Execute on main inside the existing lab test; no real app data.
    private fun verifyAvatarLease() {
        var invalidations=0
        var redraws=0
        var schedules=0
        var unschedules=0
        val task=Runnable {}
        val owner=object: Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) { invalidations++ }
            override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                assertSame(task,what);assertEquals(123L,`when`);schedules++
            }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                assertSame(task,what);unschedules++
            }
        }
        fun hidden()=ColorDrawable(android.graphics.Color.MAGENTA).apply {
            setVisible(false,false);callback=owner
        }
        val lease=DockAvatarDrawableLease(owner){redraws++}
        val first=hidden()
        lease.sync(first)
        assertTrue(first.isVisible)
        assertNotSame(owner,first.callback)
        val bridge=first.callback
        val initialRedraws=redraws
        lease.sync(first)
        assertSame(bridge,first.callback)
        assertEquals(initialRedraws,redraws)
        val before=invalidations
        first.invalidateSelf()
        assertEquals(before+1,invalidations)
        assertEquals(initialRedraws+1,redraws)
        first.scheduleSelf(task,123L);first.unscheduleSelf(task)
        assertEquals(1,schedules);assertEquals(1,unschedules)
        // Pause: return callback, make hidden drawable inactive, no redraw
        // from its later invalidation. Resume reacquires the same original.
        lease.release(first)
        assertSame(owner,first.callback);assertFalse(first.isVisible)
        val afterPause=redraws
        first.invalidateSelf();assertEquals(afterPause,redraws)
        lease.sync(first);assertTrue(first.isVisible)
        // Android can reclaim the callback when setting the same root again.
        first.callback=owner;first.setVisible(false,false)
        lease.sync(first);assertTrue(first.isVisible);assertNotSame(owner,first.callback)
        // A different drawable must never keep the previous callback lease.
        first.callback=null;first.setVisible(false,false)
        val second=hidden()
        lease.sync(second)
        assertNull(first.callback);assertFalse(first.isVisible)
        assertTrue(second.isVisible);assertNotSame(owner,second.callback)
        // Foreground close preserves the already-visible image, not a reload.
        lease.release(second,keepVisible=true)
        assertSame(owner,second.callback);assertTrue(second.isVisible)
        val afterClose=redraws
        lease.release(second);second.invalidateSelf()
        assertEquals(afterClose,redraws)
        // Fail closed if the original owner does not own the callback.
        val foreign=hidden();foreign.callback=null
        try { lease.sync(foreign);fail("foreign callback accepted") }
        catch(expected: IllegalStateException) {}
        assertNull(foreign.callback);assertFalse(foreign.isVisible)
        println("CP_COMPOSE_AVATAR_LEASE_PASS singleOwner=true invalidation=forwarded schedule=forwarded pause=restored replacement=verified close=preserved foreign=rejected")
    }
    // Run on the attached lab window, never mutate the real app hierarchy.
    // Long animation duration makes the regression deterministic without sleeps.
    private fun verifyRollbackTransition() {
        val activity=androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
            .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).single()
        val content=activity.findViewById<android.widget.FrameLayout>(android.R.id.content)
        for (enabled in listOf(false,true)) {
            val nav=android.widget.FrameLayout(activity)
            val legacy=android.view.View(activity)
            val compose=android.view.View(activity)
            nav.addView(legacy)
            nav.addView(compose)
            content.addView(nav,android.widget.FrameLayout.LayoutParams(120,120))
            try {
                assertTrue(nav.isAttachedToWindow)
                val transition=if(enabled) android.animation.LayoutTransition().apply {
                    setDuration(10000L)
                } else null
                nav.layoutTransition=transition
                legacy.visibility=android.view.View.INVISIBLE
                legacy.importantForAccessibility=android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                HomeDockMount.withoutRollbackTransition(nav) {
                    assertNull(nav.layoutTransition)
                    compose.visibility=android.view.View.GONE
                    nav.removeView(compose)
                    legacy.visibility=android.view.View.VISIBLE
                    legacy.importantForAccessibility=android.view.View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                }
                assertNull(compose.parent)
                assertFalse(compose.isAttachedToWindow)
                assertEquals(-1,nav.indexOfChild(compose))
                assertEquals(1,nav.childCount)
                assertSame(legacy,nav.getChildAt(0))
                assertEquals(android.view.View.VISIBLE,legacy.visibility)
                assertEquals(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_AUTO,legacy.importantForAccessibility)
                assertSame(transition,nav.layoutTransition)
                if(transition!=null) {
                    assertFalse(transition.isRunning)
                    assertTrue(transition.isTransitionTypeEnabled(android.animation.LayoutTransition.DISAPPEARING))
                    assertEquals(10000L,transition.getDuration(android.animation.LayoutTransition.DISAPPEARING))
                    val expected=IllegalStateException("fixture")
                    try {
                        HomeDockMount.withoutRollbackTransition(nav) { throw expected }
                    } catch (actual: IllegalStateException) { assertSame(expected,actual) }
                    assertSame(transition,nav.layoutTransition)
                }
            } finally {
                nav.layoutTransition=null
                content.removeView(nav)
            }
        }
        println("CP_COMPOSE_DOCK_ROLLBACK_TRANSITION_PASS enabled=true disabled=true parentNull=true detached=true sameTransition=true")
    }
    @Test fun controlledSelectionAndDirection() {
        val routes=HomeDockRoute.values()
        assertEquals(listOf("home","categories","search","downloads","account"),routes.map{it.key})
        val selected=mutableStateOf(HomeDockRoute.HOME)
        val direction=mutableStateOf(LayoutDirection.Rtl)
        val motion=mutableStateOf(true)
        val largeText=mutableStateOf(false)
        val calls=mutableListOf<HomeDockRoute>()
        rule.setContent {
            MaterialTheme {
                val hostDensity=LocalDensity.current
                CompositionLocalProvider(
                    LocalLayoutDirection provides direction.value,
                    LocalDensity provides Density(hostDensity.density,if(largeText.value) 1.4f else hostDensity.fontScale)
                ) {
                    HomeDock(selected.value,{calls.add(it)},motion=motion.value)
                }
            }
        }
        fun node(i:Int)=rule.onNodeWithTag("route-$i")
        fun selection(i:Int) {
            routes.indices.forEach { j ->
                val label=routes[j].label
                node(j).assertContentDescriptionEquals(label).assertHasClickAction().assertIsEnabled()
                rule.onAllNodesWithContentDescription(label,useUnmergedTree=true).assertCountEquals(1)
                if(j==i)node(j).assertIsSelected() else node(j).assertIsNotSelected()
            }
        }
        fun geometry(rtl:Boolean) {
            val bounds=routes.indices.map{node(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot}
            assertTrue(bounds.all{it.width>0&&it.height>0})
            for(i in 1..4) {
                assertTrue(if(rtl)bounds[i-1].left>=bounds[i].right-1f else bounds[i-1].right<=bounds[i].left+1f)
            }
            assertEquals((bounds.first().center.x+bounds.last().center.x)/2f,bounds[2].center.x,2f)
        }
        // The Compose test tree deliberately excludes synthetic accessibility
        // children. Verify the Android virtual tree separately, never infer a
        // named tab's action/selection from an ancestor or sibling.
        fun platformSelection(i:Int, rtl:Boolean, directionTransition:Boolean=false) {
            rule.waitForIdle()
            val instrumentation=InstrumentationRegistry.getInstrumentation()
            val automation=instrumentation.uiAutomation
            val pkg=instrumentation.targetContext.packageName
            data class Tab(val desc:String, val pkg:String, val visible:Boolean, val enabled:Boolean,
                           val selected:Boolean, val clickable:Boolean, val action:Boolean,
                           val children:Int, val bounds:Rect)
            val deadline=SystemClock.elapsedRealtime()+(if(directionTransition) 3000L else 10000L)
            var last=""
            var previous:List<Rect>?=null
            var observations=0
            do {
                // API 35 CI: refresh the observer cache, not app state.
                check(android.os.Build.VERSION.SDK_INT>=34 && automation.clearCache()) {
                    "API 34+ Android accessibility cache refresh required"
                }
                observations++
                val hits=List(routes.size){mutableListOf<Tab>()}
                var budget=512
                fun visit(n:AccessibilityNodeInfo,depth:Int) {
                    check(depth<=32 && budget-- > 0) { "bounded lab accessibility tree" }
                    val desc=n.contentDescription?.toString().orEmpty()
                    val text=n.text?.toString().orEmpty()
                    val k=routes.indexOfFirst { it.label==desc || it.label==text }
                    if(k>=0) {
                        val b=Rect()
                        n.getBoundsInScreen(b)
                        hits[k].add(Tab(desc,n.packageName?.toString().orEmpty(),n.isVisibleToUser,
                            n.isEnabled,n.isSelected,n.isClickable,
                            n.actionList.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK),
                            n.childCount,b))
                    }
                    for(c in 0 until n.childCount) {
                        val child=n.getChild(c) ?: continue
                        try { visit(child,depth+1) } finally { child.recycle() }
                    }
                }
                val root=automation.rootInActiveWindow
                val correctWindow=root?.packageName?.toString()==pkg
                if(root!=null) {
                    try { if(correctWindow) visit(root,0) } finally { root.recycle() }
                }
                last="window=$correctWindow hits=$hits"
                if(correctWindow && hits.indices.all { j ->
                    val t=hits[j].singleOrNull()
                    val active=j==i
                    t!=null && t.desc==routes[j].label && t.pkg==pkg && t.visible && t.enabled &&
                        t.selected==active && t.clickable==!active && t.action==!active &&
                        t.children==0 && !t.bounds.isEmpty
                }) {
                    val bounds=hits.map{it.single().bounds}
                    for(j in 1 until bounds.size) {
                        assertFalse("Android tab overlap",Rect.intersects(bounds[j-1],bounds[j]))
                        assertTrue("Android tabs same row",maxOf(bounds[j-1].top,bounds[j].top)<minOf(bounds[j-1].bottom,bounds[j].bottom))
                    }
                    assertTrue("Android search center",kotlin.math.abs(bounds[2].centerX()-(bounds.first().centerX()+bounds.last().centerX())/2)<=3)
                    val orderRtl=(1 until bounds.size).all { bounds[it-1].centerX()>bounds[it].centerX() }
                    val orderLtr=(1 until bounds.size).all { bounds[it-1].centerX()<bounds[it].centerX() }
                    assertTrue("Android tab order must be coherent",orderRtl || orderLtr)
                    val matches=if(rtl) orderRtl else orderLtr
                    if(!matches) {
                        assertTrue("Android tab order",directionTransition)
                        println("CP_COMPOSE_DOCK_PLATFORM_DIRECTION_PENDING rtl=$rtl selected=$i observation=$observations $last")
                        previous=null
                    } else if(!directionTransition || previous==bounds) {
                        assertTrue("Android direction settle deadline",!directionTransition || SystemClock.elapsedRealtime()<=deadline)
                        if(directionTransition) println("CP_COMPOSE_DOCK_PLATFORM_DIRECTION_STABLE rtl=$rtl selected=$i observations=$observations stableFrames=2")
                        println("CP_COMPOSE_DOCK_PLATFORM_FRAME rtl=$rtl selected=$i $last")
                        return
                    } else {
                        previous=bounds.map{Rect(it)}
                    }
                } else {
                    previous=null
                }
                SystemClock.sleep(200)
            } while(SystemClock.elapsedRealtime()<deadline)
            fail("Android named selectable leaf mismatch selected=$i rtl=$rtl $last")
        }
        geometry(true);selection(0);platformSelection(0,true)
        // A click requests a route exactly once; without acknowledgement the
        // rendered selection cannot optimistically switch on its own.
        for(i in listOf(1,2,4,3,0)) {
            val previous=selected.value.ordinal
            node(i).performClick()
            selection(previous)
            rule.runOnIdle {selected.value=routes[i]}
            selection(i);platformSelection(i,true)
        }
        rule.runOnIdle {assertEquals(listOf(routes[1],routes[2],routes[4],routes[3],routes[0]),calls); direction.value=LayoutDirection.Ltr;motion.value=false}
        geometry(false);selection(0);platformSelection(0,false,directionTransition=true)
        node(2).performClick();selection(0)
        rule.runOnIdle {assertEquals(6,calls.size);assertEquals(routes[2],calls.last());selected.value=routes[2]}
        selection(2);geometry(false);platformSelection(2,false)
        rule.runOnIdle {direction.value=LayoutDirection.Rtl;largeText.value=true}
        geometry(true);selection(2);platformSelection(2,true,directionTransition=true)
        routes.indices.forEach{node(it).assertContentDescriptionEquals(routes[it].label)}
        rule.runOnIdle {assertEquals(6,calls.size);verifyAvatarLease();verifyRollbackTransition()}
        println("CP_COMPOSE_DOCK_CONTROLLED_PASS routes=5 rtl=ltr acknowledgedOnly=true callbacks=6 motionOff=verified")
        println("CP_COMPOSE_DOCK_LARGE_TEXT_PASS scale=1.4 geometry=verified labels=5")
        println("CP_COMPOSE_DOCK_NAMED_TAB_PASS labels=5 unique=true action=verified selected=verified")
        println("CP_COMPOSE_DOCK_PLATFORM_LEAF_PASS labels=5 rtl=ltr frames=9 selectedActionSuppressed=true")
        println("CP_COMPOSE_DOCK_PLATFORM_DIRECTION_FRESH_PASS transitions=2 stableFrames=2 cache=cleared")
    }
}
