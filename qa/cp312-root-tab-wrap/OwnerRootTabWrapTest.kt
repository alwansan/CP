package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual Downloads root bar; local synthetic width/font/direction and
 * published snapshots. No live owner, device locale or visual proof. */
@RunWith(AndroidJUnit4::class)
class OwnerRootTabWrapTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        override fun prepareItem(destination:OwnerDestination):Unit=error("unexpected prepare")
        override fun request(nav:Int):Unit=error("unexpected read")
        override fun leaveMembers():Unit=error("unexpected member exit")
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected member open")
        override fun openItemDestinations(row:OwnerRow,handle:String):Unit=error("unexpected picker open")
        override fun leaveItemDestinations():Unit=error("unexpected picker exit")
        override fun itemDestinationPage(next:Boolean):Unit=error("unexpected page request")
        override fun cancelItem(prompt:OwnerItemPrompt):Unit=error("unexpected cancellation")
        override fun confirmItem(prompt:OwnerItemPrompt):Unit=error("unexpected commit")
        override fun createGroup(name:String):Unit=error("unexpected creation")
        override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?):Unit=error("unexpected group mutation")
        override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group cancellation")
        override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group commit")
    }

    @Composable
    private fun Fixture(screen:OwnerScreen,groups:Boolean,actions:RecordingActions,onSwitch:(Boolean)->Unit) {
        val density=LocalDensity.current.density
        MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density,1.6f)) {
                Box(Modifier.width(160.dp).fillMaxHeight()) {
                    OwnerReadContent(screen,actions,true,true,groups,onSwitch,
                        {error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
    }

    private fun assertWrapped() {
        val items=rule.onNodeWithTag("owner-root-items-tab")
        val groups=rule.onNodeWithTag("owner-root-groups-tab")
        items.assertIsDisplayed()
        groups.assertIsDisplayed()
        val a=items.getUnclippedBoundsInRoot()
        val b=groups.getUnclippedBoundsInRoot()
        assertTrue("fixture requires separate rows",a.bottom<=b.top)
    }

    @Test fun compactRootTabsWrapAndKeepExactSelectionCallback() {
        val screen=OwnerScreen(state="observed",pid=123,page=1,busy=false)
        val groups=mutableStateOf(false)
        val actions=RecordingActions()
        val switches=mutableListOf<Boolean>()
        rule.setContent { Fixture(screen,groups.value,actions) { next -> switches.add(next);groups.value=next } }
        assertWrapped()
        rule.onNodeWithTag("owner-root-items-tab").assertIsEnabled().assertIsSelected()
        rule.onNodeWithTag("owner-root-groups-tab").assertIsEnabled().assertIsNotSelected().performClick()
        rule.onNodeWithTag("owner-root-groups-tab").assertIsSelected()
        rule.onNodeWithTag("owner-root-items-tab").assertIsNotSelected().performClick()
        rule.runOnIdle { assertEquals(listOf(true,false),switches) }
    }

    @Test fun wrappedTabsKeepExistingPublishedCreationLocks() {
        val screen=mutableStateOf(OwnerScreen(state="creating",pid=123,page=1,busy=true))
        val actions=RecordingActions()
        val switches=mutableListOf<Boolean>()
        rule.setContent { Fixture(screen.value,true,actions) { switches.add(it) } }
        assertWrapped()
        rule.onNodeWithTag("owner-root-items-tab").assertIsNotEnabled()
        rule.onNodeWithTag("owner-root-groups-tab").assertIsNotEnabled().assertIsSelected()
        rule.runOnIdle { screen.value=screen.value.copy(state="observed",busy=false,createStatus="UNKNOWN") }
        rule.onNodeWithTag("owner-root-items-tab").assertIsNotEnabled()
        rule.onNodeWithTag("owner-root-groups-tab").assertIsNotEnabled().assertIsSelected()
        rule.runOnIdle { assertTrue(switches.isEmpty()) }
    }
}
