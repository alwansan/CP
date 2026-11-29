package com.alwansan.cinemana.composelab

import android.graphics.Rect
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
        fun platformSelection(i:Int, rtl:Boolean) {
            rule.waitForIdle()
            val instrumentation=InstrumentationRegistry.getInstrumentation()
            val automation=instrumentation.uiAutomation
            val pkg=instrumentation.targetContext.packageName
            data class Tab(val desc:String, val pkg:String, val visible:Boolean, val enabled:Boolean,
                           val selected:Boolean, val clickable:Boolean, val action:Boolean,
                           val children:Int, val bounds:Rect)
            val deadline=SystemClock.elapsedRealtime()+10000
            var last=""
            do {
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
                        assertTrue("Android tab order",if(rtl) bounds[j-1].centerX()>bounds[j].centerX()
                            else bounds[j-1].centerX()<bounds[j].centerX())
                        assertFalse("Android tab overlap",Rect.intersects(bounds[j-1],bounds[j]))
                        assertTrue("Android tabs same row",maxOf(bounds[j-1].top,bounds[j].top)<minOf(bounds[j-1].bottom,bounds[j].bottom))
                    }
                    assertTrue("Android search center",kotlin.math.abs(bounds[2].centerX()-(bounds.first().centerX()+bounds.last().centerX())/2)<=3)
                    println("CP_COMPOSE_DOCK_PLATFORM_FRAME rtl=$rtl selected=$i $last")
                    return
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
        geometry(false);selection(0);platformSelection(0,false)
        node(2).performClick();selection(0)
        rule.runOnIdle {assertEquals(6,calls.size);assertEquals(routes[2],calls.last());selected.value=routes[2]}
        selection(2);geometry(false);platformSelection(2,false)
        rule.runOnIdle {direction.value=LayoutDirection.Rtl;largeText.value=true}
        geometry(true);selection(2);platformSelection(2,true)
        routes.indices.forEach{node(it).assertContentDescriptionEquals(routes[it].label)}
        rule.runOnIdle {assertEquals(6,calls.size)}
        println("CP_COMPOSE_DOCK_CONTROLLED_PASS routes=5 rtl=ltr acknowledgedOnly=true callbacks=6 motionOff=verified")
        println("CP_COMPOSE_DOCK_LARGE_TEXT_PASS scale=1.4 geometry=verified labels=5")
        println("CP_COMPOSE_DOCK_NAMED_TAB_PASS labels=5 unique=true action=verified selected=verified")
        println("CP_COMPOSE_DOCK_PLATFORM_LEAF_PASS labels=5 rtl=ltr frames=9 selectedActionSuppressed=true")
    }
}
