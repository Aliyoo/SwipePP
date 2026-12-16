package com.example.ui

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.R

object PrivateVaultUnlocker {
    fun authenticate(
        activity: FragmentActivity,
        onUnlocked: () -> Unit,
        onFailed: (String?) -> Unit = {}
    ) {
        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            @Suppress("DEPRECATION")
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
        val canAuth = BiometricManager.from(activity).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onFailed(activity.getString(R.string.private_album_unlock_unavailable))
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val message = when (errorCode) {
                        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                        BiometricPrompt.ERROR_NO_BIOMETRICS,
                        BiometricPrompt.ERROR_HW_NOT_PRESENT,
                        BiometricPrompt.ERROR_HW_UNAVAILABLE ->
                            activity.getString(R.string.private_album_unlock_unavailable)
                        else -> errString.toString().ifBlank {
                            activity.getString(R.string.private_album_unlock_failed)
                        }
                    }
                    onFailed(message)
                }

                override fun onAuthenticationFailed() {
                    onFailed(activity.getString(R.string.private_album_unlock_failed))
                }
            }
        )
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.private_album_unlock_title))
            .setSubtitle(activity.getString(R.string.private_album_unlock_subtitle))
            .setConfirmationRequired(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(authenticators)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }
        runCatching { prompt.authenticate(builder.build()) }
            .onFailure { onFailed(activity.getString(R.string.private_album_unlock_unavailable)) }
    }
}
