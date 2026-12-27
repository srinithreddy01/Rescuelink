package com.rescuelink.rescuelink

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

enum class MessageStatus { PENDING, SENT, DELIVERED, FAILED, RECEIVED }
enum class IncomingResult { STORED, DUPLICATE, CONFLICT }
data class StoredMessage(val id: String, val peer: String, val body: String, val incoming: Boolean, val status: MessageStatus, val createdAt: Long)

class MessageStore(context: Context, databaseName: String = "rescue_messages.db") : SQLiteOpenHelper(context.applicationContext, databaseName, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE messages (id TEXT PRIMARY KEY NOT NULL, peer TEXT NOT NULL, body TEXT NOT NULL, direction TEXT NOT NULL, status TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX messages_time ON messages(created_at)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw IllegalStateException("Message database migration required")
    }

    private fun validate(peer: String, body: String) {
        require(peer.isNotBlank() && peer.length <= 256)
        require(body.isNotBlank() && body.toByteArray(Charsets.UTF_8).size <= 4096)
    }
    private fun values(id: String, peer: String, body: String, direction: String, status: MessageStatus) = ContentValues().apply {
        put("id", id); put("peer", peer); put("body", body); put("direction", direction)
        put("status", status.name); put("created_at", System.currentTimeMillis())
    }
    fun enqueue(peer: String, body: String): String {
        validate(peer, body)
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow("messages", null, values(id, peer, body, "OUT", MessageStatus.PENDING))
        return id
    }
    fun all(): List<StoredMessage> {
        val result = mutableListOf<StoredMessage>()
        readableDatabase.rawQuery("SELECT id, peer, body, direction, status, created_at FROM messages ORDER BY created_at, id", null).use { c ->
            while (c.moveToNext()) result.add(StoredMessage(c.getString(0), c.getString(1), c.getString(2), c.getString(3) == "IN", MessageStatus.valueOf(c.getString(4)), c.getLong(5)))
        }
        return result
    }
    fun recordIncoming(id: String, peer: String, body: String): IncomingResult {
        validate(peer, body)
        require(runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false))
        val db = writableDatabase
        db.beginTransaction()
        try {
            val inserted = db.insertWithOnConflict("messages", null, values(id, peer, body, "IN", MessageStatus.RECEIVED), SQLiteDatabase.CONFLICT_IGNORE)
            val result = if (inserted != -1L) IncomingResult.STORED else {
                db.rawQuery("SELECT peer, body, direction FROM messages WHERE id = ?", arrayOf(id)).use { c ->
                    if (c.moveToFirst() && c.getString(0) == peer && c.getString(1) == body && c.getString(2) == "IN") IncomingResult.DUPLICATE else IncomingResult.CONFLICT
                }
            }
            db.setTransactionSuccessful()
            return result
        } finally { db.endTransaction() }
    }
    private fun transition(id: String, peer: String, from: MessageStatus, to: MessageStatus): Boolean {
        val v = ContentValues().apply { put("status", to.name) }
        return writableDatabase.update("messages", v, "id = ? AND peer = ? AND direction = ? AND status = ?", arrayOf(id, peer, "OUT", from.name)) == 1
    }
    fun markSent(id: String, peer: String) = transition(id, peer, MessageStatus.PENDING, MessageStatus.SENT)
    fun markFailed(id: String, peer: String) = transition(id, peer, MessageStatus.SENT, MessageStatus.FAILED)
    fun retry(id: String, peer: String) = transition(id, peer, MessageStatus.FAILED, MessageStatus.PENDING)
    fun acknowledge(id: String, peer: String): Boolean {
        val v = ContentValues().apply { put("status", MessageStatus.DELIVERED.name) }
        return writableDatabase.update("messages", v, "id = ? AND peer = ? AND direction = ? AND status IN (?, ?, ?)", arrayOf(id, peer, "OUT", "PENDING", "SENT", "FAILED")) == 1
    }
    fun recoverInFlight() {
        val v = ContentValues().apply { put("status", MessageStatus.PENDING.name) }
        writableDatabase.update("messages", v, "direction = ? AND status = ?", arrayOf("OUT", "SENT"))
    }
}
