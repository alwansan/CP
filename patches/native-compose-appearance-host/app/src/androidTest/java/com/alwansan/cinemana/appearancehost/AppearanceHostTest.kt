package com.alwansan.cinemana.appearancehost

import android.graphics.Bitmap
import android.view.View
import android.widget.TextView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.alwansan.cinemana.appearanceprobe.FixtureActivity
import java.io.File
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
        val i = InstrumentationRegistry.getInstrumentation()
        val image = i.uiAutomation.takeScreenshot() ?: error("no actual fixture screenshot")
        try {
            File(i.targetContext.filesDir, label + ".png").outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        } finally { image.recycle() }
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
