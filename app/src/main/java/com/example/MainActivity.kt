package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.ui.MainStudioShell
import com.example.ui.StudioViewModel
import com.example.ui.theme.MasterAiStudioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check for Gemini AI Logic before setContent or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MasterAiStudioRoot()
        }
    }
}

@Composable
fun MasterAiStudioRoot() {
    val appContext = LocalContext.current.applicationContext
    val viewModel: StudioViewModel = viewModel(
        factory = StudioViewModel.provideFactory(appContext)
    )
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    MasterAiStudioTheme(darkTheme = prefs.darkTheme) {
        MainStudioShell(viewModel = viewModel)
    }
}
