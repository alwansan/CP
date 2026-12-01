package com.alwansan.cinemana.composelab

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual list header; synthetic published snapshots only. No owner or clock execution. */
@RunWith(AndroidJUnit4::class)
class OwnerReadLoadingTest {
    @get:Rule val rule=createComposeRule()

    @Test fun manualReadIndicatorIsIndeterminateButAutomaticObservedReadDoesNotShowIt() {
        val observed=OwnerScreen(state="observed",pid=123,page=1,busy=false,responseSerial=1)
        val state=mutableStateOf(OwnerScreen(state="connecting",busy=true))
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(state.value,null,true,true,false,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        val loading=rule.onNodeWithTag("owner-read-loading")
        val indeterminate=SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo,ProgressBarRangeInfo.Indeterminate)
        loading.assert(indeterminate)
        rule.onNodeWithTag("owner-count").assertTextEquals("عدد العناصر غير مؤكد الآن")
        rule.runOnIdle { state.value=observed }
        loading.assertDoesNotExist()
        rule.runOnIdle { state.value=observed.copy(busy=true) }
        loading.assertDoesNotExist()
        rule.onNodeWithTag("owner-count").assertTextEquals("صفحة 1 · 0 عنصر")
        rule.runOnIdle { state.value=observed.copy(state="reading",busy=true) }
        loading.assert(indeterminate)
        rule.onNodeWithTag("owner-count").assertTextEquals("عدد العناصر غير مؤكد الآن")
        rule.runOnIdle { state.value=observed.copy(state="unavailable",busy=false) }
        loading.assertDoesNotExist()
        rule.runOnIdle { state.value=observed.copy(responseSerial=2) }
        loading.assertDoesNotExist()
    }

    @Test fun groupAndMemberReadsOnlyAndNoDiagnosticOrMutationIndicator() {
        val root=OwnerScreen(state="observed",pid=123,page=1,busy=false,responseSerial=1)
        val state=mutableStateOf(root)
        val presentation=mutableStateOf(true)
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(state.value,null,true,presentation.value,true,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        val loading=rule.onNodeWithTag("owner-read-loading")
        val indeterminate=SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo,ProgressBarRangeInfo.Indeterminate)
        loading.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(state="reading",busy=true) }
        loading.assert(indeterminate)
        rule.runOnIdle { state.value=root.copy(memberOpening=true,busy=true) }
        loading.assert(indeterminate)
        rule.runOnIdle { state.value=root.copy(memberRoute=true,memberTitle="مجموعة اختبار") }
        loading.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(memberRoute=true,memberTitle="مجموعة اختبار",state="reading",busy=true) }
        loading.assert(indeterminate)
        rule.runOnIdle { state.value=root.copy(state="returning",memberReturning=true,busy=true) }
        loading.assert(indeterminate)
        rule.runOnIdle { state.value=root.copy(responseSerial=2) }
        loading.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(state="creating",busy=true) }
        loading.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(state="mutation-committing",busy=true) }
        loading.assertDoesNotExist()
        rule.runOnIdle { state.value=root.copy(state="reading",busy=true);presentation.value=false }
        loading.assertDoesNotExist()
    }
}
