package com.alwansan.cinemana.composelab

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual OwnerReadContent BackHandler and member button, synthetic
 * published snapshots and receiver. No live owner or physical Back event. */
@RunWith(AndroidJUnit4::class)
class OwnerMemberBackGuardTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        override fun prepareItem(destination:OwnerDestination):Unit=error("unexpected prepare")
        override fun request(nav:Int):Unit=error("unexpected read")
        var memberBacks=0
        var itemBacks=0
        override fun leaveMembers(){memberBacks++}
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected member open")
        override fun openItemDestinations(row:OwnerRow,handle:String):Unit=error("unexpected picker open")
        override fun leaveItemDestinations(){itemBacks++}
        override fun itemDestinationPage(next:Boolean):Unit=error("unexpected page request")
        override fun cancelItem(prompt:OwnerItemPrompt):Unit=error("unexpected cancellation")
        override fun confirmItem(prompt:OwnerItemPrompt):Unit=error("unexpected commit")
        override fun createGroup(name:String):Unit=error("unexpected creation")
        override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?):Unit=error("unexpected group mutation")
        override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group cancellation")
        override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group commit")
    }

    private lateinit var dispatcher:OnBackPressedDispatcher

    @Composable
    private fun Fixture(screen:OwnerScreen,actions:RecordingActions) {
        val current=checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
        SideEffect { dispatcher=current }
        MaterialTheme {
            OwnerReadContent(screen,actions,true,true,true,
                {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
        }
    }

    @Test fun systemBackAndMemberButtonRespectPublishedReturningState() {
        val screen=mutableStateOf(OwnerScreen(state="observed",pid=123,page=1,busy=true,memberOpening=true))
        val actions=RecordingActions()
        rule.setContent { Fixture(screen.value,actions) }
        rule.onNodeWithTag("member-back").assertIsEnabled()
        rule.runOnIdle {
            dispatcher.onBackPressed()
            assertEquals(1,actions.memberBacks)
            screen.value=screen.value.copy(state="returning",memberOpening=false,memberReturning=true,responseSerial=2)
        }
        rule.onNodeWithTag("member-back").assertIsNotEnabled()
        rule.runOnIdle {
            dispatcher.onBackPressed()
            dispatcher.onBackPressed()
            assertEquals(1,actions.memberBacks)
            assertEquals(0,actions.itemBacks)
            // Independently published later member route, not an inferred IPC reply.
            screen.value=screen.value.copy(state="observed",busy=false,memberReturning=false,memberRoute=true,
                memberTitle="مجموعة اختبار",responseSerial=3)
        }
        rule.onNodeWithTag("member-back").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(2,actions.memberBacks);assertEquals(0,actions.itemBacks) }
    }

    @Test fun itemPickerOwnsBackWhileNestedInMemberRoute() {
        val screen=mutableStateOf(OwnerScreen(state="item-picker",pid=123,page=1,busy=false,memberRoute=true,
            memberTitle="مجموعة اختبار",itemTitle="عنصر اختبار",destinationPage=1))
        val actions=RecordingActions()
        rule.setContent { Fixture(screen.value,actions) }
        rule.onNodeWithTag("item-picker-back").assertExists()
        rule.runOnIdle {
            dispatcher.onBackPressed()
            assertEquals(1,actions.itemBacks)
            assertEquals(0,actions.memberBacks)
            screen.value=screen.value.copy(state="item-returning",busy=true,responseSerial=2)
        }
        rule.onNodeWithTag("item-picker-back").assertDoesNotExist()
        rule.runOnIdle {
            dispatcher.onBackPressed()
            assertEquals(1,actions.itemBacks)
            assertEquals(0,actions.memberBacks)
        }
    }
}
