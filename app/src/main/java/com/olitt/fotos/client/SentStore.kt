package com.olitt.fotos.client

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Lembra, foto por foto, o que já foi guardado e o que está na fila para enviar. */
class SentStore private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "envios.db", null, 1) {

    /** [saved] = está no servidor. Se false, já foi enviada mas alguém apagou lá. */
    data class Sent(val saved: Boolean, val size: Long)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE sent (id INTEGER PRIMARY KEY, saved INTEGER NOT NULL, size INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE queue (id INTEGER PRIMARY KEY)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun sent(): Map<Long, Sent> {
        val result = HashMap<Long, Sent>()
        readableDatabase.rawQuery("SELECT id, saved, size FROM sent", null).use { c ->
            while (c.moveToNext()) result[c.getLong(0)] = Sent(c.getInt(1) == 1, c.getLong(2))
        }
        return result
    }

    fun queue(): Set<Long> {
        val result = HashSet<Long>()
        readableDatabase.rawQuery("SELECT id FROM queue", null).use { c ->
            while (c.moveToNext()) result += c.getLong(0)
        }
        return result
    }

    fun put(changes: Map<Long, Sent>) {
        if (changes.isEmpty()) return
        transaction { db ->
            changes.forEach { (id, s) ->
                db.insertWithOnConflict(
                    "sent", null,
                    ContentValues().apply {
                        put("id", id)
                        put("saved", if (s.saved) 1 else 0)
                        put("size", s.size)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
        }
    }

    /** Guardada no servidor: anota e tira da fila de uma vez só. */
    fun markSent(id: Long, size: Long) = transaction { db ->
        db.insertWithOnConflict(
            "sent", null,
            ContentValues().apply {
                put("id", id)
                put("saved", 1)
                put("size", size)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        db.delete("queue", "id=?", arrayOf(id.toString()))
    }

    fun enqueue(ids: Collection<Long>) = transaction { db ->
        ids.forEach { id ->
            db.insertWithOnConflict("queue", null, ContentValues().apply { put("id", id) }, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    fun dequeue(id: Long) {
        writableDatabase.delete("queue", "id=?", arrayOf(id.toString()))
        changes.update { it + 1 }
    }

    fun clearQueue() = transaction { it.delete("queue", null, null) }

    /** Usado ao conectar em outro servidor. */
    fun clear() = transaction {
        it.delete("sent", null, null)
        it.delete("queue", null, null)
    }

    private fun transaction(block: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            block(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changes.update { it + 1 }
    }

    companion object {
        /** Muda sempre que o banco muda, para as telas se atualizarem. */
        val changes = MutableStateFlow(0)

        @Volatile
        private var instance: SentStore? = null

        fun get(ctx: Context): SentStore = instance ?: synchronized(this) {
            instance ?: SentStore(ctx.applicationContext).also { instance = it }
        }
    }
}
