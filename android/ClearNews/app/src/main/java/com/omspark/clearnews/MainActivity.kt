package com.omspark.clearnews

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
    private var shownBefore = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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

    override fun onStart() {
        super.onStart()
        // The first start loads by itself; later ones are the reader coming back (docs/android-spec.md section 6).
        if (shownBefore) home.feed.comeBack(newVisit = false)
        shownBefore = true
    }
}
