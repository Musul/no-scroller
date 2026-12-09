package com.noscroller.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noscroller.app.tabs.TabSession
import com.noscroller.app.ui.NoScrollerRoot
import com.noscroller.app.ui.theme.NoScrollerTheme
import com.noscroller.app.util.LocaleManager

class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        LocaleManager.apply(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.handleIntent(intent)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            NoScrollerTheme(themeMode = settings.themeMode) {
                NoScrollerRoot(
                    viewModel,
                    onExitApp = { finishAndRemoveTask() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Being back in No-Scroller means the browser tab session is over: the
        // service persists the elapsed time and drops the overlay.
        TabSession.end(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIntent(intent)
    }
}
