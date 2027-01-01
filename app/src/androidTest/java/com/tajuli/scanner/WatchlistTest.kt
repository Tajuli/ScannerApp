package com.tajuli.scanner

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.tajuli.scanner.data.Favorite
import com.tajuli.scanner.data.MarketDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WatchlistTest {
    @Test fun favoriteSurvivesReopenUpdatesAndCanBeRemoved() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "watch-test.db"
        val id = "base:0x" + "ab".repeat(20)
        fun open() = Room.databaseBuilder(context, MarketDatabase::class.java, name).build()
        context.deleteDatabase(name)
        try {
            val first = open()
            try {
                first.dao().save(Favorite(id, "initial"))
            } finally {
                first.close()
            }
            val second = open()
            try {
                val dao = second.dao()
                assertEquals(listOf(id), dao.keys())
                dao.updateFavorite(id, "updated")
                assertEquals("updated", dao.favorites().first().single().snapshot)
                dao.remove(id)
                assertTrue(dao.favorites().first().isEmpty())
            } finally {
                second.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
