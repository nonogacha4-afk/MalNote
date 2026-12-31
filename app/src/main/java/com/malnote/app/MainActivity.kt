package com.malnote.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.malnote.app.ui.MalNoteApp
import com.malnote.app.ui.MalNoteViewModel
import com.malnote.app.ui.theme.MalNoteTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MalNoteViewModel = viewModel()
            val themePref by vm.themePreference.collectAsStateWithLifecycle()
            MalNoteTheme(themePreference = themePref) {
                MalNoteApp(vm = vm)
            }
        }
    }
}
