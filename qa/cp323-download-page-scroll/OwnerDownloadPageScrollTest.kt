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

/** Synthetic published snapshots through the actual shared route renderer.
 * Authored only; no owner binding, IPC, database, emulator or product proof. */
@RunWith(AndroidJUnit4::class)
class OwnerDownloadPageScrollTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        val requests=mutableListOf<Int>()
        var memberExits=0
        override fun request(nav:Int){requests.add(nav)}
        override fun leaveMembers(){memberExits++}
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected group open")
        override fun openItemDestinations(row:OwnerRow,handle:String):Unit=error("unexpected picker open")
        override fun leaveItemDestinations():Unit=error("unexpected picker exit")
        override fun itemDestinationPage(next:Boolean):Unit=error("unexpected destination page")
        override fun prepareItem(destination:OwnerDestination):Unit=error("unexpected prepare")
        override fun cancelItem(prompt:OwnerItemPrompt):Unit=error("unexpected cancellation")
        override fun confirmItem(prompt:OwnerItemPrompt):Unit=error("unexpected commit")
        override fun createGroup(name:String):Unit=error("unexpected creation")
        override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?):Unit=error("unexpected group mutation")
        override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group cancellation")
        override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group commit")
    }

    private fun observed(page:Int,serial:Int,members:Boolean)=OwnerScreen(
        state="observed",pid=123,page=page,busy=false,more=true,responseSerial=serial,
        memberRoute=members,memberTitle=if(members)"مجموعة اختبار" else "",
        rows=(0 until 24).map { i ->
            val key=(page*100+i).toString(16).padStart(64,'0')
            OwnerRow(i,25,100,"PAUSED","OBSERVED","CP page $page row $i",key)
        })

    @Composable private fun Fixture(screen:OwnerScreen,actions:RecordingActions,groups:Boolean) {
        MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Box(Modifier.width(320.dp).height(501.dp)) {
                    OwnerReadContent(screen,actions,true,true,groups,
                        {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
    }

    @Test fun rootMetadataAndPendingReadKeepPageThenAcceptedNextStartsAtTop() {
        val first=observed(1,1,false)
        val state=mutableStateOf(first)
        val actions=RecordingActions()
        rule.setContent { Fixture(state.value,actions,false) }
        val list=rule.onNodeWithTag("owner-download-list")
        list.assert(hasScrollAction()).performScrollToIndex(12)
        rule.onNodeWithText(first.rows[12].title).assertIsDisplayed()
        rule.runOnIdle { state.value=first.copy(responseSerial=2) }
        rule.onNodeWithText(first.rows[12].title).assertIsDisplayed()
        rule.onNodeWithTag("owner-next").assertIsEnabled().performClick()
        rule.runOnIdle { state.value=first.copy(state="reading",busy=true,responseSerial=2) }
        rule.onNodeWithTag("owner-next").assertIsNotEnabled()
        rule.onNodeWithText(first.rows[12].title).assertIsDisplayed()
        val second=observed(2,3,false)
        rule.runOnIdle { state.value=second }
        rule.onNodeWithText(second.rows.first().title).assertIsDisplayed()
        rule.onNodeWithText(first.rows[12].title).assertDoesNotExist()
        rule.onNodeWithTag("owner-refresh").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(2,3),actions.requests);assertEquals(0,actions.memberExits) }
    }

    @Test fun memberCoalescedPageChangeStartsAtTopAndRetainsMemberActions() {
        val first=observed(2,1,true)
        val state=mutableStateOf(first)
        val actions=RecordingActions()
        rule.setContent { Fixture(state.value,actions,true) }
        val list=rule.onNodeWithTag("owner-download-list")
        list.performScrollToIndex(12)
        rule.onNodeWithText(first.rows[12].title).assertIsDisplayed()
        rule.runOnIdle { state.value=first.copy(responseSerial=2) }
        rule.onNodeWithText(first.rows[12].title).assertIsDisplayed()
        rule.onNodeWithTag("owner-first").assertDoesNotExist()
        rule.onNodeWithTag("owner-next").assertIsEnabled().performClick()
        val second=observed(3,3,true)
        rule.runOnIdle { state.value=second }
        rule.onNodeWithText(second.rows.first().title).assertIsDisplayed()
        rule.onNodeWithText(first.rows[12].title).assertDoesNotExist()
        rule.onNodeWithTag("member-back").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(2),actions.requests);assertEquals(1,actions.memberExits) }
    }
}
