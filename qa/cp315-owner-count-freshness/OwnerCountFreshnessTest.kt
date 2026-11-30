package com.alwansan.cinemana.composelab

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual header, list and empty state using synthetic owner publications.
 * No binding, requests, owner state changes or product/device qualification. */
@RunWith(AndroidJUnit4::class)
class OwnerCountFreshnessTest {
    @get:Rule val rule=createComposeRule()

    @Test fun groupRootSuppressesUnsettledCountAndEmptyDuringMemberTransitions() {
        val group=OwnerGroupRow("مجموعة اختبار","a".repeat(64),"m:"+"b".repeat(64))
        val root=OwnerScreen(state="observed",pid=123,page=2,busy=false,groupRows=listOf(group),responseSerial=1)
        val state=mutableStateOf(root)
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(state.value,null,true,true,true,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        val count=rule.onNodeWithTag("owner-count")
        count.assertTextEquals("صفحة 2 · 1 مجموعة")
        rule.onNodeWithText(group.title).assertExists()
        rule.runOnIdle { state.value=root.copy(state="reading",busy=true) }
        count.assertTextEquals("عدد المجموعات غير مؤكد الآن")
        rule.onNodeWithText(group.title).assertDoesNotExist()
        rule.onNodeWithText("لا توجد مجموعات").assertDoesNotExist()
        rule.runOnIdle {
            state.value=root.copy(busy=true,memberOpening=true,groupRows=listOf(group.copy(selectionHandle="")))
        }
        count.assertTextEquals("عدد المجموعات غير مؤكد الآن")
        rule.onNodeWithText(group.title).assertExists()
        rule.onNodeWithText("لا توجد مجموعات").assertDoesNotExist()
        rule.runOnIdle {
            state.value=root.copy(state="observed",page=1,groupRows=emptyList(),memberRoute=true,
                memberTitle=group.title,responseSerial=2)
        }
        count.assertTextEquals("صفحة 1 · 0 عنصر")
        rule.onNodeWithText("لا توجد عناصر في هذه الصفحة").assertExists()
        rule.runOnIdle {
            state.value=root.copy(state="returning",busy=true,memberReturning=true,groupRows=emptyList(),responseSerial=3)
        }
        count.assertTextEquals("عدد المجموعات غير مؤكد الآن")
        rule.onNodeWithText("لا توجد مجموعات").assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(page=3,groupRows=emptyList(),responseSerial=4) }
        count.assertTextEquals("صفحة 3 · 0 مجموعة")
        rule.onNodeWithText("لا توجد مجموعات").assertExists()
        rule.runOnIdle { state.value=OwnerScreen(state="unavailable-terminal",busy=false) }
        count.assertTextEquals("عدد المجموعات غير مؤكد الآن")
        rule.onNodeWithText("لا توجد مجموعات").assertDoesNotExist()
    }

    @Test fun itemCountMatchesFreshnessWhileDiagnosticRetainsRawPage() {
        val state=mutableStateOf(OwnerScreen())
        val presentation=mutableStateOf(true)
        val row=OwnerRow(0,25,100,"PROGRESS","OBSERVED","حلقة اختبار","a".repeat(64))
        val observed=OwnerScreen(state="observed",pid=123,page=1,rows=listOf(row),busy=false,responseSerial=1)
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(state.value,null,true,presentation.value,false,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        val count=rule.onNodeWithTag("owner-count")
        count.assertTextEquals("عدد العناصر غير مؤكد الآن")
        rule.onNodeWithText("لا توجد تنزيلات").assertDoesNotExist()
        rule.onNodeWithText("صفحة 0 · 0 عنصر").assertDoesNotExist()
        rule.runOnIdle { state.value=observed }
        count.assertTextEquals("صفحة 1 · 1 عنصر")
        rule.onNodeWithText("25%").assertExists()
        // Actual automatic reads retain the last observed state and rows.
        rule.runOnIdle { state.value=observed.copy(busy=true) }
        count.assertTextEquals("صفحة 1 · 1 عنصر")
        rule.onNodeWithText("25%").assertExists()
        // Manual reads mark retained rows stale until an observed reply.
        rule.runOnIdle { state.value=observed.copy(state="reading",busy=true) }
        count.assertTextEquals("عدد العناصر غير مؤكد الآن")
        rule.onNodeWithText("بيانات سابقة").assertExists()
        rule.onNodeWithText("25%").assertDoesNotExist()
        rule.runOnIdle { state.value=observed.copy(page=2,rows=emptyList(),responseSerial=2) }
        count.assertTextEquals("صفحة 2 · 0 عنصر")
        rule.onNodeWithText("لا توجد تنزيلات").assertExists()
        rule.runOnIdle { state.value=OwnerScreen(state="unavailable-terminal",busy=false) }
        count.assertTextEquals("عدد العناصر غير مؤكد الآن")
        rule.onNodeWithText("لا توجد تنزيلات").assertDoesNotExist()
        rule.runOnIdle { presentation.value=false }
        count.assertTextEquals("صفحة 0 · 0 عنصر")
        rule.onNodeWithText("لا توجد تنزيلات").assertDoesNotExist()
    }
}
