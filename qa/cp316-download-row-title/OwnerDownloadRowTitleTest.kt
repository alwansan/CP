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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import com.shabakaty.cinemana.htmlbridge.model.OwnerPageRead
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual presentation download list, synthetic owner snapshots and event receiver.
 * No real owner, IPC, mutation, device locale or product qualification. */
@RunWith(AndroidJUnit4::class)
class OwnerDownloadRowTitleTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        val opened=mutableListOf<Pair<OwnerRow,String>>()
        override fun openItemDestinations(row:OwnerRow,handle:String){opened.add(row to handle)}
        override fun request(nav:Int):Unit=error("unexpected read")
        override fun leaveMembers():Unit=error("unexpected member exit")
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected group open")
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

    @Composable private fun Fixture(screen:OwnerScreen,actions:RecordingActions) {
        val density=LocalDensity.current.density
        MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density,1.3f)) {
                Box(Modifier.width(320.dp).fillMaxHeight()) {
                    OwnerReadContent(screen,actions,true,true,false,
                        {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
    }

    @Test fun distinctBoundedTitlesKeepSuffixAndExactMembershipCallback() {
        val prefix="حلقة من المسلسل المفضل المسجلة في أرشيف التنزيلات خلال العطلة الأسبوعية"
        val first=OwnerRow(0,100,100,"COMPLETED","OBSERVED","$prefix النسخة الأولى","a".repeat(64))
        val second=OwnerRow(1,100,100,"COMPLETED","OBSERVED","$prefix النسخة الثانية","b".repeat(64))
        val firstHandle="u:00000000-0000-0000-0000-000000000001"
        val secondHandle="u:00000000-0000-0000-0000-000000000002"
        for(row in listOf(first,second))assertEquals(row.title,OwnerPageRead.safeTitle(row.title))
        val screen=OwnerScreen(state="observed",pid=123,page=1,busy=false,rows=listOf(first,second),
            responseSerial=2,itemCapabilities=mapOf(first.displayKey to firstHandle,second.displayKey to secondHandle))
        val actions=RecordingActions()
        rule.setContent { Fixture(screen,actions) }
        val list=rule.onNodeWithTag("owner-download-list")
        for(row in listOf(first,second)) {
            list.performScrollToNode(hasText(row.title))
            val title=rule.onNode(hasTestTag("owner-download-row-title") and hasText(row.title),useUnmergedTree=true)
            val layouts=mutableListOf<TextLayoutResult>()
            title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(layouts)) }
            val layout=layouts.single()
            assertEquals(row.title,layout.layoutInput.text.text)
            assertTrue("fixture exceeds former two-line cap",layout.lineCount>2)
            assertFalse("projected title not truncated in text layout",layout.hasVisualOverflow)
            assertEquals(row.title.length,layout.getLineEnd(layout.lineCount-1,visibleEnd=false))
        }
        val label=ownerItemMembershipLabel(second.index,second.title)
        list.performScrollToNode(hasContentDescription(label))
        rule.onNode(hasTestTag("item-membership-open") and hasContentDescription(label)).assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(second to secondHandle),actions.opened) }
    }

    @Test fun blankFallbackStaleReadAndBusyGateStayUnchanged() {
        val blank=OwnerRow(0,100,100,"COMPLETED","OBSERVED","","c".repeat(64))
        val handle="u:00000000-0000-0000-0000-000000000003"
        val observed=OwnerScreen(state="observed",pid=123,page=1,busy=false,rows=listOf(blank),
            responseSerial=3,itemCapabilities=mapOf(blank.displayKey to handle))
        val state=mutableStateOf(observed)
        val actions=RecordingActions()
        rule.setContent { Fixture(state.value,actions) }
        rule.onNodeWithTag("owner-download-row-title").assertTextEquals("عنصر 1")
        rule.onNodeWithTag("item-membership-open").assertIsEnabled()
        rule.runOnIdle { state.value=observed.copy(busy=true) }
        rule.onNodeWithTag("item-membership-open").assertIsNotEnabled()
        rule.runOnIdle { state.value=observed.copy(state="reading",busy=true) }
        rule.onNodeWithTag("owner-download-row-title").assertTextEquals("عنصر 1")
        rule.onNodeWithText("بيانات سابقة").assertExists()
        rule.onNodeWithTag("item-membership-open").assertDoesNotExist()
        rule.runOnIdle { assertTrue(actions.opened.isEmpty()) }
    }
}
