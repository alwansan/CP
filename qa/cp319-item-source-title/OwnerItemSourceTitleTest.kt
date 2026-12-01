package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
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

/** Actual item membership route. Synthetic snapshots and an event receiver only.
 * Local compact constraints are not physical-device or TalkBack qualification. */
@RunWith(AndroidJUnit4::class)
class OwnerItemSourceTitleTest {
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

    @Composable private fun Fixture(screen:OwnerScreen,actions:RecordingActions) {
        val density=LocalDensity.current.density
        MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density,1.3f)) {
                Box(Modifier.width(320.dp).height(501.dp)) {
                    OwnerReadContent(screen,actions,true,true,false,
                        {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
    }

    private val title="حلقة من المسلسل المفضل المسجلة في أرشيف التنزيلات خلال العطلة الأسبوعية في مكتبة المشاهدة المنزلية مع ترجمة خاصة ومراجعة النسخة النهائية الثانية"
    private val destination=OwnerDestination("وجهة الاختبار","a".repeat(64),"m:"+"1".repeat(64))

    private fun observed(itemTitle:String)=OwnerScreen(state="item-picker",pid=123,page=1,busy=false,
        itemTitle=itemTitle,destinations=listOf(destination),destinationPage=1,responseSerial=2)

    @Test fun fullSelectedTitleIsScrollableAndDestinationRemainsActionable() {
        assertEquals(title,OwnerPageRead.safeTitle(title))
        val actions=RecordingActions()
        rule.setContent { Fixture(observed(title),actions) }
        val source=rule.onNodeWithTag("item-membership-source-title",useUnmergedTree=true)
        source.assertTextEquals(title)
        val layouts=mutableListOf<TextLayoutResult>()
        source.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(layouts)) }
        val layout=layouts.single()
        assertEquals(title,layout.layoutInput.text.text)
        assertTrue("fixture exceeds former two-line limit",layout.lineCount>2)
        assertFalse("full title layout must not ellipsize",layout.hasVisualOverflow)
        assertEquals(title.length,layout.getLineEnd(layout.lineCount-1,visibleEnd=false))
        val scroll=rule.onNodeWithTag("item-membership-source-scroll")
        scroll.assert(hasScrollAction())
        assertTrue(scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue()>0f)
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { action -> assertTrue(action(0f,10000f)) }
        rule.waitForIdle()
        assertTrue(scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()>0f)
        rule.onNodeWithTag("item-destination-card").assertIsDisplayed().assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(destination),actions.prepared) }
    }

    @Test fun titleChangeResetsTitleScrollAndBusyDoesNotAdmitDestination() {
        val state=mutableStateOf(observed(title))
        val actions=RecordingActions()
        rule.setContent { Fixture(state.value,actions) }
        val scroll=rule.onNodeWithTag("item-membership-source-scroll")
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { action -> assertTrue(action(0f,10000f)) }
        rule.waitForIdle()
        assertTrue(scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()>0f)
        val other=title.replace("الثانية","الأولى")
        rule.runOnIdle { state.value=observed(other).copy(state="item-picker-reading",busy=true) }
        rule.onNodeWithTag("item-membership-source-title",useUnmergedTree=true).assertTextEquals(other)
        assertEquals(0f,scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(),0.01f)
        rule.onNodeWithTag("item-destination-card").assertIsNotEnabled()
        rule.onNodeWithTag("item-picker-loading").assertExists()
        rule.runOnIdle { assertTrue(actions.prepared.isEmpty()) }
    }
}
