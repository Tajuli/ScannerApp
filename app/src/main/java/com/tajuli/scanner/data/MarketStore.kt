package com.tajuli.scanner.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.google.gson.Gson
import com.tajuli.scanner.engine.*
import com.tajuli.scanner.model.ScannerCoin
import com.tajuli.scanner.repository.ScannerRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MarketStore private constructor(private val context: Context) {
    private val db = Room.databaseBuilder(context, MarketDatabase::class.java, "markets.db").build()
    private val dao = db.dao()
    private val engine by lazy { ScannerEngine(ScannerRepository()) }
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

    private fun decode(json: String) = runCatching { gson.fromJson(json, ScannerCoin::class.java) }.getOrNull()

    fun history(id: String) = dao.history(id).map { rows ->
        rows.mapNotNull { decode(it.snapshot) }.reversed()
    }.flowOn(Dispatchers.Default)

    suspend fun favorite(c: ScannerCoin, add: Boolean) {
        if (add) dao.save(Favorite(c.key, gson.toJson(c))) else dao.remove(c.key)
    }

    fun configure(s: Settings) {
        preferences.edit().putString("settings", gson.toJson(s)).apply()
        config.value = s
        AlertWorker.schedule(context, s)
    }

    suspend fun restore() = withContext(Dispatchers.IO) {
        val record = dao.last() ?: return@withContext
        val rows = dao.at(record.time).mapNotNull { decode(it.snapshot) }
        result.compareAndSet(null, Scan(rows, record.scanned, rows.size, 0, record.failed, record.time, false))
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) return@withContext
        try {
            status.value = Progress()
            val favorites = dao.keys().toSet()
            val snapshot = engine.scan(config.value.maxVolume, favorites) { status.value = it }
            ensureActive()
            val s = config.value
            val rows = snapshot.coins.map { Sample(it.key, snapshot.updated, gson.toJson(it)) }
            val send = s.alerts && AlertWorker.allowed(context)
            val decisions = if (send) {
                val last = dao.alerts().associateBy { it.id }
                val prior = if (s.spike != null || s.liquidityChange != null)
                    dao.latest().associateBy { it.id } else emptyMap()
                snapshot.coins.filter { it.key in favorites || (!s.watchedOnly && it.gateVolume <= s.maxVolume) }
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
            if (send && config.value.alerts) AlertWorker.post(context, decisions.mapNotNull { it.message })
        } finally {
            status.value = null
            mutex.unlock()
        }
    }

    companion object {
        @Volatile private var instance: MarketStore? = null
        fun get(context: Context): MarketStore = instance ?: synchronized(this) {
            instance ?: MarketStore(context.applicationContext).also { instance = it }
        }
    }
}
