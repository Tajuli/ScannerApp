package com.tajuli.scanner.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tajuli.scanner.model.*
import com.tajuli.scanner.ui.components.*
import com.tajuli.scanner.viewmodel.HomeViewModel
import kotlinx.coroutines.*

private val tabs = listOf("Scan" to Icons.Default.Home, "Watchlist" to Icons.Default.Star,
    "Activity" to Icons.AutoMirrored.Filled.List, "Settings" to Icons.Default.Settings)

@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val store = viewModel.store
    val settings by store.settings.collectAsStateWithLifecycle()
    val dark = settings.theme == "Dark" || (settings.theme == "System" && isSystemInDarkTheme())
    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF78E3CF),
        background = Color(0xFF0C151C), surface = Color(0xFF0C151C), surfaceContainerLow = Color(0xFF16242E),
        primaryContainer = Color(0xFF12473F), onPrimaryContainer = Color(0xFF95F4DB),
        secondaryContainer = Color(0xFF16453D), onSecondaryContainer = Color(0xFF95F4DB))
    else lightColorScheme(primary = Color(0xFF006B5F), background = Color(0xFFF2F6F7),
        surfaceContainerLow = Color.White, primaryContainer = Color(0xFFCEEDE7),
        onPrimaryContainer = Color(0xFF00443B), secondaryContainer = Color(0xFFCEEDE7),
        onSecondaryContainer = Color(0xFF00443B))) {
        val watched by viewModel.watch.collectAsStateWithLifecycle()
        var page by rememberSaveable { mutableIntStateOf(if (watched) 1 else 0) }
        var detail by remember { mutableStateOf<ScannerCoin?>(null) }
        val scan by store.scan.collectAsStateWithLifecycle()
        val favorites by viewModel.favorites.collectAsStateWithLifecycle()
        val keys = remember(favorites) { favorites.map { it.key }.toSet() }
        val selected = detail
        BackHandler(selected != null || page != 0) {
            if (selected != null) detail = null else { page = 0; viewModel.watch.value = false }
        }
        if (selected != null) {
            val current = scan?.coins?.find { it.key == selected.key } ?: favorites.find { it.key == selected.key } ?: selected
            Details(current, current.key in keys, viewModel, { detail = null })
        } else Scaffold(bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, (title, icon) ->
                    NavigationBarItem(page == index, {
                        page = index
                        viewModel.watch.value = index == 1
                    }, icon = { Icon(icon, null) }, label = { Text(title) })
                }
            }
        }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (page == 0) "ScannerApp" else tabs[page].first,
                        Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (page < 2) {
                        val progress by store.progress.collectAsStateWithLifecycle()
                        Button(onClick = viewModel::refresh, enabled = progress == null) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (progress == null) "Refresh" else "Scanning…")
                        }
                    }
                }
                when (page) {
                    3 -> SettingsPanel(settings, store.mexcSession, store.gateSession, store::configure)
                    2 -> ActivityPanel(viewModel) { detail = it }
                    else -> Markets(viewModel, keys, watched, { page = 3 }) { detail = it }
                }
            }
        }
    }
}

@Composable
private fun Markets(vm: HomeViewModel, keys: Set<String>, watch: Boolean, settings: () -> Unit,
                    open: (ScannerCoin) -> Unit) {
    val config by vm.store.settings.collectAsStateWithLifecycle()
    val result by vm.results.collectAsStateWithLifecycle()
    val f by vm.filters.collectAsStateWithLifecycle()
    val scan by vm.store.scan.collectAsStateWithLifecycle()
    val progress by vm.store.progress.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var showFilters by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(f, watch) { list.scrollToItem(0) }
    if (showFilters) FilterDialog(f, watch, { showFilters = false }) { vm.filters.value = it; showFilters = false }
    val p = progress
    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(f.search, { vm.filters.value = f.copy(search = it.take(150)) },
            Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.large,
            placeholder = { Text("Symbol, CEX, DEX or contract", maxLines = 1) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = if (f.search.isBlank()) null else ({
                IconButton({ vm.filters.value = f.copy(search = "") }) { Icon(Icons.Default.Close, "Clear") }
            }))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Choice(f.order, Order.entries, { it.title }) { vm.filters.value = f.copy(order = it) }
        TextButton({ showFilters = true }) {
            Text(if (f == Filters(f.search, f.order)) "Filters" else "Filters •")
        }
        ExportButton(result.rows)
    }
    if (p != null) {
        if (p.total == 0) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LinearProgressIndicator(progress = { p.done.toFloat() / p.total }, modifier = Modifier.fillMaxWidth())
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(14.dp, 6.dp, 14.dp, 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("summary") {
            val current = scan
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(config.exchanges.joinToString("  ·  ") { it.title },
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("${current?.scanned ?: 0} scanned   ·   ${result.rows.size} of ${result.total} ${if (watch) "saved" else "matched"}",
                    style = MaterialTheme.typography.titleSmall)
                Text(when {
                    p?.quoting == true -> "Checking swap quotes  ${p.done} / ${p.total}"
                    p != null && p.total > 0 -> "Checking DEX contracts  ${p.done} / ${p.total}"
                    p != null -> "Loading spot markets…"
                    current != null -> "Last scan  ${time(current.updated)}"
                    else -> "No completed scan"
                }, style = MaterialTheme.typography.bodySmall)
                if (current != null && p == null) {
                    val stats = remember(current) {
                        current.coins.count { it.swap != null } to current.coins.count { it.swapIssue != null }
                    }
                    Text("Swap quotes · ${stats.first} received · ${stats.second} unavailable",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (result.priceOnly > 0 && f.requiresRoute(watch)) {
                    Text("${result.priceOnly} price-only matches hidden · no confirmed transfer or bid/ask gap",
                        style = MaterialTheme.typography.bodySmall)
                }
                val problem = error ?: current?.takeIf { it.failed > 0 }?.let {
                    "Partial scan · ${it.failed} contracts failed" + if (it.limited) " (rate limit)" else ""
                }
                if (current != null && current.unavailable.isNotEmpty()) {
                    Text("Unavailable · " + current.unavailable.joinToString { it.title },
                        color = MaterialTheme.colorScheme.error)
                }
                if (problem != null) {
                    Text(problem, color = MaterialTheme.colorScheme.error)
                    Text("Tap Refresh to retry.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (result.rows.isEmpty() && p == null && error == null) item("empty") {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(when {
                    result.total > 0 && result.total == result.priceOnly && f.requiresRoute(watch) ->
                        "No open same-chain routes with a quoted gap."
                    result.total > 0 -> "No matches for these filters."
                    watch -> "Tap a star to save a market."
                    scan == null -> "Tap Refresh to scan markets."
                    else -> "No matching pools. Tap Refresh or check the CEX and DEX limits."
                })
                if (result.priceOnly > 0 && f.requiresRoute(watch)) {
                    TextButton({ vm.filters.value = f.copy(openRouteOnly = false, minimum = null, maximum = null) }) {
                        Text("Include price-only markets")
                    }
                }
                if (result.total > 0 && f != Filters()) TextButton({ vm.filters.value = Filters() }) { Text("Clear filters") }
                else if (!watch && scan != null) TextButton(settings) { Text("Scan settings") }
            }
        }
        items(result.rows, key = { it.key }) { c ->
            CoinCard(c, c.key in keys, c.observed != scan?.updated || error != null || c.exchange !in config.exchanges,
                onToggle = { vm.toggle(c) }, open = { open(c) })
        }
    }
}

@Composable
private fun ExportButton(rows: List<ScannerCoin>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(emptyList<ScannerCoin>()) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val snapshot = pending
        pending = emptyList()
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.bufferedWriter().use { writer ->
                    writer.write(csv(snapshot))
                } }.isSuccess
            }
            Toast.makeText(context, if (ok) "CSV saved" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }
    TextButton(onClick = { pending = rows; export.launch("ScannerApp.csv") }, enabled = rows.isNotEmpty()) {
        Text("CSV")
    }
}
