package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual item membership picker with synthetic published snapshots.
 * No owner bind, IPC, database writes or physical device qualification. */
@RunWith(AndroidJUnit4::class)
class OwnerDestinationPageScrollTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        val pages=mutableListOf<Boolean>()
        val prepared=mutableListOf<OwnerDestination>()
        override fun itemDestinationPage(next:Boolean){pages.add(next)}
        override fun prepareItem(destination:OwnerDestination){prepared.add(destination)}
        override fun request(nav:Int):Unit=error("unexpected read")
        override fun leaveMembers():Unit=error("unexpected member exit")
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected member open")
        override fun openItemDestinations(row:OwnerRow,handle:String):Unit=error("unexpected picker open")
        override fun leaveItemDestinations():Unit=error("unexpected picker exit")
        override fun cancelItem(prompt:OwnerItemPrompt):Unit=error("unexpected cancellation")
        override fun confirmItem(prompt:OwnerItemPrompt):Unit=error("unexpected commit")
        override fun createGroup(name:String):Unit=error("unexpected creation")
        override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?):Unit=error("unexpected group mutation")
        override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group cancellation")
        override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group commit")
    }

    private fun rows(page:Int)=(1..24).map { i ->
        val key=(page*100+i).toString(16).padStart(64,'0')
        OwnerDestination("CP destination page $page row $i",key,"m:$key")
    }

    private fun observed(page:Int,serial:Int)=OwnerScreen(state="item-picker",pid=123,page=1,
        busy=false,itemTitle="عنصر اختبار",destinations=rows(page),destinationPage=page,
        destinationMore=true,responseSerial=serial)

    @Composable private fun Fixture(screen:OwnerScreen,actions:RecordingActions) {
        MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Box(Modifier.width(320.dp).height(501.dp)) {
                    OwnerReadContent(screen,actions,true,true,false,
                        {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
    }

    @Test fun samePageMetadataKeepsScrollAndCoalescedNextStartsAtFirstDestination() {
        val first=observed(1,1)
        val state=mutableStateOf(first)
        val actions=RecordingActions()
        rule.setContent { Fixture(state.value,actions) }
        val list=rule.onNodeWithTag("item-destination-list")
        list.assert(hasScrollAction()).performScrollToIndex(12)
        rule.onNodeWithText(first.destinations[12].title).assertIsDisplayed()
        rule.runOnIdle { state.value=first.copy(responseSerial=2) }
        rule.onNodeWithText(first.destinations[12].title).assertIsDisplayed()
        rule.onNodeWithTag("item-picker-next").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(true),actions.pages) }
        // Accepted page can be composed directly without the intermediate busy state.
        val second=observed(2,3)
        rule.runOnIdle { state.value=second }
        rule.onNodeWithText(second.destinations.first().title).assertIsDisplayed()
        rule.onNodeWithText(first.destinations[12].title).assertDoesNotExist()
        rule.onNode(hasTestTag("item-destination-card") and hasText(second.destinations.first().title))
            .assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(second.destinations.first()),actions.prepared) }
    }

    @Test fun pendingReadKeepsPublishedPageLabelAndNextAcceptedPageStartsAtTop() {
        val first=observed(2,1)
        val state=mutableStateOf(first)
        val actions=RecordingActions()
        rule.setContent { Fixture(state.value,actions) }
        val list=rule.onNodeWithTag("item-destination-list")
        list.performScrollToIndex(12)
        rule.onNodeWithText(first.destinations[12].title).assertIsDisplayed()
        rule.onNodeWithTag("item-picker-next").performClick()
        rule.runOnIdle { state.value=first.copy(state="item-picker-reading",busy=true,
            destinations=emptyList(),destinationMore=false) }
        rule.onNodeWithTag("item-destination-page").assertTextEquals("جارٍ تحديث الوجهات · آخر صفحة 2")
        rule.onNodeWithTag("item-picker-loading").assertExists()
        rule.onNodeWithTag("item-picker-next").assertIsNotEnabled()
        rule.onNodeWithTag("item-picker-refresh").assertIsNotEnabled()
        rule.onAllNodesWithTag("item-destination-card").assertCountEquals(0)
        val second=observed(3,2)
        rule.runOnIdle { state.value=second }
        rule.onNodeWithText(second.destinations.first().title).assertIsDisplayed()
        rule.onNodeWithTag("item-picker-loading").assertDoesNotExist()
        rule.onNodeWithTag("item-picker-refresh").assertIsEnabled().performClick()
        rule.runOnIdle {
            assertEquals(listOf(true,false),actions.pages)
            assertTrue(actions.prepared.isEmpty())
        }
    }
}
