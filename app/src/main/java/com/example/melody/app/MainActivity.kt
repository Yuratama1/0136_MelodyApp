package com.example.melody.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.example.melody.app.theme.MelodyTheme
import com.example.melody.app.shell.MelodyAppShell
import com.example.melody.feature.auth.AuthViewModel
import com.example.melody.feature.catalog.CatalogViewModel
import com.example.melody.feature.player.PlaybackViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val authViewModel: AuthViewModel by viewModels()
    private val catalogViewModel: CatalogViewModel by viewModels()
    private val playbackViewModel: PlaybackViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MelodyTheme {
                MelodyAppShell(authViewModel, catalogViewModel, playbackViewModel)
            }
        }
    }
}
