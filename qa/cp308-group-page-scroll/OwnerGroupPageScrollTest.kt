package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** No live owner, IPC, data, requests or writes. The first test isolates
 * state identity; the second uses the actual route and group renderer. */
@RunWith(AndroidJUnit4::class)
class OwnerGroupPageScrollTest {
    @get:Rule val rule=createComposeRule()

    @Test fun rootPageIdentityIgnoresReadAndMemberTransitions() {
        val root=OwnerScreen(state="observed",pid=123,page=2,busy=false,responseSerial=1)
        val snapshot=mutableStateOf(root)
        val groups=mutableStateOf(true)
        lateinit var rendered:LazyListState
        rule.setContent {
            MaterialTheme {
                val scroll=rememberOwnerGroupScroll(groups.value,snapshot.value)
                SideEffect { rendered=scroll }
                Box(Modifier.height(144.dp)) {
                    LazyColumn(Modifier.testTag("cp308-state-list"),state=scroll) {
                        items(24) { Text("CP row $it",Modifier.height(48.dp)) }
                    }
                }
            }
        }
        rule.onNodeWithTag("cp308-state-list").performScrollToIndex(12)
        val original=rule.runOnIdle { rendered }
        val index=rule.runOnIdle { original.firstVisibleItemIndex }
        assertTrue(index>0)
        fun keep(next:OwnerScreen,groupMode:Boolean=true) {
            rule.runOnIdle { groups.value=groupMode; snapshot.value=next }
            rule.runOnIdle {
                assertSame("non-root or unsettled page must not reset",original,rendered)
                assertEquals(index,rendered.firstVisibleItemIndex)
            }
        }
        keep(root.copy(responseSerial=2))
        keep(root.copy(state="reading",busy=true,page=3))
        keep(root.copy(busy=true,page=3))
        keep(root.copy(memberOpening=true))
        keep(root.copy(page=1,memberRoute=true))
        keep(root.copy(page=4,memberRoute=true))
        keep(root.copy(page=1,memberReturning=true,state="returning",busy=true))
        keep(root.copy(state="timeout",page=0))
        keep(root.copy(page=3),groupMode=false)
        keep(root.copy(responseSerial=3))
        rule.runOnIdle { groups.value=true; snapshot.value=root.copy(page=3,responseSerial=4) }
        val next=rule.runOnIdle {
            assertNotSame(original,rendered)
            assertEquals(0,rendered.firstVisibleItemIndex)
            assertEquals(0,rendered.firstVisibleItemScrollOffset)
            rendered
        }
        rule.onNodeWithTag("cp308-state-list").performScrollToIndex(10)
        rule.runOnIdle { snapshot.value=root.copy(page=2,responseSerial=5) }
        rule.runOnIdle {
            assertNotSame(next,rendered)
            assertNotSame(original,rendered)
            assertEquals(0,rendered.firstVisibleItemIndex)
        }
    }

    @Test fun actualGroupListStartsNewObservedPageAtTop() {
        fun rows(page:Int)=(1..24).map {
            OwnerGroupRow("CP group page $page row $it","cp308-$page-$it","")
        }
        val root=OwnerScreen(state="observed",pid=123,page=2,busy=false,responseSerial=1,groupRows=rows(2))
        val snapshot=mutableStateOf(root)
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(snapshot.value,null,true,true,true,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        val list=rule.onNodeWithTag("owner-group-list").assert(hasScrollAction())
        rule.onNodeWithText("CP group page 2 row 1").assertIsDisplayed()
        list.performScrollToIndex(12)
        rule.onNodeWithText("CP group page 2 row 13").assertIsDisplayed()
        rule.runOnIdle { snapshot.value=root.copy(responseSerial=2) }
        rule.onNodeWithText("CP group page 2 row 13").assertIsDisplayed()
        rule.runOnIdle { snapshot.value=root.copy(page=3,responseSerial=3,groupRows=rows(3)) }
        rule.onNodeWithText("CP group page 3 row 1").assertIsDisplayed()
        rule.onNodeWithText("CP group page 2 row 13").assertDoesNotExist()
    }
}
