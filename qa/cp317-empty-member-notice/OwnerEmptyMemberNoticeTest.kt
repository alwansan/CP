package com.alwansan.cinemana.composelab

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual root header; synthetic published snapshots only, not owner or Toast execution. */
@RunWith(AndroidJUnit4::class)
class OwnerEmptyMemberNoticeTest {
    @get:Rule val rule=createComposeRule()

    @Test fun noticeOnlyAfterSettledEmptyMemberReturnAndClearsOnNewOpen() {
        val group=OwnerGroupRow("مجموعة اختبار","a".repeat(64),"m:"+"b".repeat(64))
        val root=OwnerScreen(state="observed",pid=123,page=1,busy=false,groupRows=listOf(group),
            responseSerial=1)
        val state=mutableStateOf(root)
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(state.value,null,true,true,true,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        val notice=rule.onNodeWithTag("member-empty-notice")
        notice.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(state="returning",busy=true,memberReturning=true,memberNotice="empty") }
        notice.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(state="reading",busy=true,memberReturning=true,memberNotice="empty") }
        notice.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(memberNotice="empty",responseSerial=2) }
        notice.assertTextEquals("المجموعة التي فتحتها كانت فارغة عند القراءة")
        rule.onNodeWithText(group.title).assertExists()
        rule.onNodeWithText("لا توجد مجموعات").assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(memberNotice="empty",state="reading",busy=true) }
        notice.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(memberNotice="empty",state="unavailable") }
        notice.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(memberNotice="empty",responseSerial=3) }
        notice.assertExists()
        rule.runOnIdle { state.value=root.copy(memberNotice="",memberOpening=true,busy=true) }
        notice.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(memberNotice="",responseSerial=4) }
        notice.assertDoesNotExist()
    }

    @Test fun previousEmptyIsNotAGroupListEmptyOrFailureOrDiagnosticNotice() {
        val root=OwnerScreen(state="observed",pid=123,page=1,busy=false,memberNotice="empty",responseSerial=2)
        val state=mutableStateOf(root)
        val presentation=mutableStateOf(true)
        val groups=mutableStateOf(true)
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(state.value,null,true,presentation.value,groups.value,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        val notice=rule.onNodeWithTag("member-empty-notice")
        notice.assertExists()
        rule.onNodeWithText("لا توجد مجموعات").assertExists()
        rule.runOnIdle { state.value=root.copy(memberNotice="unavailable") }
        notice.assertDoesNotExist()
        rule.onNodeWithText("تعذر قراءة أعضاء المجموعة، اخترها من جديد").assertExists()
        rule.runOnIdle { state.value=root.copy(memberRoute=true,memberTitle="مجموعة اختبار") }
        notice.assertDoesNotExist()
        rule.runOnIdle { state.value=root;groups.value=false }
        notice.assertDoesNotExist()
        rule.runOnIdle { groups.value=true;presentation.value=false }
        notice.assertDoesNotExist()
        rule.runOnIdle { presentation.value=true;state.value=root.copy(page=0) }
        notice.assertDoesNotExist()
    }
}
