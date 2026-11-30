package com.alwansan.cinemana.composelab

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual result nodes in OwnerReadContent; synthetic snapshots only.
 * No owner, actual announcement, command or device evidence. */
@RunWith(AndroidJUnit4::class)
class OwnerResultLiveRegionTest {
    @get:Rule val rule=createComposeRule()

    private class RecordingActions:OwnerReadActions {
        override fun prepareItem(destination:OwnerDestination):Unit=error("unexpected prepare")
        override fun request(nav:Int):Unit=error("unexpected read")
        override fun leaveMembers():Unit=error("unexpected member exit")
        override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected member open")
        override fun openItemDestinations(row:OwnerRow,handle:String):Unit=error("unexpected picker open")
        override fun leaveItemDestinations():Unit=error("unexpected picker exit")
        override fun itemDestinationPage(next:Boolean):Unit=error("unexpected page request")
        override fun cancelItem(prompt:OwnerItemPrompt):Unit=error("unexpected cancellation")
        override fun confirmItem(prompt:OwnerItemPrompt):Unit=error("unexpected commit")
        override fun createGroup(name:String):Unit=error("unexpected creation")
        override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?):Unit=error("unexpected group mutation")
        override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group cancellation")
        override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group commit")
    }

    private val polite=SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion,LiveRegionMode.Polite)

    @Test fun groupResultsExposePoliteSemanticsWithoutPeriodicStatusAnnouncement() {
        val screen=mutableStateOf(OwnerScreen(state="observed",pid=123,page=1,busy=false))
        val actions=RecordingActions()
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(screen.value,actions,true,true,true,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        rule.onNodeWithTag("group-create-result").assertDoesNotExist()
        rule.onNodeWithTag("group-mutation-result").assertDoesNotExist()
        rule.onNodeWithTag("owner-status",useUnmergedTree=true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
        rule.runOnIdle { screen.value=screen.value.copy(createStatus="COMMITTED",responseSerial=2) }
        rule.onNodeWithTag("group-create-result",useUnmergedTree=true)
            .assertTextEquals("تم إنشاء المجموعة").assert(polite)
        rule.runOnIdle { screen.value=screen.value.copy(createStatus="",mutationStatus="UNKNOWN",responseSerial=3) }
        rule.onNodeWithTag("group-create-result").assertDoesNotExist()
        rule.onNodeWithTag("group-mutation-result",useUnmergedTree=true)
            .assertTextEquals("نتيجة التعديل غير مؤكدة. أغلق القائمة وراجع المجموعات قبل أي محاولة جديدة.").assert(polite)
        rule.onNodeWithTag("owner-status",useUnmergedTree=true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
    }

    @Test fun itemResultExposesPoliteSemanticsAndClearsWhenOwnerClearsResult() {
        val screen=mutableStateOf(OwnerScreen(state="observed",pid=123,page=1,busy=false))
        val actions=RecordingActions()
        rule.setContent {
            MaterialTheme {
                OwnerReadContent(screen.value,actions,true,true,false,
                    {error("unexpected tab")},{error("unexpected reconnect")},{error("unexpected close")})
            }
        }
        rule.onNodeWithTag("item-membership-result").assertDoesNotExist()
        rule.runOnIdle { screen.value=screen.value.copy(itemStatus="COMMITTED",responseSerial=2) }
        rule.onNodeWithTag("item-membership-result",useUnmergedTree=true)
            .assertTextEquals("تم تغيير عضوية العنصر").assert(polite)
        rule.runOnIdle { screen.value=screen.value.copy(itemStatus="UNKNOWN",responseSerial=3) }
        rule.onNodeWithTag("item-membership-result",useUnmergedTree=true)
            .assertTextEquals("نتيجة نقل العنصر غير مؤكدة. أغلق القائمة وراجع العضوية قبل أي محاولة جديدة.").assert(polite)
        rule.runOnIdle { screen.value=screen.value.copy(itemStatus="",responseSerial=4) }
        rule.onNodeWithTag("item-membership-result").assertDoesNotExist()
    }
}
