package com.alwansan.cinemana.appearanceprobe

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity

// Synthetic fixture only: no original package, database, or service.
// Match the audited four-child layout; listeners only count local calls.
class FixtureActivity : ComponentActivity() {
    lateinit var scroll: ScrollView
    lateinit var body: LinearLayout
    lateinit var header: FrameLayout
    lateinit var rows: List<TextView>
    var rowCalls = 0
    var backCalls = 0
    private fun dp(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(0xff121212.toInt()) }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(8),dp(8),dp(8),dp(24))
        }
        scroll.addView(body,FrameLayout.LayoutParams(-1,-2))
        header = FrameLayout(this).apply { setBackgroundColor(0xff1b1b1b.toInt()) }
        header.addView(TextView(this).apply {
            text = "المظهر"; textSize = 22f; setTextColor(Color.WHITE)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL; setTypeface(null,Typeface.BOLD)
            setPadding(dp(8),0,dp(56),0)
        }, FrameLayout.LayoutParams(-1,-1))
        header.addView(ImageButton(this).apply {
            tag = "ca1_theme142_back"; contentDescription = "رجوع"
            setImageResource(android.R.drawable.ic_media_previous)
            setOnClickListener { backCalls++; finish() }
        }, FrameLayout.LayoutParams(dp(52),-1,Gravity.END or Gravity.CENTER_VERTICAL))
        body.addView(header,LinearLayout.LayoutParams(-1,dp(60)))
        rows = listOf("الافتراضي","Dark   ✓","OLED").mapIndexed { index, label ->
            TextView(this).apply {
                text = label; tag = "ca1_theme142_preset_" + index
                textSize = 18f; setTextColor(Color.WHITE)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTypeface(null,Typeface.BOLD)
                setPadding(dp(20),dp(18),dp(20),dp(18))
                background = GradientDrawable().apply {
                    setColor(0xff242424.toInt()); cornerRadius = dp(6).toFloat()
                }
                setOnClickListener { rowCalls++ }
            }.also { body.addView(it,LinearLayout.LayoutParams(-1,-2)) }
        }
        setContentView(scroll)
    }
}
