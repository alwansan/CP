package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual shared download list, with synthetic published row values only.
 * Authored, not compiled/run by Android. */
@RunWith(AndroidJUnit4::class)
class OwnerTransferProgressTest {
    @get:Rule val rule=createComposeRule()
    private val handle="u:00000000-0000-0000-0000-000000000324"
    private val key="a".repeat(64)
    private fun row(bytes:Long,total:Long,transport:String="PROGRESS")=
        OwnerRow(0,bytes,total,transport,"OBSERVED","CP transfer",key)
    private fun slice(row:OwnerRow,fresh:Boolean=true)=OwnerListSlice(1,listOf(row),fresh)
    private val range=SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    @Test fun exactPercentageAndIncompleteTransportKeepSeparateActionGate() {
        val ordinary=row(29L,100L)
        val near=row(Long.MAX_VALUE-1L,Long.MAX_VALUE)
        val equal=row(Long.MAX_VALUE,Long.MAX_VALUE)
        val completed=row(Long.MAX_VALUE,Long.MAX_VALUE,"COMPLETED")
        val state=mutableStateOf(slice(ordinary))
        val opened=mutableListOf<Pair<OwnerRow,String>>()
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.width(320.dp).height(501.dp)) {
                        OwnerReadSlice(state.value,true,true,Modifier,
                            itemActions=OwnerItemActions(mapOf(key to handle),true),
                            onItem={r,h->opened.add(r to h)})
                    }
                }
            }
        }
        rule.onNodeWithText("29%").assertIsDisplayed()
        rule.onNodeWithText("28%").assertDoesNotExist()
        rule.onNodeWithTag("item-membership-open").assertDoesNotExist()
        rule.runOnIdle { state.value=slice(near) }
        rule.onNodeWithText("99%").assertIsDisplayed()
        rule.onNodeWithText("100%").assertDoesNotExist()
        assertTrue(rule.onNode(range).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current<1f)
        rule.onNodeWithTag("item-membership-open").assertDoesNotExist()
        rule.runOnIdle { state.value=slice(equal) }
        rule.onNodeWithText("100%").assertIsDisplayed()
        rule.onNodeWithTag("item-membership-open").assertDoesNotExist()
        rule.runOnIdle { state.value=slice(completed) }
        rule.onNodeWithText("اكتمل النقل · لم تثبت جاهزية الملف").assertExists()
        rule.onNodeWithTag("item-membership-open").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf(completed to handle),opened) }
    }

    @Test fun unknownStaleAndMalformedCountsDoNotInventPercent() {
        val unknown=row(25L,-1L)
        val state=mutableStateOf(slice(unknown))
        rule.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp).height(501.dp)) {
                    OwnerReadSlice(state.value,true,true,Modifier)
                }
            }
        }
        rule.onNodeWithText("25 بايت · الحجم غير معروف").assertExists()
        rule.onAllNodes(range).assertCountEquals(0)
        rule.runOnIdle { state.value=slice(row(29L,100L),false) }
        rule.onNodeWithText("بيانات سابقة").assertExists()
        rule.onNodeWithText("29%").assertDoesNotExist()
        rule.onAllNodes(range).assertCountEquals(0)
        // Invalid OBSERVED counts cannot pass the live client's validation.
        // The synthetic renderer also must not turn them into 0%/100%.
        rule.runOnIdle { state.value=slice(row(101L,100L)) }
        rule.onNodeWithText("100%").assertDoesNotExist()
        rule.onAllNodes(range).assertCountEquals(0)
        rule.runOnIdle { state.value=slice(row(0L,0L)) }
        rule.onNodeWithText("0%").assertDoesNotExist()
        rule.onNodeWithText("0 بايت · الحجم غير معروف").assertDoesNotExist()
        rule.onAllNodes(range).assertCountEquals(0)
    }
}
