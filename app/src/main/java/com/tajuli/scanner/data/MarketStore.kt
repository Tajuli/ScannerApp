package com.tajuli.scanner.data

import android.content.Context
import androidx.core.content.edit
import androidx.room.Room
import androidx.room.withTransaction
import com.google.gson.Gson
import com.tajuli.scanner.api.MexcSession
import com.tajuli.scanner.engine.*
import com.tajuli.scanner.model.ScannerCoin
import com.tajuli.scanner.repository.ScannerRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex

class MarketStore internal constructor(private val context: Context) {
    private val db = Room.databaseBuilder(context, MarketDatabase::class.java, "markets.db").build()
    private val dao = db.dao()
    val mexcSession = MexcSession()
    val gateSession = com.tajuli.scanner.api.GateSession()
    private val swaps by lazy { com.tajuli.scanner.repository.SwapRepository() }
    private val engine by lazy { ScannerEngine(ScannerRepository(session = mexcSession, gateSession = gateSession)) }
    private val mutex = Mutex()
    private val gson = Gson()
    private val preferences = context.getSharedPreferences("scanner", Context.MODE_PRIVATE)
    private val config = MutableStateFlow(runCatching {
        gson.fromJson(preferences.getString("settings", null), Settings::class.java)
    }.getOrNull() ?: Settings())
    val settings = config.asStateFlow()
    val favorites = dao.favorites().map { rows -> rows.mapNotNull { decode(it.snapshot) } }.flowOn(Dispatchers.Default)
    val recent = dao.recent()
    private val result = MutableStateFlow<Scan?>(null)
    val scan = result.asStateFlow()
    private val status = MutableStateFlow<Progress?>(null)
    val progress = status.asStateFlow()

    private fun decode(json: String) = runCatching {
        val c = gson.fromJson(json, ScannerCoin::class.java)
        // Legacy CEX quotes used the entire purchase and combined transfer costs in USD.
        if (c.quoteSide == com.tajuli.scanner.model.QuoteSide.ASK && c.swap != null && c.swap.withdrawal == null)
            c.copy(swap = null, swapIssue = "Refresh to include withdrawal fee") else c
    }.getOrNull()

    fun history(id: String) = dao.history(id).map { rows ->
        rows.mapNotNull { decode(it.snapshot) }.reversed()
    }.flowOn(Dispatchers.Default)

    suspend fun favorite(c: ScannerCoin, add: Boolean) {
        if (add) dao.save(Favorite(c.key, gson.toJson(c))) else dao.remove(c.key)
    }

    fun configure(s: Settings) {
        require(s.quotes.valid && s.exchanges.isNotEmpty() && s.gateRange.valid && s.dexRange.valid)
        if (com.tajuli.scanner.model.Exchange.MEXC !in s.exchanges) mexcSession.clear()
        if (com.tajuli.scanner.model.Exchange.GATE !in s.exchanges) gateSession.clear()
        preferences.edit { putString("settings", gson.toJson(s)) }
        config.value = s
    }

    suspend fun restore() = withContext(Dispatchers.IO) {
        val record = dao.last() ?: return@withContext
        val rows = dao.at(record.time).mapNotNull { decode(it.snapshot) }
        result.compareAndSet(null, Scan(rows, record.scanned, rows.size, 0, record.failed, record.time, false))
    }

    suspend fun refresh(plan: QuotePlan) = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) return@withContext
        try {
            status.value = Progress()
            val favorites = dao.keys().toSet()
            val request = config.value
            val range = request.gateRange
            val retained = plan.preferred?.let { favorites + it } ?: favorites
            val screen = engine.scan(range.max, retained, range.min, request.exchanges) { status.value = it }
            val snapshot = plan.enrich(screen, request, favorites, { status.value = it }, swaps::check)
            ensureActive()
            val s = config.value
            val rows = snapshot.coins.map { Sample(it.key, snapshot.updated, gson.toJson(it)) }
            val send = s.alerts && MarketNotifications.allowed(context)
            val decisions = if (send) {
                val last = dao.alerts().associateBy { it.id }
                val prior = if (s.spike != null || s.liquidityChange != null)
                    dao.latest().associateBy { it.id } else emptyMap()
                snapshot.coins.filter { s.matches(it) && (!s.watchedOnly || it.key in favorites) }
                    .map { decide(s, it, prior[it.key]?.let { row -> decode(row.snapshot) }, last[it.key]) }
            } else emptyList()
            db.withTransaction {
                dao.insert(rows)
                rows.filter { it.id in favorites }.forEach { dao.updateFavorite(it.id, it.snapshot) }
                dao.record(ScanRecord(snapshot.updated, snapshot.scanned, rows.size, snapshot.failed))
                dao.trim()
                dao.prune()
                dao.updateAlerts(decisions.map { it.state })
            }
            result.value = snapshot
            if (send && config.value.alerts) MarketNotifications.post(context, decisions.mapNotNull { it.message })
        } finally {
            status.value = null
            mutex.unlock()
        }
    }

}
