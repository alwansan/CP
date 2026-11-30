package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compact RTL layout of the same action container used by the owner routes.
 * Synthetic callbacks only: no owner, data, mutations or Android service. */
@RunWith(AndroidJUnit4::class)
class OwnerActionFlowTest {
    @get:Rule val rule=createComposeRule()

    @Test fun compactRtlActionsWrapAndRemainReachable() {
        val clicks=mutableListOf<Int>()
        val labels=listOf("الأولى","التالي","تحديث","إغلاق")
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.width(144.dp)) {
                        OwnerActionFlow {
                            labels.forEachIndexed { index,label ->
                                TextButton(onClick={clicks.add(index)},
                                    enabled=index!=1,modifier=Modifier.testTag("cp-flow-$"+"index")) {
                                    Text(label)
                                }
                            }
                        }
                    }
                }
            }
        }
        val nodes=(0..3).map { rule.onNodeWithTag("cp-flow-$"+"it") }
        nodes.forEach { it.assertIsDisplayed() }
        nodes[1].assertIsNotEnabled()
        val first=nodes.first().getUnclippedBoundsInRoot()
        val last=nodes.last().getUnclippedBoundsInRoot()
        assertTrue("last action must wrap into a later row",last.top>first.top)
        nodes[0].performClick()
        nodes[2].performClick()
        nodes[3].performClick()
        rule.runOnIdle { assertEquals(listOf(0,2,3),clicks) }
    }
}
