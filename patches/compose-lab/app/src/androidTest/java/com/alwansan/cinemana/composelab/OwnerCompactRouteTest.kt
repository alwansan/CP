package com.alwansan.cinemana.composelab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityWindowInfo
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupCreate
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual OwnerReadContent -> item picker -> AlertDialog, not a duplicate UI.
 * No real owner, IPC, service, files, account, DB or download operation. The
 * synthetic receiver accepts only the exact expected row/handle/prompt. */
@RunWith(AndroidJUnit4::class)
class OwnerCompactRouteTest {
    @get:Rule val rule=createComposeRule()

    @Test fun shortRtlRouteReachesRowsAndRealReviewDecisions() {
        // The ordinary suite is not an eligible short-screen run. The dedicated
        // QA must explicitly select this class and request the strict viewport gate.
        assumeTrue("dedicated compact viewport admission",InstrumentationRegistry.getArguments().getString("cp289Compact")=="true")
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val automation=instrumentation.uiAutomation
        // Test-observer flag only. Never dismiss or change any system window.
        val info=automation.serviceInfo
        info.flags=info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo=info
        fun windows():List<CompactWindowSample> = automation.windows.map { w ->
            val rect=Rect()
            w.getBoundsInScreen(rect)
            CompactWindowSample(w.root?.packageName?.toString(),w.type,w.layer,w.isActive,w.isFocused,
                rect.left,rect.top,rect.right,rect.bottom)
        }
        fun capture(name:String){
            rule.waitForIdle()
            val before=runCatching { windows() }
            val image=checkNotNull(automation.takeScreenshot())
            try {
                instrumentation.targetContext.openFileOutput("cp289-$name.png",0).use {
                    assertTrue("actual screenshot $name",image.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally { image.recycle() }
            val after=runCatching { windows() }
            val target=instrumentation.targetContext.packageName
            val problems=mutableListOf<String>()
            val evidence=buildString {
                appendLine("stage=$name target=$target")
                for ((whenCaptured,result) in listOf("before" to before,"after" to after)) {
                    result.fold(onSuccess={ observed ->
                        appendLine("$whenCaptured windows=${observed.size}")
                        observed.forEach { appendLine(it.toString()) }
                        compactWindowProblem(observed,target,AccessibilityWindowInfo.TYPE_APPLICATION)?.let {
                            problems.add("$whenCaptured: $it")
                        }
                    },onFailure={ error ->
                        problems.add("$whenCaptured: observer unavailable: ${error.javaClass.simpleName}")
                    })
                }
                appendLine("problems=$problems")
            }
            // Preserve the screenshot and observed metadata even when the gate fails.
            instrumentation.targetContext.openFileOutput("cp289-$name-windows.txt",0).bufferedWriter().use {
                it.write(evidence)
            }
            Log.i("CP289Compact","window gate $name problems=$problems")
            assertTrue("unobscured lab window required: $name $problems",problems.isEmpty())
        }
        val longTitle=("عنوان حلقة اصطناعي طويل لاختبار التفاف النص والوصول إلى القائمة ".repeat(2)).trim()
        val targetTitle="حلقة الهدف الاصطناعية"
        val sourceTitle=("المجموعة المصدر الطويلة لمراجعة بيانات العضوية دون أي حذف ".repeat(2)).trim()
        val destinationTitle=("المجموعة الوجهة الطويلة لمراجعة بيانات العضوية دون أي حذف ".repeat(2)).trim()
        listOf(longTitle,targetTitle,sourceTitle,destinationTitle).forEach {
            assertTrue("fixture title within owner display domain",OwnerGroupCreate.validName(it))
        }
        val rows=(0..4).map { i ->
            OwnerRow(i,if(i==4)100L else 25L,100L,if(i==4)"COMPLETED" else "PROGRESS",
                "OBSERVED",when(i){0->longTitle;4->targetTitle;else->"حلقة اصطناعية ${i+1}"},
                (i+1).toString().repeat(64))
        }
        val target=rows.last()
        val handle="u:00000000-0000-0000-0000-000000000001"
        val destination=OwnerDestination(destinationTitle,"a".repeat(64),"m:"+"b".repeat(64))
        val initial=OwnerScreen("observed",123,1,rows,true,false,1,itemCapabilities=mapOf(target.displayKey to handle))
        val state=mutableStateOf(initial)
        val decisions=mutableListOf<Pair<OwnerItemPrompt,Boolean>>()
        val navigation=mutableListOf<Int>()
        var selected=0
        var prepared=0
        val fake=object:OwnerReadActions {
            override fun request(nav:Int){ navigation.add(nav) }
            override fun openItemDestinations(row:OwnerRow,handleValue:String){
                assertEquals(target,row); assertEquals(handle,handleValue)
                selected++
                state.value=state.value.copy(state="item-picker",itemTitle=row.title,destinationPage=1,
                    destinations=listOf(destination),itemStatus="",itemPrompt=null,responseSerial=state.value.responseSerial+1)
            }
            override fun prepareItem(value:OwnerDestination){
                assertEquals(destination,value)
                prepared++
                val prompt=OwnerItemPrompt("synthetic-prompt-$prepared",targetTitle,sourceTitle,destinationTitle,false,false)
                state.value=state.value.copy(state="item-confirmation",itemPrompt=prompt,itemStatus="PREPARED",
                    responseSerial=state.value.responseSerial+1)
            }
            private fun decide(prompt:OwnerItemPrompt,confirm:Boolean){
                assertEquals(state.value.itemPrompt,prompt)
                decisions.add(prompt to confirm)
                state.value=initial.copy(responseSerial=state.value.responseSerial+1,itemStatus=if(confirm)"COMMITTED" else "CANCELED")
            }
            override fun cancelItem(prompt:OwnerItemPrompt)=decide(prompt,false)
            override fun confirmItem(prompt:OwnerItemPrompt)=decide(prompt,true)
            override fun leaveMembers():Unit=error("unexpected members")
            override fun openMembers(row:OwnerGroupRow):Unit=error("unexpected members")
            override fun leaveItemDestinations():Unit=error("unexpected picker back")
            override fun itemDestinationPage(next:Boolean):Unit=error("unexpected destination page")
            override fun createGroup(name:String):Unit=error("unexpected create")
            override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?):Unit=error("unexpected group mutation")
            override fun cancelGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group cancel")
            override fun confirmGroupMutation(prompt:OwnerMutationPrompt):Unit=error("unexpected group confirm")
        }
        var screenWidth=0; var screenHeight=0; var fontScale=0f
        rule.setContent {
            val configuration=LocalConfiguration.current
            val scale=LocalDensity.current.fontScale
            SideEffect { screenWidth=configuration.screenWidthDp; screenHeight=configuration.screenHeightDp; fontScale=scale }
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.width(280.dp).fillMaxHeight()) {
                        OwnerReadContent(state.value,fake,true,true,false,{}, {}, {error("unexpected close")})
                    }
                }
            }
        }
        rule.runOnIdle {
            assertTrue("actual compact Android width: $screenWidth",screenWidth in 280..400)
            assertTrue("actual short Android height: $screenHeight",screenHeight in 400..620)
            assertTrue("actual large font scale: $fontScale",fontScale>=1.3f)
        }
        val buttons=listOf("owner-first","owner-next","owner-refresh","owner-close").map { rule.onNodeWithTag(it) }
        buttons.forEach { it.assertIsDisplayed().assertIsEnabled() }
        val bounds=buttons.map { it.getUnclippedBoundsInRoot() }
        var sameRow=false; var wrapped=false
        bounds.zipWithNext().forEach { (a,b)->
            if(b.top==a.top) {
                assertTrue("logical RTL actions advance right-to-left",a.left>=b.right)
                sameRow=true
            } else {
                assertTrue("wrapped action order advances down",b.top>a.top)
                wrapped=true
            }
        }
        assertTrue("same row and wrapped rows both observed",sameRow&&wrapped)
        buttons.take(3).forEach { it.performClick() }
        rule.runOnIdle { assertEquals(listOf(1,2,3),navigation) }
        val list=rule.onNodeWithTag("owner-download-list").assert(hasScrollAction())
        val first=rule.onNodeWithText(longTitle).assertIsDisplayed().getUnclippedBoundsInRoot()
        capture("01-header-and-wrap")
        list.performScrollToNode(hasText(targetTitle))
        val last=rule.onNodeWithText(targetTitle).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("long title wraps relative to short title",first.bottom-first.top>last.bottom-last.top)
        capture("02-later-row")
        val warning="إذا انقطع الاتصال، راجع العضوية قبل أي محاولة جديدة."
        fun openReview(name:String){
            list.performScrollToNode(hasText(targetTitle))
            rule.onNodeWithText(targetTitle).assertIsDisplayed()
            rule.onNodeWithTag("item-membership-open").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
            rule.onNodeWithTag("item-membership-title").assertIsDisplayed()
            rule.onNodeWithTag("item-destination-card").assertIsEnabled().performClick()
            rule.onNodeWithText("مراجعة نقل العنصر").assertIsDisplayed()
            val body=rule.onNodeWithTag("item-review-scroll").assert(hasScrollAction())
            fun range()=body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            assertTrue("review really scrolls",range().maxValue()>0f)
            assertEquals("new prompt starts at top",0f,range().value(),0.001f)
            rule.onNodeWithText(warning).performScrollTo().assertIsDisplayed()
            assertTrue("review warning reached after actual scrolling",range().value()>0f)
            rule.onNodeWithText("تتغير عضوية المجموعة فقط، دون حذف ملف التنزيل أو تغيير حالته.").performScrollTo().assertIsDisplayed()
            rule.onNodeWithText(warning).performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("item-cancel").assertIsDisplayed().assertIsEnabled()
            rule.onNodeWithTag("item-confirm").assertIsDisplayed().assertIsEnabled()
            capture(name)
        }
        openReview("03-cancel-dialog")
        rule.onNodeWithTag("item-cancel").performClick()
        rule.onNodeWithTag("item-review-scroll").assertDoesNotExist()
        rule.runOnIdle { assertEquals(listOf(false),decisions.map { it.second }) }
        capture("04-cancel-return")
        openReview("05-confirm-dialog")
        rule.onNodeWithTag("item-confirm").performClick()
        rule.onNodeWithTag("item-review-scroll").assertDoesNotExist()
        rule.runOnIdle {
            assertEquals(2,selected);assertEquals(2,prepared)
            assertEquals(listOf(false,true),decisions.map { it.second })
            assertNotEquals(decisions[0].first.token,decisions[1].first.token)
            assertEquals(rows,state.value.rows)
        }
        capture("06-confirm-return")
        val receipt="CP_289_COMPACT_DOWNLOAD_ROUTE_PASS synthetic=true real_dialog=true rtl=true actual_viewport=true cancel=1 confirm=1"
        instrumentation.targetContext.openFileOutput("cp289-receipt.txt",0).bufferedWriter().use {
            it.appendLine("widthDp=$screenWidth heightDp=$screenHeight fontScale=$fontScale")
            it.appendLine("header=$bounds firstTitle=$first laterTitle=$last")
            it.appendLine(receipt)
        }
        Log.i("CP289Compact",receipt)
    }
}
