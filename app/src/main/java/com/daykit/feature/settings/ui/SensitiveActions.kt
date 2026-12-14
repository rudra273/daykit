package com.daykit.feature.settings.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.*
import androidx.fragment.app.FragmentActivity
import com.daykit.AppContainer
import com.daykit.core.security.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext

/** An approval belongs to one callback and one unlocked session. No reusable grants. */
internal class SensitiveActionAuthorizer(
    val request: (String, () -> Unit) -> Unit,
) {
    operator fun invoke(description: String, action: () -> Unit) = request(description, action)
}

private class Request(val description: String, val generation: Long, val action: () -> Unit)

@Composable
internal fun rememberSensitiveActions(container: AppContainer): SensitiveActionAuthorizer {
    val keys = container.sensitiveKeyManager
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as FragmentActivity
    val biometric = remember(activity) { BiometricAuthenticator(activity) }
    var pending by remember { mutableStateOf<Request?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val unlocked by keys.unlockedFlow.collectAsState()
    val enabled by remember(container) {
        container.secureSettingRepository.observeBoolean(com.daykit.core.data.SecureSettingRepository.KEY_BIOMETRIC_ENABLED).catch { emit(false) }
    }.collectAsState(initial = null)
    DisposableEffect(keys) { onDispose { pending = null } }
    LaunchedEffect(unlocked) { if (!unlocked) pending = null }
    pending?.takeIf { unlocked }?.let { request ->
        fun finish(success: Boolean, message: String? = null) {
            if (pending !== request) return
            busy = false
            if (!success) {
                error = message ?: "Authentication failed"
                return
            }
            pending = null
            if (keys.isUnlocked() && keys.unlockGeneration() == request.generation &&
                !activity.isFinishing && !activity.isDestroyed
            ) request.action()
        }
        val kind = container.credentialRepository.credentialKind()
        ConfirmPinSheet(
            credentialKind = kind,
            title = "Confirm identity",
            message = request.description,
            onDismiss = { pending = null },
            error = error,
            onConfirm = { pin ->
                if (!busy) {
                    busy = true
                    scope.launch {
                        val result = withContext(Dispatchers.Default) {
                            container.credentialRepository.verify(pin.toCharArray())
                        }
                        finish(result == PinVerifyResult.Success, result.errorMessageOrNull(kind))
                    }
                }
            },
            showFingerprint = enabled == true && container.biometricUnlockManager.isEnrolled() && biometric.canAuthenticate(),
            onFingerprint = {
                if (!busy) {
                    val cipher = container.biometricUnlockManager.unlockCipher()
                    if (cipher == null) error = "Use your master credential"
                    else biometric.authenticate(
                        cipher, "Confirm identity", request.description,
                        onSuccess = { finish(container.biometricUnlockManager.verifyAuthenticatedCipher(it)) },
                        onError = { finish(false, it) },
                    )
                }
            },
        )
    }
    return remember(keys) {
        SensitiveActionAuthorizer { message, action ->
            if (keys.isUnlocked() && pending == null) {
                error = null
                busy = false
                pending = Request(message, keys.unlockGeneration(), action)
            }
        }
    }
}
