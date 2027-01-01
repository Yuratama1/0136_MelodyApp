package com.example.melody.app.navigation

import com.example.melody.data.session.AuthState

/** Decides only client navigation; backend authorization remains authoritative. */
object AuthGuardPolicy {
    fun redirectFor(authState: AuthState, currentRoute: String?): String? {
        if (currentRoute == null) return null
        return when (authState) {
            AuthState.Restoring, is AuthState.Error -> null
            AuthState.Unauthenticated ->
                if (isProtected(currentRoute)) AuthRoute.Login else null
            is AuthState.Authenticated ->
                if (isAuthenticationRoute(currentRoute)) MelodyRoute.Home.route else null
        }
    }

    fun canDisplayRoute(authState: AuthState, currentRoute: String?): Boolean = when (authState) {
        AuthState.Restoring, is AuthState.Error -> false
        AuthState.Unauthenticated -> currentRoute != null && isAuthenticationRoute(currentRoute)
        is AuthState.Authenticated -> currentRoute != null && isProtected(currentRoute)
    }

    private fun isProtected(route: String): Boolean = MelodyRoute.entries.any { it.route == route } ||
        route == PlaybackRoute.NowPlaying || route == PlaybackRoute.Queue ||
        route == AdminRoute.MusicBrainz || route == AdminRoute.Catalog || route.startsWith(CatalogRoute.DetailBase + "/")

    private fun isAuthenticationRoute(route: String): Boolean = route in setOf(
        AuthRoute.Login,
        AuthRoute.Register,
        AuthRoute.VerifyEmail,
        AuthRoute.ForgotPassword,
        AuthRoute.ResetPassword,
    )
}
