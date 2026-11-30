package com.alwansan.cp.syntheticplayerdisplay

import android.app.Activity
import android.app.Dialog
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import cp.qa.player.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Real Android view/window/a11y observations. No original app or player. */
class DisplayInstrumentation : Instrumentation() {
    private var assertions = 0
    private val passed = mutableListOf<String>()
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }
    private fun must(value: Boolean, label: String) {
        check(value) { label }
        assertions++
    }
    private fun <T> main(block: () -> T): T {
        var result: Result<T>? = null
        runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }
    private fun await(label: String, predicate: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 10000L
        do {
            waitForIdleSync()
            if (main(predicate)) { must(true, label); return }
            SystemClock.sleep(80L)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("timeout: $label")
    }
    private fun sample(k: HostKey, seq: Long, pos: Long? = 12000L): Sample =
        Sample(k, seq, Phase.READY, pos, 60000L, false, 1000, true)
    private fun legacy(a: HostActivity, original: TextView, id: Int) {
        main {
            must(a.legacy === original && original.id == id && original.parent === a.root, "legacy reference/id/parent")
            must(original.visibility == View.VISIBLE && original.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_YES, "legacy visibility/a11y")
            must(original.isFocusable && original.isFocusableInTouchMode, "legacy focusability")
            must(a.stage == null && !a.hasLease() && a.root.childCount == 1, "no staged child or lease")
            must(a.state() is Surface.Legacy, "legacy model")
        }
    }
    private fun staged(a: HostActivity, original: TextView, token: PlayerProjection.Lease): TextView {
        await("stage attached and laid out") { a.stage?.let { it.isAttachedToWindow && it.width > 0 && it.height > 0 } == true }
        return main {
            val s = checkNotNull(a.stage)
            must(a.root.childCount == 2 && s.parent === a.root, "two attached children")
            must(a.legacy === original && original.visibility == View.VISIBLE && original.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_YES, "legacy still exposed")
            must(s.visibility == View.INVISIBLE && s.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, "staged not drawn or accessible")
            must(!s.isClickable && !s.isFocusable && !s.isLongClickable, "no staged action")
            must(a.state() is Surface.Legacy && a.hasLease(), "stage is not active renderer")
            s
        }
    }
    private fun shown(a: HostActivity, original: TextView, overlay: TextView, seq: Long) {
        main {
            must(a.legacy === original && a.stage === overlay && a.root.childCount == 2, "overlay and legacy identity")
            must(original.parent === a.root && original.visibility == View.GONE && !original.isShown, "legacy remains attached but hidden")
            must(original.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS && !original.isFocusable, "legacy accessibility/focus off")
            must(overlay.parent === a.root && overlay.visibility == View.VISIBLE && overlay.isShown, "actual overlay visible")
            must(overlay.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_YES && !overlay.isClickable && !overlay.isLongClickable && !overlay.isFocusable, "read-only overlay accessibility")
            must((a.state() as? Surface.Overlay)?.display?.sequence == seq, "exact frame sequence")
        }
    }
    private fun mount(a: HostActivity, original: TextView, seq: Long, readyFirst: Boolean): Pair<PlayerProjection.Lease, TextView> {
        val token = main { checkNotNull(a.open()) }
        val s = staged(a, original, token)
        if (readyFirst) {
            main {
                must(a.ready(token), "ready")
                must(a.state() is Surface.Legacy && s.visibility == View.INVISIBLE, "ready alone not visible")
                must(a.publish(token, sample(a.key, seq)), "sample")
            }
        } else {
            main {
                must(a.publish(token, sample(a.key, seq)), "sample")
                must(a.state() is Surface.Legacy && s.visibility == View.INVISIBLE, "sample alone not visible")
                must(a.ready(token), "ready")
            }
        }
        shown(a, original, s, seq)
        return token to s
    }
    private data class Node(val text: String, val clickable: Boolean, val longClickable: Boolean, val description: String)
    private fun nodes(): List<Node> {
        val root = uiAutomation.rootInActiveWindow ?: return emptyList()
        val result = mutableListOf<Node>()
        fun walk(n: AccessibilityNodeInfo) {
            val bounds = Rect()
            n.getBoundsInScreen(bounds)
            if (n.packageName?.toString() == targetContext.packageName && n.isVisibleToUser && n.text != null) {
                result += Node(n.text.toString(), n.isClickable, n.isLongClickable,
                    "${n.className} ${bounds.toShortString()} clickable=${n.isClickable} longClickable=${n.isLongClickable} text=${n.text}")
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it); it.recycle() }
        }
        walk(root)
        root.recycle()
        return result
    }
    private fun capture(name: String, expected: String) {
        val deadline = SystemClock.elapsedRealtime() + 10000L
        var visible = emptyList<Node>()
        var matched = false
        do {
            waitForIdleSync()
            visible = nodes().filter { it.text.startsWith("LEGACY") || it.text.startsWith("OVERLAY") || it.text.startsWith("STAGED") }
            matched = visible.size == 1 && visible[0].text == expected && !visible[0].clickable && !visible[0].longClickable
            if (matched) break
            SystemClock.sleep(100L)
        } while (SystemClock.elapsedRealtime() < deadline)
        targetContext.openFileOutput("$name.a11y.txt", 0).bufferedWriter().use { out ->
            visible.forEach { out.appendLine(it.description) }
        }
        must(matched, "actual a11y exclusive state $name: $visible")
        val bitmap = checkNotNull(uiAutomation.takeScreenshot()) { "screenshot $name" }
        must(bitmap.width > 0 && bitmap.height > 0, "real screenshot dimensions")
        targetContext.openFileOutput("$name.png", 0).use { must(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it), "PNG $name") }
        bitmap.recycle()
    }
    private fun case(name: String) { passed += name }
    private fun suite() {
        val a = startActivitySync(Intent(targetContext, HostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HostActivity
        await("actual window focus") { a.active && a.hasWindowFocus() }
        val old = main { checkNotNull(a.legacy) }
        val oldId = main { old.id }
        val oldText = main { old.text.toString() }
        legacy(a, old, oldId)
        capture("01-legacy", oldText)
        val t1 = main { checkNotNull(a.open()) }
        val s1 = staged(a, old, t1)
        capture("02-staged", oldText)
        main {
            must(a.publish(t1, sample(a.key, 1)), "sample before ready")
            must(a.state() is Surface.Legacy && s1.visibility == View.INVISIBLE, "no premature handoff")
            must(a.ready(t1), "real staged view ready")
        }
        shown(a, old, s1, 1)
        capture("03-overlay", main { s1.text.toString() })
        case("staged-exclusive")
        val firstText = main { s1.text.toString() }
        main {
            must(!a.publish(t1, sample(a.key, 1)), "duplicate")
            must(!a.publish(t1, sample(a.key.copy(episode = 99), 2)), "foreign host")
            must(!a.ready(t1), "duplicate ready")
            must(s1.text.toString() == firstText, "unchanged text after stale/foreign")
            must(a.publish(t1, sample(a.key, 3, 36000L)), "new sample")
            must(!a.publish(t1, sample(a.key, 2)), "out of order")
        }
        shown(a, old, s1, 3)
        capture("04-updated", main { s1.text.toString() })
        case("identity-sequence")
        val latch = CountDownLatch(1)
        val lateRejected = AtomicBoolean(false)
        main {
            Handler(Looper.getMainLooper()).postDelayed({
                try { lateRejected.set(!a.publish(t1, sample(a.key, 4))) }
                finally { latch.countDown() }
            }, 150L)
            must(a.close(t1), "explicit close")
        }
        must(latch.await(5, TimeUnit.SECONDS) && lateRejected.get(), "actual delayed callback rejected")
        legacy(a, old, oldId)
        main { must(s1.parent == null && !s1.isAttachedToWindow, "old overlay detached") }
        capture("05-closed", oldText)
        case("close-late-restore")
        val (bad, badView) = mount(a, old, 5, true)
        main { must(!a.publish(bad, sample(a.key, 6, -1)), "malformed current sample rejected") }
        legacy(a, old, oldId)
        main { must(badView.parent == null && !a.publish(bad, sample(a.key, 7)), "malformed lease gone") }
        val badStage = main { checkNotNull(a.open()) }
        val badStageView = staged(a, old, badStage)
        main {
            must(!a.publish(badStage, sample(a.key, 1, -1)), "malformed staged sample rejected")
            must(badStageView.parent == null && !a.hasLease(), "malformed staged lease cleaned")
        }
        legacy(a, old, oldId)
        case("malformed-active-and-staged")
        val (focusLease, focusView) = mount(a, old, 8, false)
        val dialog = main {
            Dialog(a).apply { setContentView(TextView(a).apply { text = "SYNTHETIC FOCUS COVER" }); show() }
        }
        await("actual dialog window focus loss") { !a.hasWindowFocus() && !a.active && a.stage == null }
        legacy(a, old, oldId)
        main { must(focusView.parent == null && !a.publish(focusLease, sample(a.key, 9)), "focus lease invalid") }
        main { dialog.dismiss() }
        await("focus regained") { a.hasWindowFocus() && a.active }
        legacy(a, old, oldId)
        capture("06-focus-restored", oldText)
        case("window-focus-cleanup")
        val (stopLease, stopView) = mount(a, old, 10, true)
        val cover = startActivitySync(Intent(targetContext, CoverActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as CoverActivity
        await("actual stop and pause") { a.pauseCount > 0 && a.stopCount > 0 && !a.active }
        legacy(a, old, oldId)
        main { must(stopView.parent == null && !a.publish(stopLease, sample(a.key, 11)), "stop lease invalid") }
        main { cover.finish() }
        await("actual resumed window") { a.active && a.hasWindowFocus() }
        legacy(a, old, oldId)
        capture("07-resumed", oldText)
        case("actual-pause-stop-resume")
        val (replaceLease, replaceView) = mount(a, old, 12, false)
        val next = main {
            val nextKey = HostKey(12, 22, 2)
            must(a.install(nextKey, 202L), "replacement host")
            must(!a.install(HostKey(99, 99, 1), 303L), "old epoch rejected")
            must(old.parent == null && replaceView.parent == null, "old actual views detached")
            must(!a.publish(replaceLease, sample(nextKey, 13)), "old lease cannot affect replacement")
            checkNotNull(a.legacy)
        }
        val nextId = main { next.id }
        val nextText = main { next.text.toString() }
        must(next !== old && nextId != oldId, "replacement actual identity")
        legacy(a, next, nextId)
        capture("08-replaced", nextText)
        case("host-replacement")
        val (backLease, backView) = mount(a, next, 14, true)
        capture("09-before-back", main { backView.text.toString() })
        sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        await("real Back restored") { a.stage == null && !a.hasLease() && !a.isFinishing }
        legacy(a, next, nextId)
        main { must(backView.parent == null && !a.publish(backLease, sample(a.key, 15)), "Back invalidates lease") }
        capture("10-back-restored", nextText)
        case("real-back")
        val (destroyLease, destroyView) = mount(a, next, 16, false)
        main { a.finish() }
        await("actual destroy") { a.destroyCount == 1 }
        main {
            must(next.parent == null && destroyView.parent == null && a.root.childCount == 0, "destroy detaches both views")
            must(a.legacy == null && a.stage == null && !a.hasLease() && a.state() === Surface.NoHost, "destroy clears state")
            must(!a.publish(destroyLease, sample(a.key, 17)) && a.open() == null, "destroy rejects late/open")
        }
        case("actual-destroy")
    }
    override fun onStart() {
        try {
            suite()
            check(passed.size == 9)
            val result = "CP_PLAYER_ANDROID_DISPLAY_PASS cases=${passed.size} assertions=$assertions source=synthetic runtime=AndroidViews actions=none"
            targetContext.openFileOutput("test-receipt.txt", 0).bufferedWriter().use {
                passed.forEach { name -> it.appendLine("PASS $name") }
                it.appendLine(result)
            }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$result\n"); putString("cases", passed.joinToString(",")) })
        } catch (t: Throwable) {
            finish(Activity.RESULT_CANCELED, Bundle().apply {
                putString("stream", "\nCP_PLAYER_ANDROID_DISPLAY_FAIL after=${passed.joinToString(",")}\n${t.stackTraceToString()}\n")
            })
        }
    }
}
