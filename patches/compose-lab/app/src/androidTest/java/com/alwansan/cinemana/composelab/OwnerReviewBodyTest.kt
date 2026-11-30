package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compact viewport regression of the actual shared confirmation body.
 * No owner client, mutation, IPC, real downloads or dialog decisions. */
@RunWith(AndroidJUnit4::class)
class OwnerReviewBodyTest {
    @get:Rule val rule=createComposeRule()

    @Test fun reviewDetailsReachableAndNewPromptStartsAtTop() {
        val identity=mutableStateOf(1)
        rule.setContent {
            MaterialTheme {
                Box(Modifier.height(144.dp)) {
                    OwnerReviewBody(identity.value,"review-body") {
                        Text("CP review start ${identity.value}")
                        repeat(20) { Text("مراجعة بيانات المجموعة ${it+1}") }
                        Text("CP review warning")
                    }
                }
            }
        }
        rule.onNodeWithTag("review-body").assert(hasScrollAction())
        rule.onNodeWithText("CP review start 1").assertIsDisplayed()
        rule.onNodeWithText("CP review warning").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { identity.value=2 }
        rule.onNodeWithText("CP review start 2").assertIsDisplayed()
        rule.onNodeWithText("CP review start 1").assertDoesNotExist()
    }
}
