package com.example.melody.app.navigation

import androidx.compose.runtime.*
import androidx.compose.material3.Text
import com.example.melody.core.common.UiState
import com.example.melody.data.session.AuthState
import com.example.melody.feature.catalog.CatalogDraft
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.melody.feature.auth.AuthViewModel
import com.example.melody.feature.auth.login.LoginScreen
import com.example.melody.feature.auth.recovery.ForgotPasswordScreen
import com.example.melody.feature.auth.recovery.ResetPasswordScreen
import com.example.melody.feature.home.HomeScreen
import com.example.melody.feature.library.LibraryScreen
import com.example.melody.feature.profile.ProfileScreen
import com.example.melody.feature.search.SearchScreen
import com.example.melody.feature.auth.register.RegisterScreen
import com.example.melody.feature.auth.verification.VerifyEmailScreen
import com.example.melody.feature.catalog.CatalogViewModel
import com.example.melody.feature.catalog.CatalogDetailScreen
import com.example.melody.feature.player.PlaybackViewModel
import com.example.melody.feature.player.NowPlayingScreen
import com.example.melody.feature.player.PlaybackQueueScreen
import com.example.melody.feature.musicbrainz.MusicBrainzScreen
import com.example.melody.feature.musicbrainz.MusicBrainzViewModel
import com.example.melody.feature.catalog.AdminCatalogScreen
import com.example.melody.data.repository.storage.CatalogFileUploadRepository

@Composable
fun MelodyNavHost(
    navController: NavHostController,
    authViewModel: AuthViewModel,
    catalogViewModel: CatalogViewModel,
    playbackViewModel: PlaybackViewModel,
    musicBrainzViewModel: MusicBrainzViewModel,
    catalogUploader: CatalogFileUploadRepository,
    modifier: Modifier = Modifier,
) {
    val profile by catalogViewModel.profile.collectAsState()
    val auth by authViewModel.authState.collectAsState()
    val user = (auth as? AuthState.Authenticated)?.session?.userId
    val admin = (profile as? UiState.Success)?.data?.let { it.id == user && it.role == "admin" } == true
    NavHost(
        navController = navController,
        startDestination = MelodyRoute.Home.route,
        modifier = modifier,
    ) {
        composable(MelodyRoute.Home.route) {
            HomeScreen(
                viewModel = catalogViewModel,
                playbackViewModel = playbackViewModel,
                onOpenDetail = { kind, id -> navController.navigate(CatalogRoute.detail(kind, id)) },
                onOpenSearch = { navController.navigate(MelodyRoute.Search.route) },
            )
        }
        composable(MelodyRoute.Search.route) {
            SearchScreen(catalogViewModel, playbackViewModel) { kind, id -> navController.navigate(CatalogRoute.detail(kind, id)) }
        }
        composable(MelodyRoute.Library.route) {
            LibraryScreen(catalogViewModel, playbackViewModel) { kind, id -> navController.navigate(CatalogRoute.detail(kind, id)) }
        }
        composable(MelodyRoute.Profile.route) {
            ProfileScreen(
                viewModel = authViewModel,
                catalogViewModel = catalogViewModel,

                onOpenAdminCatalog = { navController.navigate(AdminRoute.Catalog) },
            )
        }
        composable(AdminRoute.MusicBrainz) {
            if (admin) MusicBrainzScreen(musicBrainzViewModel,{ navController.popBackStack() }) { draft ->
                navController.previousBackStackEntry?.savedStateHandle?.set("candidate",draft)
                navController.popBackStack()
            } else Text("Akses Admin diperlukan.")
        }
        composable(AdminRoute.Catalog) { entry ->
            val candidate by entry.savedStateHandle.getStateFlow<CatalogDraft?>("candidate",null).collectAsState()
            if (admin) key(user) {
                AdminCatalogScreen(catalogViewModel,catalogUploader,
                    { navController.navigate(MelodyRoute.Profile.route) { popUpTo(AdminRoute.Catalog) { inclusive=true }; launchSingleTop=true } },
                    { musicBrainzViewModel.clear(); navController.navigate(AdminRoute.MusicBrainz) },
                    candidate,{ entry.savedStateHandle.set<CatalogDraft?>("candidate",null) })
            } else Text("Akses Admin diperlukan.")
        }
        composable(PlaybackRoute.NowPlaying) {
            NowPlayingScreen(
                playbackViewModel = playbackViewModel,
                catalogViewModel = catalogViewModel,
                onOpenQueue = { navController.navigate(PlaybackRoute.Queue) },
            )
        }
        composable(PlaybackRoute.Queue) {
            PlaybackQueueScreen(playbackViewModel)
        }
        composable(
            route = CatalogRoute.Detail,
            arguments = listOf(
                navArgument(CatalogRoute.KindArgument) { type = NavType.StringType },
                navArgument(CatalogRoute.IdArgument) { type = NavType.StringType },
            ),
        ) { entry ->
            CatalogDetailScreen(
                kind = entry.arguments?.getString(CatalogRoute.KindArgument).orEmpty(),
                id = entry.arguments?.getString(CatalogRoute.IdArgument).orEmpty(),
                viewModel = catalogViewModel,
                playbackViewModel = playbackViewModel,
                onBack = { navController.popBackStack() },
            )
        }
        composable(AuthRoute.Login) {
            LoginScreen(
                viewModel = authViewModel,
                onRegisterClick = { navController.navigate(AuthRoute.Register) },
                onForgotPasswordClick = { navController.navigate(AuthRoute.ForgotPassword) },
                onLoginSuccess = {},
            )
        }
        composable(AuthRoute.ForgotPassword) {
            ForgotPasswordScreen(
                viewModel = authViewModel,
                onBackToLogin = {
                    authViewModel.clearRecoveryState()
                    navController.popBackStack()
                },
                onContinueToReset = { email ->
                    navController.navigate("${AuthRoute.ResetPasswordBase}/${android.net.Uri.encode(email)}")
                },
            )
        }
        composable(
            route = AuthRoute.ResetPassword,
            arguments = listOf(navArgument(AuthRoute.EmailArgument) { type = NavType.StringType }),
        ) { entry ->
            val email = entry.arguments?.getString(AuthRoute.EmailArgument).orEmpty()
            ResetPasswordScreen(
                email = email,
                viewModel = authViewModel,
                onBack = {
                    authViewModel.clearPasswordResetState()
                    navController.popBackStack()
                },
                onResetSuccess = {
                    navController.navigate(AuthRoute.Login) {
                        popUpTo(AuthRoute.Login) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(AuthRoute.Register) {
            RegisterScreen(
                viewModel = authViewModel,
                onVerificationRequired = { email ->
                    navController.navigate("${AuthRoute.VerifyEmailBase}/${android.net.Uri.encode(email)}")
                },
            )
        }
        composable(
            route = AuthRoute.VerifyEmail,
            arguments = listOf(navArgument(AuthRoute.EmailArgument) { type = NavType.StringType }),
        ) { entry ->
            val email = entry.arguments?.getString(AuthRoute.EmailArgument).orEmpty()
            VerifyEmailScreen(
                email = email,
                viewModel = authViewModel,
                onBack = {
                    authViewModel.clearVerificationFlowState()
                    navController.popBackStack()
                },
                onVerified = {
                    authViewModel.clearVerificationFlowState()
                    navController.navigate(AuthRoute.Login) {
                        popUpTo(AuthRoute.Login) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}

object PlaybackRoute {
    const val NowPlaying = "now-playing"
    const val Queue = "playback-queue"
}

object AdminRoute { const val MusicBrainz = "admin-musicbrainz"; const val Catalog = "admin-catalog" }

object CatalogRoute {
    const val DetailBase = "catalog-detail"
    const val KindArgument = "kind"
    const val IdArgument = "id"
    const val Detail = "$DetailBase/{$KindArgument}/{$IdArgument}"
    fun detail(kind: String, id: String): String = "$DetailBase/${android.net.Uri.encode(kind)}/${android.net.Uri.encode(id)}"
}

object AuthRoute {
    const val Login = "login"
    const val ForgotPassword = "forgot-password"
    const val ResetPasswordBase = "reset-password"
    const val EmailArgument = "email"
    const val ResetPassword = "$ResetPasswordBase/{$EmailArgument}"
    const val Register = "register"
    const val VerifyEmailBase = "verify-email"
    const val VerifyEmail = "$VerifyEmailBase/{$EmailArgument}"
}
