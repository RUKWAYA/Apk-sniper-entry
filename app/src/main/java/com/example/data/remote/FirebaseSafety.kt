package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Guards Firebase and Credential Manager startup lookups so builds missing google-services.json
 * or running on restricted/OEM devices degrade gracefully instead of crashing in MainActivity.
 */
object FirebaseSafety {
    private const val TAG = "FirebaseSafety"

    fun isInitialized(context: Context): Boolean {
        val appContext = context.applicationContext
        return runCatching {
            FirebaseApp.getApps(appContext).isNotEmpty() ||
                FirebaseApp.initializeApp(appContext) != null
        }.onFailure { err ->
            Log.w(TAG, "FirebaseApp unavailable: ${err.message}")
        }.getOrDefault(false)
    }

    fun authOrNull(context: Context): FirebaseAuth? {
        if (!isInitialized(context)) return null
        return runCatching { Firebase.auth }
            .onFailure { err -> Log.w(TAG, "FirebaseAuth unavailable: ${err.message}") }
            .getOrNull()
    }

    fun firestoreOrNull(context: Context): FirebaseFirestore? {
        if (!isInitialized(context)) return null
        val appContext = context.applicationContext
        return runCatching {
            val dbId = appContext.getString(R.string.firestore_database_id).trim()
            if (dbId.isNotEmpty()) {
                FirebaseFirestore.getInstance(dbId)
            } else {
                FirebaseFirestore.getInstance()
            }
        }.onFailure { err ->
            Log.w(TAG, "FirebaseFirestore unavailable: ${err.message}")
        }.getOrNull()
    }

    fun credentialManagerOrNull(context: Context): CredentialManager? =
        runCatching { CredentialManager.create(context) }
            .onFailure { err -> Log.w(TAG, "CredentialManager unavailable: ${err.message}") }
            .getOrNull()

    @SuppressLint("DiscouragedApi")
    fun resolveDefaultWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName,
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId).trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
    }

    fun hasWebClientId(context: Context): Boolean = resolveDefaultWebClientId(context) != null
}
