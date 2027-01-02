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
import com.tajuli.scanner.api.ReadSession
import com.tajuli.scanner.api.GateSession

@Composable
internal fun WalletAccess(session: ReadSession) {
    val gate = session is GateSession
    val name = if (gate) "Gate.io" else "MEXC"
    val permission = if (gate) "Wallet read-only" else "SPOT_ACCOUNT_READ"
    val host = if (gate) "api.gateio.ws" else "api.mexc.com"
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
    }) { Text(if (active) "Clear $name access" else "Optional $name withdrawal fees") }
    if (!show) return

    // Never save these fields across process death or Activity recreation.
    var key by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { show = false },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("$name · read-only access") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Use a dedicated $permission key only. Never grant trading or withdrawal permissions. Skip this on an untrusted device or build.")
                Text("Refresh requests fee data from $host. The secret signs locally. Access is cleared when the app goes into the background.")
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
