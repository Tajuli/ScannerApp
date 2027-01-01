package com.tajuli.scanner.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Favorite(@PrimaryKey val id: String, val snapshot: String)

@Entity(primaryKeys = ["id", "time"], indices = [Index("time")])
data class Sample(val id: String, val time: Long, val snapshot: String)

@Entity
data class ScanRecord(@PrimaryKey val time: Long, val scanned: Int, val matched: Int, val failed: Int)

@Entity
data class AlertState(@PrimaryKey val id: String, val active: String, val sent: Long)

@Dao
interface MarketDao {
    @Query("SELECT * FROM Favorite") fun favorites(): Flow<List<Favorite>>
    @Query("SELECT id FROM Favorite") suspend fun keys(): List<String>
    @Upsert suspend fun save(row: Favorite)
    @Query("DELETE FROM Favorite WHERE id = :id") suspend fun remove(id: String)
    @Query("UPDATE Favorite SET snapshot = :json WHERE id = :id")
    suspend fun updateFavorite(id: String, json: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(rows: List<Sample>)
    @Query("SELECT * FROM Sample WHERE id = :id ORDER BY time DESC LIMIT 60")
    fun history(id: String): Flow<List<Sample>>
    @Query("SELECT * FROM Sample WHERE time = :time") suspend fun at(time: Long): List<Sample>
    @Query("SELECT * FROM Sample AS s WHERE time = (SELECT MAX(t.time) FROM Sample AS t WHERE t.id = s.id)")
    suspend fun latest(): List<Sample>
    @Query("DELETE FROM Sample WHERE time NOT IN (SELECT time FROM ScanRecord ORDER BY time DESC LIMIT 60)")
    suspend fun prune()

    @Upsert suspend fun record(row: ScanRecord)
    @Query("DELETE FROM ScanRecord WHERE time NOT IN (SELECT time FROM ScanRecord ORDER BY time DESC LIMIT 60)")
    suspend fun trim()
    @Query("SELECT * FROM ScanRecord ORDER BY time DESC LIMIT 12") fun recent(): Flow<List<ScanRecord>>
    @Query("SELECT * FROM ScanRecord ORDER BY time DESC LIMIT 1") suspend fun last(): ScanRecord?
    @Query("SELECT * FROM AlertState") suspend fun alerts(): List<AlertState>
    @Upsert suspend fun updateAlerts(rows: List<AlertState>)
}

@Database(entities = [Favorite::class, Sample::class, ScanRecord::class, AlertState::class], version = 1)
abstract class MarketDatabase : RoomDatabase() {
    abstract fun dao(): MarketDao
}
