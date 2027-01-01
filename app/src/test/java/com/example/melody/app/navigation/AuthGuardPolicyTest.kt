package com.example.melody.app.navigation

import com.example.melody.data.session.AuthSession
import com.example.melody.data.session.AuthState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthGuardPolicyTest {
    @Test
    fun unauthenticatedUserIsRedirectedFromEveryProtectedRoute() {
        MelodyRoute.entries.forEach { route ->
            assertEquals(AuthRoute.Login, AuthGuardPolicy.redirectFor(AuthState.Unauthenticated, route.route))
            assertFalse(AuthGuardPolicy.canDisplayRoute(AuthState.Unauthenticated, route.route))
        }
    }

    @Test
    fun authenticationRoutesRemainPublicAndRestorationNeverRedirects() {
        listOf(AuthRoute.Login, AuthRoute.Register, AuthRoute.VerifyEmail, AuthRoute.ForgotPassword, AuthRoute.ResetPassword)
            .forEach { route ->
                assertNull(AuthGuardPolicy.redirectFor(AuthState.Unauthenticated, route))
                assertTrue(AuthGuardPolicy.canDisplayRoute(AuthState.Unauthenticated, route))
                assertNull(AuthGuardPolicy.redirectFor(AuthState.Restoring, route))
                assertFalse(AuthGuardPolicy.canDisplayRoute(AuthState.Restoring, route))
            }
    }

    @Test
    fun authenticatedUserCanAccessProtectedRoutesAndAuthRoutesReturnHome() {
        val authenticated = AuthState.Authenticated(
            AuthSession("access", "refresh", "bearer", "user", "user@example.com", null, 1_900_000_000),
        )
        MelodyRoute.entries.forEach { route ->
            assertNull(AuthGuardPolicy.redirectFor(authenticated, route.route))
            assertTrue(AuthGuardPolicy.canDisplayRoute(authenticated, route.route))
        }
        assertEquals(MelodyRoute.Home.route, AuthGuardPolicy.redirectFor(authenticated, AuthRoute.Login))
        assertEquals(MelodyRoute.Home.route, AuthGuardPolicy.redirectFor(authenticated, AuthRoute.Register))
        assertNull(AuthGuardPolicy.redirectFor(authenticated, AdminRoute.MusicBrainz))
        assertTrue(AuthGuardPolicy.canDisplayRoute(authenticated, AdminRoute.MusicBrainz))
        assertEquals(AuthRoute.Login, AuthGuardPolicy.redirectFor(AuthState.Unauthenticated, AdminRoute.MusicBrainz))
        assertFalse(AuthGuardPolicy.canDisplayRoute(AuthState.Unauthenticated, AdminRoute.MusicBrainz))
        assertFalse(AuthGuardPolicy.canDisplayRoute(AuthState.Unauthenticated, AdminRoute.Catalog))
    }

    @Test
    fun errorStateDoesNotDisplayProtectedOrAuthenticationContentUntilRetry() {
        val error = AuthState.Error("Session belum dapat dipastikan")
        assertFalse(AuthGuardPolicy.canDisplayRoute(error, MelodyRoute.Home.route))
        assertFalse(AuthGuardPolicy.canDisplayRoute(error, AuthRoute.Login))
        assertNull(AuthGuardPolicy.redirectFor(error, MelodyRoute.Profile.route))
    }

    @Test
    fun stableDestinationDoesNotRequestAnotherRedirect() {
        assertNull(AuthGuardPolicy.redirectFor(AuthState.Unauthenticated, AuthRoute.Login))
        val authenticated = AuthState.Authenticated(
            AuthSession("access", "refresh", "bearer", "user", "user@example.com", null, 1_900_000_000),
        )
        assertNull(AuthGuardPolicy.redirectFor(authenticated, MelodyRoute.Home.route))
    }
}
