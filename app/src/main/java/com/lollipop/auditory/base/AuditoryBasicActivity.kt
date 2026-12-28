package com.lollipop.auditory.base

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import com.lollipop.auditory.state.UIStateRepository

abstract class AuditoryBasicActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        updateDarkMode(resources.configuration)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateDarkMode(newConfig)
    }

    private fun updateDarkMode(config: Configuration) {
        UIStateRepository.onDarkModeChanged(checkUiModeIsDark(config.uiMode))
    }

    private fun checkUiModeIsDark(uiMode: Int): Boolean {
        return (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

}
