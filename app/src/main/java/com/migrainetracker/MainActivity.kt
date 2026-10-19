package com.migrainetracker

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.migrainetracker.ui.AppNav
import com.migrainetracker.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenshotBlocking((application as MigraineTrackerApp).blockScreenshots)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                AppNav(onBlockScreenshotsChanged = ::applyScreenshotBlocking)
            }
        }
    }

    /** FLAG_SECURE hides app content from screenshots, screen recorders and the recent-apps preview. */
    fun applyScreenshotBlocking(block: Boolean) {
        if (block) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
