package com.alwansan.cinemana.composelab

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual destination picker with synthetic published snapshots and callback
 * receiver. No owner binding, live transfer or device qualification. */
@RunWith(AndroidJUnit4::class)
class OwnerItemPickerLoadingTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        override fun prepareItem(destination:OwnerDestination):Unit=error("unexpected prepare")
        override fun request(nav:Int):Unit=error("unexpected read")
        override fun leaveMembers():Unit=error("unexpected member exit")
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected member open")
        override fun openItemDestinations(row:OwnerRow,handle:String):Unit=error("unexpected picker open")
        var backs=0
        val pages=mutableListOf<Boolean>()
        override fun leaveItemDestinations(){backs++}
        override fun itemDestinationPage(next:Boolean){pages.add(next)}
        override fun cancelItem(prompt:OwnerItemPrompt):Unit=error("unexpected cancellation")
        override fun confirmItem(prompt:OwnerItemPrompt):Unit=error("unexpected commit")
        override fun createGroup(name:String):Unit=error("unexpected creation")
        override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?):Unit=error("unexpected group mutation")
        override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group cancellation")
        override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group commit")
    }

    @Composable
    private fun Fixture(screen:OwnerScreen,actions:RecordingActions) {
        MaterialTheme {
            OwnerReadContent(screen,actions,true,true,false,
                {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
        }
    }

    @Test fun initialLoadingDoesNotClaimPageZeroAndKeepsBack() {
        val screen=OwnerScreen(state="item-picker-reading",pid=123,page=1,busy=true,
            itemTitle="عنصر اختبار",destinationPage=0,destinationMore=false)
        val actions=RecordingActions()
        rule.setContent { Fixture(screen,actions) }
        rule.onNodeWithTag("item-destination-page").assertTextEquals("جارٍ تحميل الوجهات")
        rule.onNodeWithText("صفحة 0 · الوجهات").assertDoesNotExist()
        rule.onNodeWithTag("item-picker-loading").assertIsDisplayed()
        rule.onNodeWithText("لا توجد وجهات متاحة").assertDoesNotExist()
        rule.onNodeWithTag("item-picker-refresh").assertIsNotEnabled()
        rule.onNodeWithTag("item-picker-next").assertIsNotEnabled()
        rule.onNodeWithTag("item-picker-back").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(1,actions.backs);assertTrue(actions.pages.isEmpty()) }
    }

    @Test fun pendingNextDistinguishesLastPageUntilObservedEmptyPage() {
        val destination=OwnerDestination("مجموعة اختبار","a".repeat(64),"m:"+"b".repeat(64))
        val screen=mutableStateOf(OwnerScreen(state="item-picker",pid=123,page=1,busy=false,
            itemTitle="عنصر اختبار",destinations=listOf(destination),destinationPage=1,destinationMore=true))
        val actions=RecordingActions()
        rule.setContent { Fixture(screen.value,actions) }
        rule.onNodeWithTag("item-destination-page").assertTextEquals("صفحة 1 · الوجهات")
        rule.onNodeWithTag("item-picker-loading").assertDoesNotExist()
        rule.onNodeWithTag("item-destination-card").assertExists()
        rule.onNodeWithTag("item-picker-next").assertIsEnabled().performClick()
        rule.runOnIdle {
            assertEquals(listOf(true),actions.pages)
            // Synthetic owner publication, not a client response.
            screen.value=screen.value.copy(state="item-picker-reading",busy=true,
                destinations=emptyList(),destinationMore=false)
        }
        rule.onNodeWithTag("item-destination-page").assertTextEquals("جارٍ تحديث الوجهات · آخر صفحة 1")
        rule.onNodeWithTag("item-picker-loading").assertIsDisplayed()
        rule.onNodeWithTag("item-picker-next").assertIsNotEnabled()
        rule.onNodeWithTag("item-picker-refresh").assertIsNotEnabled()
        rule.onNodeWithTag("item-picker-back").assertIsEnabled()
        rule.onNodeWithTag("item-destination-card").assertDoesNotExist()
        rule.onNodeWithText("لا توجد وجهات متاحة").assertDoesNotExist()
        rule.runOnIdle { screen.value=screen.value.copy(state="item-picker",busy=false,destinationPage=2,responseSerial=2) }
        rule.onNodeWithTag("item-destination-page").assertTextEquals("صفحة 2 · الوجهات")
        rule.onNodeWithTag("item-picker-loading").assertDoesNotExist()
        rule.onNodeWithText("لا توجد وجهات متاحة").assertExists()
        rule.onNodeWithTag("item-picker-next").assertIsNotEnabled()
        rule.onNodeWithTag("item-picker-refresh").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(true,false),actions.pages);assertEquals(0,actions.backs) }
    }
}
