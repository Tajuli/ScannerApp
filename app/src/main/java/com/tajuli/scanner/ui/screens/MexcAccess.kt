package com.tajuli.scanner.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.tajuli.scanner.api.MexcSession

@Composable
internal fun MexcAccess(session: MexcSession) {
    var show by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(session.active) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        session.clear()
        active = false
        show = false
    }
    OutlinedButton(onClick = {
        if (active) {
            session.clear()
            active = false
        } else show = true
    }) { Text(if (active) "Clear MEXC access" else "Optional MEXC transfer checks") }
    if (!show) return

    // Never save these fields across process death or Activity recreation.
    var key by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { show = false },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("MEXC network status") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Use a dedicated SPOT_ACCOUNT_READ key only. Never grant trading or withdrawal permissions. Skip this on an untrusted device or build.")
                Text("Refresh requests network data from api.mexc.com. The secret signs locally. Access is cleared when the app goes into the background.")
                OutlinedTextField(key, { key = it.trim() }, singleLine = true, label = { Text("Read-only API key") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(secret, { secret = it.trim() }, singleLine = true, label = { Text("API secret") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation())
            }
        }, confirmButton = {
            TextButton(onClick = {
                session.enable(key, secret)
                active = true
                show = false
            }, enabled = key.isNotBlank() && secret.isNotBlank()) { Text("Use this session") }
        }, dismissButton = { TextButton({ show = false }) { Text("Cancel") } })
}
