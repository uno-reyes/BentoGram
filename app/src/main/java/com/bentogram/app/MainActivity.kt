package com.bentogram.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.navigation.BentoNavHost
import com.bentogram.app.ui.theme.BentoGramTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as BentoGramApp
        val factory = MainViewModel.factory(app.repository, app.soundEngine, app.securePrefs)

        setContent {
            val vm: MainViewModel = viewModel(factory = factory)
            val profile by vm.profileFlow.collectAsState()
            val darkTheme = when (profile.darkModePref) {
                "DARK" -> true
                "LIGHT" -> false
                else -> isSystemInDarkTheme()
            }
            BentoGramTheme(
                darkTheme = darkTheme,
                reduceMotion = profile.reduceMotion
            ) {
                BentoNavHost(viewModel = vm)
            }
        }
    }
}
