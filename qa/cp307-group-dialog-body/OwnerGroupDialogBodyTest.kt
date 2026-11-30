package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual shared body and actual OwnerReadContent group dialogs; synthetic
 * receiver only. No owner connection, real writes, IPC, files or engine. */
@RunWith(AndroidJUnit4::class)
class OwnerGroupDialogBodyTest {
    @get:Rule val rule=createComposeRule()

    @Test fun constrainedBodyRetainsScrollAcrossDraftEdit() {
        val draft=mutableStateOf("one")
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.width(220.dp).height(144.dp)) {
                        OwnerGroupDialogBody("cp307-draft-body") {
                            Text("CP draft start ${draft.value}")
                            repeat(20) { Text("نص اصطناعي ${it+1}") }
                            Text("CP draft end")
                        }
                    }
                }
            }
        }
        val body=rule.onNodeWithTag("cp307-draft-body").assert(hasScrollAction())
        fun range()=body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        rule.onNodeWithText("CP draft start one").assertIsDisplayed()
        assertTrue("constrained body overflows",range().maxValue()>0f)
        rule.onNodeWithText("CP draft end").performScrollTo().assertIsDisplayed()
        val before=range().value()
        assertTrue("scrolled to end",before>0f)
        rule.runOnIdle { draft.value="two" }
        rule.onNodeWithText("CP draft end").assertIsDisplayed()
        assertEquals("editing does not reset scroll",before,range().value(),0.001f)
        rule.onNodeWithText("CP draft start two").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("CP draft start one").assertDoesNotExist()
    }

    @Test fun actualGroupDialogsKeepInputAndExplicitActions() {
        val group=OwnerGroupRow("مجموعة اختبار أصلية","cp307-row","synthetic-selection")
        val state=OwnerScreen(state="observed",pid=123,page=1,busy=false,responseSerial=1,
            groupRows=listOf(group))
        val created=mutableListOf<String>()
        val prepared=mutableListOf<Triple<OwnerGroupRow,OwnerGroupMutation.Action,String?>>()
        val actions=object:OwnerReadActions {
            override fun request(nav:Int):Unit=error("unexpected read")
            override fun leaveMembers():Unit=error("unexpected leave members")
            override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected open members")
            override fun openItemDestinations(row:OwnerRow,handle:String):Unit=error("unexpected item")
            override fun leaveItemDestinations():Unit=error("unexpected item back")
            override fun itemDestinationPage(next:Boolean):Unit=error("unexpected destination page")
            override fun prepareItem(destination:OwnerDestination):Unit=error("unexpected item prepare")
            override fun cancelItem(prompt:OwnerItemPrompt):Unit=error("unexpected item cancel")
            override fun confirmItem(prompt:OwnerItemPrompt):Unit=error("unexpected item confirm")
            override fun createGroup(name:String){created.add(name)}
            override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?){
                prepared.add(Triple(row,action,name))
            }
            override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected owner cancel")
            override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected owner confirm")
        }
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    OwnerReadContent(state,actions,true,true,true,
                        {error("unexpected tab switch")},{error("unexpected reconnect")},{error("unexpected close")})
                }
            }
        }
        fun openCreate(){
            rule.onNodeWithTag("group-create-open").assertIsEnabled().performClick()
            rule.onNodeWithTag("group-create-draft-scroll").assert(hasScrollAction())
        }
        fun openRename(){
            rule.onNodeWithTag("group-manage-1").performScrollTo().assertIsEnabled().performClick()
            rule.onNodeWithTag("group-manage-scroll").assert(hasScrollAction())
            rule.onNodeWithTag("group-rename-open").performScrollTo().assertIsEnabled().performClick()
            rule.onNodeWithTag("group-rename-draft-scroll").assert(hasScrollAction())
            rule.onNodeWithTag("group-manage-scroll").assertDoesNotExist()
        }
        openCreate()
        rule.onNodeWithTag("group-create-name").performScrollTo().performTextReplacement("   ")
        rule.onNodeWithTag("group-create-confirm").assertIsNotEnabled()
        rule.onNodeWithText("إلغاء").performClick()
        rule.onNodeWithTag("group-create-draft-scroll").assertDoesNotExist()
        rule.runOnIdle { assertTrue(created.isEmpty()); assertTrue(prepared.isEmpty()) }
        openCreate()
        rule.onNodeWithTag("group-create-confirm").assertIsNotEnabled()
        val newName="مجموعة جديدة للاختبار"
        rule.onNodeWithTag("group-create-name").performScrollTo().performTextReplacement(newName)
        rule.onNodeWithTag("group-create-confirm").assertIsEnabled().performClick()
        rule.onNodeWithTag("group-create-draft-scroll").assertDoesNotExist()
        rule.runOnIdle { assertEquals(listOf(newName),created); assertTrue(prepared.isEmpty()) }
        openRename()
        rule.onNodeWithTag("group-rename-name").performScrollTo().performTextReplacement("   ")
        rule.onNodeWithTag("group-rename-prepare").assertIsNotEnabled()
        rule.onNodeWithText("إلغاء").performClick()
        rule.onNodeWithTag("group-rename-draft-scroll").assertDoesNotExist()
        rule.runOnIdle { assertTrue(prepared.isEmpty()) }
        openRename()
        val renamed="اسم بديل للاختبار"
        rule.onNodeWithTag("group-rename-name").performScrollTo().performTextReplacement(renamed)
        rule.onNodeWithTag("group-rename-prepare").assertIsEnabled().performClick()
        rule.onNodeWithTag("group-rename-draft-scroll").assertDoesNotExist()
        rule.runOnIdle {
            assertEquals(listOf(newName),created)
            assertEquals(listOf(Triple(group,OwnerGroupMutation.Action.RENAME,renamed)),prepared)
        }
    }
}
