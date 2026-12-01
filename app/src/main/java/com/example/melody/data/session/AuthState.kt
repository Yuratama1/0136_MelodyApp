package com.example.melody.data.session

sealed interface AuthState {
    data object Restoring : AuthState

    data object Unauthenticated : AuthState

    data class Authenticated(val session: AuthSession) : AuthState

    data class Error(
        val message: String,
        val recovery: Recovery = Recovery.RestoreSession,
    ) : AuthState {
        enum class Recovery { RestoreSession, ClearLocalSession }
    }
}
