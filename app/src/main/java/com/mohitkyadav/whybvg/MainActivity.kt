package com.mohitkyadav.whybvg

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mohitkyadav.whybvg.ui.App
import com.mohitkyadav.whybvg.ui.WhyBvgTheme

class MainActivity : ComponentActivity() {
    /** A stop to open from a whybvg://stop/{id} link (the widget). */
    private var deepLinkStop by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) deepLinkStop = stopId(intent)
        setContent {
            WhyBvgTheme {
                App(deepLinkStop = deepLinkStop, onDeepLinkHandled = { deepLinkStop = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        stopId(intent)?.let { deepLinkStop = it }
    }

    private fun stopId(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (data.scheme != "whybvg" || data.host != "stop") return null
        return data.lastPathSegment
    }
}
