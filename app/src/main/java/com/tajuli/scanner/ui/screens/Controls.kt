package com.tajuli.scanner.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tajuli.scanner.data.*
import com.tajuli.scanner.model.*

@Composable
fun <T> Choice(value: T, options: List<T>, title: (T) -> String, select: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton({ expanded = true }) {
            Text(title(value))
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { item ->
                DropdownMenuItem({ Text(title(item)) }, { expanded = false; select(item) })
            }
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value, role = Role.Switch, onValueChange = set),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onCheckedChange = null)
    }
}

private class Fields {
    val values = mutableStateMapOf<String, String>()
    val errors = mutableStateMapOf<String, Boolean>()

    @Composable
    fun number(label: String, initial: Number?, min: Double = 0.0, max: Double = 1e15,
               integer: Boolean = false): Double? {
        val text = values[label] ?: initial?.toString().orEmpty()
        val parsed = text.toDoubleOrNull()?.takeIf { it in min..max && (!integer || it % 1 == 0.0) }
        val invalid = parsed == null && text.isNotBlank()
        SideEffect { errors[label] = invalid }
        OutlinedTextField(text, { values[label] = it.trim().take(24) }, Modifier.fillMaxWidth(),
            label = { Text(label) }, singleLine = true, isError = invalid)
        return parsed
    }
}

@Composable
fun FilterDialog(initial: Filters, watching: Boolean, dismiss: () -> Unit, apply: (Filters) -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    val fields = remember { Fields() }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Filter markets") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Choice(draft.chain, listOf(null) + Network.entries, { it?.title ?: "All chains" }) {
                draft = draft.copy(chain = it)
            }
            Choice(draft.risk, listOf(null) + Risk.entries, { it?.name ?: "All risk levels" }) {
                draft = draft.copy(risk = it)
            }
            Toggle("Open transfer route only", draft.requiresRoute(watching)) { draft = draft.copy(openRouteOnly = it) }
            Text("DEX above ask needs withdrawal. DEX below bid needs deposit. Turn off to include price-only rows without a gap.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(draft.dex, { draft = draft.copy(dex = it) }, Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("DEX name") })
            val min = fields.number("Minimum signed gap %", initial.minimum, -100.0)
            val max = fields.number("Maximum signed gap %", initial.maximum, -100.0)
            val depth = fields.number("Minimum liquidity USD", initial.liquidity)
            Text("24h volume · blank means no limit", style = MaterialTheme.typography.labelMedium)
            val gate = fields.number("Min CEX · USDT", initial.gateMin)
            val gateMax = fields.number("Max CEX · USDT", initial.gateMax)
            if (!VolumeRange(gate, gateMax).valid) Text("CEX minimum exceeds maximum")
            val volume = fields.number("Min DEX · USD", initial.volume)
            val dexMax = fields.number("Max DEX · USD", initial.dexMax)
            if (!VolumeRange(volume, dexMax).valid) Text("DEX minimum exceeds maximum")
            val score = fields.number("Minimum score 0–100", initial.score, max = 100.0, integer = true)
            SideEffect {
                draft = draft.copy(minimum = min, maximum = max, liquidity = depth, gateMin = gate,
                    gateMax = gateMax, volume = volume, dexMax = dexMax, score = score?.toInt() ?: 0)
            }
            if (min != null && max != null && min > max) Text("Minimum exceeds maximum")
        }
    }, confirmButton = {
        Button({ apply(draft) }, enabled = fields.errors.values.none { it } &&
            draft.gateRange.valid && draft.dexRange.valid &&
            (draft.minimum ?: -100.0) <= (draft.maximum ?: Double.MAX_VALUE)) { Text("Apply") }
    }, dismissButton = {
        TextButton({ apply(Filters(initial.search, initial.order)) }) { Text("Reset") }
    })
}

@Composable
fun SettingsPanel(initial: Settings, mexc: com.tajuli.scanner.api.MexcSession? = null,
                  gate: com.tajuli.scanner.api.GateSession? = null, save: (Settings) -> Unit) {
    val context = LocalContext.current
    val fields = remember { Fields() }
    var draft by remember { mutableStateOf(initial) }
    var saved by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(MarketNotifications.allowed(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = MarketNotifications.allowed(context)
    }
    Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Markets", style = MaterialTheme.typography.titleMedium)
        Text("Spot exchanges", style = MaterialTheme.typography.titleSmall)
        Text("Select one or more exchanges. Save, then tap Refresh on Scan or Watchlist.",
            style = MaterialTheme.typography.bodySmall)
        Exchange.entries.forEach { exchange ->
            Toggle(exchange.title, exchange in draft.exchanges) { enabled ->
                draft = draft.copy(exchanges = if (enabled) draft.exchanges + exchange else draft.exchanges - exchange)
            }
        }
        if (Exchange.GATE in draft.exchanges && gate != null) WalletAccess(gate)
        if (Exchange.MEXC in draft.exchanges) {
            Text("MEXC public mode covers a limited set of confirmed contracts. Transfer status is UNKNOWN without read-only access.",
                style = MaterialTheme.typography.bodySmall)
            if (mexc != null) WalletAccess(mexc)
        }
        if (draft.exchanges.isEmpty()) Text("Select at least one exchange.", color = MaterialTheme.colorScheme.error)
        HorizontalDivider()
        Text("CEX · 24h volume (USDT)", style = MaterialTheme.typography.titleSmall)
        Text("Blank means no limit. Set maximum to 0 for zero volume only. Volume limits apply to Scan and alerts. Watchlist keeps saved markets.",
            style = MaterialTheme.typography.bodySmall)
        val floor = fields.number("Minimum volume (optional)", initial.minVolume)
        val cap = fields.number("Maximum volume (optional)", initial.maxVolume)
        val validRange = VolumeRange(floor, cap).valid
        if (!validRange) Text("Minimum exceeds maximum", color = MaterialTheme.colorScheme.error)
        Text("DEX · 24h volume (USD)", style = MaterialTheme.typography.titleSmall)
        Text("Applies to the selected pool. Unknown volume is excluded when either limit is set.",
            style = MaterialTheme.typography.bodySmall)
        val dexMin = fields.number("Minimum DEX volume (optional)", initial.minDexVolume)
        val dexMax = fields.number("Maximum DEX volume (optional)", initial.maxDexVolume)
        val validDexRange = VolumeRange(dexMin, dexMax).valid
        if (!validDexRange) Text("DEX minimum exceeds maximum", color = MaterialTheme.colorScheme.error)
        Choice(draft.theme, listOf("System", "Light", "Dark"), { "Theme · $it" }) {
            draft = draft.copy(theme = it)
        }
        HorizontalDivider()
        Toggle("Market alerts", draft.alerts) { on ->
            draft = draft.copy(alerts = on)
            if (on && !allowed && Build.VERSION.SDK_INT >= 33)
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (draft.alerts && !allowed) Text("Notifications are off. Enable them in Android settings.",
            color = MaterialTheme.colorScheme.error)
        Toggle("Watchlist only", draft.watchedOnly) { draft = draft.copy(watchedOnly = it) }
        Text("Alerts are checked only when you tap Refresh.", style = MaterialTheme.typography.bodySmall)
        Text("Leave a rule blank to disable it. Changes compare the same pool across observations.",
            style = MaterialTheme.typography.bodySmall)
        val gap = fields.number("Absolute gap %", initial.gap, min = 0.01)
        val score = fields.number("Score 1–100", initial.score, 1.0, 100.0, integer = true)
        val change = fields.number("Liquidity change %", initial.liquidityChange, min = 0.01)
        val spike = fields.number("DEX 24h volume multiple (>1)", initial.spike, min = 1.000001)
        HorizontalDivider()
        Text("Swap quotes", style = MaterialTheme.typography.titleMedium)
        Text("Refresh checks up to the first selected number of matching routes. Use 0 for Details only. Net profit needs every cost. Enter 0 only for known zero costs.",
            style = MaterialTheme.typography.bodySmall)
        val q = initial.quotes
        val size = fields.number("Trade size USD", q.budget, min = 0.01, max = 1_000_000.0)
        val count = fields.number("Quotes per refresh (0–10)", q.count, max = 10.0, integer = true)
        val fee = fields.number("CEX taker fee %", q.takerPct, max = 99.99)
        val slip = fields.number("Slippage buffer %", q.bufferPct, max = 99.99)
        val transfer = fields.number("Other costs USD (exclude withdrawal)", q.otherUsd, max = 1_000_000.0)
        val gas = fields.number("Swap gas override USD", q.gasOverride, max = 1_000_000.0)
        Text("Withdrawal fees are deducted in tokens before quoting. If unavailable, enter the fee in Details for one refresh. Other costs apply to all routes. Exclude swap gas and embedded swap fees. Leave gas blank for KyberSwap’s estimate. Solana needs a gas override. Recheck assumptions per route.",
            style = MaterialTheme.typography.bodySmall)
        val options = QuoteOptions(size ?: 0.0, count?.toInt() ?: -1, fee, slip, transfer, gas)
        val valid = draft.exchanges.isNotEmpty() && validRange && validDexRange && fields.errors.values.none { it } &&
            options.valid &&
            (!draft.alerts || listOfNotNull(gap, score, change, spike).isNotEmpty())
        val result = draft.copy(minVolume = floor, maxVolume = cap, minDexVolume = dexMin, maxDexVolume = dexMax,
            gap = gap, score = score?.toInt(),
            liquidityChange = change, spike = spike, quotes = options)
        if (!valid) Text("Check the values, active rules and spread fields.", color = MaterialTheme.colorScheme.error)
        Button({ save(result); saved = true }, Modifier.fillMaxWidth(), enabled = valid) {
            Text(if (saved && result == initial) "Saved" else "Save settings")
        }
        Spacer(Modifier.height(18.dp))
    }
}
