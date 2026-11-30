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

/** Actual item-picker renderer, synthetic published snapshots and exact
 * destination receiver only. No owner connection or commit operation. */
@RunWith(AndroidJUnit4::class)
class OwnerDestinationTitleTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        val prepared=mutableListOf<OwnerDestination>()
        override fun prepareItem(destination:OwnerDestination){prepared.add(destination)}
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
    private fun Fixture(destinations:List<OwnerDestination>,actions:RecordingActions) {
        val state=OwnerScreen(state="item-picker",pid=123,page=1,busy=false,
            itemTitle="عنصر اختبار",destinations=destinations,destinationPage=1,responseSerial=2)
        val density=LocalDensity.current.density
        MaterialTheme {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density,1.3f)
            ) {
                Box(Modifier.width(280.dp).fillMaxHeight()) {
                    OwnerReadContent(state,actions,true,true,false,
                        {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
    }

    @Test fun longNamesShowCompleteDistinctSuffixAndPrepareExactDestination() {
        val prefix="مجموعة مفضلة لمشاهدة الحلقات المسجلة في أرشيف التنزيلات خلال العطلة الأسبوعية"
        val first=OwnerDestination("$prefix النسخة الأولى", "a".repeat(64),"m:"+"1".repeat(64))
        val second=OwnerDestination("$prefix النسخة الثانية", "b".repeat(64),"m:"+"2".repeat(64))
        assertTrue(OwnerGroupCreate.validName(first.title))
        assertTrue(OwnerGroupCreate.validName(second.title))
        val actions=RecordingActions()
        rule.setContent { Fixture(listOf(first,second),actions) }
        val list=rule.onNode(hasScrollAction())
        for(destination in listOf(first,second)) {
            list.performScrollToNode(hasText(destination.title))
            val title=rule.onNode(hasTestTag("item-destination-title") and hasText(destination.title),
                useUnmergedTree=true)
            val layouts=mutableListOf<TextLayoutResult>()
            title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                assertTrue(action(layouts))
            }
            val layout=layouts.single()
            assertEquals(destination.title,layout.layoutInput.text.text)
            assertTrue("fixture must exceed former two-line limit",layout.lineCount>2)
            assertFalse("bounded title must not be truncated in text layout",layout.hasVisualOverflow)
            assertEquals(destination.title.length,layout.getLineEnd(layout.lineCount-1,visibleEnd=false))
        }
        rule.onNode(hasTestTag("item-destination-card") and hasText(second.title))
            .assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(second),actions.prepared) }
    }

    @Test fun blankUnavailableDestinationAndRootRemainDistinct() {
        val blank=OwnerDestination("","c".repeat(64),"")
        val root=OwnerDestination("","root","synthetic-root-handle",true)
        val actions=RecordingActions()
        rule.setContent { Fixture(listOf(blank,root),actions) }
        rule.onNode(hasTestTag("item-destination-card") and hasText("مجموعة دون اسم"))
            .assertIsNotEnabled()
        rule.onNodeWithText("هذه الوجهة غير متاحة للتعديل هنا").assertExists()
        val rootText="إزالة من المجموعة (دون مجموعة)"
        rule.onNode(hasScrollAction()).performScrollToNode(hasText(rootText))
        rule.onNode(hasTestTag("item-destination-root") and hasText(rootText))
            .assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(root),actions.prepared) }
    }
}
