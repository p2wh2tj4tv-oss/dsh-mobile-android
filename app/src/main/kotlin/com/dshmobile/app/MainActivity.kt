package com.dshmobile.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import android.webkit.WebView
import com.dshmobile.app.ui.DshMobileApp
import com.dshmobile.app.ui.theme.DshMobileTheme

class MainActivity : ComponentActivity() {
    private val vm: DshViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(true)
        enableEdgeToEdge()
        setContent {
            DshMobileTheme {
                DshMobileApp(vm = vm)
            }
        }
    }
}
