package com.alwansan.cinemana.composelab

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
        geometry(true);selection(0)
        // A click requests a route exactly once; without acknowledgement the
        // rendered selection cannot optimistically switch on its own.
        for(i in listOf(1,2,4,3,0)) {
            val previous=selected.value.ordinal
            node(i).performClick()
            selection(previous)
            rule.runOnIdle {selected.value=routes[i]}
            selection(i)
        }
        rule.runOnIdle {assertEquals(listOf(routes[1],routes[2],routes[4],routes[3],routes[0]),calls); direction.value=LayoutDirection.Ltr;motion.value=false}
        geometry(false);selection(0)
        node(2).performClick();selection(0)
        rule.runOnIdle {assertEquals(6,calls.size);assertEquals(routes[2],calls.last());selected.value=routes[2]}
        selection(2);geometry(false)
        rule.runOnIdle {direction.value=LayoutDirection.Rtl;largeText.value=true}
        geometry(true);selection(2)
        routes.indices.forEach{node(it).assertContentDescriptionEquals(routes[it].label)}
        rule.runOnIdle {assertEquals(6,calls.size)}
        println("CP_COMPOSE_DOCK_CONTROLLED_PASS routes=5 rtl=ltr acknowledgedOnly=true callbacks=6 motionOff=verified")
        println("CP_COMPOSE_DOCK_LARGE_TEXT_PASS scale=1.4 geometry=verified labels=5")
        println("CP_COMPOSE_DOCK_NAMED_TAB_PASS labels=5 unique=true action=verified selected=verified")
    }
}
