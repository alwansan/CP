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
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupCreate
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import com.shabakaty.cinemana.htmlbridge.model.OwnerPageRead
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual member-route header, synthetic immutable snapshots and action receiver.
 * Local compact constraints, not physical device or live owner qualification. */
@RunWith(AndroidJUnit4::class)
class OwnerMemberRouteTitleTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        var leaves=0
        val requests=mutableListOf<Int>()
        override fun leaveMembers(){leaves++}
        override fun request(nav:Int){requests.add(nav)}
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected member open")
        override fun openItemDestinations(row:OwnerRow,handle:String):Unit=error("unexpected picker open")
        override fun leaveItemDestinations():Unit=error("unexpected picker exit")
        override fun itemDestinationPage(next:Boolean):Unit=error("unexpected page")
        override fun prepareItem(destination:OwnerDestination):Unit=error("unexpected prepare")
        override fun cancelItem(prompt:OwnerItemPrompt):Unit=error("unexpected cancellation")
        override fun confirmItem(prompt:OwnerItemPrompt):Unit=error("unexpected commit")
        override fun createGroup(name:String):Unit=error("unexpected creation")
        override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?):Unit=error("unexpected group mutation")
        override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group cancellation")
        override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group commit")
    }

    private val title="مجموعة مفضلة لمشاهدة الحلقات المسجلة في أرشيف التنزيلات خلال العطلة الأسبوعية في مكتبة المشاهدة المنزلية مع الترجمة الخاصة النسخة الثانية"
    private val row=OwnerRow(0,100,100,"COMPLETED","OBSERVED","عضو اختبار","a".repeat(64))
    private fun observed(name:String)=OwnerScreen(state="observed",pid=123,page=1,
        rows=listOf(row),busy=false,responseSerial=2,memberRoute=true,memberTitle=name)

    @Composable private fun Fixture(screen:OwnerScreen,actions:RecordingActions,
        presentation:Boolean=true,groups:Boolean=true) {
        val density=LocalDensity.current.density
        MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density,1.3f)) {
                Box(Modifier.width(320.dp).height(501.dp)) {
                    OwnerReadContent(screen,actions,true,presentation,groups,
                        {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
    }

    @Test fun fullOpenedGroupTitleIsScrollableAndMemberActionsRemainReachable() {
        assertTrue(OwnerGroupCreate.validName(title))
        assertEquals(title,OwnerPageRead.safeTitle(title))
        val actions=RecordingActions()
        rule.setContent { Fixture(observed(title),actions) }
        val node=rule.onNodeWithTag("member-title",useUnmergedTree=true)
        node.assertTextEquals(title)
        val layouts=mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(layouts)) }
        val layout=layouts.single()
        assertEquals(title,layout.layoutInput.text.text)
        assertTrue("fixture exceeds former two-line cap",layout.lineCount>2)
        assertFalse(layout.hasVisualOverflow)
        assertEquals(title.length,layout.getLineEnd(layout.lineCount-1,visibleEnd=false))
        val scroll=rule.onNodeWithTag("member-title-scroll")
        scroll.assert(hasScrollAction())
        assertTrue(scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue()>0f)
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { action -> assertTrue(action(0f,10000f)) }
        rule.waitForIdle()
        assertTrue(scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()>0f)
        rule.onNodeWithTag("owner-count").assertTextEquals("صفحة 1 · 1 عنصر")
        rule.onNodeWithTag("owner-status").assertTextEquals("أعضاء المجموعة · قراءة محدودة")
        rule.onNodeWithTag("owner-refresh").assertIsDisplayed().assertIsEnabled().performClick()
        rule.onNodeWithTag("member-back").assertIsDisplayed().assertIsEnabled().performClick()
        rule.runOnIdle {
            assertEquals(listOf(3),actions.requests)
            assertEquals(1,actions.leaves)
        }
    }

    @Test fun titleIdentityAndRouteTransitionDoNotAlterExistingHeaderGates() {
        val state=mutableStateOf(observed(title))
        val presentation=mutableStateOf(true)
        val groups=mutableStateOf(true)
        val actions=RecordingActions()
        rule.setContent { Fixture(state.value,actions,presentation.value,groups.value) }
        val scroll=rule.onNodeWithTag("member-title-scroll")
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { action -> assertTrue(action(0f,10000f)) }
        rule.waitForIdle()
        val before=scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue(before>0f)
        rule.runOnIdle { state.value=observed(title).copy(responseSerial=3) }
        assertEquals(before,scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(),0.01f)
        val other=title.replace("الثانية","الأولى")
        rule.runOnIdle { state.value=observed(other).copy(responseSerial=4) }
        rule.onNodeWithTag("member-title",useUnmergedTree=true).assertTextEquals(other)
        assertEquals(0f,scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(),0.01f)
        rule.runOnIdle { state.value=observed("") }
        rule.onNodeWithTag("member-title",useUnmergedTree=true).assertTextEquals("مجموعة دون اسم")
        rule.runOnIdle { state.value=OwnerScreen(state="returning",pid=123,page=1,busy=true,memberReturning=true) }
        scroll.assertDoesNotExist()
        rule.onNodeWithTag("owner-title").assertTextEquals("مجموعات التنزيلات")
        rule.onNodeWithTag("member-back").assertIsNotEnabled()
        rule.onNodeWithTag("owner-read-loading").assertExists()
        rule.runOnIdle { groups.value=false;state.value=OwnerScreen(state="observed",pid=123,page=1,busy=false,rows=listOf(row)) }
        rule.onNodeWithTag("owner-title").assertTextEquals("التنزيلات")
        scroll.assertDoesNotExist()
        rule.runOnIdle { groups.value=true;presentation.value=false;state.value=observed(title) }
        scroll.assertDoesNotExist()
        rule.onNodeWithTag("member-title").assertDoesNotExist()
        rule.onNodeWithTag("owner-status").assertTextEquals("حالة: observed")
        rule.runOnIdle { assertTrue(actions.requests.isEmpty());assertEquals(0,actions.leaves) }
    }
}
