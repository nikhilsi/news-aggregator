package com.omspark.clearnews

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.omspark.clearnews.theme.ClearNewsTheme
import com.omspark.clearnews.ui.common.LocalClock
import com.omspark.clearnews.ui.navigation.ClearNewsNavGraph
import com.omspark.clearnews.viewmodel.HomeViewModel

class MainActivity : ComponentActivity() {
    private val home: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A rebuilt activity, or one opened again from the list of recent apps, still has the tap it began with.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) openTapped(intent)
        val app = application as ClearNewsApplication
        val settings = app.settings
        setContent {
            val appearance by settings.appearance.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalClock provides app.now) {
                ClearNewsTheme(appearance = appearance) {
                    ClearNewsNavGraph(nav = rememberNavController(), home = home, settings = settings)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openTapped(intent)
    }

    /** An alert says its kind, and usually the address of its story. */
    private fun openTapped(intent: Intent) {
        if (intent.hasExtra("kind")) home.alertTapped(intent.getStringExtra("url"))
    }

    override fun onStart() {
        super.onStart()
        home.onShown()
    }

    override fun onStop() {
        home.onHidden()
        super.onStop()
    }
}
