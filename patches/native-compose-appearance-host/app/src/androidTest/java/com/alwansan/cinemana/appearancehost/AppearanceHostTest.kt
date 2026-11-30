package com.alwansan.cinemana.appearancehost

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.alwansan.cinemana.appearanceprobe.FixtureActivity
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceHostTest {
    @get:Rule val rule = createAndroidComposeRule<FixtureActivity>()

    private fun reject(block: () -> Unit) {
        var rejected = false
        try { block() }
        catch (expected: IllegalArgumentException) { rejected = true }
        catch (expected: IllegalStateException) { rejected = true }
        assertTrue("invalid host or labels accepted", rejected)
    }
    private fun screenshot(label: String) {
        rule.waitForIdle()
        val a = rule.activity
        val i = InstrumentationRegistry.getInstrumentation()
        val replacement = label == "fixture-compose"
        assertTrue(replacement || label == "fixture-original" || label == "fixture-restored")
        fun requireLiveSurface() = rule.runOnIdle {
            assertTrue(a.hasWindowFocus() && !a.isFinishing && !a.isDestroyed)
            assertSame(a.header,a.body.getChildAt(0))
            assertTrue(a.header.isShown)
            assertEquals(if (replacement) 5 else 4,a.body.childCount)
            a.rows.forEachIndexed { index, row ->
                assertSame(row,a.body.getChildAt(index+1))
                assertEquals(if (replacement) View.GONE else View.VISIBLE,row.visibility)
                if (replacement) assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                    row.importantForAccessibility)
            }
            if (replacement) {
                val compose = a.body.getChildAt(4) as ComposeView
                assertTrue(compose.isShown && compose.isAttachedToWindow && compose.hasComposition)
            }
        }
        requireLiveSurface()
        val file = File(i.targetContext.filesDir, label + ".png")
        assertFalse("capture must be fresh",file.exists())
        val start = SystemClock.elapsedRealtimeNanos()
        val image = i.uiAutomation.takeScreenshot() ?: error("no actual fixture screenshot")
        try {
            file.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it)) }
        } finally { image.recycle() }
        requireLiveSurface()
        val end = SystemClock.elapsedRealtimeNanos()
        val bytes = file.readBytes()
        println("CP_APPEARANCE_FIXTURE_CAPTURE label=" + label + " startNs=" + start +
            " endNs=" + end + " originalVisible=" + (if (replacement) 0 else 3) +
            " composeActive=" + replacement + " bytes=" + bytes.size + " sha256=" + sha256(bytes))
    }
    private data class OriginalRows(
        val header: View,
        val rows: List<TextView>,
        val accessibility: List<Int>
    )

    // Capture once, before any attach or invalid-shape mutation. Android can
    // promote clickable rows from AUTO to YES; restore the exact observed flag.
    private fun captureOriginal(a: FixtureActivity): OriginalRows {
        assertEquals(4,a.body.childCount)
        assertEquals(3,a.rows.size)
        val original = OriginalRows(a.header,a.rows.toList(),
            a.rows.map { it.importantForAccessibility })
        assertTrue("original rows must be accessible",
            original.accessibility.all { it == View.IMPORTANT_FOR_ACCESSIBILITY_AUTO ||
                it == View.IMPORTANT_FOR_ACCESSIBILITY_YES })
        restored(a,original)
        println("CP_APPEARANCE_FIXTURE_BASELINE_ACCESSIBILITY flags="+original.accessibility.joinToString(","))
        return original
    }

    private fun restored(a: FixtureActivity, original: OriginalRows) {
        assertEquals(4,a.body.childCount)
        assertSame(original.header,a.header)
        assertSame(original.header,a.body.getChildAt(0))
        assertEquals(original.rows.size,a.rows.size)
        original.rows.forEachIndexed { index,row ->
            assertSame(row,a.rows[index])
            assertSame(row,a.body.getChildAt(index+1))
            assertEquals(View.VISIBLE,row.visibility)
            assertEquals("original accessibility row "+index,
                original.accessibility[index],row.importantForAccessibility)
        }
    }

    private fun originalGeometry(a: FixtureActivity): List<Rect> = a.rows.mapIndexed { index, row ->
        val location = IntArray(2)
        row.getLocationInWindow(location)
        val bounds = Rect(location[0], location[1], location[0]+row.width, location[1]+row.height)
        val screen = IntArray(2)
        row.getLocationOnScreen(screen)
        val layout = checkNotNull(row.layout)
        println("CP_APPEARANCE_ORIGINAL_GEOMETRY index=$index left=${bounds.left} top=${bounds.top} screenLeft=${screen[0]} screenTop=${screen[1]} width=${row.width} height=${row.height} baseline=${row.baseline} lineBaseline=${layout.getLineBaseline(0)} lineHeight=${layout.height} fontPadding=${row.includeFontPadding}")
        bounds
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }

    @Test fun actualHeaderBackAndSyntheticPreferences() {
        val a = rule.activity
        val i = InstrumentationRegistry.getInstrumentation()
        val original = rule.runOnIdle { assertTrue(a.hasWindowFocus()); captureOriginal(a) }
        val name = "cp_appearance_fixture_witness"
        val prefs = a.getSharedPreferences(name,Context.MODE_PRIVATE)
        val expected = mapOf("preset" to "synthetic-dark", "scale" to 130, "motion" to false)
        assertTrue(prefs.edit().clear().putString("preset","synthetic-dark")
            .putInt("scale",130).putBoolean("motion",false).commit())
        val disk = File(a.applicationInfo.dataDir,"shared_prefs/$name.xml")
        val diskSha = sha256(disk.readBytes())
        val changes = AtomicInteger()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _,_ -> changes.incrementAndGet() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        var mount: AutoCloseable? = null
        lateinit var compose: ComposeView
        fun witness(phase: String) {
            assertEquals(expected,prefs.all)
            assertEquals(diskSha,sha256(disk.readBytes()))
            assertEquals(0,changes.get())
            println("CP_APPEARANCE_FIXTURE_PREFS phase=$phase entries=3 diskSha=$diskSha changes=0")
        }
        try {
            rule.runOnIdle {
                witness("before")
                mount = AppearancePresetMount.attachFixture(a)
            }
            rule.onNodeWithTag("cp-appearance-preset-1").assertIsDisplayed()
            val point = rule.runOnIdle {
                witness("during")
                assertEquals(0,a.rowCalls); assertEquals(0,a.backCalls)
                compose = a.body.getChildAt(4) as ComposeView
                assertTrue(compose.isAttachedToWindow && compose.hasComposition)
                val back = a.header.getChildAt(1)
                assertTrue(back.isShown && back.isClickable)
                val pos = IntArray(2)
                back.getLocationOnScreen(pos)
                floatArrayOf(pos[0]+back.width/2f,pos[1]+back.height/2f)
            }
            // Deliver a real touch through Android to the unchanged original-header
            // object in this synthetic fixture. No direct callback or theme click.
            val downTime = SystemClock.uptimeMillis()
            for (action in intArrayOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(downTime,SystemClock.uptimeMillis(),action,point[0],point[1],0)
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                try { i.sendPointerSync(event) } finally { event.recycle() }
            }
            val deadline = SystemClock.uptimeMillis()+5000
            while (rule.activityRule.scenario.state != Lifecycle.State.DESTROYED &&
                SystemClock.uptimeMillis() < deadline) SystemClock.sleep(50)
            assertEquals(Lifecycle.State.DESTROYED,rule.activityRule.scenario.state)
            i.waitForIdleSync()
            i.runOnMainSync {
                assertTrue(a.isDestroyed); assertEquals(1,a.backCalls); assertEquals(0,a.rowCalls)
                restored(a,original)
                assertNull(compose.parent); assertFalse(compose.isAttachedToWindow)
                assertFalse(compose.hasComposition)
                witness("after")
                mount?.close()
                restored(a,original)
            }
            println("CP_APPEARANCE_FIXTURE_BACK_PASS actualTouch=true headerCalls=1 rowCalls=0 activityDestroyed=true originalRowsRestored=true parentNull=true attached=false disposed=true")
        } finally {
            i.runOnMainSync {
                mount?.close()
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
                assertTrue(prefs.edit().clear().commit())
                assertTrue(prefs.all.isEmpty())
            }
        }
        println("CP_APPEARANCE_FIXTURE_PREFS_CLEANUP_PASS empty=true")
    }

    // Force the exact lifecycle boundary within one main-thread turn. This
    // is an additional diagnostic, not a substitute for the real header touch.
    @Test fun finishingPreDrawSuppressesAndRestores() {
        val a = rule.activity
        val i = InstrumentationRegistry.getInstrumentation()
        val original = rule.runOnIdle { assertTrue(a.hasWindowFocus()); captureOriginal(a) }
        lateinit var mount: AppearancePresetMount
        var cleanup: AutoCloseable? = null
        lateinit var compose: ComposeView
        try {
            rule.runOnIdle {
                mount = AppearancePresetMount.attachFixture(a) as AppearancePresetMount
                cleanup = mount
            }
            rule.onNodeWithTag("cp-appearance-preset-1").assertIsDisplayed()
            i.runOnMainSync {
                compose = a.body.getChildAt(4) as ComposeView
                assertTrue(compose.isAttachedToWindow && compose.hasComposition)
                a.finish()
                assertTrue(a.isFinishing)
                assertFalse("finishing pre-draw must suppress the frame",mount.onPreDraw())
                assertFalse("pending close must suppress subsequent frames",mount.onPreDraw())
                println("CP_APPEARANCE_FIXTURE_FINISH_PREDRAW_SUPPRESSED frames=2 finishing=true")
            }
            val deadline = SystemClock.uptimeMillis()+5000
            while (rule.activityRule.scenario.state != Lifecycle.State.DESTROYED &&
                SystemClock.uptimeMillis() < deadline) SystemClock.sleep(50)
            assertEquals(Lifecycle.State.DESTROYED,rule.activityRule.scenario.state)
            i.waitForIdleSync()
            i.runOnMainSync {
                assertTrue(a.isDestroyed)
                assertEquals(0,a.backCalls); assertEquals(0,a.rowCalls)
                restored(a,original)
                assertNull(compose.parent); assertFalse(compose.isAttachedToWindow)
                assertFalse(compose.hasComposition)
                mount.close(); restored(a,original)
            }
            println("CP_APPEARANCE_FIXTURE_FINISH_PREDRAW_PASS frames=2 activityDestroyed=true originalRowsRestored=true parentNull=true attached=false disposed=true rowCalls=0 headerCalls=0")
        } finally {
            i.runOnMainSync { cleanup?.close() }
        }
    }

    @Test fun exactLabels() {
        for (selected in 0..2) {
            val labels = listOf("Default","Dark","OLED").mapIndexed { index, value ->
                if (index == selected) value + "   ✓" else value
            }
            assertEquals(selected,presetLabels(labels).indexOfFirst { it.selected })
        }
        val invalid = listOf(
            listOf("Default","Dark","OLED"),
            listOf("Default   ✓","Dark   ✓","OLED"),
            listOf("Default","OLED   ✓","Dark"),
            listOf("Default","Dark ✓","OLED"),
            listOf("Dark","Dark   ✓","OLED"),
            listOf("Default","Dark   ✓","OLED","Other")
        )
        invalid.forEach { labels -> reject { presetLabels(labels) } }
        println("CP_APPEARANCE_LABEL_CONTRACT_PASS modes=3 negative=6")
    }

    @Test fun explicitMountRollbackAndPause() {
        val a = rule.activity
        val original = rule.runOnIdle { assertTrue(a.hasWindowFocus()); captureOriginal(a) }
        val originalBounds = rule.runOnIdle { originalGeometry(a) }
        screenshot("fixture-original")
        lateinit var mount: AutoCloseable
        rule.runOnIdle {
            reject { AppearancePresetMount.attachReadOnly(a) }
            mount = AppearancePresetMount.attachFixture(a)
        }
        for (index in 0..2) {
            val node = rule.onNodeWithTag("cp-appearance-preset-" + index)
            node.assertIsDisplayed().assertTextEquals(a.rows[index].text.toString())
            node.assert(SemanticsMatcher("no action") { !it.config.contains(SemanticsActions.OnClick) })
            if (index == 1) node.assertIsSelected() else node.assertIsNotSelected()
        }
        rule.runOnIdle {
            assertEquals(5,a.body.childCount)
            assertSame(a.header,a.body.getChildAt(0))
            assertTrue(a.header.isShown)
            assertTrue(a.rows.all { it.visibility == View.GONE &&
                it.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS })
            reject { AppearancePresetMount.attachFixture(a) }
        }
        screenshot("fixture-compose")
        val composeBounds = (0..2).map { index ->
            val b = rule.onNodeWithTag("cp-appearance-preset-" + index).fetchSemanticsNode().boundsInWindow
            println("CP_APPEARANCE_COMPOSE_GEOMETRY index=$index left=${b.left} top=${b.top} right=${b.right} bottom=${b.bottom}")
            b
        }
        rule.onNodeWithTag("cp-appearance-preset-0").performTouchInput { click() }
        rule.onNodeWithTag("cp-appearance-preset-2").performTouchInput { click() }
        rule.runOnIdle {
            assertEquals(0,a.rowCalls); assertEquals(0,a.backCalls)
            mount.close(); mount.close()
            restored(a,original)
        }
        rule.onNodeWithTag("cp-appearance-preset-1").assertDoesNotExist()
        screenshot("fixture-restored")
        rule.runOnIdle {
            // Original listener remains attached, tested ONLY in the synthetic fixture.
            assertTrue(a.rows[1].performClick()); assertEquals(1,a.rowCalls)
            mount = AppearancePresetMount.attachFixture(a)
        }
        rule.onNodeWithTag("cp-appearance-preset-1").assertIsDisplayed()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.runOnIdle {
            restored(a,original); mount.close(); restored(a,original)
            assertEquals(1,a.rowCalls); assertEquals(0,a.backCalls)
        }
        rule.onNodeWithTag("cp-appearance-preset-1").assertDoesNotExist()
        originalBounds.zip(composeBounds).forEachIndexed { index, (expected, actual) ->
            assertEquals("row $index left",expected.left.toFloat(),actual.left,0f)
            assertEquals("row $index top",expected.top.toFloat(),actual.top,0f)
            assertEquals("row $index right",expected.right.toFloat(),actual.right,0f)
            assertEquals("row $index bottom",expected.bottom.toFloat(),actual.bottom,0f)
        }
        println("CP_APPEARANCE_GEOMETRY_MATCH_PASS rows=3")
        println("CP_APPEARANCE_FIXTURE_MOUNT_PASS readOnly=true oldRows=same header=same clicks=0 doubleClose=true pauseRollback=true")
    }

    @Test fun rejectInvalidOriginalShape() {
        val a = rule.activity
        val original = rule.runOnIdle { captureOriginal(a) }
        rule.runOnIdle {
            restored(a,original)
            val text = a.rows[1].text
            a.rows[1].text = "Dark"
            reject { AppearancePresetMount.attachFixture(a) }
            a.rows[1].text = text
            val tag = a.rows[2].tag
            a.rows[2].tag = "other"
            reject { AppearancePresetMount.attachFixture(a) }
            a.rows[2].tag = tag
            val extra = TextView(a)
            a.body.addView(extra)
            reject { AppearancePresetMount.attachFixture(a) }
            a.body.removeView(extra)
            restored(a,original); assertEquals(0,a.rowCalls)
        }
        println("CP_APPEARANCE_FIXTURE_REJECT_PASS shape=3")
    }
}
