package com.example.fitnessgo.auth

import kotlinx.coroutines.flow.Flow

// Application-side boundary for the Firebase Authentication service.
//
// Code outside this package does not need to know about Firebase users, credentials, or tokens.
interface AuthService {
    // Emits the persisted Firebase account, or null when the user is signed out.
    fun observeAccount(): Flow<Account?>

    // Exchanges a Google ID token for a Firebase session. The token is never logged or stored.
    suspend fun signInWithGoogle(idToken: String): Result<Account>

    // Clears the Firebase session on this device without modifying local workout data.
    fun signOut()
}
