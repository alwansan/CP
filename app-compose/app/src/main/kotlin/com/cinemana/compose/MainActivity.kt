package com.cinemana.compose

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cinemana.compose.ui.CinemanaApp
import com.cinemana.compose.ui.theme.CinemanaComposeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // لا عمل ثقيل؛ مجرد إعداد نافذة
        setContent {
            CinemanaComposeTheme {
                CinemanaApp()
            }
        }
    }
}
