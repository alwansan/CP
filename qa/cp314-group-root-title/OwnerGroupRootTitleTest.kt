package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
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
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupCreate
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual root group list, synthetic owner snapshots and exact row receiver.
 * No live owner, IPC, device locale or product layout qualification. */
@RunWith(AndroidJUnit4::class)
class OwnerGroupRootTitleTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        val opened=mutableListOf<OwnerGroupRow>()
        override fun prepareItem(destination:OwnerDestination):Unit=error("unexpected prepare")
        override fun request(nav:Int):Unit=error("unexpected read")
        override fun leaveMembers():Unit=error("unexpected member exit")
        override fun openMembers(row:OwnerGroupRow){opened.add(row)}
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
    private fun Fixture(rows:List<OwnerGroupRow>,actions:RecordingActions) {
        val screen=OwnerScreen(state="observed",pid=123,page=1,busy=false,
            groupRows=rows,responseSerial=2)
        val density=LocalDensity.current.density
        MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density,1.3f)) {
                Box(Modifier.width(320.dp).fillMaxHeight()) {
                    OwnerReadContent(screen,actions,true,true,true,
                        {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
    }

    @Test fun longRootNamesKeepDistinctSuffixAndOpenExactRow() {
        val prefix="مجموعة مفضلة لمشاهدة الحلقات المسجلة في أرشيف التنزيلات خلال العطلة الأسبوعية"
        val first=OwnerGroupRow("$prefix النسخة الأولى","a".repeat(64),"m:"+"1".repeat(64))
        val second=OwnerGroupRow("$prefix النسخة الثانية","b".repeat(64),"m:"+"2".repeat(64))
        assertTrue(OwnerGroupCreate.validName(first.title))
        assertTrue(OwnerGroupCreate.validName(second.title))
        val actions=RecordingActions()
        rule.setContent { Fixture(listOf(first,second),actions) }
        val list=rule.onNodeWithTag("owner-group-list")
        for(row in listOf(first,second)) {
            list.performScrollToNode(hasText(row.title))
            val title=rule.onNode(hasTestTag("owner-group-row-title") and hasText(row.title),useUnmergedTree=true)
            val layouts=mutableListOf<TextLayoutResult>()
            title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(layouts)) }
            val layout=layouts.single()
            assertEquals(row.title,layout.layoutInput.text.text)
            assertTrue("fixture exceeds former two-line cap",layout.lineCount>2)
            assertFalse("projected title not truncated in text layout",layout.hasVisualOverflow)
            assertEquals(row.title.length,layout.getLineEnd(layout.lineCount-1,visibleEnd=false))
        }
        rule.onNode(hasTestTag("owner-group-card") and hasText(second.title)).assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(second),actions.opened) }
    }

    @Test fun unavailableRowRemainsDisabledAndManageUsesCurrentRow() {
        val blank=OwnerGroupRow("","c".repeat(64),"")
        val valid=OwnerGroupRow("مجموعة اختبار","d".repeat(64),"m:"+"3".repeat(64))
        val actions=RecordingActions()
        rule.setContent { Fixture(listOf(blank,valid),actions) }
        val list=rule.onNodeWithTag("owner-group-list")
        list.performScrollToIndex(0)
        rule.onNode(hasTestTag("owner-group-card") and hasText("مجموعة دون اسم")).assertIsNotEnabled()
        rule.onNodeWithText("الاسم طويل، افتح المجموعة من الواجهة القديمة").assertExists()
        rule.onNodeWithTag("group-manage-1").assertIsNotEnabled()
        list.performScrollToIndex(1)
        rule.onNode(hasTestTag("owner-group-card") and hasText(valid.title)).assertIsEnabled()
        rule.onNodeWithTag("group-manage-2").assertIsEnabled().performClick()
        rule.onNodeWithText("إدارة المجموعة").assertExists()
        rule.onNode(isDialog()).assertExists()
        rule.onNode(hasText(valid.title) and hasAnyAncestor(isDialog()),useUnmergedTree=true).assertExists()
        rule.runOnIdle { assertTrue(actions.opened.isEmpty()) }
    }
}
