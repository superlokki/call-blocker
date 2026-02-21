package com.example.callblocker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.callblocker.ui.MainScreen
import com.example.callblocker.ui.MainViewModel
import com.example.callblocker.ui.OnboardingScreen
import com.example.callblocker.ui.theme.CallBlockerTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            CallBlockerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val viewModel: MainViewModel = viewModel()
                    val onboardingCompleted by viewModel.onboardingCompleted.collectAsState()

                    when (onboardingCompleted) {
                        null -> { /* Loading — show nothing while DataStore initializes */ }
                        false -> OnboardingScreen(onGetStarted = viewModel::completeOnboarding)
                        true -> MainScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}
