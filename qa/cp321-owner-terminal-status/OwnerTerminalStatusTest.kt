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

/** Actual OwnerReadContent header with synthetic owner snapshots only. */
@RunWith(AndroidJUnit4::class)
class OwnerTerminalStatusTest {
    @get:Rule val rule=createComposeRule()

    private class NoCommands:OwnerReadActions {
        override fun request(nav:Int):Unit=error("unexpected read")
        override fun leaveMembers():Unit=error("unexpected member exit")
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected member open")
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

    @Composable private fun Fixture(screen:OwnerScreen,presentation:Boolean,groups:Boolean,
        actions:OwnerReadActions,reconnect:()->Unit,close:()->Unit) {
        MaterialTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Box(Modifier.width(360.dp).height(640.dp)) {
                    OwnerReadContent(screen,actions,true,presentation,groups,
                        {error("unexpected tab")},reconnect,close)
                }
            }
        }
    }

    @Test fun terminalReasonsAreDistinctAndDiagnosticAndOtherStatesUnchanged() {
        val state=mutableStateOf(OwnerScreen(state="timeout",busy=false))
        val presentation=mutableStateOf(true)
        val groups=mutableStateOf(false)
        val actions=NoCommands()
        var reconnects=0
        rule.setContent { Fixture(state.value,presentation.value,groups.value,actions,
            {reconnects++},{error("unexpected close")}) }
        val cases=listOf(
            "timeout" to "انتهت مهلة انتظار الاستجابة",
            "disconnected" to "اتصال خدمة التنزيلات غير قائم",
            "invalid" to "تعذر التحقق من الاستجابة",
            "unavailable-terminal" to "تعذر الوصول إلى خدمة التنزيلات")
        for(groupMode in listOf(false,true)) {
            for((reason,label) in cases) {
                rule.runOnIdle { groups.value=groupMode;state.value=OwnerScreen(state=reason,busy=false) }
                rule.onNodeWithTag("owner-status").assertTextEquals(label)
                rule.onNodeWithTag("owner-read-loading").assertDoesNotExist()
                rule.onNodeWithTag("owner-count").assertTextEquals(
                    if(groupMode)"عدد المجموعات غير مؤكد الآن" else "عدد العناصر غير مؤكد الآن")
                rule.onNodeWithTag("owner-reconnect").assertIsEnabled()
                rule.onNodeWithTag("owner-refresh").assertIsNotEnabled()
                rule.onNodeWithTag("owner-first").assertIsNotEnabled()
                rule.onNodeWithTag("owner-next").assertIsNotEnabled()
                rule.onNodeWithText("لا توجد تنزيلات").assertDoesNotExist()
                rule.onNodeWithText("لا توجد مجموعات").assertDoesNotExist()
            }
        }
        rule.onNodeWithTag("owner-reconnect").performClick()
        rule.runOnIdle { assertEquals(1,reconnects);state.value=OwnerScreen(state="unavailable",busy=false,pid=123,page=1) }
        rule.onNodeWithTag("owner-status").assertTextEquals("تعذر تحديث البيانات")
        rule.runOnIdle { state.value=OwnerScreen(state="changed",busy=false,pid=123,page=1) }
        rule.onNodeWithTag("owner-status").assertTextEquals("تغيرت القائمة، حدّث البيانات")
        rule.runOnIdle { state.value=OwnerScreen(state="reading",busy=true,pid=123,page=1) }
        rule.onNodeWithTag("owner-status").assertTextEquals("جارٍ تحديث البيانات")
        rule.onNodeWithTag("owner-read-loading").assertExists()
        for((reason,_) in cases) {
            rule.runOnIdle { presentation.value=false;state.value=OwnerScreen(state=reason,busy=false) }
            rule.onNodeWithTag("owner-status").assertTextEquals("حالة: $reason")
        }
    }

    @Test fun uncertainResultsKeepTheirWarningsAndSuppressReconnect() {
        val state=mutableStateOf(OwnerScreen(state="timeout",busy=false,itemStatus="UNKNOWN"))
        val groups=mutableStateOf(false)
        val actions=NoCommands()
        var closes=0
        rule.setContent { Fixture(state.value,true,groups.value,actions,
            {error("unknown operation must not reconnect")},{closes++}) }
        rule.onNodeWithTag("owner-status").assertTextEquals("انتهت مهلة انتظار الاستجابة")
        rule.onNodeWithTag("item-membership-result").assertTextEquals(
            "نتيجة نقل العنصر غير مؤكدة. أغلق القائمة وراجع العضوية قبل أي محاولة جديدة.")
        rule.onNodeWithTag("owner-reconnect").assertDoesNotExist()
        rule.onNodeWithTag("owner-close").assertIsEnabled().performClick()
        rule.runOnIdle {
            assertEquals(1,closes)
            groups.value=true
            state.value=OwnerScreen(state="invalid",busy=false,mutationStatus="UNKNOWN")
        }
        rule.onNodeWithTag("owner-status").assertTextEquals("تعذر التحقق من الاستجابة")
        rule.onNodeWithTag("group-mutation-result").assertTextEquals(
            "نتيجة التعديل غير مؤكدة. أغلق القائمة وراجع المجموعات قبل أي محاولة جديدة.")
        rule.onNodeWithTag("owner-reconnect").assertDoesNotExist()
        rule.onNodeWithTag("group-create-open").assertIsNotEnabled()
        rule.runOnIdle { state.value=OwnerScreen(state="disconnected",busy=false,createStatus="UNKNOWN") }
        rule.onNodeWithTag("owner-status").assertTextEquals("اتصال خدمة التنزيلات غير قائم")
        rule.onNodeWithTag("group-create-result").assertTextEquals(
            "تعذر تأكيد الإنشاء. أغلق التطبيق وافتحه وراجع المجموعات قبل أي محاولة جديدة.")
        rule.onNodeWithTag("owner-reconnect").assertDoesNotExist()
        rule.onNodeWithTag("group-create-open").assertIsNotEnabled()
    }
}
