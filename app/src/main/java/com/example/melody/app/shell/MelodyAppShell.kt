package com.example.melody.app.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.example.melody.app.navigation.MelodyNavHost
import com.example.melody.app.navigation.MelodyRoute
import com.example.melody.app.navigation.PlaybackRoute
import com.example.melody.app.navigation.CatalogRoute
import com.example.melody.app.navigation.AdminRoute
import com.example.melody.app.navigation.AuthGuardPolicy
import com.example.melody.core.common.UiState
import com.example.melody.data.repository.auth.LogoutResult
import com.example.melody.data.session.AuthState
import com.example.melody.feature.auth.AuthViewModel
import com.example.melody.feature.catalog.CatalogViewModel
import com.example.melody.feature.player.PlaybackViewModel
import com.example.melody.feature.player.PlaybackBar
import com.example.melody.feature.musicbrainz.MusicBrainzViewModel
import com.example.melody.data.repository.storage.CatalogFileUploadRepository

@Composable
fun MelodyAppShell(
    authViewModel: AuthViewModel,
    catalogViewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
    musicBrainzViewModel: MusicBrainzViewModel,
    catalogUploader: CatalogFileUploadRepository,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val authState by authViewModel.authState.collectAsState()
    val logoutState by authViewModel.logoutState.collectAsState()
    val route = currentDestination?.route
    val showBottomBar = authState is AuthState.Authenticated &&
        (MelodyRoute.entries.any { it.route == route } || route == PlaybackRoute.NowPlaying || route == PlaybackRoute.Queue ||
            route == AdminRoute.Catalog || route?.startsWith(CatalogRoute.DetailBase + "/") == true)
    val canRenderNavHost = AuthGuardPolicy.canDisplayRoute(authState, route) ||
        (route == null && (authState is AuthState.Authenticated || authState == AuthState.Unauthenticated))
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(authState, route) {
        val redirect = AuthGuardPolicy.redirectFor(authState, route) ?: return@LaunchedEffect
        navController.navigate(redirect) {
            when (authState) {
                AuthState.Unauthenticated -> popUpTo(MelodyRoute.Home.route) { inclusive = true }
                is AuthState.Authenticated -> popUpTo(com.example.melody.app.navigation.AuthRoute.Login) { inclusive = true }
                else -> Unit
            }
            launchSingleTop = true
        }
    }

    LaunchedEffect(logoutState) {
        when (val result = logoutState) {
            is UiState.Success -> {
                snackbarHostState.showSnackbar(
                    when (result.data) {
                        LogoutResult.ServerConfirmed -> "Logout berhasil."
                        LogoutResult.LocalOnly -> "Sesi lokal diakhiri, tetapi server belum mengonfirmasi logout."
                    },
                )
                authViewModel.clearLogoutState()
            }
            is UiState.Error -> {
                snackbarHostState.showSnackbar(result.message)
                authViewModel.clearLogoutState()
            }
            else -> Unit
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    PlaybackBar(
                        playbackViewModel,
                        onOpenNowPlaying = {
                            if (route != PlaybackRoute.NowPlaying) navController.navigate(PlaybackRoute.NowPlaying)
                        },
                        onOpenQueue = {
                            if (route != PlaybackRoute.Queue) navController.navigate(PlaybackRoute.Queue)
                        },
                    )
                    NavigationBar(
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp,
                    ) {
                        MelodyRoute.entries.forEach { destination ->
                            val selected = currentDestination?.route == destination.route ||
                                (route == AdminRoute.Catalog && destination == MelodyRoute.Profile)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = destination.icon,
                                        contentDescription = destination.label,
                                    )
                                },
                                label = { Text(destination.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            if (canRenderNavHost) {
                MelodyNavHost(
                    navController = navController,
                    authViewModel = authViewModel,
                    catalogViewModel = catalogViewModel,
                    playbackViewModel = playbackViewModel,
                    musicBrainzViewModel = musicBrainzViewModel,
                    catalogUploader = catalogUploader,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!AuthGuardPolicy.canDisplayRoute(authState, route)) {
                Surface(Modifier.fillMaxSize()) {
                    when (authState) {
                        AuthState.Restoring -> Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        is AuthState.Error -> {
                            val error = authState as AuthState.Error
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                            ) {
                                Text(error.message)
                                Button(onClick = authViewModel::retrySessionRecovery) {
                                    Text("Coba lagi")
                                }
                            }
                        }
                        else -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                }
            }
        }
    }
}
