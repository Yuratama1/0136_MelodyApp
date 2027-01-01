package com.example.melody.data.remote.auth.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AuthResendRequestDto(
    val type: String,
    val email: String,
)
