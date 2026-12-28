package com.example.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.R

enum class DeviceAuthStatus {
    AVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE,
}

/**
 * Wraps AndroidX BiometricPrompt using BIOMETRIC_WEAK or DEVICE_CREDENTIAL so users can unlock
 * with biometrics and automatically fall back to their device PIN, pattern, or password.
 */
object AppLockHelper {
    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun checkStatus(context: Context): DeviceAuthStatus {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(ALLOWED_AUTHENTICATORS)) {
            BiometricManager.BIOMETRIC_SUCCESS -> DeviceAuthStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> DeviceAuthStatus.NOT_ENROLLED
            else -> DeviceAuthStatus.UNAVAILABLE
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (message: String, isCancelled: Boolean) -> Unit,
        title: String? = null,
        subtitle: String? = null,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    onError(errString.toString(), cancelled)
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title ?: activity.getString(R.string.lock_prompt_title))
            .setSubtitle(subtitle ?: activity.getString(R.string.lock_prompt_subtitle))
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()

        runCatching {
            prompt.authenticate(promptInfo)
        }.onFailure { err ->
            onError(err.localizedMessage ?: "Error", false)
        }
    }
}
