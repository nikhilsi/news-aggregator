package com.omspark.clearnews

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.omspark.clearnews.theme.ClearNewsTheme
import com.omspark.clearnews.ui.navigation.ClearNewsNavGraph
import com.omspark.clearnews.viewmodel.ClearNewsViewModel
import com.omspark.clearnews.viewmodel.HomeViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: ClearNewsViewModel = viewModel()
            val home: HomeViewModel = viewModel()
            val appearance by viewModel.settings.appearance.collectAsState()

            ClearNewsTheme(appearance = appearance) {
                val navController = rememberNavController()
                ClearNewsNavGraph(
                    navController = navController,
                    viewModel = viewModel,
                    home = home,
                )
            }
        }
    }
}
